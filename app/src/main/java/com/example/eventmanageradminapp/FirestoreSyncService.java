package com.example.eventmanageradminapp;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Synchronises local SQLite data with Google Cloud Firestore in both directions.
 *
 * Responsibilities:
 * 1. Push queued local event and session changes to Firestore.
 * 2. Preserve local deletions as cloud tombstones so other devices can learn
 *    that a record was deleted.
 * 3. Pull remote events and sessions into SQLite without re-queueing them.
 * 4. Preserve stable document IDs and event/session relationships.
 * 5. Protect local records that still have pending local changes.
 * 6. Retain failed push operations in SQLite for retry.
 * 7. Report synchronisation progress and results to the UI and WorkManager.
 *
 * Firestore documents use event_<localId> and session_<localId> IDs for
 * compatibility with the existing uploaded data. Devices should complete an
 * initial sync before independently creating records while offline.
 */
public class FirestoreSyncService {

    private static final String COLLECTION_EVENTS = "events";
    private static final String COLLECTION_SESSIONS = "sessions";

    private static final String DOCUMENT_PREFIX_EVENT = "event_";
    private static final String DOCUMENT_PREFIX_SESSION = "session_";

    private final Context context;
    private final DatabaseHelper databaseHelper;
    private final FirebaseFirestore firestore;
    private final ExecutorService executorService;
    private final Handler mainHandler;

    private boolean syncInProgress = false;

    public FirestoreSyncService(Context context) {
        this.context = context.getApplicationContext();
        this.databaseHelper = new DatabaseHelper(this.context);
        this.firestore = FirebaseFirestore.getInstance();
        this.executorService = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public interface SyncCallback {
        void onSyncStarted(int totalOperations);
        void onProgress(int completed, int total, int succeeded, int failed);
        void onSyncCompleted(SyncResult result);
        void onSyncError(String message);
    }

    public static class SyncResult {
        private final int totalOperations;
        private final int succeeded;
        private final int failed;
        private final int remaining;

        public SyncResult(int totalOperations, int succeeded, int failed, int remaining) {
            this.totalOperations = totalOperations;
            this.succeeded = succeeded;
            this.failed = failed;
            this.remaining = remaining;
        }

        public int getTotalOperations() { return totalOperations; }
        public int getSucceeded() { return succeeded; }
        public int getFailed() { return failed; }
        public int getRemaining() { return remaining; }

        public boolean isSuccessful() {
            return failed == 0 && remaining == 0;
        }
    }

    /**
     * Performs push first, then pull. The entire operation runs off the UI thread.
     */
    public void syncAll(SyncCallback callback) {
        if (callback == null) return;

        synchronized (this) {
            if (syncInProgress) {
                postError(callback, "Synchronisation is already in progress.");
                return;
            }
            syncInProgress = true;
        }

        executorService.execute(() -> {
            int totalOperations = 0;
            int succeeded = 0;
            int failed = 0;

            try {
                if (!isNetworkAvailable()) {
                    postError(callback,
                            "No network connection is available. Changes remain saved locally.");
                    return;
                }

                // Anonymous Authentication must be enabled in Firebase Console.
                FirebaseAuth auth = FirebaseAuth.getInstance();
                if (auth.getCurrentUser() == null) {
                    Tasks.await(auth.signInAnonymously());
                }

                ArrayList<DatabaseHelper.PendingSyncOperation> operations =
                        databaseHelper.getPendingSyncOperations();
                totalOperations = operations.size();
                final int initialTotal = totalOperations;

                postToMainThread(() -> callback.onSyncStarted(initialTotal));

                int completed = 0;
                for (DatabaseHelper.PendingSyncOperation operation : operations) {
                    try {
                        processOperation(operation);
                        if (databaseHelper.markSyncOperationComplete(operation.getQueueId())) {
                            succeeded++;
                        } else {
                            // A newer operation may have replaced the queue entry.
                            failed++;
                        }
                    } catch (Exception exception) {
                        failed++;
                        android.util.Log.e("FirestoreSyncService",
                                "Failed to push " + operation.getEntityType()
                                        + " ID " + operation.getEntityId(), exception);
                    }

                    completed++;
                    final int completedCount = completed;
                    final int succeededCount = succeeded;
                    final int failedCount = failed;
                    postToMainThread(() -> callback.onProgress(
                            completedCount, initialTotal, succeededCount, failedCount));
                }

                // Pull after pushing so this device's latest successful writes are included.
                int pulled = pullRemoteChanges();
                succeeded += pulled;

                SyncResult result = new SyncResult(
                        totalOperations, succeeded, failed,
                        databaseHelper.getPendingSyncCount());

                postToMainThread(() -> callback.onSyncCompleted(result));

            } catch (Exception exception) {
                android.util.Log.e("FirestoreSyncService",
                        "Bidirectional synchronisation failed.", exception);
                String message = exception.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "An unexpected error prevented synchronisation.";
                }
                postError(callback, message);
            } finally {
                synchronized (FirestoreSyncService.this) {
                    syncInProgress = false;
                }
            }
        });
    }

    /**
     * Downloads Firestore events and sessions into SQLite without uploading
     * local queued changes. Remote database methods do not enqueue new uploads.
     */
    public void syncFromCloud(SyncCallback callback) {
        if (callback == null) return;

        synchronized (this) {
            if (syncInProgress) {
                postError(callback, "Synchronisation is already in progress.");
                return;
            }
            syncInProgress = true;
        }

        executorService.execute(() -> {
            try {
                if (!isNetworkAvailable()) {
                    postError(callback,
                            "No network connection is available. Please connect and try again.");
                    return;
                }

                // Anonymous Authentication must be enabled in Firebase Console.
                FirebaseAuth auth = FirebaseAuth.getInstance();
                if (auth.getCurrentUser() == null) {
                    Tasks.await(auth.signInAnonymously());
                }

                postToMainThread(() -> callback.onSyncStarted(0));

                // This method pulls events first, then sessions, preserving their relationships.
                int downloaded = pullRemoteChanges();

                postToMainThread(() -> callback.onProgress(
                        downloaded, downloaded, downloaded, 0));

                // Download-only success is independent of any queued local uploads.
                SyncResult result = new SyncResult(downloaded, downloaded, 0, 0);
                postToMainThread(() -> callback.onSyncCompleted(result));

            } catch (Exception exception) {
                android.util.Log.e("FirestoreSyncService",
                        "Download from Firestore failed.", exception);
                String message = exception.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "An unexpected error prevented downloading from the cloud.";
                }
                postError(callback, message);
            } finally {
                synchronized (FirestoreSyncService.this) {
                    syncInProgress = false;
                }
            }
        });
    }

    /**
     * Pushes a queued local change. Deletes are represented by tombstones rather
     * than physically deleting the cloud document, allowing other devices to pull them.
     */
    private void processOperation(DatabaseHelper.PendingSyncOperation operation)
            throws Exception {
        String entityType = operation.getEntityType();
        long entityId = operation.getEntityId();
        String operationType = operation.getOperation();

        if (entityId <= 0) {
            throw new IllegalArgumentException("Invalid local record ID: " + entityId);
        }

        if (DatabaseHelper.ENTITY_EVENT.equals(entityType)) {
            String documentId = eventDocumentId(entityId);

            if (DatabaseHelper.OPERATION_DELETE.equals(operationType)) {
                Map<String, Object> tombstone = new HashMap<>();
                tombstone.put("localId", entityId);
                tombstone.put("recordType", DatabaseHelper.ENTITY_EVENT);
                tombstone.put("deleted", true);
                tombstone.put("updatedAt", System.currentTimeMillis());
                awaitTask(firestore.collection(COLLECTION_EVENTS)
                        .document(documentId).set(tombstone, SetOptions.merge()));
                return;
            }

            if (!DatabaseHelper.OPERATION_UPSERT.equals(operationType)) {
                throw new IllegalArgumentException("Unsupported event operation: " + operationType);
            }
            Event event = databaseHelper.getEventById(entityId);
            if (event == null) {
                throw new IllegalStateException("Event " + entityId + " is missing from SQLite.");
            }
            awaitTask(firestore.collection(COLLECTION_EVENTS)
                    .document(documentId).set(eventToMap(event), SetOptions.merge()));

        } else if (DatabaseHelper.ENTITY_SESSION.equals(entityType)) {
            String documentId = sessionDocumentId(entityId);

            if (DatabaseHelper.OPERATION_DELETE.equals(operationType)) {
                Map<String, Object> tombstone = new HashMap<>();
                tombstone.put("localId", entityId);
                tombstone.put("recordType", DatabaseHelper.ENTITY_SESSION);
                tombstone.put("deleted", true);
                tombstone.put("updatedAt", System.currentTimeMillis());
                awaitTask(firestore.collection(COLLECTION_SESSIONS)
                        .document(documentId).set(tombstone, SetOptions.merge()));
                return;
            }

            if (!DatabaseHelper.OPERATION_UPSERT.equals(operationType)) {
                throw new IllegalArgumentException("Unsupported session operation: " + operationType);
            }
            Session session = databaseHelper.getSessionById(entityId);
            if (session == null) {
                throw new IllegalStateException("Session " + entityId + " is missing from SQLite.");
            }
            if (session.getEventId() > 0 && !databaseHelper.eventExists(session.getEventId())) {
                throw new IllegalStateException(
                        "The parent event for session " + entityId + " no longer exists in SQLite.");
            }
            awaitTask(firestore.collection(COLLECTION_SESSIONS)
                    .document(documentId).set(sessionToMap(session), SetOptions.merge()));
        } else {
            throw new IllegalArgumentException("Unsupported entity type: " + entityType);
        }
    }

    /**
     * Downloads remote events first and then sessions. Downloaded records are
     * written through DatabaseHelper remote methods that do not queue uploads.
     *
     * @return number of remote records applied locally
     */
    private int pullRemoteChanges() throws Exception {
        int applied = 0;

        QuerySnapshot eventSnapshot =
                awaitTask(firestore.collection(COLLECTION_EVENTS).get());

        for (DocumentSnapshot document : eventSnapshot.getDocuments()) {
            long localId = readLong(document, "localId", parseDocumentId(document.getId()));
            if (localId <= 0) continue;

            if (databaseHelper.hasPendingSyncOperation(DatabaseHelper.ENTITY_EVENT, localId)) {
                continue;
            }

            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                if (databaseHelper.deleteRemoteEvent(localId)) applied++;
                continue;
            }

            Event event = new Event(
                    localId,
                    readString(document, "name"),
                    readString(document, "date"),
                    readString(document, "location"),
                    readString(document, "organiser"),
                    readString(document, "type"),
                    readString(document, "status"),
                    readString(document, "description"),
                    readString(document, "contactEmail"),
                    readString(document, "contactPhone"),
                    readDouble(document, "latitude"),
                    readDouble(document, "longitude"),
                    readString(document, "gpsAddress")
            );

            if (databaseHelper.applyRemoteEvent(event)) applied++;
        }

        QuerySnapshot sessionSnapshot =
                awaitTask(firestore.collection(COLLECTION_SESSIONS).get());

        for (DocumentSnapshot document : sessionSnapshot.getDocuments()) {
            long localId = readLong(document, "localId", parseDocumentId(document.getId()));
            if (localId <= 0) continue;

            if (databaseHelper.hasPendingSyncOperation(DatabaseHelper.ENTITY_SESSION, localId)) {
                continue;
            }

            if (Boolean.TRUE.equals(document.getBoolean("deleted"))) {
                if (databaseHelper.deleteRemoteSession(localId)) applied++;
                continue;
            }

            long eventId = readLong(document, "eventId", 0L);
            if (eventId <= 0) {
                String eventDocumentId = document.getString("eventDocumentId");
                if (eventDocumentId != null && eventDocumentId.startsWith(DOCUMENT_PREFIX_EVENT)) {
                    eventId = parseDocumentId(eventDocumentId);
                }
            }

            // An orphaned linked session is skipped until its parent event is available.
            if (eventId > 0 && !databaseHelper.eventExists(eventId)) {
                android.util.Log.w("FirestoreSyncService",
                        "Skipping session " + localId + " because event " + eventId
                                + " is not available locally yet.");
                continue;
            }

            Session session = new Session(
                    localId,
                    readString(document, "name"),
                    readString(document, "time"),
                    readString(document, "speaker"),
                    readString(document, "room"),
                    readString(document, "type"),
                    readString(document, "description"),
                    eventId,
                    readDouble(document, "latitude"),
                    readDouble(document, "longitude"),
                    readString(document, "gpsAddress")
            );

            if (databaseHelper.applyRemoteSession(session)) applied++;
        }

        return applied;
    }

    private Map<String, Object> eventToMap(Event event) {
        Map<String, Object> data = new HashMap<>();
        data.put("localId", event.getId());
        data.put("name", event.getName());
        data.put("date", event.getDate());
        data.put("location", event.getLocation());
        data.put("organiser", event.getOrganiser());
        data.put("type", event.getType());
        data.put("status", event.getStatus());
        data.put("description", event.getDescription());
        data.put("contactEmail", event.getContactEmail());
        data.put("contactPhone", event.getContactPhone());
        // Optional GPS fields. Null coordinates are supported for older/manual records.
        data.put("latitude", event.getLatitude());
        data.put("longitude", event.getLongitude());
        data.put("gpsAddress", event.getGpsAddress());
        data.put("recordType", DatabaseHelper.ENTITY_EVENT);
        data.put("deleted", false);
        data.put("updatedAt", System.currentTimeMillis());
        return data;
    }

    private Map<String, Object> sessionToMap(Session session) {
        Map<String, Object> data = new HashMap<>();
        data.put("localId", session.getId());
        data.put("name", session.getName());
        data.put("time", session.getTime());
        data.put("speaker", session.getSpeaker());
        data.put("room", session.getRoom());
        data.put("type", session.getType());
        data.put("description", session.getDescription());
        data.put("eventId", session.getEventId());
        data.put("eventDocumentId",
                session.getEventId() > 0 ? eventDocumentId(session.getEventId()) : null);
        // Optional GPS fields. Null coordinates are supported for older/manual records.
        data.put("latitude", session.getLatitude());
        data.put("longitude", session.getLongitude());
        data.put("gpsAddress", session.getGpsAddress());
        data.put("recordType", DatabaseHelper.ENTITY_SESSION);
        data.put("deleted", false);
        data.put("updatedAt", System.currentTimeMillis());
        return data;
    }

    public static String eventDocumentId(long eventId) {
        return DOCUMENT_PREFIX_EVENT + eventId;
    }

    public static String sessionDocumentId(long sessionId) {
        return DOCUMENT_PREFIX_SESSION + sessionId;
    }

    private long parseDocumentId(String documentId) {
        if (documentId == null) return -1;
        int separator = documentId.indexOf('_');
        if (separator < 0 || separator == documentId.length() - 1) return -1;
        try {
            return Long.parseLong(documentId.substring(separator + 1));
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private long readLong(DocumentSnapshot document, String field, long fallback) {
        Long value = document.getLong(field);
        return value == null ? fallback : value;
    }

    private String readString(DocumentSnapshot document, String field) {
        String value = document.getString(field);
        return value == null ? "" : value;
    }

    /**
     * Reads an optional numeric GPS field.
     * Older Firestore documents do not contain these fields, so null is returned
     * when a field is absent or is not stored as a number.
     */
    private Double readDouble(DocumentSnapshot document, String field) {
        Object value = document.get(field);
        return value instanceof Number ? ((Number) value).doubleValue() : null;
    }

    public boolean isNetworkAvailable() {
        ConnectivityManager manager = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;

        try {
            Network network = manager.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            return capabilities != null
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (SecurityException exception) {
            android.util.Log.e("FirestoreSyncService", "Network permission is missing.", exception);
            return false;
        }
    }

    private <T> T awaitTask(Task<T> task) throws Exception {
        try {
            return Tasks.await(task);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw exception;
        }
    }

    private void postToMainThread(Runnable action) {
        mainHandler.post(action);
    }

    private void postError(SyncCallback callback, String message) {
        postToMainThread(() -> callback.onSyncError(message));
    }

    public int getPendingSyncCount() {
        return databaseHelper.getPendingSyncCount();
    }

    public int getPendingEventSyncCount() {
        return databaseHelper.getPendingSyncCount(DatabaseHelper.ENTITY_EVENT);
    }

    public int getPendingSessionSyncCount() {
        return databaseHelper.getPendingSyncCount(DatabaseHelper.ENTITY_SESSION);
    }

    public synchronized boolean isSyncInProgress() {
        return syncInProgress;
    }

    /**
     * Releases resources when no synchronisation is running.
     */
    public void shutdown() {
        synchronized (this) {
            if (syncInProgress) return;
            executorService.shutdown();
            databaseHelper.close();
        }
    }
}
