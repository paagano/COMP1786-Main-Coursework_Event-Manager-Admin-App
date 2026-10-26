package com.example.eventmanageradminapp;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Registers automatic bidirectional synchronisation.
 * A periodic request runs approximately every hour when network is available.
 */
public final class SyncScheduler {

    private static final String PERIODIC_SYNC_NAME =
            "event_manager_hourly_bidirectional_sync";
    private static final String IMMEDIATE_SYNC_NAME =
            "event_manager_startup_bidirectional_sync";

    private SyncScheduler() {
        // Utility class; do not instantiate.
    }

    /**
     * Schedules hourly sync and requests a sync soon after the app starts.
     * Calling this repeatedly does not create duplicate periodic jobs.
     */
    public static void schedule(Context context) {
        Context appContext = context.getApplicationContext();

        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        PeriodicWorkRequest periodicRequest =
                new PeriodicWorkRequest.Builder(
                        SyncWorker.class, 1, TimeUnit.HOURS)
                        .setConstraints(constraints)
                        .build();

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
                PERIODIC_SYNC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
        );

        OneTimeWorkRequest startupRequest =
                new OneTimeWorkRequest.Builder(SyncWorker.class)
                        .setConstraints(constraints)
                        .build();

        WorkManager.getInstance(appContext).enqueueUniqueWork(
                IMMEDIATE_SYNC_NAME,
                ExistingWorkPolicy.KEEP,
                startupRequest
        );
    }
}
