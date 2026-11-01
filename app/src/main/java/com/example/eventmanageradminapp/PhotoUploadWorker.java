package com.example.eventmanageradminapp;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

/** Uploads locally persisted event/session photos to the private Supabase bucket. */
public class PhotoUploadWorker extends Worker {
    private static final String TAG = "PhotoUploadWorker";
    private static final String WORK_NAME = "event_manager_supabase_photo_upload";
    private static final String FUNCTION_URL =
            "https://jyewhswjupzfpspscztw.supabase.co/functions/v1/event-manager-photos";

    public PhotoUploadWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    public static void enqueueNow(Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(PhotoUploadWorker.class)
                .setConstraints(constraints)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL,
                        30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context.getApplicationContext()).enqueueUniqueWork(
                WORK_NAME, ExistingWorkPolicy.KEEP, request);
    }

    @NonNull
    @Override
    public Result doWork() {
        DatabaseHelper db = new DatabaseHelper(getApplicationContext());
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Log.w(TAG, "No authenticated Firebase user; photo uploads deferred.");
            return Result.retry();
        }

        String idToken;
        try {
            idToken = Tasks.await(user.getIdToken(false), 60, TimeUnit.SECONDS).getToken();
        } catch (Exception e) {
            Log.e(TAG, "Unable to obtain Firebase ID token", e);
            return Result.retry();
        }

        ArrayList<DatabaseHelper.PhotoRecord> pending = db.getPendingPhotoUploads();
        boolean anyFailed = false;
        for (DatabaseHelper.PhotoRecord photo : pending) {
            if (isStopped()) return Result.retry();
            db.updatePhotoSyncDetails(photo.getId(), photo.getLocalPath(), null,
                    photo.getStoragePath(), DatabaseHelper.PHOTO_STATUS_UPLOADING);
            try {
                File file = new File(photo.getLocalPath());
                if (!file.isFile() || file.length() == 0) {
                    throw new IllegalStateException("Local photo file is missing or empty: " + photo.getId());
                }
                UploadResult result = upload(file, photo, idToken);
                db.updatePhotoSyncDetails(photo.getId(), photo.getLocalPath(), null,
                        result.storagePath, DatabaseHelper.PHOTO_STATUS_UPLOADED);
            } catch (Exception e) {
                anyFailed = true;
                db.updatePhotoSyncDetails(photo.getId(), photo.getLocalPath(), null,
                        photo.getStoragePath(), DatabaseHelper.PHOTO_STATUS_FAILED);
                Log.e(TAG, "Photo upload failed for photo ID " + photo.getId(), e);
            }
        }
        return anyFailed ? Result.retry() : Result.success();
    }

    private UploadResult upload(File file, DatabaseHelper.PhotoRecord photo,
                                String firebaseIdToken) throws Exception {
        String mime = mimeType(file.getName());
        HttpURLConnection connection = (HttpURLConnection)
                new URL(FUNCTION_URL).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(60000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + firebaseIdToken);
        connection.setRequestProperty("x-action", "upload");
        connection.setRequestProperty("x-entity-type", photo.getEntityType());
        connection.setRequestProperty("x-entity-id", String.valueOf(photo.getEntityId()));
        connection.setRequestProperty("Content-Type", mime);
        connection.setFixedLengthStreamingMode(file.length());

        try {
            try (InputStream input = new FileInputStream(file);
                 OutputStream output = connection.getOutputStream()) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            }
            int status = connection.getResponseCode();
            InputStream responseStream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readText(responseStream);
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("Supabase returned HTTP " + status + ": " + response);
            }
            JSONObject json = new JSONObject(response);
            if (!json.optBoolean("success", false)) {
                throw new IllegalStateException("Supabase upload was not confirmed: " + response);
            }
            String storagePath = json.optString("storagePath", "");
            if (storagePath.trim().isEmpty()) {
                throw new IllegalStateException("Supabase response did not include storagePath.");
            }
            return new UploadResult(storagePath);
        } finally {
            connection.disconnect();
        }
    }

    private String readText(InputStream input) throws Exception {
        if (input == null) return "";
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toString("UTF-8");
        }
    }

    private String mimeType(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    private static class UploadResult {
        final String storagePath;
        UploadResult(String storagePath) { this.storagePath = storagePath; }
    }
}
