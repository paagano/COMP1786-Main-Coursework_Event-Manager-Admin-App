package com.example.eventmanageradminapp;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;




import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    // Cloud sync button colours.
    private static final int CLOUD_SYNC_GREEN = Color.rgb(15, 118, 110);
    private static final int CLOUD_SYNC_ROYAL_BLUE = Color.rgb(37, 99, 235);

    // ---------------------------------------------------------------
    // DASHBOARD VIEWS
    // ---------------------------------------------------------------

    private TextView totalEventsTextView;
    private TextView eventSummaryTextView;
    private TextView upcomingEventsTextView;
    private TextView completedEventsTextView;
    private TextView cancelledEventsTextView;
    private Button addEventButton;
    private Button manageSessionsButton;
    private Button searchEventsButton;
    private Button syncToCloudButton;
    private Button syncFromCloudButton;
    private ProgressBar cloudSyncProgressBar;
    private TextView cloudSyncStatusTextView;

    // Tracks only the current manual sync operation.
    private int currentSyncTotalOperations = 0;
    private int currentSyncSucceededOperations = 0;
    private int currentSyncFailedOperations = 0;

    // Restores the default sync-ready message ten seconds after completion.
    private final Handler cloudSyncStatusHandler = new Handler(Looper.getMainLooper());
    private final Runnable restoreCloudSyncReadyMessage = () -> {
        if (cloudSyncStatusTextView != null) {
            cloudSyncStatusTextView.setText("Cloud sync ready. Your local changes are saved on this device.");
            cloudSyncStatusTextView.setTextColor(Color.rgb(71, 85, 105));
        }
    };

    private View emptyStateLayout;
    private LinearLayout eventListLayout;
    private Button expandCollapseAllEventsButton;

    // References to each card's collapsible content and indicator.
    private final ArrayList<LinearLayout> eventCardContents = new ArrayList<>();
    private final ArrayList<TextView> eventCardExpandIndicators = new ArrayList<>();

    // False means the cards are collapsed by default.
    private boolean allEventCardsExpanded = false;

    // Controls the collapsible fixed dashboard header. Expanded on launch.
    private boolean dashboardHeaderExpanded = true;

    // ---------------------------------------------------------------
    // SQLITE DATABASE AND EVENTS
    // ---------------------------------------------------------------

    private DatabaseHelper databaseHelper;
    private FirestoreSyncService firestoreSyncService;
    private ArrayList<Event> events = new ArrayList<>();

    // ---------------------------------------------------------------
    // FORM RESULT HANDLER
    // ---------------------------------------------------------------

    private ActivityResultLauncher<Intent> eventFormLauncher;

    // Photo URIs returned by AddEventActivity are retained until the event
    // is confirmed and has a valid SQLite ID.
    private ArrayList<String> pendingEventPhotoUris = new ArrayList<>();

    // ---------------------------------------------------------------
    // ACTIVITY INITIALISATION
    // ---------------------------------------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        configureWindowInsets();
        initialiseViews();
        configureCollapsibleDashboardHeader();

        databaseHelper = new DatabaseHelper(this);

        registerEventFormResultHandler();
        configureAddEventButton();
        configureManageSessionsButton();
        configureSearchEventsButton();
        configureExpandCollapseAllEventsButton();
        configureCloudSyncButton();
        configureCloudDownloadButton();

        // Register hourly background sync and request a sync when the app starts.
        SyncScheduler.schedule(getApplicationContext());

        loadEventsFromDatabase();
    }

    // ---------------------------------------------------------------
    // REFRESH DASHBOARD WHEN RETURNING TO THE ACTIVITY
    // ---------------------------------------------------------------

    /**
     * Reload events whenever the dashboard becomes active again.
     * This refreshes event cards, including their linked session counts,
     * after returning from Manage Sessions or another activity.
     */
    @Override
    protected void onResume() {
        super.onResume();

        if (databaseHelper != null && eventListLayout != null) {
            loadEventsFromDatabase();
        }
    }

    // ---------------------------------------------------------------
    // WINDOW INSETS
    // ---------------------------------------------------------------

    private void configureWindowInsets() {

        View rootView = findViewById(R.id.main);

        ViewCompat.setOnApplyWindowInsetsListener(
                rootView,
                (view, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );

                    view.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                }
        );
    }

    // ---------------------------------------------------------------
    // COLLAPSIBLE FIXED DASHBOARD HEADER
    // ---------------------------------------------------------------

    /**
     * Keeps the application title visible while allowing the fixed dashboard
     * details and controls to collapse, giving the event list more screen space.
     * The header starts expanded whenever the dashboard is launched.
     */
    private void configureCollapsibleDashboardHeader() {

        LinearLayout dashboardHeader = findViewById(R.id.dashboardHeader);
        LinearLayout dashboardSummarySection =
                findViewById(R.id.dashboardSummarySection);

        if (dashboardHeader == null || dashboardSummarySection == null
                || dashboardHeader.getChildCount() == 0) {
            return;
        }

        // The first item in dashboardHeader is the existing application title.
        View firstChild = dashboardHeader.getChildAt(0);
        if (!(firstChild instanceof TextView)) {
            return;
        }

        TextView appTitle = (TextView) firstChild;
        dashboardHeader.removeView(appTitle);

        // Create a compact fixed row containing the unchanged app title and an arrow.
        LinearLayout titleToggleRow = new LinearLayout(this);
        titleToggleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleToggleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleToggleRow.setClickable(true);
        titleToggleRow.setFocusable(true);
        titleToggleRow.setContentDescription(
                getString(R.string.dashboard_title));

        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        appTitle.setLayoutParams(titleParams);
        titleToggleRow.addView(appTitle);

        TextView expandIndicator = new TextView(this);
        expandIndicator.setText("⌃");
        expandIndicator.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        expandIndicator.setTextColor(Color.rgb(71, 85, 105));
        expandIndicator.setGravity(Gravity.CENTER);
        expandIndicator.setIncludeFontPadding(false);
        expandIndicator.setContentDescription("Collapse or expand dashboard header");

        titleToggleRow.addView(expandIndicator, new LinearLayout.LayoutParams(
                dpToPixels(32), dpToPixels(36)));

        dashboardHeader.addView(titleToggleRow, 0);

        // Open by default. All other header content and dashboard controls remain visible.
        dashboardHeaderExpanded = true;
        dashboardSummarySection.setVisibility(View.VISIBLE);
        setDashboardHeaderDetailsVisibility(dashboardHeader, true);
        expandIndicator.setText("⌃");

        titleToggleRow.setOnClickListener(view -> {
            dashboardHeaderExpanded = !dashboardHeaderExpanded;

            setDashboardHeaderDetailsVisibility(
                    dashboardHeader, dashboardHeaderExpanded);

            dashboardSummarySection.setVisibility(
                    dashboardHeaderExpanded ? View.VISIBLE : View.GONE);

            expandIndicator.setText(
                    dashboardHeaderExpanded ? "⌃" : "⌄");
        });
    }

    /**
     * Shows or hides the fixed header subtitles while leaving the app title row visible.
     */
    private void setDashboardHeaderDetailsVisibility(
            LinearLayout dashboardHeader, boolean visible) {

        for (int index = 1; index < dashboardHeader.getChildCount(); index++) {
            dashboardHeader.getChildAt(index).setVisibility(
                    visible ? View.VISIBLE : View.GONE);
        }
    }

    // ---------------------------------------------------------------
    // INITIALISE VIEWS
    // ---------------------------------------------------------------

    private void initialiseViews() {

        totalEventsTextView =
                findViewById(R.id.totalEventsTextView);

        eventSummaryTextView =
                findViewById(R.id.eventSummaryTextView);

        // Dynamic event status counters in the dashboard summary card.
        upcomingEventsTextView = findViewById(R.id.upcomingEventsTextView);
        completedEventsTextView = findViewById(R.id.completedEventsTextView);
        cancelledEventsTextView = findViewById(R.id.cancelledEventsTextView);

        addEventButton =
                findViewById(R.id.addEventButton);

        manageSessionsButton =
                findViewById(R.id.manageSessionsButton);

        searchEventsButton =
                findViewById(R.id.searchEventsButton);

        emptyStateLayout =
                findViewById(R.id.emptyStateLayout);

        eventListLayout =
                findViewById(R.id.eventListLayout);

        expandCollapseAllEventsButton =
                findViewById(R.id.expandCollapseAllEventsButton);

        // Cloud synchronisation controls added to the dashboard.
        syncToCloudButton = findViewById(R.id.syncToCloudButton);
        syncFromCloudButton = findViewById(R.id.syncFromCloudButton);
        cloudSyncProgressBar = findViewById(R.id.cloudSyncProgressBar);
        cloudSyncStatusTextView = findViewById(R.id.cloudSyncStatusTextView);
    }

    // ---------------------------------------------------------------
    // REGISTER ADD / EDIT FORM RESULT
    // ---------------------------------------------------------------

    private void registerEventFormResultHandler() {

        eventFormLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {

                    if (result.getResultCode() != RESULT_OK
                            || result.getData() == null) {
                        return;
                    }

                    Intent resultIntent = result.getData();

                    ArrayList<String> returnedPhotoUris =
                            resultIntent.getStringArrayListExtra("event_photo_uris");
                    pendingEventPhotoUris = returnedPhotoUris == null
                            ? new ArrayList<>() : new ArrayList<>(returnedPhotoUris);

                    String name = resultIntent.getStringExtra("event_name");
                    String date = resultIntent.getStringExtra("event_date");
                    String location = resultIntent.getStringExtra("event_location");
                    String organiser = resultIntent.getStringExtra("event_organiser");
                    String type = resultIntent.getStringExtra("event_type");
                    String status = resultIntent.getStringExtra("event_status");
                    String description = resultIntent.getStringExtra("event_description");
                    String contactEmail = resultIntent.getStringExtra("event_contact_email");
                    String contactPhone = resultIntent.getStringExtra("event_contact_phone");

                    // Optional GPS coordinates captured in AddEventActivity.
                    Double latitude = resultIntent.hasExtra("event_latitude")
                            ? resultIntent.getDoubleExtra("event_latitude", 0) : null;
                    Double longitude = resultIntent.hasExtra("event_longitude")
                            ? resultIntent.getDoubleExtra("event_longitude", 0) : null;
                    String gpsAddress = resultIntent.getStringExtra("event_gps_address");

                    boolean isEditMode = resultIntent.getBooleanExtra(
                            "is_edit_mode", false);
                    long eventId = resultIntent.getLongExtra("event_id", 0);

                    // Confirm that every required value was returned.
                    if (name == null || date == null || location == null
                            || organiser == null || type == null || status == null) {
                        Toast.makeText(
                                MainActivity.this,
                                R.string.error_event_details_unavailable,
                                Toast.LENGTH_LONG
                        ).show();
                        return;
                    }

                    Event event = new Event(
                            eventId, name, date, location, organiser, type, status,
                            description == null ? "" : description,
                            contactEmail == null ? "" : contactEmail,
                            contactPhone == null ? "" : contactPhone,
                            latitude, longitude, gpsAddress
                    );

                    if (isEditMode && eventId <= 0) {
                        Toast.makeText(
                                MainActivity.this,
                                R.string.event_not_found,
                                Toast.LENGTH_LONG
                        ).show();
                        return;
                    }

                    // Prevent duplicate event names on the same date.
                    if (isDuplicateEvent(name, date, isEditMode ? eventId : 0)) {
                        Toast.makeText(
                                MainActivity.this,
                                R.string.error_duplicate_event,
                                Toast.LENGTH_LONG
                        ).show();

                        // Return to the form so the user can correct the details.
                        reopenEventForm(event, isEditMode);
                        return;
                    }

                    // Let the user review the complete details before saving.
                    showEventConfirmation(event, isEditMode);
                }
        );
    }

    // ---------------------------------------------------------------
    // DUPLICATE EVENT CHECK
    // ---------------------------------------------------------------

    private boolean isDuplicateEvent(String name, String date, long excludedEventId) {

        ArrayList<Event> savedEvents = databaseHelper.getAllEvents();

        for (Event savedEvent : savedEvents) {
            if (savedEvent.getId() == excludedEventId) {
                continue;
            }

            boolean sameName = savedEvent.getName() != null
                    && savedEvent.getName().trim().equalsIgnoreCase(name.trim());

            boolean sameDate = savedEvent.getDate() != null
                    && savedEvent.getDate().trim().equalsIgnoreCase(date.trim());

            if (sameName && sameDate) {
                return true;
            }
        }

        return false;
    }

    // ---------------------------------------------------------------
    // EVENT DETAILS CONFIRMATION
    // ---------------------------------------------------------------

    private void showEventConfirmation(Event event, boolean isEditMode) {

        StringBuilder details = new StringBuilder();

        details.append(getString(R.string.event_card_type, event.getType()))
                .append("\n");

        details.append(getString(R.string.event_card_date, event.getDate()))
                .append("\n");

        details.append(getString(R.string.event_card_location, event.getLocation()))
                .append("\n");

        details.append(getString(R.string.event_card_organiser, event.getOrganiser()))
                .append("\n");

        details.append(getString(R.string.event_card_status, event.getStatus()));

        if (event.getDescription() != null
                && !event.getDescription().trim().isEmpty()) {
            details.append("\n").append(getString(
                    R.string.event_card_description, event.getDescription()));
        }

        if (event.getContactEmail() != null
                && !event.getContactEmail().trim().isEmpty()) {
            details.append("\n").append(getString(
                    R.string.event_card_contact_email, event.getContactEmail()));
        }

        if (event.getContactPhone() != null
                && !event.getContactPhone().trim().isEmpty()) {
            details.append("\n").append(getString(
                    R.string.event_card_contact_phone, event.getContactPhone()));
        }

        if (event.getLatitude() != null && event.getLongitude() != null) {
            String gpsDisplay = event.getGpsAddress() == null
                    || event.getGpsAddress().trim().isEmpty()
                    ? String.format(java.util.Locale.getDefault(), "%.6f, %.6f",
                    event.getLatitude(), event.getLongitude())
                    : event.getGpsAddress();
            details.append("\nGPS venue: ").append(gpsDisplay);
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.event_confirmation_title)
                .setMessage(event.getName() + "\n\n" + details)
                .setPositiveButton(R.string.event_confirmation_confirm,
                        (dialog, which) -> saveConfirmedEvent(event, isEditMode))
                .setNegativeButton(R.string.event_confirmation_back,
                        (dialog, which) -> reopenEventForm(event, isEditMode))
                .setCancelable(false)
                .show();
    }

    // ---------------------------------------------------------------
    // SAVE CONFIRMED EVENT
    // ---------------------------------------------------------------

    private void saveConfirmedEvent(Event event, boolean isEditMode) {

        long savedEventId = -1;

        if (isEditMode) {
            boolean updated = databaseHelper.updateEvent(event);
            if (updated) {
                savedEventId = event.getId();
                Toast.makeText(this, R.string.event_updated_successfully,
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.database_update_error,
                        Toast.LENGTH_LONG).show();
            }
        } else {
            Event newEvent = new Event(
                    event.getName(), event.getDate(), event.getLocation(),
                    event.getOrganiser(), event.getType(), event.getStatus(),
                    event.getDescription(), event.getContactEmail(), event.getContactPhone(),
                    event.getLatitude(), event.getLongitude(), event.getGpsAddress()
            );

            savedEventId = databaseHelper.insertEvent(newEvent);
            if (savedEventId != -1) {
                Toast.makeText(this, R.string.event_added_successfully,
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.database_save_failed,
                        Toast.LENGTH_LONG).show();
            }
        }

        if (savedEventId > 0) {
            int failedPhotos = persistEventPhotos(savedEventId);
            loadEventsFromDatabase();
            if (failedPhotos > 0) {
                Toast.makeText(this, failedPhotos + " photo(s) could not be saved locally. " +
                        "Please add them again.", Toast.LENGTH_LONG).show();
            }
        }
    }

    /** Copies selected images into private storage and records their paths in SQLite. */
    private int persistEventPhotos(long eventId) {
        int failedCount = 0;
        if (pendingEventPhotoUris == null || pendingEventPhotoUris.isEmpty()) {
            return failedCount;
        }

        for (String uriString : new ArrayList<>(pendingEventPhotoUris)) {
            java.io.File copiedFile = null;
            try {
                copiedFile = PhotoStorageHelper.copyToPrivateStorage(
                        getApplicationContext(),
                        android.net.Uri.parse(uriString),
                        DatabaseHelper.PHOTO_ENTITY_EVENT
                );

                long photoId = databaseHelper.insertPhoto(
                        DatabaseHelper.PHOTO_ENTITY_EVENT,
                        eventId,
                        copiedFile.getAbsolutePath()
                );

                if (photoId == -1) {
                    failedCount++;
                    //noinspection ResultOfMethodCallIgnored
                    copiedFile.delete();
                }
            } catch (Exception exception) {
                failedCount++;
                if (copiedFile != null && copiedFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    copiedFile.delete();
                }
            }
        }

        pendingEventPhotoUris.clear();
        return failedCount;
    }

    // ---------------------------------------------------------------
    // REOPEN FORM TO REVIEW OR CORRECT EVENT DETAILS
    // ---------------------------------------------------------------

    private void reopenEventForm(Event event, boolean isEditMode) {

        Intent intent = new Intent(MainActivity.this, AddEventActivity.class);

        // Only include the database ID when editing an existing event.
        if (isEditMode) {
            intent.putExtra("event_id", event.getId());
        }

        intent.putExtra("event_name", event.getName());
        intent.putExtra("event_date", event.getDate());
        intent.putExtra("event_location", event.getLocation());
        intent.putExtra("event_organiser", event.getOrganiser());
        intent.putExtra("event_type", event.getType());
        intent.putExtra("event_status", event.getStatus());
        intent.putExtra("event_description", event.getDescription());
        intent.putExtra("event_contact_email", event.getContactEmail());
        intent.putExtra("event_contact_phone", event.getContactPhone());
        if (event.getLatitude() != null && event.getLongitude() != null) {
            intent.putExtra("event_latitude", event.getLatitude());
            intent.putExtra("event_longitude", event.getLongitude());
            intent.putExtra("event_gps_address", event.getGpsAddress());
        }
        if (pendingEventPhotoUris != null && !pendingEventPhotoUris.isEmpty()) {
            intent.putStringArrayListExtra("event_photo_uris",
                    new ArrayList<>(pendingEventPhotoUris));
        }

        eventFormLauncher.launch(intent);
    }

    // ---------------------------------------------------------------
    // ADD EVENT BUTTON
    // ---------------------------------------------------------------

    private void configureAddEventButton() {

        addEventButton.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    AddEventActivity.class
            );

            eventFormLauncher.launch(intent);
        });
    }

    // ---------------------------------------------------------------
    // MANAGE SESSIONS BUTTON
    // ---------------------------------------------------------------

    private void configureManageSessionsButton() {

        manageSessionsButton.setOnClickListener(view -> {

            Intent intent = new Intent(
                    MainActivity.this,
                    ManageSessionsActivity.class
            );

            startActivity(intent);
        });
    }

    // ---------------------------------------------------------------
    // SEARCH EVENTS BUTTON
    // ---------------------------------------------------------------

    private void configureSearchEventsButton() {
        searchEventsButton.setOnClickListener(view -> {
            Intent intent = new Intent(
                    MainActivity.this,
                    SearchEventsActivity.class
            );
            startActivity(intent);
        });
    }


    // ---------------------------------------------------------------
    // EXPAND / COLLAPSE ALL EVENT CARDS
    // ---------------------------------------------------------------

    /**
     * Expands every event card when at least one card is collapsed, and
     * collapses every card when all cards are currently expanded.
     * The button label always describes the action that will happen next.
     */
    private void configureExpandCollapseAllEventsButton() {
        if (expandCollapseAllEventsButton == null) {
            return;
        }

        updateExpandCollapseAllButtonLabel();

        expandCollapseAllEventsButton.setOnClickListener(view -> {
            boolean expandAll = !areAllEventCardsExpanded();

            for (int index = 0; index < eventCardContents.size(); index++) {
                eventCardContents.get(index).setVisibility(
                        expandAll ? View.VISIBLE : View.GONE);

                eventCardExpandIndicators.get(index).setText(
                        expandAll ? "⌃" : "⌄");
            }

            allEventCardsExpanded = expandAll;
            updateExpandCollapseAllButtonLabel();
        });
    }

    /**
     * Returns true only when there is at least one card and every card is open.
     */
    private boolean areAllEventCardsExpanded() {
        if (eventCardContents.isEmpty()) {
            return false;
        }

        for (LinearLayout content : eventCardContents) {
            if (content.getVisibility() != View.VISIBLE) {
                return false;
            }
        }

        return true;
    }

    /**
     * Keeps the button label in sync with the cards' current state.
     */
    private void updateExpandCollapseAllButtonLabel() {
        if (expandCollapseAllEventsButton != null) {
            boolean allExpanded = areAllEventCardsExpanded();
            expandCollapseAllButtonText(allExpanded);
        }
    }

    private void expandCollapseAllButtonText(boolean allExpanded) {
        expandCollapseAllEventsButton.setText(
                allExpanded ? "Collapse All" : "Expand All");
    }

    // ---------------------------------------------------------------
    // TEMPORARY FIREBASE-TO-SUPABASE TESTS
    // ---------------------------------------------------------------

    // ---------------------------------------------------------------
    // FIRESTORE CLOUD SYNCHRONISATION BUTTON
    // ---------------------------------------------------------------

    /**
     * Connects the dashboard button to the existing Firestore
     * synchronisation service and displays progress and results.
     */
    private void configureCloudSyncButton() {

        syncToCloudButton.setOnClickListener(view -> {

            // Upload pending event/session photos to Supabase independently of Firestore.
            PhotoUploadWorker.enqueueNow(getApplicationContext());

            // A new sync starts with fresh counters and cancels any pending status reset.
            cloudSyncStatusHandler.removeCallbacks(restoreCloudSyncReadyMessage);
            currentSyncTotalOperations = 0;
            currentSyncSucceededOperations = 0;
            currentSyncFailedOperations = 0;

            // Highlight the upload half in royal blue while synchronisation runs.
            setCloudSyncButtonActive(syncToCloudButton, true);

            // Prevent duplicate taps while synchronisation is running.
            syncToCloudButton.setEnabled(false);
            syncFromCloudButton.setEnabled(false);
            cloudSyncProgressBar.setVisibility(View.VISIBLE);
            cloudSyncProgressBar.setIndeterminate(true);

            cloudSyncStatusTextView.setText(
                    R.string.cloud_sync_starting
            );
            cloudSyncStatusTextView.setTextColor(
                    Color.rgb(71, 85, 105)
            );

            // Create the service only when cloud sync is first requested.
            if (firestoreSyncService == null) {
                firestoreSyncService =
                        new FirestoreSyncService(MainActivity.this);
            }

            firestoreSyncService.syncAll(
                    new FirestoreSyncService.SyncCallback() {

                        @Override
                        public void onSyncStarted(int totalOperations) {
                            currentSyncTotalOperations = totalOperations;
                            currentSyncSucceededOperations = 0;
                            currentSyncFailedOperations = 0;

                            if (totalOperations == 0) {
                                cloudSyncStatusTextView.setText(
                                        R.string.cloud_sync_no_changes
                                );
                            } else {
                                cloudSyncStatusTextView.setText(
                                        getString(
                                                R.string.cloud_sync_progress,
                                                0,
                                                totalOperations,
                                                0,
                                                0
                                        )
                                );
                            }
                        }

                        @Override
                        public void onProgress(
                                int completed,
                                int total,
                                int succeeded,
                                int failed
                        ) {
                            currentSyncSucceededOperations = succeeded;
                            currentSyncFailedOperations = failed;

                            cloudSyncStatusTextView.setText(
                                    getString(
                                            R.string.cloud_sync_progress,
                                            completed,
                                            total,
                                            succeeded,
                                            failed
                                    )
                            );
                        }

                        @Override
                        public void onSyncCompleted(
                                FirestoreSyncService.SyncResult result
                        ) {
                            cloudSyncProgressBar.setVisibility(View.GONE);
                            setCloudSyncButtonActive(syncToCloudButton, false);
                            syncToCloudButton.setEnabled(true);
                            syncFromCloudButton.setEnabled(true);

                            // Report results from this sync only. Pending refers to
                            // operations from this run that were not successfully pushed.
                            int currentRunPending = Math.max(
                                    0,
                                    currentSyncTotalOperations
                                            - currentSyncSucceededOperations
                            );

                            cloudSyncStatusTextView.setText(
                                    getString(
                                            R.string.cloud_sync_completed,
                                            result.getSucceeded(),
                                            currentSyncFailedOperations,
                                            currentRunPending
                                    )
                            );

                            if (currentSyncFailedOperations == 0 && currentRunPending == 0) {
                                cloudSyncStatusTextView.setTextColor(
                                        Color.rgb(22, 128, 70)
                                );
                            } else {
                                cloudSyncStatusTextView.setTextColor(
                                        Color.rgb(185, 55, 55)
                                );
                            }

                            // Show the same readable result displayed on the dashboard.
                            Toast.makeText(
                                    MainActivity.this,
                                    cloudSyncStatusTextView.getText(),
                                    result.isSuccessful()
                                            ? Toast.LENGTH_SHORT
                                            : Toast.LENGTH_LONG
                            ).show();

                            cloudSyncStatusHandler.removeCallbacks(
                                    restoreCloudSyncReadyMessage);
                            cloudSyncStatusHandler.postDelayed(
                                    restoreCloudSyncReadyMessage, 10_000L);
                        }

                        @Override
                        public void onSyncError(String message) {

                            cloudSyncProgressBar.setVisibility(View.GONE);
                            setCloudSyncButtonActive(syncToCloudButton, false);
                            syncToCloudButton.setEnabled(true);
                            syncFromCloudButton.setEnabled(true);

                            cloudSyncStatusTextView.setText(
                                    getString(
                                            R.string.cloud_sync_failed,
                                            message
                                    )
                            );
                            cloudSyncStatusTextView.setTextColor(
                                    Color.rgb(185, 55, 55)
                            );

                            Toast.makeText(
                                    MainActivity.this,
                                    message,
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    }
            );
        });
    }

    // ---------------------------------------------------------------
    // FIRESTORE CLOUD DOWNLOAD BUTTON
    // ---------------------------------------------------------------

    /**
     * Downloads events and sessions from Firestore into SQLite without
     * uploading local pending changes.
     */
    private void configureCloudDownloadButton() {

        syncFromCloudButton.setOnClickListener(view -> {

            // Highlight the download half in royal blue while synchronisation runs.
            setCloudSyncButtonActive(syncFromCloudButton, true);

            syncFromCloudButton.setEnabled(false);
            syncToCloudButton.setEnabled(false);
            cloudSyncProgressBar.setVisibility(View.VISIBLE);
            cloudSyncProgressBar.setIndeterminate(true);

            cloudSyncStatusTextView.setText("Downloading events and sessions from cloud...");
            cloudSyncStatusTextView.setTextColor(Color.rgb(71, 85, 105));

            if (firestoreSyncService == null) {
                firestoreSyncService = new FirestoreSyncService(MainActivity.this);
            }

            firestoreSyncService.syncFromCloud(
                    new FirestoreSyncService.SyncCallback() {

                        @Override
                        public void onSyncStarted(int totalOperations) {
                            cloudSyncStatusTextView.setText(
                                    "Downloading events and sessions from cloud...");
                        }

                        @Override
                        public void onProgress(
                                int completed,
                                int total,
                                int succeeded,
                                int failed) {
                            cloudSyncStatusTextView.setText(
                                    "Cloud download progress: " + completed
                                            + " records applied.");
                        }

                        @Override
                        public void onSyncCompleted(
                                FirestoreSyncService.SyncResult result) {
                            cloudSyncProgressBar.setVisibility(View.GONE);
                            cloudSyncProgressBar.setIndeterminate(false);
                            setCloudSyncButtonActive(syncFromCloudButton, false);
                            syncFromCloudButton.setEnabled(true);
                            syncToCloudButton.setEnabled(true);

                            cloudSyncStatusTextView.setText(
                                    "Cloud download finished. Records applied: "
                                            + result.getSucceeded() + ".");
                            cloudSyncStatusTextView.setTextColor(
                                    Color.rgb(22, 128, 70));

                            loadEventsFromDatabase();

                            Toast.makeText(
                                    MainActivity.this,
                                    cloudSyncStatusTextView.getText(),
                                    Toast.LENGTH_SHORT
                            ).show();
                        }

                        @Override
                        public void onSyncError(String message) {
                            cloudSyncProgressBar.setVisibility(View.GONE);
                            cloudSyncProgressBar.setIndeterminate(false);
                            setCloudSyncButtonActive(syncFromCloudButton, false);
                            syncFromCloudButton.setEnabled(true);
                            syncToCloudButton.setEnabled(true);

                            cloudSyncStatusTextView.setText(
                                    "Cloud download failed: " + message);
                            cloudSyncStatusTextView.setTextColor(
                                    Color.rgb(185, 55, 55));

                            Toast.makeText(
                                    MainActivity.this,
                                    message,
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    }
            );
        });
    }

    /**
     * Highlights the active half of the segmented cloud sync control.
     * The XML supplies the shared green background; a transparent button
     * shows that background when idle and royal blue while its action runs.
     */
    private void setCloudSyncButtonActive(Button button, boolean active) {
        if (button == null) {
            return;
        }

        // Remove the theme's default Button tint so it cannot override the
        // custom colour. The parent segmented control supplies the green
        // background when this button is inactive.
        button.setBackgroundTintList(null);

        GradientDrawable buttonBackground = new GradientDrawable();
        buttonBackground.setColor(
                active ? CLOUD_SYNC_ROYAL_BLUE : Color.TRANSPARENT
        );

        // Applying a drawable directly makes the active colour independent
        // of the Material/AppCompat Button tint and disabled-state styling.
        button.setBackground(buttonBackground);
    }
    // ---------------------------------------------------------------
    // OPEN EVENT FOR EDITING
    // ---------------------------------------------------------------

    private void openEditEventForm(Event event) {

        Intent intent = new Intent(
                MainActivity.this,
                AddEventActivity.class
        );

        // Pass the database ID so the existing row can be updated.
        intent.putExtra("event_id", event.getId());

        intent.putExtra("event_name", event.getName());
        intent.putExtra("event_date", event.getDate());
        intent.putExtra("event_location", event.getLocation());
        intent.putExtra("event_organiser", event.getOrganiser());
        intent.putExtra("event_type", event.getType());
        intent.putExtra("event_status", event.getStatus());
        intent.putExtra("event_description", event.getDescription());
        intent.putExtra("event_contact_email", event.getContactEmail());
        intent.putExtra("event_contact_phone", event.getContactPhone());
        if (event.getLatitude() != null && event.getLongitude() != null) {
            intent.putExtra("event_latitude", event.getLatitude());
            intent.putExtra("event_longitude", event.getLongitude());
            intent.putExtra("event_gps_address", event.getGpsAddress());
        }

        eventFormLauncher.launch(intent);
    }

    // ---------------------------------------------------------------
    // LOAD EVENTS FROM SQLITE
    // ---------------------------------------------------------------

    private void loadEventsFromDatabase() {

        events = databaseHelper.getAllEvents();

        refreshDashboard();
    }

    // ---------------------------------------------------------------
    // REFRESH DASHBOARD
    // ---------------------------------------------------------------

    private void refreshDashboard() {

        updateEventSummary(events.size());
        updateEventStatusCounters();
        updateEventList();
    }

    // ---------------------------------------------------------------
    // UPDATE EVENT COUNTS BY STATUS
    // ---------------------------------------------------------------

    /**
     * Updates the status counters from the same SQLite-backed event list used
     * to render the dashboard. Status comparison is case-insensitive and
     * tolerant of surrounding spaces and common wording variations.
     */
    private void updateEventStatusCounters() {

        int upcomingCount = 0;
        int completedCount = 0;
        int cancelledCount = 0;

        for (Event event : events) {
            String status = normaliseEventStatus(event.getStatus());

            if (isUpcomingStatus(status)) {
                upcomingCount++;
            } else if (isCompletedStatus(status)) {
                completedCount++;
            } else if (isCancelledStatus(status)) {
                cancelledCount++;
            }
        }

        if (upcomingEventsTextView != null) {
            upcomingEventsTextView.setText(String.valueOf(upcomingCount));
        }

        if (completedEventsTextView != null) {
            completedEventsTextView.setText(String.valueOf(completedCount));
        }

        if (cancelledEventsTextView != null) {
            cancelledEventsTextView.setText(String.valueOf(cancelledCount));
        }
    }

    /**
     * Normalises status labels so values such as "Upcoming", " upcoming ",
     * and the configured string resource are compared consistently.
     */
    private String normaliseEventStatus(String status) {
        if (status == null) {
            return "";
        }

        return status.trim()
                .toLowerCase(java.util.Locale.ROOT)
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceAll("\\s+", " ");
    }

    private boolean isUpcomingStatus(String status) {
        return matchesConfiguredStatus(status, R.string.event_status_upcoming)
                || status.equals("upcoming")
                || status.equals("upcoming event")
                || status.equals("scheduled")
                || status.equals("planned");
    }

    private boolean isCompletedStatus(String status) {
        return matchesConfiguredStatus(status, R.string.event_status_completed)
                || status.equals("completed")
                || status.equals("complete")
                || status.equals("finished")
                || status.equals("concluded");
    }

    private boolean isCancelledStatus(String status) {
        return matchesConfiguredStatus(status, R.string.event_status_cancelled)
                || status.equals("cancelled")
                || status.equals("canceled")
                || status.equals("cancelled event")
                || status.equals("canceled event");
    }

    private boolean matchesConfiguredStatus(String normalisedStatus, int stringResource) {
        String configuredStatus = normaliseEventStatus(getString(stringResource));
        return !configuredStatus.isEmpty() && normalisedStatus.equals(configuredStatus);
    }

    // ---------------------------------------------------------------
    // UPDATE TOTAL EVENT COUNT
    // ---------------------------------------------------------------

    private void updateEventSummary(int eventCount) {

        totalEventsTextView.setText(String.valueOf(eventCount));

        if (eventCount == 0) {

            eventSummaryTextView.setText(
                    R.string.event_count_zero
            );

        } else if (eventCount == 1) {

            eventSummaryTextView.setText(
                    R.string.event_count_one
            );

        } else {

            eventSummaryTextView.setText(
                    getString(
                            R.string.event_count_multiple,
                            eventCount
                    )
            );
        }
    }

    // ---------------------------------------------------------------
    // UPDATE EVENT LIST
    // ---------------------------------------------------------------

    private void updateEventList() {

        eventListLayout.removeAllViews();

        // Clear stale view references before handling either the empty state or cards.
        eventCardContents.clear();
        eventCardExpandIndicators.clear();
        allEventCardsExpanded = false;

        if (events.isEmpty()) {
            updateExpandCollapseAllButtonLabel();

            emptyStateLayout.setVisibility(View.VISIBLE);
            eventListLayout.setVisibility(View.GONE);

            return;
        }

        emptyStateLayout.setVisibility(View.GONE);
        eventListLayout.setVisibility(View.VISIBLE);

        for (Event event : events) {
            // Every event card starts collapsed for a cleaner dashboard.
            eventListLayout.addView(createEventCard(event, false));
        }

        updateExpandCollapseAllButtonLabel();
    }

    // ---------------------------------------------------------------
    // CREATE EVENT CARD
    // ---------------------------------------------------------------

    private View createEventCard(Event event, boolean initiallyExpanded) {

        // Main event card with a clean white surface, rounded corners and a subtle border.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);

        int padding = dpToPixels(16);
        card.setPadding(padding, padding, padding, padding);

        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(Color.WHITE);
        cardBackground.setCornerRadius(dpToPixels(16));
        cardBackground.setStroke(dpToPixels(1), Color.rgb(226, 232, 240));
        card.setBackground(cardBackground);
        card.setElevation(dpToPixels(2));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dpToPixels(14);
        card.setLayoutParams(cardParams);

        // Card header remains visible and controls expansion of the card details.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClickable(true);
        header.setFocusable(true);

        TextView nameView = new TextView(this);
        nameView.setText(event.getName());
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        nameView.setTextColor(Color.rgb(15, 23, 42));
        nameView.setTypeface(null, Typeface.BOLD);
        nameView.setMaxLines(3);
        nameView.setIncludeFontPadding(false);

        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        nameView.setLayoutParams(nameParams);

        TextView statusBadge = new TextView(this);
        statusBadge.setText(event.getStatus());
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        statusBadge.setTextColor(getStatusColor(event.getStatus()));
        statusBadge.setTypeface(null, Typeface.BOLD);
        statusBadge.setPadding(dpToPixels(9), dpToPixels(5),
                dpToPixels(9), dpToPixels(5));
        statusBadge.setGravity(Gravity.CENTER);

        GradientDrawable statusBadgeBackground = new GradientDrawable();
        statusBadgeBackground.setColor(getStatusBackgroundColor(event.getStatus()));
        statusBadgeBackground.setCornerRadius(dpToPixels(20));
        statusBadge.setBackground(statusBadgeBackground);

        LinearLayout.LayoutParams statusBadgeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        statusBadgeParams.leftMargin = dpToPixels(8);

        TextView cardExpandIndicator = new TextView(this);
        cardExpandIndicator.setText("⌃");
        cardExpandIndicator.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        cardExpandIndicator.setTextColor(Color.rgb(100, 116, 139));
        cardExpandIndicator.setGravity(Gravity.CENTER);
        cardExpandIndicator.setIncludeFontPadding(false);
        cardExpandIndicator.setContentDescription("Collapse or expand event details");

        header.addView(nameView);
        header.addView(statusBadge, statusBadgeParams);
        header.addView(cardExpandIndicator, new LinearLayout.LayoutParams(
                dpToPixels(28), dpToPixels(32)));
        card.addView(header);

        // All event details and management controls are grouped in a collapsible container.
        // The container is visible by default, as requested.
        LinearLayout cardContent = new LinearLayout(this);
        cardContent.setOrientation(LinearLayout.VERTICAL);
        cardContent.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        cardExpandIndicator.setText(initiallyExpanded ? "⌃" : "⌄");

        // Register these views so Expand All / Collapse All can control every card.
        eventCardContents.add(cardContent);
        eventCardExpandIndicators.add(cardExpandIndicator);

        // Event description. Existing field names and string resources remain unchanged.
        if (event.getDescription() != null
                && !event.getDescription().trim().isEmpty()) {
            addIconDetailRow(
                    cardContent,
                    "i",
                    getString(R.string.event_card_description, event.getDescription()),
                    Color.rgb(71, 85, 105),
                    12
            );
        }

        // Event type remains visible as a normal field; the header badge displays status.
        addIconDetailRow(
                cardContent,
                "◇",
                getString(R.string.event_card_type, event.getType()),
                Color.rgb(37, 99, 235),
                12
        );

        addIconDetailRow(
                cardContent,
                "▦",
                getString(R.string.event_card_date, event.getDate()),
                Color.rgb(71, 85, 105),
                9
        );

        addIconDetailRow(
                cardContent,
                "⌖",
                getString(R.string.event_card_location, event.getLocation()),
                Color.rgb(71, 85, 105),
                9
        );

        addIconDetailRow(
                cardContent,
                "♙",
                getString(R.string.event_card_organiser, event.getOrganiser()),
                Color.rgb(71, 85, 105),
                9
        );

        // Optional contact details are displayed only when supplied.
        if (event.getContactEmail() != null
                && !event.getContactEmail().trim().isEmpty()) {
            addIconDetailRow(
                    cardContent,
                    "✉",
                    getString(R.string.event_card_contact_email, event.getContactEmail()),
                    Color.rgb(71, 85, 105),
                    9
            );
        }

        if (event.getContactPhone() != null
                && !event.getContactPhone().trim().isEmpty()) {
            addIconDetailRow(
                    cardContent,
                    "☎",
                    getString(R.string.event_card_contact_phone, event.getContactPhone()),
                    Color.rgb(71, 85, 105),
                    9
            );
        }

        // Session count takes the place previously occupied by the bottom Status row.
        int sessionCount = databaseHelper.getSessionCountForEvent(event.getId());
        addIconDetailRow(
                cardContent,
                "▤",
                getResources().getQuantityString(
                        R.plurals.event_card_session_count, sessionCount, sessionCount),
                Color.rgb(30, 64, 175),
                10
        );

        // Optional GPS venue details. Existing manually entered location remains unchanged.
        if (event.getLatitude() != null && event.getLongitude() != null) {
            String gpsDisplay = event.getGpsAddress() == null
                    || event.getGpsAddress().trim().isEmpty()
                    ? String.format(java.util.Locale.getDefault(), "%.6f, %.6f",
                    event.getLatitude(), event.getLongitude())
                    : event.getGpsAddress();

            addIconDetailRow(
                    cardContent,
                    "◎",
                    "GPS venue: " + gpsDisplay,
                    Color.rgb(71, 85, 105),
                    9
            );

            Button directionsButton = new Button(this);
            directionsButton.setText("Open GPS Location in Maps");
            directionsButton.setAllCaps(false);
            directionsButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            directionsButton.setTextColor(Color.rgb(29, 78, 216));
            directionsButton.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(Color.rgb(235, 242, 255)));
            directionsButton.setMinHeight(dpToPixels(42));
            directionsButton.setMinimumHeight(dpToPixels(42));

            LinearLayout.LayoutParams directionsParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dpToPixels(42));
            directionsParams.topMargin = dpToPixels(8);
            cardContent.addView(directionsButton, directionsParams);
            directionsButton.setOnClickListener(view -> openEventLocationInMaps(event));
        }

        // Event photo gallery: previews and full-screen viewing are loaded on demand.
        ArrayList<DatabaseHelper.PhotoRecord> eventPhotos =
                databaseHelper.getPhotos(DatabaseHelper.PHOTO_ENTITY_EVENT, event.getId());
        {
            Button viewEventPhotosButton = new Button(this);
            viewEventPhotosButton.setText(eventPhotos.isEmpty()
                    ? "View Photos" : "View Photos (" + eventPhotos.size() + ")");
            viewEventPhotosButton.setAllCaps(false);
            viewEventPhotosButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            viewEventPhotosButton.setTextColor(Color.rgb(29, 78, 216));
            viewEventPhotosButton.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(Color.rgb(235, 242, 255)));
            viewEventPhotosButton.setMinHeight(dpToPixels(42));
            viewEventPhotosButton.setMinimumHeight(dpToPixels(42));
            LinearLayout.LayoutParams photoButtonParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dpToPixels(42));
            photoButtonParams.topMargin = dpToPixels(10);
            cardContent.addView(viewEventPhotosButton, photoButtonParams);
            viewEventPhotosButton.setOnClickListener(view ->
                    PhotoGalleryHelper.showGallery(
                            MainActivity.this,
                            databaseHelper,
                            DatabaseHelper.PHOTO_ENTITY_EVENT,
                            event.getId(),
                            "Event Photos",
                            MainActivity.this::loadEventsFromDatabase
                    ));
        }

        // Separate event details from the collapsible event-management actions.
        View separator = new View(this);
        separator.setBackgroundColor(Color.rgb(226, 232, 240));
        LinearLayout.LayoutParams separatorParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpToPixels(1)
        );
        separatorParams.topMargin = dpToPixels(14);
        separatorParams.bottomMargin = dpToPixels(10);
        cardContent.addView(separator, separatorParams);

        // Nested collapsible header labelled exactly as requested: Manage Event.
        LinearLayout manageEventHeader = new LinearLayout(this);
        manageEventHeader.setOrientation(LinearLayout.HORIZONTAL);
        manageEventHeader.setGravity(Gravity.CENTER_VERTICAL);
        manageEventHeader.setPadding(dpToPixels(4), dpToPixels(7),
                dpToPixels(4), dpToPixels(7));
        manageEventHeader.setClickable(true);
        manageEventHeader.setFocusable(true);

        TextView manageEventIcon = new TextView(this);
        manageEventIcon.setText("⚙");
        manageEventIcon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        manageEventIcon.setTextColor(Color.rgb(37, 99, 235));
        manageEventIcon.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams manageIconParams = new LinearLayout.LayoutParams(
                dpToPixels(28), dpToPixels(28)
        );
        manageIconParams.rightMargin = dpToPixels(8);
        manageEventHeader.addView(manageEventIcon, manageIconParams);

        TextView manageEventTitle = new TextView(this);
        manageEventTitle.setText("Manage Event");
        manageEventTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        manageEventTitle.setTextColor(Color.rgb(30, 41, 59));
        manageEventTitle.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams manageTitleParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        manageEventHeader.addView(manageEventTitle, manageTitleParams);

        TextView manageExpandIndicator = new TextView(this);
        manageExpandIndicator.setText("⌄");
        manageExpandIndicator.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        manageExpandIndicator.setTextColor(Color.rgb(100, 116, 139));
        manageExpandIndicator.setGravity(Gravity.CENTER);
        manageEventHeader.addView(manageExpandIndicator,
                new LinearLayout.LayoutParams(dpToPixels(28), dpToPixels(28)));
        cardContent.addView(manageEventHeader);

        // Manage Event action buttons remain collapsed until requested.
        LinearLayout actionLayout = new LinearLayout(this);
        actionLayout.setOrientation(LinearLayout.HORIZONTAL);
        actionLayout.setGravity(Gravity.CENTER_VERTICAL);
        actionLayout.setVisibility(View.GONE);

        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        actionParams.topMargin = dpToPixels(8);
        actionLayout.setLayoutParams(actionParams);

        Button viewSessionsButton = createCardActionButton(
                R.string.view_sessions_button,
                Color.rgb(241, 245, 249),
                Color.rgb(51, 65, 85)
        );
        LinearLayout.LayoutParams viewSessionsParams = new LinearLayout.LayoutParams(
                0, dpToPixels(44), 1f
        );
        viewSessionsParams.rightMargin = dpToPixels(5);
        actionLayout.addView(viewSessionsButton, viewSessionsParams);
        viewSessionsButton.setOnClickListener(view -> openEventSessions(event));

        Button editButton = createCardActionButton(
                R.string.edit_event_action,
                Color.rgb(241, 245, 249),
                Color.rgb(51, 65, 85)
        );
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                0, dpToPixels(44), 1f
        );
        editParams.rightMargin = dpToPixels(5);
        actionLayout.addView(editButton, editParams);
        editButton.setOnClickListener(view -> openEditEventForm(event));

        Button deleteButton = createCardActionButton(
                R.string.delete_event_action,
                Color.rgb(254, 226, 226),
                Color.rgb(185, 28, 28)
        );
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                0, dpToPixels(44), 1f
        );
        actionLayout.addView(deleteButton, deleteParams);
        deleteButton.setOnClickListener(view -> showDeleteConfirmation(event));

        cardContent.addView(actionLayout);

        // Expand/collapse the Manage Event action buttons independently.
        manageEventHeader.setOnClickListener(view -> {
            boolean shouldExpand = actionLayout.getVisibility() != View.VISIBLE;
            actionLayout.setVisibility(shouldExpand ? View.VISIBLE : View.GONE);
            manageExpandIndicator.setText(shouldExpand ? "⌃" : "⌄");
        });

        card.addView(cardContent);

        // Each event card starts expanded; tapping its title/status header toggles all content.
        header.setOnClickListener(view -> {
            boolean shouldExpand = cardContent.getVisibility() != View.VISIBLE;
            cardContent.setVisibility(shouldExpand ? View.VISIBLE : View.GONE);
            cardExpandIndicator.setText(shouldExpand ? "⌃" : "⌄");
            updateExpandCollapseAllButtonLabel();
        });

        return card;
    }

    /**
     * Returns a light background colour corresponding to the existing event status.
     */
    private int getStatusBackgroundColor(String status) {
        if (status != null && status.equalsIgnoreCase(
                getString(R.string.event_status_upcoming))) {
            return Color.rgb(219, 234, 254);
        }
        if (status != null && status.equalsIgnoreCase(
                getString(R.string.event_status_completed))) {
            return Color.rgb(220, 252, 231);
        }
        if (status != null && status.equalsIgnoreCase(
                getString(R.string.event_status_cancelled))) {
            return Color.rgb(254, 226, 226);
        }
        return Color.rgb(241, 245, 249);
    }

    /**
     * Adds a compact icon-and-text row while retaining the existing field text.
     * Icons are rendered as text glyphs so no additional icon dependency is required.
     */
    private void addIconDetailRow(
            LinearLayout parent,
            String iconGlyph,
            String fieldText,
            int textColor,
            int topMarginDp
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP | Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = dpToPixels(topMarginDp);
        row.setLayoutParams(rowParams);

        TextView iconView = new TextView(this);
        iconView.setText(iconGlyph);
        iconView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        iconView.setTextColor(Color.rgb(37, 99, 235));
        iconView.setGravity(Gravity.CENTER);
        iconView.setIncludeFontPadding(false);

        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(Color.rgb(239, 246, 255));
        iconBackground.setCornerRadius(dpToPixels(8));
        iconView.setBackground(iconBackground);

        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                dpToPixels(30), dpToPixels(30)
        );
        iconParams.rightMargin = dpToPixels(10);
        row.addView(iconView, iconParams);

        TextView detailView = new TextView(this);
        detailView.setText(fieldText);
        detailView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        detailView.setTextColor(textColor);
        detailView.setGravity(Gravity.CENTER_VERTICAL);
        detailView.setLineSpacing(dpToPixels(2), 1.0f);
        detailView.setMaxLines(5);
        detailView.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);

        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        detailParams.gravity = Gravity.CENTER_VERTICAL;
        row.addView(detailView, detailParams);

        parent.addView(row);
    }

    /**
     * Creates a rounded action button for the event card.
     */
    private Button createCardActionButton(
            int textResource,
            int backgroundColor,
            int textColor
    ) {
        Button button = new Button(this);
        button.setText(textResource);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        button.setTypeface(null, Typeface.BOLD);
        button.setTextColor(textColor);
        button.setMinHeight(dpToPixels(44));
        button.setMinimumHeight(dpToPixels(44));
        button.setPadding(dpToPixels(3), 0, dpToPixels(3), 0);
        button.setIncludeFontPadding(false);
        button.setBackgroundTintList(null);

        GradientDrawable background = new GradientDrawable();
        background.setColor(backgroundColor);
        background.setCornerRadius(dpToPixels(10));
        button.setBackground(background);

        return button;
    }

    // ---------------------------------------------------------------
    // OPEN GPS VENUE IN GOOGLE MAPS (NO MAPS SDK REQUIRED)
    // ---------------------------------------------------------------

    private void openEventLocationInMaps(Event event) {
        if (event == null || event.getLatitude() == null || event.getLongitude() == null) {
            Toast.makeText(this, "GPS coordinates are not available for this event.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        String coordinates = event.getLatitude() + "," + event.getLongitude();
        String label = event.getName() == null ? "Event venue" : event.getName();

        // Prefer turn-by-turn navigation; fall back to the standard map pin URI.
        Intent navigationIntent = new Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse("google.navigation:q=" + coordinates)
        );

        try {
            startActivity(navigationIntent);
            return;
        } catch (android.content.ActivityNotFoundException ignored) {
            // Continue with the standard geo URI if turn-by-turn navigation is unavailable.
        }

        Intent mapIntent = new Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse("geo:" + coordinates + "?q="
                        + coordinates + "("
                        + android.net.Uri.encode(label) + ")")
        );

        try {
            startActivity(mapIntent);
        } catch (android.content.ActivityNotFoundException exception) {
            Toast.makeText(this, "No maps application is available on this device.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------
    // OPEN SESSIONS FOR A SELECTED EVENT
    // ---------------------------------------------------------------

    private void openEventSessions(Event event) {
        Intent intent = new Intent(MainActivity.this, ManageSessionsActivity.class);
        intent.putExtra(ManageSessionsActivity.EXTRA_EVENT_ID, event.getId());
        intent.putExtra(ManageSessionsActivity.EXTRA_EVENT_NAME, event.getName());
        startActivity(intent);
    }

    // ---------------------------------------------------------------
    // SELECTABLE TOUCH BACKGROUND
    // ---------------------------------------------------------------

    private void applySelectableBackground(View view) {

        TypedValue selectableBackground = new TypedValue();

        if (getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground,
                selectableBackground,
                true
        )) {
            view.setBackgroundResource(
                    selectableBackground.resourceId
            );
        }
    }

    // ---------------------------------------------------------------
    // STATUS COLOUR
    // ---------------------------------------------------------------

    private int getStatusColor(String status) {

        if (status == null) {
            return Color.rgb(75, 85, 99);
        }

        if (status.equalsIgnoreCase(
                getString(R.string.event_status_upcoming))) {
            return Color.rgb(37, 99, 235);
        }

        if (status.equalsIgnoreCase(
                getString(R.string.event_status_completed))) {
            return Color.rgb(22, 128, 70);
        }

        if (status.equalsIgnoreCase(
                getString(R.string.event_status_cancelled))) {
            return Color.rgb(185, 55, 55);
        }

        return Color.rgb(75, 85, 99);
    }

    // ---------------------------------------------------------------
    // CARD DETAIL HELPER
    // ---------------------------------------------------------------

    private void addCardDetail(
            LinearLayout card,
            TextView detailView,
            int topMarginDp
    ) {

        detailView.setMaxLines(4);

        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        params.topMargin = dpToPixels(topMarginDp);
        detailView.setLayoutParams(params);

        card.addView(detailView);
    }

    // ---------------------------------------------------------------
    // DELETE CONFIRMATION
    // ---------------------------------------------------------------

    private void showDeleteConfirmation(Event event) {

        new AlertDialog.Builder(this)

                .setTitle(R.string.delete_confirmation_title)

                .setMessage(
                        getString(
                                R.string.delete_confirmation_message,
                                event.getName()
                        )
                )

                .setPositiveButton(
                        R.string.delete_confirmation_action,
                        (dialog, which) -> {

                            boolean deleted =
                                    databaseHelper.deleteEvent(event.getId());

                            if (deleted) {

                                loadEventsFromDatabase();

                                Toast.makeText(
                                        MainActivity.this,
                                        R.string.event_deleted_successfully,
                                        Toast.LENGTH_SHORT
                                ).show();

                            } else {

                                Toast.makeText(
                                        MainActivity.this,
                                        R.string.database_delete_error,
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }
                )

                .setNegativeButton(
                        R.string.cancel_button,
                        (dialog, which) -> dialog.dismiss()
                )

                .show();
    }

    // ---------------------------------------------------------------
    // DISPLAY DIMENSION HELPER
    // ---------------------------------------------------------------

    private int dpToPixels(int dp) {

        return Math.round(
                dp * getResources().getDisplayMetrics().density
        );
    }

    // ---------------------------------------------------------------
    // CLOSE DATABASE HELPER
    // ---------------------------------------------------------------

    @Override
    protected void onDestroy() {
        cloudSyncStatusHandler.removeCallbacks(restoreCloudSyncReadyMessage);
        super.onDestroy();

        if (firestoreSyncService != null
                && !firestoreSyncService.isSyncInProgress()) {
            firestoreSyncService.shutdown();
            firestoreSyncService = null;
        }

        if (databaseHelper != null) {
            databaseHelper.close();
        }
    }
}