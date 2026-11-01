package com.example.eventmanageradminapp;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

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
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Displays locally saved and Supabase-hosted event/session photos.
 * Signed URLs are requested when needed and are never persisted because they expire.
 */
public final class PhotoGalleryHelper {
    private static final String FUNCTION_URL =
            "https://jyewhswjupzfpspscztw.supabase.co/functions/v1/event-manager-photos";
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private PhotoGalleryHelper() { }

    public static void showGallery(Activity activity, DatabaseHelper database,
                                   String entityType, long entityId, String title,
                                   Runnable onChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        ArrayList<DatabaseHelper.PhotoRecord> photos =
                database.getPhotos(entityType, entityId);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 16), dp(activity, 8),
                dp(activity, 16), dp(activity, 12));

        TextView count = new TextView(activity);
        count.setText(photos.size() + (photos.size() == 1 ? " photo" : " photos"));
        count.setTextColor(Color.rgb(71, 84, 103));
        count.setTextSize(13);
        count.setPadding(0, 0, 0, dp(activity, 10));
        content.addView(count);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout photoList = new LinearLayout(activity);
        photoList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(photoList);
        content.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(activity, 420)));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(content)
                .setPositiveButton("Close", null)
                .create();

        if (photos.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText("No photos have been added to this record yet.");
            empty.setTextColor(Color.rgb(100, 116, 139));
            empty.setTextSize(14);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(activity, 30), 0, dp(activity, 30));
            photoList.addView(empty);
        } else {
            for (DatabaseHelper.PhotoRecord photo : photos) {
                addPhotoItem(activity, database, photoList, photo, dialog,
                        entityType, entityId, title, onChanged);
            }
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    Math.min(activity.getResources().getDisplayMetrics().widthPixels
                            - dp(activity, 36), dp(activity, 440)),
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void addPhotoItem(Activity activity, DatabaseHelper database,
                                     LinearLayout parent,
                                     DatabaseHelper.PhotoRecord photo,
                                     AlertDialog galleryDialog,
                                     String entityType, long entityId, String title,
                                     Runnable onChanged) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(activity, 10), dp(activity, 10),
                dp(activity, 10), dp(activity, 10));

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(248, 250, 252));
        background.setCornerRadius(dp(activity, 12));
        background.setStroke(dp(activity, 1), Color.rgb(226, 232, 240));
        item.setBackground(background);

        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(Color.rgb(226, 232, 240));
        image.setContentDescription("Event or session photo");
        item.addView(image, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(activity, 190)));

        TextView status = new TextView(activity);
        status.setText(photo.getStoragePath() == null
                ? "Stored on this device"
                : "Available in Supabase");
        status.setTextColor(Color.rgb(71, 84, 103));
        status.setTextSize(12);
        status.setPadding(0, dp(activity, 7), 0, dp(activity, 5));
        item.addView(status);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        Button viewButton = new Button(activity);
        viewButton.setText("View");
        viewButton.setAllCaps(false);
        viewButton.setTextSize(12);
        actions.addView(viewButton);
        viewButton.setOnClickListener(v -> {
            Bitmap bitmap = image.getTag() instanceof Bitmap ? (Bitmap) image.getTag() : null;
            if (bitmap != null) showFullScreenPhoto(activity, bitmap);
        });

        Button deleteButton = new Button(activity);
        deleteButton.setText("Delete");
        deleteButton.setAllCaps(false);
        deleteButton.setTextSize(12);
        deleteButton.setTextColor(Color.WHITE);
        deleteButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(190, 45, 45)));
        actions.addView(deleteButton);
        deleteButton.setOnClickListener(v -> new AlertDialog.Builder(activity)
                .setTitle("Delete photo?")
                .setMessage("This photo will be removed from this event or session and, if uploaded, from Supabase.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, which) ->
                        deletePhoto(activity, database, photo, galleryDialog,
                                entityType, entityId, title, onChanged))
                .show());

        item.addView(actions);
        LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        itemParams.bottomMargin = dp(activity, 10);
        parent.addView(item, itemParams);

        EXECUTOR.execute(() -> {
            Bitmap bitmap = loadPhotoBitmap(activity, photo);
            MAIN.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (bitmap != null) {
                    image.setImageBitmap(bitmap);
                    image.setTag(bitmap);
                    image.setOnClickListener(v -> showFullScreenPhoto(activity, bitmap));
                } else {
                    status.setText("Photo could not be retrieved. Check connectivity and try again.");
                }
            });
        });
    }

    private static Bitmap loadPhotoBitmap(Context context,
                                          DatabaseHelper.PhotoRecord photo) {
        // Prefer Supabase for uploaded records so the gallery exercises cloud retrieval.
        if (photo.getStoragePath() != null && !photo.getStoragePath().trim().isEmpty()) {
            try {
                String token = getFirebaseToken();
                String signedUrl = requestSignedUrl(photo.getStoragePath(), token);
                Bitmap cloudBitmap = downloadBitmap(signedUrl);
                if (cloudBitmap != null) return cloudBitmap;
            } catch (Exception ignored) {
                // A local copy remains available as a fallback when the network is unavailable.
            }
        }

        String localPath = photo.getLocalPath();
        if (localPath != null) {
            File file = new File(localPath);
            if (file.isFile()) {
                try (InputStream input = new FileInputStream(file)) {
                    return BitmapFactory.decodeStream(input);
                } catch (Exception ignored) {
                    // The caller displays a retrieval error if both sources fail.
                }
            }
        }
        return null;
    }

    private static void deletePhoto(Activity activity, DatabaseHelper database,
                                    DatabaseHelper.PhotoRecord photo,
                                    AlertDialog galleryDialog, String entityType,
                                    long entityId, String title, Runnable onChanged) {
        galleryDialog.dismiss();
        Toast.makeText(activity, "Deleting photo...", Toast.LENGTH_SHORT).show();

        EXECUTOR.execute(() -> {
            String failure = null;
            try {
                if (photo.getStoragePath() != null
                        && !photo.getStoragePath().trim().isEmpty()) {
                    String token = getFirebaseToken();
                    requestDelete(photo.getStoragePath(), token);
                }

                if (!database.deletePhoto(photo.getId())) {
                    throw new IllegalStateException("The photo record could not be removed from SQLite.");
                }

                String localPath = photo.getLocalPath();
                if (localPath != null) {
                    File localFile = new File(localPath);
                    if (localFile.exists() && !localFile.delete()) {
                        android.util.Log.w("PhotoGalleryHelper",
                                "Could not remove local photo file: " + localPath);
                    }
                }
            } catch (Exception e) {
                failure = e.getMessage() == null ? "Photo deletion failed." : e.getMessage();
            }

            String finalFailure = failure;
            MAIN.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (finalFailure == null) {
                    Toast.makeText(activity, "Photo deleted successfully.",
                            Toast.LENGTH_SHORT).show();
                    if (onChanged != null) onChanged.run();
                    showGallery(activity, database, entityType, entityId, title, onChanged);
                } else {
                    Toast.makeText(activity, "Could not delete photo: " + finalFailure,
                            Toast.LENGTH_LONG).show();
                    showGallery(activity, database, entityType, entityId, title, onChanged);
                }
            });
        });
    }

    private static String getFirebaseToken() throws Exception {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) throw new IllegalStateException("Firebase authentication is unavailable.");
        String token = Tasks.await(user.getIdToken(false), 60, TimeUnit.SECONDS).getToken();
        if (token == null || token.trim().isEmpty()) {
            throw new IllegalStateException("Firebase did not provide an authentication token.");
        }
        return token;
    }

    private static String requestSignedUrl(String storagePath, String token) throws Exception {
        JSONObject response = postAction("get-url", storagePath, token);
        String signedUrl = response.optString("signedUrl", "");
        if (signedUrl.trim().isEmpty()) {
            throw new IllegalStateException("Supabase did not return a signed photo URL.");
        }
        return signedUrl;
    }

    private static void requestDelete(String storagePath, String token) throws Exception {
        JSONObject response = postAction("delete", storagePath, token);
        if (!response.optBoolean("success", false)) {
            throw new IllegalStateException("Supabase did not confirm photo deletion.");
        }
    }

    private static JSONObject postAction(String action, String storagePath,
                                         String token) throws Exception {
        HttpURLConnection connection = (HttpURLConnection)
                new URL(FUNCTION_URL).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("x-action", action);
        connection.setRequestProperty("x-storage-path", storagePath);
        connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        byte[] body = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(body.length);
        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = readText(stream);
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("Supabase returned HTTP " + code + ": " + response);
            }
            return new JSONObject(response);
        } finally {
            connection.disconnect();
        }
    }

    private static Bitmap downloadBitmap(String signedUrl) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(signedUrl).openConnection();
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(30000);
        try {
            if (connection.getResponseCode() < 200 || connection.getResponseCode() >= 300) {
                throw new IllegalStateException("The signed photo URL could not be downloaded.");
            }
            try (InputStream input = connection.getInputStream()) {
                return BitmapFactory.decodeStream(input);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String readText(InputStream input) throws Exception {
        if (input == null) return "";
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toString("UTF-8");
        }
    }

    private static void showFullScreenPhoto(Activity activity, Bitmap bitmap) {
        ImageView full = new ImageView(activity);
        full.setImageBitmap(bitmap);
        full.setAdjustViewBounds(true);
        full.setScaleType(ImageView.ScaleType.FIT_CENTER);
        full.setBackgroundColor(Color.BLACK);
        new AlertDialog.Builder(activity)
                .setView(full)
                .setPositiveButton("Close", null)
                .show();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
