package com.example.eventmanageradminapp;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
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

    // ---------------------------------------------------------------
    // DASHBOARD VIEWS
    // ---------------------------------------------------------------

    private TextView totalEventsTextView;
    private TextView eventSummaryTextView;
    private Button addEventButton;
    private Button manageSessionsButton;
    private Button searchEventsButton;
    private Button syncToCloudButton;
    private Button syncFromCloudButton;
    private ProgressBar cloudSyncProgressBar;
    private TextView cloudSyncStatusTextView;
    private View emptyStateLayout;
    private LinearLayout eventListLayout;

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

        databaseHelper = new DatabaseHelper(this);

        registerEventFormResultHandler();
        configureAddEventButton();
        configureManageSessionsButton();
        configureSearchEventsButton();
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
    // INITIALISE VIEWS
    // ---------------------------------------------------------------

    private void initialiseViews() {

        totalEventsTextView =
                findViewById(R.id.totalEventsTextView);

        eventSummaryTextView =
                findViewById(R.id.eventSummaryTextView);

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

                    String name = resultIntent.getStringExtra("event_name");
                    String date = resultIntent.getStringExtra("event_date");
                    String location = resultIntent.getStringExtra("event_location");
                    String organiser = resultIntent.getStringExtra("event_organiser");
                    String type = resultIntent.getStringExtra("event_type");
                    String status = resultIntent.getStringExtra("event_status");
                    String description = resultIntent.getStringExtra("event_description");
                    String contactEmail = resultIntent.getStringExtra("event_contact_email");
                    String contactPhone = resultIntent.getStringExtra("event_contact_phone");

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
                            contactPhone == null ? "" : contactPhone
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

        if (isEditMode) {

            boolean updated = databaseHelper.updateEvent(event);

            if (updated) {
                loadEventsFromDatabase();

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
                    event.getDescription(), event.getContactEmail(), event.getContactPhone()
            );

            long insertedId = databaseHelper.insertEvent(newEvent);

            if (insertedId != -1) {
                loadEventsFromDatabase();

                Toast.makeText(this, R.string.event_added_successfully,
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.database_save_failed,
                        Toast.LENGTH_LONG).show();
            }
        }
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
    // FIRESTORE CLOUD SYNCHRONISATION BUTTON
    // ---------------------------------------------------------------

    /**
     * Connects the dashboard button to the existing Firestore
     * synchronisation service and displays progress and results.
     */
    private void configureCloudSyncButton() {

        syncToCloudButton.setOnClickListener(view -> {

            // Prevent duplicate taps while synchronisation is running.
            syncToCloudButton.setEnabled(false);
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
                            syncToCloudButton.setEnabled(true);

                            cloudSyncStatusTextView.setText(
                                    getString(
                                            R.string.cloud_sync_completed,
                                            result.getSucceeded(),
                                            result.getFailed(),
                                            result.getRemaining()
                                    )
                            );

                            if (result.isSuccessful()) {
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
                        }

                        @Override
                        public void onSyncError(String message) {

                            cloudSyncProgressBar.setVisibility(View.GONE);
                            syncToCloudButton.setEnabled(true);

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
        updateEventList();
    }

    // ---------------------------------------------------------------
    // UPDATE EVENT COUNT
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

        if (events.isEmpty()) {

            emptyStateLayout.setVisibility(View.VISIBLE);
            eventListLayout.setVisibility(View.GONE);

            return;
        }

        emptyStateLayout.setVisibility(View.GONE);
        eventListLayout.setVisibility(View.VISIBLE);

        for (Event event : events) {
            eventListLayout.addView(createEventCard(event));
        }
    }

    // ---------------------------------------------------------------
    // CREATE EVENT CARD
    // ---------------------------------------------------------------

    private View createEventCard(Event event) {

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);

        int padding = dpToPixels(16);
        card.setPadding(padding, padding, padding, padding);

        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(Color.WHITE);
        cardBackground.setCornerRadius(dpToPixels(14));

        cardBackground.setStroke(
                dpToPixels(1),
                Color.rgb(225, 232, 240)
        );

        card.setBackground(cardBackground);

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dpToPixels(12);
        card.setLayoutParams(cardParams);

        // Event name
        TextView nameView = new TextView(this);
        nameView.setText(event.getName());
        nameView.setTextSize(18);
        nameView.setTextColor(Color.rgb(31, 41, 55));
        nameView.setTypeface(null, Typeface.BOLD);
        nameView.setMaxLines(3);

        card.addView(nameView);

        // Optional event description
        if (event.getDescription() != null
                && !event.getDescription().trim().isEmpty()) {

            TextView descriptionView = new TextView(this);

            descriptionView.setText(getString(
                    R.string.event_card_description, event.getDescription()));

            descriptionView.setTextSize(14);
            descriptionView.setTextColor(Color.rgb(75, 85, 99));

            addCardDetail(card, descriptionView, 8);
        }

        // Event type
        TextView typeView = new TextView(this);
        typeView.setText(
                getString(R.string.event_card_type, event.getType())
        );

        typeView.setTextSize(13);
        typeView.setTextColor(Color.rgb(37, 99, 235));

        addCardDetail(card, typeView, 5);

        // Event date
        TextView dateView = new TextView(this);
        dateView.setText(
                getString(R.string.event_card_date, event.getDate())
        );

        dateView.setTextSize(14);
        dateView.setTextColor(Color.rgb(75, 85, 99));

        addCardDetail(card, dateView, 8);

        // Event location
        TextView locationView = new TextView(this);
        locationView.setText(
                getString(
                        R.string.event_card_location,
                        event.getLocation()
                )
        );

        locationView.setTextSize(14);
        locationView.setTextColor(Color.rgb(75, 85, 99));

        addCardDetail(card, locationView, 8);

        // Event organiser
        TextView organiserView = new TextView(this);
        organiserView.setText(
                getString(
                        R.string.event_card_organiser,
                        event.getOrganiser()
                )
        );

        organiserView.setTextSize(14);
        organiserView.setTextColor(Color.rgb(75, 85, 99));

        addCardDetail(card, organiserView, 8);

        // Optional event contact details
        if (event.getContactEmail() != null
                && !event.getContactEmail().trim().isEmpty()) {

            TextView emailView = new TextView(this);

            emailView.setText(getString(
                    R.string.event_card_contact_email, event.getContactEmail()));

            emailView.setTextSize(14);
            emailView.setTextColor(Color.rgb(75, 85, 99));

            addCardDetail(card, emailView, 8);
        }

        if (event.getContactPhone() != null
                && !event.getContactPhone().trim().isEmpty()) {

            TextView phoneView = new TextView(this);

            phoneView.setText(getString(
                    R.string.event_card_contact_phone, event.getContactPhone()));

            phoneView.setTextSize(14);
            phoneView.setTextColor(Color.rgb(75, 85, 99));

            addCardDetail(card, phoneView, 8);
        }

        // Event status
        TextView statusView = new TextView(this);
        statusView.setText(
                getString(R.string.event_card_status, event.getStatus())
        );

        statusView.setTextSize(14);
        statusView.setTextColor(getStatusColor(event.getStatus()));
        statusView.setTypeface(null, Typeface.BOLD);

        addCardDetail(card, statusView, 8);

        // Number of sessions linked to this event.
        int sessionCount = databaseHelper.getSessionCountForEvent(event.getId());
        TextView sessionCountView = new TextView(this);
        sessionCountView.setText(getResources().getQuantityString(
                R.plurals.event_card_session_count, sessionCount, sessionCount));
        sessionCountView.setTextSize(13);
        sessionCountView.setTextColor(Color.rgb(23, 70, 162));
        sessionCountView.setTypeface(null, Typeface.BOLD);
        addCardDetail(card, sessionCountView, 8);

        // Tapping the event card opens sessions belonging to this event.
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(view -> openEventSessions(event));

        // -----------------------------------------------------------
        // VIEW SESSIONS, EDIT AND DELETE BUTTONS
        // Explicit actions make the event card easier to understand.
        // Styled consistently with the Manage Sessions page.
        // -----------------------------------------------------------

        LinearLayout actionLayout = new LinearLayout(this);
        actionLayout.setOrientation(LinearLayout.HORIZONTAL);
        actionLayout.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams actionParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        actionParams.topMargin = dpToPixels(12);
        actionLayout.setLayoutParams(actionParams);

        // View Sessions button
        Button viewSessionsButton = new Button(this);
        viewSessionsButton.setText(R.string.view_sessions_button);
        viewSessionsButton.setAllCaps(false);
        viewSessionsButton.setTextSize(12);
        viewSessionsButton.setMinHeight(dpToPixels(44));
        viewSessionsButton.setMinimumHeight(dpToPixels(44));

        LinearLayout.LayoutParams viewSessionsParams =
                new LinearLayout.LayoutParams(
                        0,
                        dpToPixels(48),
                        1
                );

        viewSessionsParams.rightMargin = dpToPixels(4);
        viewSessionsButton.setLayoutParams(viewSessionsParams);
        viewSessionsButton.setOnClickListener(
                view -> openEventSessions(event)
        );

        // Edit button
        Button editButton = new Button(this);
        editButton.setText(R.string.edit_event_action);
        editButton.setAllCaps(false);
        editButton.setTextSize(12);
        editButton.setMinHeight(dpToPixels(44));
        editButton.setMinimumHeight(dpToPixels(44));

        LinearLayout.LayoutParams editParams =
                new LinearLayout.LayoutParams(
                        0,
                        dpToPixels(48),
                        1
                );

        editParams.rightMargin = dpToPixels(4);
        editButton.setLayoutParams(editParams);
        editButton.setOnClickListener(
                view -> openEditEventForm(event)
        );

        // Delete button
        Button deleteButton = new Button(this);
        deleteButton.setText(R.string.delete_event_action);
        deleteButton.setAllCaps(false);
        deleteButton.setTextSize(12);
        deleteButton.setMinHeight(dpToPixels(44));
        deleteButton.setMinimumHeight(dpToPixels(44));
        deleteButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        Color.rgb(190, 45, 45)
                )
        );
        deleteButton.setTextColor(Color.WHITE);

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        0,
                        dpToPixels(48),
                        1
                );

        deleteButton.setLayoutParams(deleteParams);
        deleteButton.setOnClickListener(
                view -> showDeleteConfirmation(event)
        );

        actionLayout.addView(viewSessionsButton);
        actionLayout.addView(editButton);
        actionLayout.addView(deleteButton);

        card.addView(actionLayout);

        return card;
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


