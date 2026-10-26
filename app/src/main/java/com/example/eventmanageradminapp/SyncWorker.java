package com.example.eventmanageradminapp;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runs bidirectional SQLite/Firestore synchronisation as background work.
 * WorkManager can retry this worker when connectivity returns or a sync fails.
 */
public class SyncWorker extends Worker {

    private static final AtomicBoolean SYNC_LOCK = new AtomicBoolean(false);

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        if (!SYNC_LOCK.compareAndSet(false, true)) {
            return Result.retry();
        }

        FirestoreSyncService syncService = new FirestoreSyncService(getApplicationContext());
        CountDownLatch latch = new CountDownLatch(1);
        final FirestoreSyncService.SyncResult[] syncResult =
                new FirestoreSyncService.SyncResult[1];
        final boolean[] syncFailed = {false};

        try {
            syncService.syncAll(new FirestoreSyncService.SyncCallback() {
                @Override
                public void onSyncStarted(int totalOperations) {
                    // No UI is required for scheduled background synchronisation.
                }

                @Override
                public void onProgress(int completed, int total, int succeeded, int failed) {
                    setProgressAsync(new androidx.work.Data.Builder()
                            .putInt("completed", completed)
                            .putInt("total", total)
                            .putInt("succeeded", succeeded)
                            .putInt("failed", failed)
                            .build());
                }

                @Override
                public void onSyncCompleted(FirestoreSyncService.SyncResult result) {
                    syncResult[0] = result;
                    latch.countDown();
                }

                @Override
                public void onSyncError(String message) {
                    android.util.Log.e("SyncWorker", "Scheduled sync failed: " + message);
                    syncFailed[0] = true;
                    latch.countDown();
                }
            });

            boolean completed = latch.await(9, TimeUnit.MINUTES);

            if (!completed || syncFailed[0] || syncResult[0] == null) {
                return Result.retry();
            }

            if (syncResult[0].isSuccessful()) {
                return Result.success();
            }

            return Result.retry();

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Result.retry();
        } finally {
            syncService.shutdown();
            SYNC_LOCK.set(false);
        }
    }
}
