package com.example.eventmanageradminapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

/**
 * Manages SQLite storage for the Event Manager application.
 *
 * Responsibilities:
 * 1. Create and upgrade the events and sessions tables.
 * 2. Insert, retrieve, update and delete events.
 * 3. Insert, retrieve, update and delete sessions.
 * 4. Store optional event description, contact email and contact phone.
 * 5. Link sessions to their corresponding events.
 * 6. Retrieve sessions and session counts for individual events.
 * 7. Delete associated sessions when an event is deleted.
 * 8. Preserve existing records during database upgrades.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    // Database configuration.
    private static final String DATABASE_NAME = "event_manager.db";
    private static final int DATABASE_VERSION = 6;

    // ---------------------------------------------------------------
    // EVENTS TABLE
    // ---------------------------------------------------------------

    private static final String TABLE_EVENTS = "events";

    private static final String COLUMN_ID = "id";
    private static final String COLUMN_NAME = "name";
    private static final String COLUMN_DATE = "date";
    private static final String COLUMN_LOCATION = "location";
    private static final String COLUMN_ORGANISER = "organiser";
    private static final String COLUMN_TYPE = "type";
    private static final String COLUMN_STATUS = "status";

    private static final String COLUMN_EVENT_DESCRIPTION = "event_description";
    private static final String COLUMN_CONTACT_EMAIL = "contact_email";
    private static final String COLUMN_CONTACT_PHONE = "contact_phone";
    private static final String COLUMN_EVENT_LATITUDE = "event_latitude";
    private static final String COLUMN_EVENT_LONGITUDE = "event_longitude";
    private static final String COLUMN_EVENT_GPS_ADDRESS = "event_gps_address";

    private static final String CREATE_EVENTS_TABLE =
            "CREATE TABLE " + TABLE_EVENTS + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_NAME + " TEXT NOT NULL, " +
                    COLUMN_DATE + " TEXT NOT NULL, " +
                    COLUMN_LOCATION + " TEXT NOT NULL, " +
                    COLUMN_ORGANISER + " TEXT NOT NULL, " +
                    COLUMN_TYPE + " TEXT NOT NULL, " +
                    COLUMN_STATUS + " TEXT NOT NULL, " +
                    COLUMN_EVENT_DESCRIPTION + " TEXT, " +
                    COLUMN_CONTACT_EMAIL + " TEXT, " +
                    COLUMN_CONTACT_PHONE + " TEXT, " +
                    COLUMN_EVENT_LATITUDE + " REAL, " +
                    COLUMN_EVENT_LONGITUDE + " REAL, " +
                    COLUMN_EVENT_GPS_ADDRESS + " TEXT" +
                    ")";

    // ---------------------------------------------------------------
    // SESSIONS TABLE
    // ---------------------------------------------------------------

    private static final String TABLE_SESSIONS = "sessions";

    private static final String COLUMN_SESSION_ID = "session_id";
    private static final String COLUMN_SESSION_NAME = "session_name";
    private static final String COLUMN_SESSION_TIME = "session_time";
    private static final String COLUMN_SESSION_SPEAKER = "speaker";
    private static final String COLUMN_SESSION_ROOM = "room";
    private static final String COLUMN_SESSION_TYPE = "session_type";
    private static final String COLUMN_SESSION_DESCRIPTION = "session_description";
    private static final String COLUMN_SESSION_EVENT_ID = "event_id";
    private static final String COLUMN_SESSION_LATITUDE = "session_latitude";
    private static final String COLUMN_SESSION_LONGITUDE = "session_longitude";
    private static final String COLUMN_SESSION_GPS_ADDRESS = "session_gps_address";

    private static final String CREATE_SESSIONS_TABLE =
            "CREATE TABLE " + TABLE_SESSIONS + " (" +
                    COLUMN_SESSION_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_SESSION_NAME + " TEXT NOT NULL, " +
                    COLUMN_SESSION_TIME + " TEXT NOT NULL, " +
                    COLUMN_SESSION_SPEAKER + " TEXT, " +
                    COLUMN_SESSION_ROOM + " TEXT, " +
                    COLUMN_SESSION_TYPE + " TEXT NOT NULL, " +
                    COLUMN_SESSION_DESCRIPTION + " TEXT, " +
                    COLUMN_SESSION_EVENT_ID + " INTEGER, " +
                    COLUMN_SESSION_LATITUDE + " REAL, " +
                    COLUMN_SESSION_LONGITUDE + " REAL, " +
                    COLUMN_SESSION_GPS_ADDRESS + " TEXT" +
                    ")";

    // ---------------------------------------------------------------
    // FIRESTORE SYNCHRONISATION QUEUE
    // ---------------------------------------------------------------

    private static final String TABLE_SYNC_QUEUE = "sync_queue";
    private static final String COLUMN_SYNC_QUEUE_ID = "queue_id";
    private static final String COLUMN_SYNC_ENTITY_TYPE = "entity_type";
    private static final String COLUMN_SYNC_ENTITY_ID = "entity_id";
    private static final String COLUMN_SYNC_OPERATION = "operation";
    private static final String COLUMN_SYNC_CREATED_AT = "created_at";

    public static final String ENTITY_EVENT = "event";
    public static final String ENTITY_SESSION = "session";
    public static final String OPERATION_UPSERT = "UPSERT";
    public static final String OPERATION_DELETE = "DELETE";

    private static final String CREATE_SYNC_QUEUE_TABLE =
            "CREATE TABLE " + TABLE_SYNC_QUEUE + " (" +
                    COLUMN_SYNC_QUEUE_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_SYNC_ENTITY_TYPE + " TEXT NOT NULL, " +
                    COLUMN_SYNC_ENTITY_ID + " INTEGER NOT NULL, " +
                    COLUMN_SYNC_OPERATION + " TEXT NOT NULL, " +
                    COLUMN_SYNC_CREATED_AT + " INTEGER NOT NULL DEFAULT (strftime('%s','now')), " +
                    "UNIQUE(" + COLUMN_SYNC_ENTITY_TYPE + ", " + COLUMN_SYNC_ENTITY_ID + ")" +
                    ")";

    // ---------------------------------------------------------------
    // PHOTO METADATA TABLE
    // ---------------------------------------------------------------

    private static final String TABLE_PHOTOS = "photos";
    private static final String COLUMN_PHOTO_ID = "photo_id";
    private static final String COLUMN_PHOTO_ENTITY_TYPE = "entity_type";
    private static final String COLUMN_PHOTO_ENTITY_ID = "entity_id";
    private static final String COLUMN_PHOTO_LOCAL_PATH = "local_path";
    private static final String COLUMN_PHOTO_CLOUD_URL = "cloud_url";
    private static final String COLUMN_PHOTO_STORAGE_PATH = "storage_path";
    private static final String COLUMN_PHOTO_UPLOAD_STATUS = "upload_status";
    private static final String COLUMN_PHOTO_CREATED_AT = "created_at";
    private static final String COLUMN_PHOTO_UPDATED_AT = "updated_at";

    public static final String PHOTO_ENTITY_EVENT = ENTITY_EVENT;
    public static final String PHOTO_ENTITY_SESSION = ENTITY_SESSION;
    public static final String PHOTO_STATUS_LOCAL_ONLY = "LOCAL_ONLY";
    public static final String PHOTO_STATUS_UPLOADING = "UPLOADING";
    public static final String PHOTO_STATUS_UPLOADED = "UPLOADED";
    public static final String PHOTO_STATUS_FAILED = "FAILED";

    private static final String CREATE_PHOTOS_TABLE =
            "CREATE TABLE " + TABLE_PHOTOS + " (" +
                    COLUMN_PHOTO_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_PHOTO_ENTITY_TYPE + " TEXT NOT NULL, " +
                    COLUMN_PHOTO_ENTITY_ID + " INTEGER NOT NULL, " +
                    COLUMN_PHOTO_LOCAL_PATH + " TEXT NOT NULL, " +
                    COLUMN_PHOTO_CLOUD_URL + " TEXT, " +
                    COLUMN_PHOTO_STORAGE_PATH + " TEXT, " +
                    COLUMN_PHOTO_UPLOAD_STATUS + " TEXT NOT NULL DEFAULT 'LOCAL_ONLY', " +
                    COLUMN_PHOTO_CREATED_AT + " INTEGER NOT NULL, " +
                    COLUMN_PHOTO_UPDATED_AT + " INTEGER NOT NULL, " +
                    "CHECK (" + COLUMN_PHOTO_ENTITY_TYPE + " IN ('event', 'session'))" +
                    ")";

    // ---------------------------------------------------------------
    // DATABASE INITIALISATION AND MIGRATION
    // ---------------------------------------------------------------

    /**
     * Opens or creates the application's SQLite database.
     */
    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    /**
     * Creates both tables when the database is first created.
     */
    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_EVENTS_TABLE);
        db.execSQL(CREATE_SESSIONS_TABLE);
        db.execSQL(CREATE_SYNC_QUEUE_TABLE);
        db.execSQL(CREATE_PHOTOS_TABLE);
    }

    /**
     * Upgrades the database while preserving existing records.
     *
     * Version 1 to 2: adds optional event fields.
     * Version 2 to 3: creates the sessions table.
     * Version 3 to 4: creates a persistent sync queue and queues existing
     *                 events and sessions for their initial cloud upload.
     * Version 4 to 5: creates photo metadata storage for multiple photos per record.
     * Version 5 to 6: adds optional GPS coordinates and readable addresses to events and sessions.
     */
    @Override
    public void onUpgrade(
            SQLiteDatabase db,
            int oldVersion,
            int newVersion
    ) {
        if (oldVersion < 2) {
            db.execSQL(
                    "ALTER TABLE " + TABLE_EVENTS +
                            " ADD COLUMN " + COLUMN_EVENT_DESCRIPTION + " TEXT"
            );

            db.execSQL(
                    "ALTER TABLE " + TABLE_EVENTS +
                            " ADD COLUMN " + COLUMN_CONTACT_EMAIL + " TEXT"
            );

            db.execSQL(
                    "ALTER TABLE " + TABLE_EVENTS +
                            " ADD COLUMN " + COLUMN_CONTACT_PHONE + " TEXT"
            );
        }

        if (oldVersion < 3) {
            db.execSQL(CREATE_SESSIONS_TABLE);
        }

        if (oldVersion < 4) {
            db.execSQL(CREATE_SYNC_QUEUE_TABLE);
            enqueueExistingRecordsForInitialSync(db);
        }

        if (oldVersion < 5) {
            db.execSQL(CREATE_PHOTOS_TABLE);
        }

        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE " + TABLE_EVENTS +
                    " ADD COLUMN " + COLUMN_EVENT_LATITUDE + " REAL");
            db.execSQL("ALTER TABLE " + TABLE_EVENTS +
                    " ADD COLUMN " + COLUMN_EVENT_LONGITUDE + " REAL");
            db.execSQL("ALTER TABLE " + TABLE_EVENTS +
                    " ADD COLUMN " + COLUMN_EVENT_GPS_ADDRESS + " TEXT");

            db.execSQL("ALTER TABLE " + TABLE_SESSIONS +
                    " ADD COLUMN " + COLUMN_SESSION_LATITUDE + " REAL");
            db.execSQL("ALTER TABLE " + TABLE_SESSIONS +
                    " ADD COLUMN " + COLUMN_SESSION_LONGITUDE + " REAL");
            db.execSQL("ALTER TABLE " + TABLE_SESSIONS +
                    " ADD COLUMN " + COLUMN_SESSION_GPS_ADDRESS + " TEXT");
        }
    }

    // ---------------------------------------------------------------
    // PHOTO METADATA OPERATIONS
    // ---------------------------------------------------------------

    /**
     * Stores one photo reference for an event or session. Image bytes are kept
     * as files; this table stores local/cloud references and upload state.
     * Multiple rows may reference the same parent record.
     *
     * @return generated photo ID, or -1 if the photo metadata could not be saved
     */
    public long insertPhoto(String entityType, long entityId, String localPath) {
        if (!isValidPhotoParent(entityType, entityId) || localPath == null
                || localPath.trim().isEmpty()) {
            return -1;
        }

        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put(COLUMN_PHOTO_ENTITY_TYPE, entityType);
        values.put(COLUMN_PHOTO_ENTITY_ID, entityId);
        values.put(COLUMN_PHOTO_LOCAL_PATH, localPath);
        values.putNull(COLUMN_PHOTO_CLOUD_URL);
        values.putNull(COLUMN_PHOTO_STORAGE_PATH);
        values.put(COLUMN_PHOTO_UPLOAD_STATUS, PHOTO_STATUS_LOCAL_ONLY);
        values.put(COLUMN_PHOTO_CREATED_AT, now);
        values.put(COLUMN_PHOTO_UPDATED_AT, now);
        return getWritableDatabase().insert(TABLE_PHOTOS, null, values);
    }

    /** Returns all photo references for one event or session, oldest first. */
    public ArrayList<PhotoRecord> getPhotos(String entityType, long entityId) {
        ArrayList<PhotoRecord> photos = new ArrayList<>();
        if (!isValidPhotoParent(entityType, entityId)) return photos;

        try (Cursor cursor = getReadableDatabase().query(
                TABLE_PHOTOS, null,
                COLUMN_PHOTO_ENTITY_TYPE + " = ? AND " + COLUMN_PHOTO_ENTITY_ID + " = ?",
                new String[]{entityType, String.valueOf(entityId)},
                null, null, COLUMN_PHOTO_CREATED_AT + " ASC, " + COLUMN_PHOTO_ID + " ASC")) {
            while (cursor.moveToNext()) {
                photos.add(photoFromCursor(cursor));
            }
        }
        return photos;
    }

    /** Returns photos that still need to be uploaded to Supabase. */
    public ArrayList<PhotoRecord> getPendingPhotoUploads() {
        ArrayList<PhotoRecord> photos = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_PHOTOS, null,
                COLUMN_PHOTO_UPLOAD_STATUS + " IN (?, ?)",
                new String[]{PHOTO_STATUS_LOCAL_ONLY, PHOTO_STATUS_FAILED},
                null, null, COLUMN_PHOTO_CREATED_AT + " ASC, " + COLUMN_PHOTO_ID + " ASC")) {
            while (cursor.moveToNext()) {
                photos.add(photoFromCursor(cursor));
            }
        }
        return photos;
    }

    /** Returns one photo reference by its local database ID. */
    public PhotoRecord getPhotoById(long photoId) {
        if (photoId <= 0) return null;
        try (Cursor cursor = getReadableDatabase().query(
                TABLE_PHOTOS, null, COLUMN_PHOTO_ID + " = ?",
                new String[]{String.valueOf(photoId)}, null, null, null, "1")) {
            return cursor.moveToFirst() ? photoFromCursor(cursor) : null;
        }
    }

    /** Updates the local file path, cloud URL, storage path and upload state. */
    public boolean updatePhotoSyncDetails(long photoId, String localPath, String cloudUrl,
                                          String storagePath, String uploadStatus) {
        if (photoId <= 0 || uploadStatus == null || uploadStatus.trim().isEmpty()) {
            return false;
        }
        ContentValues values = new ContentValues();
        if (localPath != null) values.put(COLUMN_PHOTO_LOCAL_PATH, localPath);
        if (cloudUrl == null || cloudUrl.trim().isEmpty()) values.putNull(COLUMN_PHOTO_CLOUD_URL);
        else values.put(COLUMN_PHOTO_CLOUD_URL, cloudUrl);
        if (storagePath == null || storagePath.trim().isEmpty()) values.putNull(COLUMN_PHOTO_STORAGE_PATH);
        else values.put(COLUMN_PHOTO_STORAGE_PATH, storagePath);
        values.put(COLUMN_PHOTO_UPLOAD_STATUS, uploadStatus);
        values.put(COLUMN_PHOTO_UPDATED_AT, System.currentTimeMillis());
        return getWritableDatabase().update(TABLE_PHOTOS, values, COLUMN_PHOTO_ID + " = ?",
                new String[]{String.valueOf(photoId)}) > 0;
    }

    /** Removes one photo's local metadata. Cloud-file deletion is handled by cloud sync. */
    public boolean deletePhoto(long photoId) {
        if (photoId <= 0) return false;
        return getWritableDatabase().delete(TABLE_PHOTOS, COLUMN_PHOTO_ID + " = ?",
                new String[]{String.valueOf(photoId)}) > 0;
    }

    /** Removes all photo metadata belonging to a parent record. */
    private void deletePhotosForParent(SQLiteDatabase db, String entityType, long entityId) {
        db.delete(TABLE_PHOTOS,
                COLUMN_PHOTO_ENTITY_TYPE + " = ? AND " + COLUMN_PHOTO_ENTITY_ID + " = ?",
                new String[]{entityType, String.valueOf(entityId)});
    }

    /** Validates that the parent entity exists locally. */
    private boolean isValidPhotoParent(String entityType, long entityId) {
        if (entityId <= 0) return false;
        if (ENTITY_EVENT.equals(entityType)) return eventExists(entityId);
        if (ENTITY_SESSION.equals(entityType)) return getSessionById(entityId) != null;
        return false;
    }

    private PhotoRecord photoFromCursor(Cursor cursor) {
        return new PhotoRecord(
                cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_ENTITY_TYPE)),
                cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_ENTITY_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_LOCAL_PATH)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_CLOUD_URL)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_STORAGE_PATH)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_UPLOAD_STATUS)),
                cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_CREATED_AT)),
                cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_PHOTO_UPDATED_AT)));
    }

    /** Data object representing one photo and its local/cloud metadata. */
    public static class PhotoRecord {
        private final long id;
        private final String entityType;
        private final long entityId;
        private final String localPath;
        private final String cloudUrl;
        private final String storagePath;
        private final String uploadStatus;
        private final long createdAt;
        private final long updatedAt;

        public PhotoRecord(long id, String entityType, long entityId, String localPath,
                           String cloudUrl, String storagePath, String uploadStatus,
                           long createdAt, long updatedAt) {
            this.id = id;
            this.entityType = entityType;
            this.entityId = entityId;
            this.localPath = localPath;
            this.cloudUrl = cloudUrl;
            this.storagePath = storagePath;
            this.uploadStatus = uploadStatus;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
        }

        public long getId() { return id; }
        public String getEntityType() { return entityType; }
        public long getEntityId() { return entityId; }
        public String getLocalPath() { return localPath; }
        public String getCloudUrl() { return cloudUrl; }
        public String getStoragePath() { return storagePath; }
        public String getUploadStatus() { return uploadStatus; }
        public long getCreatedAt() { return createdAt; }
        public long getUpdatedAt() { return updatedAt; }
    }

    // ---------------------------------------------------------------
    // EVENT DATABASE OPERATIONS
    // ---------------------------------------------------------------

    /**
     * Inserts a new event into SQLite.
     *
     * @param event event to store
     * @return generated database ID, or -1 if insertion fails
     */
    public long insertEvent(Event event) {
        if (event == null) {
            return -1;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = eventToContentValues(event);
        long eventId = -1;

        db.beginTransaction();
        try {
            eventId = db.insert(TABLE_EVENTS, null, values);
            if (eventId != -1) {
                enqueueSyncOperation(db, ENTITY_EVENT, eventId, OPERATION_UPSERT);
                db.setTransactionSuccessful();
            }
        } finally {
            db.endTransaction();
        }

        return eventId;
    }

    /**
     * Retrieves all saved events from SQLite, newest first.
     *
     * @return list of saved events
     */
    public ArrayList<Event> getAllEvents() {
        ArrayList<Event> events = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                null,
                null,
                null,
                null,
                COLUMN_ID + " DESC"
        )) {
            int idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID);
            int nameIndex = cursor.getColumnIndexOrThrow(COLUMN_NAME);
            int dateIndex = cursor.getColumnIndexOrThrow(COLUMN_DATE);
            int locationIndex = cursor.getColumnIndexOrThrow(COLUMN_LOCATION);
            int organiserIndex = cursor.getColumnIndexOrThrow(COLUMN_ORGANISER);
            int typeIndex = cursor.getColumnIndexOrThrow(COLUMN_TYPE);
            int statusIndex = cursor.getColumnIndexOrThrow(COLUMN_STATUS);

            int descriptionIndex =
                    cursor.getColumnIndexOrThrow(COLUMN_EVENT_DESCRIPTION);
            int contactEmailIndex =
                    cursor.getColumnIndexOrThrow(COLUMN_CONTACT_EMAIL);
            int contactPhoneIndex =
                    cursor.getColumnIndexOrThrow(COLUMN_CONTACT_PHONE);

            while (cursor.moveToNext()) {
                Event event = new Event(
                        cursor.getLong(idIndex),
                        cursor.getString(nameIndex),
                        cursor.getString(dateIndex),
                        cursor.getString(locationIndex),
                        cursor.getString(organiserIndex),
                        cursor.getString(typeIndex),
                        cursor.getString(statusIndex),
                        nullToEmpty(cursor.getString(descriptionIndex)),
                        nullToEmpty(cursor.getString(contactEmailIndex)),
                        nullToEmpty(cursor.getString(contactPhoneIndex)),
                        cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LATITUDE))
                                ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LATITUDE)),
                        cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LONGITUDE))
                                ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LONGITUDE)),
                        nullToEmpty(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EVENT_GPS_ADDRESS)))
                );

                events.add(event);
            }
        }

        return events;
    }

    /**
     * Searches saved events by event name or description.
     *
     * Matching is partial and case-insensitive. An empty query returns
     * all saved events, newest first.
     *
     * @param query text entered by the user
     * @return matching events, newest first
     */
    public ArrayList<Event> searchEvents(String query) {
        return searchEvents(query, "", "");
    }

    /**
     * Searches saved events using the basic text query and optional advanced filters.
     * Name/description and organiser matching are partial and case-insensitive.
     * The date filter matches the stored DD/MM/YYYY date exactly.
     * Empty filters are ignored.
     *
     * @param query partial event name or description
     * @param date exact event date in DD/MM/YYYY format, or empty
     * @param organiser partial organiser name, or empty
     * @return matching events, newest first
     */
    public ArrayList<Event> searchEvents(
            String query,
            String date,
            String organiser
    ) {
        ArrayList<Event> matchingEvents = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        String trimmedQuery = query == null ? "" : query.trim();
        String trimmedDate = date == null ? "" : date.trim();
        String trimmedOrganiser = organiser == null ? "" : organiser.trim();

        StringBuilder selection = new StringBuilder();
        ArrayList<String> selectionArgs = new ArrayList<>();

        if (!trimmedQuery.isEmpty()) {
            selection.append("(").append(COLUMN_NAME).append(" LIKE ? COLLATE NOCASE OR ")
                    .append(COLUMN_EVENT_DESCRIPTION).append(" LIKE ? COLLATE NOCASE)");
            String pattern = "%" + trimmedQuery + "%";
            selectionArgs.add(pattern);
            selectionArgs.add(pattern);
        }

        if (!trimmedDate.isEmpty()) {
            if (selection.length() > 0) selection.append(" AND ");
            selection.append(COLUMN_DATE).append(" = ?");
            selectionArgs.add(trimmedDate);
        }

        if (!trimmedOrganiser.isEmpty()) {
            if (selection.length() > 0) selection.append(" AND ");
            selection.append(COLUMN_ORGANISER).append(" LIKE ? COLLATE NOCASE");
            selectionArgs.add("%" + trimmedOrganiser + "%");
        }

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                selection.length() == 0 ? null : selection.toString(),
                selectionArgs.isEmpty() ? null : selectionArgs.toArray(new String[0]),
                null,
                null,
                COLUMN_ID + " DESC"
        )) {
            int idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID);
            int nameIndex = cursor.getColumnIndexOrThrow(COLUMN_NAME);
            int dateIndex = cursor.getColumnIndexOrThrow(COLUMN_DATE);
            int locationIndex = cursor.getColumnIndexOrThrow(COLUMN_LOCATION);
            int organiserIndex = cursor.getColumnIndexOrThrow(COLUMN_ORGANISER);
            int typeIndex = cursor.getColumnIndexOrThrow(COLUMN_TYPE);
            int statusIndex = cursor.getColumnIndexOrThrow(COLUMN_STATUS);
            int descriptionIndex = cursor.getColumnIndexOrThrow(COLUMN_EVENT_DESCRIPTION);
            int contactEmailIndex = cursor.getColumnIndexOrThrow(COLUMN_CONTACT_EMAIL);
            int contactPhoneIndex = cursor.getColumnIndexOrThrow(COLUMN_CONTACT_PHONE);

            while (cursor.moveToNext()) {
                matchingEvents.add(new Event(
                        cursor.getLong(idIndex),
                        cursor.getString(nameIndex),
                        cursor.getString(dateIndex),
                        cursor.getString(locationIndex),
                        cursor.getString(organiserIndex),
                        cursor.getString(typeIndex),
                        cursor.getString(statusIndex),
                        nullToEmpty(cursor.getString(descriptionIndex)),
                        nullToEmpty(cursor.getString(contactEmailIndex)),
                        nullToEmpty(cursor.getString(contactPhoneIndex)),
                        cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LATITUDE))
                                ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LATITUDE)),
                        cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LONGITUDE))
                                ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LONGITUDE)),
                        nullToEmpty(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EVENT_GPS_ADDRESS)))
                ));
            }
        }

        return matchingEvents;
    }

    /**
     * Retrieves one event using its database ID.
     *
     * This supports event selection and validation when linking sessions.
     *
     * @param eventId database ID of the event
     * @return the matching Event, or null if it does not exist
     */
    public Event getEventById(long eventId) {
        if (eventId <= 0) {
            return null;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                null,
                "1"
        )) {
            if (cursor.moveToFirst()) {
                return new Event(
                        cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NAME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DATE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_LOCATION)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ORGANISER)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TYPE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STATUS)),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_EVENT_DESCRIPTION))),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_CONTACT_EMAIL))),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_CONTACT_PHONE))),
                        cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LATITUDE))
                                ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LATITUDE)),
                        cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LONGITUDE))
                                ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_EVENT_LONGITUDE)),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_EVENT_GPS_ADDRESS)))
                );
            }
        }

        return null;
    }

    /**
     * Checks whether an event with the supplied ID exists.
     *
     * @param eventId event database ID
     * @return true if the event exists
     */
    public boolean eventExists(long eventId) {
        if (eventId <= 0) {
            return false;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                new String[]{COLUMN_ID},
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                null,
                "1"
        )) {
            return cursor.moveToFirst();
        }
    }


    /**
     * Applies an event downloaded from Firestore without adding it to the
     * upload queue. Remote changes must not create a push/pull loop.
     */
    public boolean applyRemoteEvent(Event event) {
        if (event == null || event.getId() <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = eventToContentValues(event);
        db.beginTransaction();
        try {
            int updated = db.update(
                    TABLE_EVENTS, values, COLUMN_ID + " = ?",
                    new String[]{String.valueOf(event.getId())}
            );

            if (updated == 0) {
                values.put(COLUMN_ID, event.getId());
                long inserted = db.insertWithOnConflict(
                        TABLE_EVENTS, null, values, SQLiteDatabase.CONFLICT_IGNORE
                );
                if (inserted == -1) {
                    return false;
                }
            }

            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Applies a remote event deletion locally without creating an upload
     * operation. Linked sessions are removed in the same transaction.
     */
    public boolean deleteRemoteEvent(long eventId) {
        if (eventId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            // Remove photo metadata for linked sessions and the event.
            try (Cursor cursor = db.query(TABLE_SESSIONS, new String[]{COLUMN_SESSION_ID},
                    COLUMN_SESSION_EVENT_ID + " = ?", new String[]{String.valueOf(eventId)},
                    null, null, null)) {
                while (cursor.moveToNext()) {
                    deletePhotosForParent(db, ENTITY_SESSION, cursor.getLong(0));
                }
            }
            deletePhotosForParent(db, ENTITY_EVENT, eventId);
            db.delete(
                    TABLE_SESSIONS,
                    COLUMN_SESSION_EVENT_ID + " = ?",
                    new String[]{String.valueOf(eventId)}
            );
            db.delete(
                    TABLE_EVENTS,
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(eventId)}
            );
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Applies a session downloaded from Firestore without adding it to the
     * upload queue. A linked session is only accepted if its event exists.
     */
    public boolean applyRemoteSession(Session session) {
        if (session == null || session.getId() <= 0 || session.getEventId() < 0) {
            return false;
        }
        if (session.getEventId() > 0 && !eventExists(session.getEventId())) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = sessionToContentValues(session);
        db.beginTransaction();
        try {
            int updated = db.update(
                    TABLE_SESSIONS, values, COLUMN_SESSION_ID + " = ?",
                    new String[]{String.valueOf(session.getId())}
            );

            if (updated == 0) {
                values.put(COLUMN_SESSION_ID, session.getId());
                long inserted = db.insertWithOnConflict(
                        TABLE_SESSIONS, null, values, SQLiteDatabase.CONFLICT_IGNORE
                );
                if (inserted == -1) {
                    return false;
                }
            }

            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Applies a remote session deletion locally without queueing an upload.
     */
    public boolean deleteRemoteSession(long sessionId) {
        if (sessionId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        deletePhotosForParent(db, ENTITY_SESSION, sessionId);
        db.delete(
                TABLE_SESSIONS,
                COLUMN_SESSION_ID + " = ?",
                new String[]{String.valueOf(sessionId)}
        );
        return true;
    }

    /**
     * Returns true when this record has a local change waiting to be pushed.
     * Pull operations use this to avoid overwriting unsynchronised local work.
     */
    public boolean hasPendingSyncOperation(String entityType, long entityId) {
        if ((!ENTITY_EVENT.equals(entityType) && !ENTITY_SESSION.equals(entityType))
                || entityId <= 0) {
            return false;
        }

        try (Cursor cursor = getReadableDatabase().query(
                TABLE_SYNC_QUEUE,
                new String[]{COLUMN_SYNC_QUEUE_ID},
                COLUMN_SYNC_ENTITY_TYPE + " = ? AND " +
                        COLUMN_SYNC_ENTITY_ID + " = ?",
                new String[]{entityType, String.valueOf(entityId)},
                null, null, null, "1"
        )) {
            return cursor.moveToFirst();
        }
    }

    /**
     * Updates an existing event using its database ID.
     *
     * @param event event containing updated values and existing ID
     * @return true if a database record was updated
     */
    public boolean updateEvent(Event event) {
        if (event == null || event.getId() <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = eventToContentValues(event);
        boolean updated = false;

        db.beginTransaction();
        try {
            int rowsUpdated = db.update(
                    TABLE_EVENTS,
                    values,
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(event.getId())}
            );

            if (rowsUpdated > 0) {
                enqueueSyncOperation(db, ENTITY_EVENT, event.getId(), OPERATION_UPSERT);
                db.setTransactionSuccessful();
                updated = true;
            }
        } finally {
            db.endTransaction();
        }

        return updated;
    }

    /**
     * Deletes an event and all sessions linked to it.
     *
     * Both deletions happen in one transaction. If either operation fails,
     * SQLite rolls back the transaction so the event and its sessions are
     * not left in a partially deleted state.
     *
     * Existing unlinked sessions are not affected.
     *
     * @param eventId ID of the event to delete
     * @return true if the event and its associated sessions were deleted
     */
    public boolean deleteEvent(long eventId) {
        if (eventId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        boolean deleted = false;

        db.beginTransaction();
        try {
            // Confirm the event exists before attempting deletion.
            try (Cursor cursor = db.query(
                    TABLE_EVENTS,
                    new String[]{COLUMN_ID},
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(eventId)},
                    null,
                    null,
                    null,
                    "1"
            )) {
                if (!cursor.moveToFirst()) {
                    return false;
                }
            }

            // Preserve deletion records for every linked session before removing it.
            try (Cursor cursor = db.query(
                    TABLE_SESSIONS,
                    new String[]{COLUMN_SESSION_ID},
                    COLUMN_SESSION_EVENT_ID + " = ?",
                    new String[]{String.valueOf(eventId)},
                    null,
                    null,
                    null
            )) {
                while (cursor.moveToNext()) {
                    long sessionId = cursor.getLong(0);
                    enqueueSyncOperation(db, ENTITY_SESSION, sessionId, OPERATION_DELETE);
                }
            }

            // Queue the event deletion before removing the local row.
            enqueueSyncOperation(db, ENTITY_EVENT, eventId, OPERATION_DELETE);

            // Remove photo metadata for the event and its linked sessions.
            try (Cursor cursor = db.query(TABLE_SESSIONS, new String[]{COLUMN_SESSION_ID},
                    COLUMN_SESSION_EVENT_ID + " = ?", new String[]{String.valueOf(eventId)},
                    null, null, null)) {
                while (cursor.moveToNext()) {
                    deletePhotosForParent(db, ENTITY_SESSION, cursor.getLong(0));
                }
            }
            deletePhotosForParent(db, ENTITY_EVENT, eventId);

            db.delete(
                    TABLE_SESSIONS,
                    COLUMN_SESSION_EVENT_ID + " = ?",
                    new String[]{String.valueOf(eventId)}
            );

            int rowsDeleted = db.delete(
                    TABLE_EVENTS,
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(eventId)}
            );

            if (rowsDeleted == 1) {
                db.setTransactionSuccessful();
                deleted = true;
            }
        } finally {
            db.endTransaction();
        }

        return deleted;
    }

    /**
     * Converts an Event object into values suitable for SQLite.
     */
    private ContentValues eventToContentValues(Event event) {
        ContentValues values = new ContentValues();

        values.put(COLUMN_NAME, event.getName());
        values.put(COLUMN_DATE, event.getDate());
        values.put(COLUMN_LOCATION, event.getLocation());
        values.put(COLUMN_ORGANISER, event.getOrganiser());
        values.put(COLUMN_TYPE, event.getType());
        values.put(COLUMN_STATUS, event.getStatus());

        values.put(COLUMN_EVENT_DESCRIPTION, event.getDescription());
        values.put(COLUMN_CONTACT_EMAIL, event.getContactEmail());
        values.put(COLUMN_CONTACT_PHONE, event.getContactPhone());
        if (event.getLatitude() == null) values.putNull(COLUMN_EVENT_LATITUDE);
        else values.put(COLUMN_EVENT_LATITUDE, event.getLatitude());
        if (event.getLongitude() == null) values.putNull(COLUMN_EVENT_LONGITUDE);
        else values.put(COLUMN_EVENT_LONGITUDE, event.getLongitude());
        values.put(COLUMN_EVENT_GPS_ADDRESS, event.getGpsAddress());

        return values;
    }

    // ---------------------------------------------------------------
    // SESSION DATABASE OPERATIONS
    // ---------------------------------------------------------------

    /**
     * Inserts a session into SQLite.
     * SQLite generates the session ID automatically.
     *
     * If an event ID is supplied, it must refer to an existing event.
     * Event ID 0 remains allowed temporarily for existing Part B workflows.
     *
     * @param session session to store
     * @return generated session ID, or -1 if insertion fails
     */
    public long insertSession(Session session) {
        if (session == null) {
            return -1;
        }

        if (session.getEventId() < 0) {
            return -1;
        }

        if (session.getEventId() > 0 && !eventExists(session.getEventId())) {
            return -1;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = sessionToContentValues(session);
        long sessionId = -1;

        db.beginTransaction();
        try {
            sessionId = db.insert(TABLE_SESSIONS, null, values);
            if (sessionId != -1) {
                enqueueSyncOperation(db, ENTITY_SESSION, sessionId, OPERATION_UPSERT);
                db.setTransactionSuccessful();
            }
        } finally {
            db.endTransaction();
        }

        return sessionId;
    }

    /**
     * Retrieves all saved sessions, newest first.
     *
     * @return list of sessions
     */
    public ArrayList<Session> getAllSessions() {
        ArrayList<Session> sessions = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                null,
                null,
                null,
                null,
                COLUMN_SESSION_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                sessions.add(sessionFromCursor(cursor));
            }
        }

        return sessions;
    }

    /**
     * Searches saved sessions by session name or description.
     *
     * Matching is partial and case-insensitive. A blank query returns
     * all sessions, newest first.
     *
     * @param query text entered by the user
     * @return matching sessions, newest first
     */
    public ArrayList<Session> searchSessions(String query) {
        ArrayList<Session> sessions = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        String trimmedQuery = query == null ? "" : query.trim();
        String selection = null;
        String[] selectionArgs = null;

        if (!trimmedQuery.isEmpty()) {
            selection = COLUMN_SESSION_NAME + " LIKE ? COLLATE NOCASE OR "
                    + COLUMN_SESSION_DESCRIPTION + " LIKE ? COLLATE NOCASE";
            String pattern = "%" + trimmedQuery + "%";
            selectionArgs = new String[]{pattern, pattern};
        }

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                selection,
                selectionArgs,
                null,
                null,
                COLUMN_SESSION_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                sessions.add(sessionFromCursor(cursor));
            }
        }

        return sessions;
    }

    /**
     * Retrieves all sessions belonging to a specific event.
     *
     * Sessions are returned newest first.
     *
     * @param eventId database ID of the parent event
     * @return sessions linked to the event, or an empty list
     */
    public ArrayList<Session> getSessionsForEvent(long eventId) {
        ArrayList<Session> sessions = new ArrayList<>();

        if (eventId <= 0) {
            return sessions;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                COLUMN_SESSION_EVENT_ID + " = ?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                COLUMN_SESSION_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                sessions.add(sessionFromCursor(cursor));
            }
        }

        return sessions;
    }

    /**
     * Counts the sessions linked to a specific event.
     *
     * @param eventId database ID of the parent event
     * @return number of sessions linked to the event
     */
    public int getSessionCountForEvent(long eventId) {
        if (eventId <= 0) {
            return 0;
        }

        SQLiteDatabase db = getReadableDatabase();

        String sql = "SELECT COUNT(*) FROM " + TABLE_SESSIONS +
                " WHERE " + COLUMN_SESSION_EVENT_ID + " = ?";

        try (Cursor cursor = db.rawQuery(
                sql,
                new String[]{String.valueOf(eventId)}
        )) {
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }

        return 0;
    }

    /**
     * Retrieves one session by its generated database ID.
     *
     * @param sessionId database ID of the session
     * @return the matching Session, or null if not found
     */
    public Session getSessionById(long sessionId) {
        if (sessionId <= 0) {
            return null;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                COLUMN_SESSION_ID + " = ?",
                new String[]{String.valueOf(sessionId)},
                null,
                null,
                null,
                "1"
        )) {
            if (cursor.moveToFirst()) {
                return sessionFromCursor(cursor);
            }
        }

        return null;
    }

    /**
     * Updates an existing session using its generated ID.
     *
     * If an event ID is supplied, it must refer to an existing event.
     *
     * @param session session containing updated values and ID
     * @return true if a database record was updated
     */
    public boolean updateSession(Session session) {
        if (session == null
                || session.getId() <= 0
                || session.getEventId() < 0) {
            return false;
        }

        if (session.getEventId() > 0 && !eventExists(session.getEventId())) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = sessionToContentValues(session);
        boolean updated = false;

        db.beginTransaction();
        try {
            int rowsUpdated = db.update(
                    TABLE_SESSIONS,
                    values,
                    COLUMN_SESSION_ID + " = ?",
                    new String[]{String.valueOf(session.getId())}
            );

            if (rowsUpdated > 0) {
                enqueueSyncOperation(db, ENTITY_SESSION, session.getId(), OPERATION_UPSERT);
                db.setTransactionSuccessful();
                updated = true;
            }
        } finally {
            db.endTransaction();
        }

        return updated;
    }

    /**
     * Deletes a session by its generated ID.
     *
     * @param sessionId ID of the session to delete
     * @return true if a database record was deleted
     */
    public boolean deleteSession(long sessionId) {
        if (sessionId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        boolean deleted = false;

        db.beginTransaction();
        try {
            deletePhotosForParent(db, ENTITY_SESSION, sessionId);
            int rowsDeleted = db.delete(
                    TABLE_SESSIONS,
                    COLUMN_SESSION_ID + " = ?",
                    new String[]{String.valueOf(sessionId)}
            );

            if (rowsDeleted > 0) {
                enqueueSyncOperation(db, ENTITY_SESSION, sessionId, OPERATION_DELETE);
                db.setTransactionSuccessful();
                deleted = true;
            }
        } finally {
            db.endTransaction();
        }

        return deleted;
    }

    /**
     * Converts a database cursor row into a Session object.
     */
    private Session sessionFromCursor(Cursor cursor) {

        int eventIdIndex =
                cursor.getColumnIndexOrThrow(COLUMN_SESSION_EVENT_ID);

        long eventId = cursor.isNull(eventIdIndex)
                ? 0
                : cursor.getLong(eventIdIndex);

        return new Session(
                cursor.getLong(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_ID)),
                cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_NAME)),
                cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_TIME)),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_SPEAKER))),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_ROOM))),
                cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_TYPE)),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_DESCRIPTION))),
                eventId,
                cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_SESSION_LATITUDE))
                        ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_SESSION_LATITUDE)),
                cursor.isNull(cursor.getColumnIndexOrThrow(COLUMN_SESSION_LONGITUDE))
                        ? null : cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_SESSION_LONGITUDE)),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_GPS_ADDRESS)))
        );
    }

    /**
     * Converts a Session object into values suitable for SQLite.
     * The session ID is generated by SQLite and is not inserted manually.
     */
    private ContentValues sessionToContentValues(Session session) {
        ContentValues values = new ContentValues();

        values.put(COLUMN_SESSION_NAME, session.getName());
        values.put(COLUMN_SESSION_TIME, session.getTime());
        values.put(COLUMN_SESSION_SPEAKER, session.getSpeaker());
        values.put(COLUMN_SESSION_ROOM, session.getRoom());
        values.put(COLUMN_SESSION_TYPE, session.getType());
        values.put(COLUMN_SESSION_DESCRIPTION, session.getDescription());

        if (session.getEventId() > 0) {
            values.put(COLUMN_SESSION_EVENT_ID, session.getEventId());
        } else {
            values.putNull(COLUMN_SESSION_EVENT_ID);
        }

        if (session.getLatitude() == null) values.putNull(COLUMN_SESSION_LATITUDE);
        else values.put(COLUMN_SESSION_LATITUDE, session.getLatitude());
        if (session.getLongitude() == null) values.putNull(COLUMN_SESSION_LONGITUDE);
        else values.put(COLUMN_SESSION_LONGITUDE, session.getLongitude());
        values.put(COLUMN_SESSION_GPS_ADDRESS, session.getGpsAddress());

        return values;
    }

    // ---------------------------------------------------------------
    // FIRESTORE SYNCHRONISATION QUEUE OPERATIONS
    // ---------------------------------------------------------------

    /**
     * Represents one queued cloud synchronisation operation.
     * Document IDs can be formed consistently from entityType and entityId.
     */
    public static class PendingSyncOperation {
        private final long queueId;
        private final String entityType;
        private final long entityId;
        private final String operation;

        public PendingSyncOperation(long queueId, String entityType,
                                    long entityId, String operation) {
            this.queueId = queueId;
            this.entityType = entityType;
            this.entityId = entityId;
            this.operation = operation;
        }

        public long getQueueId() { return queueId; }
        public String getEntityType() { return entityType; }
        public long getEntityId() { return entityId; }
        public String getOperation() { return operation; }
    }

    /**
     * Adds or replaces the pending operation for a record. Keeping one latest
     * operation per record prevents a long queue of redundant updates.
     * Call this with the same SQLite transaction as the local data change.
     */
    private void enqueueSyncOperation(SQLiteDatabase db, String entityType,
                                      long entityId, String operation) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_SYNC_ENTITY_TYPE, entityType);
        values.put(COLUMN_SYNC_ENTITY_ID, entityId);
        values.put(COLUMN_SYNC_OPERATION, operation);
        values.put(COLUMN_SYNC_CREATED_AT, System.currentTimeMillis() / 1000L);

        db.insertWithOnConflict(
                TABLE_SYNC_QUEUE,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
        );
    }

    /**
     * Queues all records already present when a version 3 database is upgraded.
     * This ensures existing local data is included in the first cloud sync.
     */
    private void enqueueExistingRecordsForInitialSync(SQLiteDatabase db) {
        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                new String[]{COLUMN_ID},
                null, null, null, null, null
        )) {
            while (cursor.moveToNext()) {
                enqueueSyncOperation(db, ENTITY_EVENT, cursor.getLong(0), OPERATION_UPSERT);
            }
        }

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                new String[]{COLUMN_SESSION_ID},
                null, null, null, null, null
        )) {
            while (cursor.moveToNext()) {
                enqueueSyncOperation(db, ENTITY_SESSION, cursor.getLong(0), OPERATION_UPSERT);
            }
        }
    }

    /**
     * Returns pending sync operations in queue order (oldest first).
     */
    public ArrayList<PendingSyncOperation> getPendingSyncOperations() {
        ArrayList<PendingSyncOperation> operations = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SYNC_QUEUE,
                null,
                null,
                null,
                null,
                null,
                COLUMN_SYNC_QUEUE_ID + " ASC"
        )) {
            while (cursor.moveToNext()) {
                operations.add(new PendingSyncOperation(
                        cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_SYNC_QUEUE_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_SYNC_ENTITY_TYPE)),
                        cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_SYNC_ENTITY_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_SYNC_OPERATION))
                ));
            }
        }

        return operations;
    }

    /**
     * Removes a queued operation after its Firestore operation succeeds.
     * Do not call this when a network request fails.
     */
    public boolean markSyncOperationComplete(long queueId) {
        if (queueId <= 0) {
            return false;
        }

        int rowsDeleted = getWritableDatabase().delete(
                TABLE_SYNC_QUEUE,
                COLUMN_SYNC_QUEUE_ID + " = ?",
                new String[]{String.valueOf(queueId)}
        );
        return rowsDeleted > 0;
    }

    /** Returns the number of records still awaiting cloud synchronisation. */
    public int getPendingSyncCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_SYNC_QUEUE, null
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    /**
     * Returns the number of pending operations for one entity type.
     * Valid entity types are ENTITY_EVENT and ENTITY_SESSION.
     */
    public int getPendingSyncCount(String entityType) {
        if (!ENTITY_EVENT.equals(entityType) && !ENTITY_SESSION.equals(entityType)) {
            return 0;
        }

        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_SYNC_QUEUE +
                        " WHERE " + COLUMN_SYNC_ENTITY_TYPE + " = ?",
                new String[]{entityType}
        )) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    // ---------------------------------------------------------------
    // SHARED HELPER
    // ---------------------------------------------------------------

    /**
     * Converts SQL NULL optional values into empty strings for the UI.
     */
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
