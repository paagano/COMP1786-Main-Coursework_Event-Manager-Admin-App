package com.example.eventmanageradminapp;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.UUID;

/**
 * Copies selected gallery or camera images into durable app-private storage.
 * SQLite stores the resulting local file path, not a temporary picker URI.
 */
public final class PhotoStorageHelper {

    private PhotoStorageHelper() { }

    /**
     * Copies a content/file URI into the app's private files directory.
     * The caller should insert the returned absolute path into the photos table.
     */
    public static File copyToPrivateStorage(Context context, Uri sourceUri, String entityType)
            throws Exception {
        if (context == null || sourceUri == null) {
            throw new IllegalArgumentException("A valid photo URI is required.");
        }

        String safeEntity = "session".equals(entityType) ? "session" : "event";
        ContentResolver resolver = context.getContentResolver();
        String mimeType = resolver.getType(sourceUri);
        String extension = extensionForMimeType(mimeType);

        File directory = new File(context.getFilesDir(), "photos/" + safeEntity);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("Unable to create the photo storage directory.");
        }

        File destination = new File(directory, UUID.randomUUID().toString() + extension);
        try (InputStream input = resolver.openInputStream(sourceUri);
             OutputStream output = new FileOutputStream(destination)) {
            if (input == null) {
                throw new IllegalStateException("The selected photo could not be opened.");
            }
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = input.read(buffer)) != -1) {
                output.write(buffer, 0, bytesRead);
            }
            output.flush();
        } catch (Exception exception) {
            // Do not leave an incomplete file behind when copying fails.
            //noinspection ResultOfMethodCallIgnored.
            destination.delete();
            throw exception;
        }

        if (!destination.exists() || destination.length() == 0) {
            //noinspection ResultOfMethodCallIgnored
            destination.delete();
            throw new IllegalStateException("The selected photo is empty.");
        }
        return destination;
    }

    private static String extensionForMimeType(String mimeType) {
        if (mimeType == null) return ".jpg";
        String normalized = mimeType.toLowerCase(Locale.ROOT);
        if (normalized.contains("png")) return ".png";
        if (normalized.contains("webp")) return ".webp";
        if (normalized.contains("gif")) return ".gif";
        if (normalized.contains("heic") || normalized.contains("heif")) return ".heic";
        return ".jpg";
    }
}
