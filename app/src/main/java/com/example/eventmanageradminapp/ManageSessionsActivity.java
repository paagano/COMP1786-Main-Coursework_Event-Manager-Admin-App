package com.example.eventmanageradminapp;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.List;

/**
 * ManageSessionsActivity
 *
 * Responsibilities:
 * 1. Load saved sessions from the SQLite database.
 * 2. Display the total number of sessions.
 * 3. Display an empty-state message when no sessions exist.
 * 4. Display saved sessions as individual cards.
 * 5. Refresh the screen when the activity resumes.
 * 6. Open the Add/Edit Session form and refresh after saving.
 * 7. Allow existing sessions to be edited or deleted.
 * 8. Display complete details for a selected session.
 */
public class ManageSessionsActivity extends AppCompatActivity {

    public static final String EXTRA_EVENT_ID = "event_id";
    public static final String EXTRA_EVENT_NAME = "event_name";

    private DatabaseHelper databaseHelper;
    private long selectedEventId = 0;
    private String selectedEventName = "";

    private TextView sessionCountTextView;
    private TextView sessionSummaryTextView;

    private LinearLayout emptySessionsLayout;
    private LinearLayout sessionListLayout;

    private Button addSessionButton;
    private Button backToDashboardButton;
    private EditText searchSessionsEditText;
    private Button clearSessionSearchButton;
    private TextView emptySessionsMessageTextView;
    private String currentSearchQuery = "";

    // Receives the result when the Add/Edit Session form closes.
    private ActivityResultLauncher<Intent> sessionFormLauncher;

    // Session details modal colours, matching the Event Details modal.
    private static final int COLOR_PRIMARY = Color.rgb(29, 78, 216);
    private static final int COLOR_HEADING = Color.rgb(23, 43, 77);
    private static final int COLOR_BODY = Color.rgb(71, 84, 103);
    private static final int COLOR_SURFACE = Color.WHITE;
    private static final int COLOR_DIVIDER = Color.rgb(226, 232, 240);
    private static final int COLOR_LIGHT_BACKGROUND =
            Color.rgb(248, 250, 252);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manage_sessions);

        // Register the form launcher before the activity reaches STARTED.
        sessionFormLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    // Refresh the session list when a session is saved.
                    if (result.getResultCode() == RESULT_OK) {
                        loadSessions();
                    }
                }
        );

        // Apply system-bar insets to the current root view.
        View rootView = findViewById(R.id.manageSessionsRoot);

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (view, insets) -> {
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
        });

        // Initialise the database helper.
        databaseHelper = new DatabaseHelper(this);

        // Read an optional event filter passed from the dashboard.
        selectedEventId = getIntent().getLongExtra(EXTRA_EVENT_ID, 0);
        selectedEventName = getIntent().getStringExtra(EXTRA_EVENT_NAME);

        if (selectedEventName == null) {
            selectedEventName = "";
        }

        // Connect Java variables to the XML views.
        sessionCountTextView = findViewById(R.id.sessionCountTextView);
        sessionSummaryTextView = findViewById(R.id.sessionSummaryTextView);

        emptySessionsLayout = findViewById(R.id.emptySessionsLayout);
        sessionListLayout = findViewById(R.id.sessionListLayout);

        addSessionButton = findViewById(R.id.addSessionButton);
        backToDashboardButton = findViewById(R.id.backToDashboardButton);
        searchSessionsEditText = findViewById(R.id.searchSessionsEditText);
        clearSessionSearchButton = findViewById(R.id.clearSessionSearchButton);
        emptySessionsMessageTextView =
                findViewById(R.id.emptySessionsMessageTextView);

        // Filter saved sessions as the user types.
        searchSessionsEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
                // No action is required before the search text changes.
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                currentSearchQuery = s == null ? "" : s.toString();
                loadSessions();
            }

            @Override
            public void afterTextChanged(Editable s) {
                // Filtering is handled in onTextChanged.
            }
        });

        // Clear the search field and restore the complete session list.
        clearSessionSearchButton.setOnClickListener(view ->
                searchSessionsEditText.setText("")
        );

        // Configure the Back to Dashboard button.
        backToDashboardButton.setOnClickListener(view -> {
            Intent intent = new Intent(
                    ManageSessionsActivity.this,
                    MainActivity.class
            );

            intent.addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP |
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
            );

            startActivity(intent);
            finish();
        });

        // Open the Add Session form.
        addSessionButton.setOnClickListener(view -> {
            Intent intent = new Intent(
                    ManageSessionsActivity.this,
                    AddEditSessionActivity.class
            );

            sessionFormLauncher.launch(intent);
        });

        // Load the saved sessions.
        loadSessions();
    }

    /**
     * Refresh the displayed sessions whenever this activity resumes.
     */
    @Override
    protected void onResume() {
        super.onResume();

        if (databaseHelper != null && sessionCountTextView != null) {
            loadSessions();
        }
    }

    /**
     * Retrieves all sessions from SQLite and updates the screen.
     */
    private void loadSessions() {

        List<Session> sessions =
                databaseHelper.searchSessions(currentSearchQuery);

        // Preserve event-specific filtering when sessions are opened from an event.
        if (selectedEventId > 0) {
            java.util.Iterator<Session> iterator = sessions.iterator();

            while (iterator.hasNext()) {
                if (iterator.next().getEventId() != selectedEventId) {
                    iterator.remove();
                }
            }
        }

        // Update the heading according to whether a specific event is selected.
        TextView savedSessionsHeadingTextView =
                findViewById(R.id.savedSessionsHeadingTextView);

        if (selectedEventId > 0 && !selectedEventName.trim().isEmpty()) {
            savedSessionsHeadingTextView.setText(
                    getString(
                            R.string.sessions_for_event_title,
                            selectedEventName
                    )
            );
        } else {
            savedSessionsHeadingTextView.setText(
                    R.string.saved_sessions_heading
            );
        }

        // Update the total session count for the current view.
        int sessionCount = sessions.size();

        sessionCountTextView.setText(String.valueOf(sessionCount));

        if (sessionCount == 0) {
            sessionSummaryTextView.setText(
                    R.string.session_count_zero
            );
        } else if (sessionCount == 1) {
            sessionSummaryTextView.setText(
                    R.string.session_count_one
            );
        } else {
            sessionSummaryTextView.setText(
                    getString(
                            R.string.session_count_multiple,
                            sessionCount
                    )
            );
        }

        // Remove previously displayed cards before refreshing.
        sessionListLayout.removeAllViews();

        // Show either the empty state or the saved session cards.
        if (sessions.isEmpty()) {
            emptySessionsLayout.setVisibility(View.VISIBLE);
            sessionListLayout.setVisibility(View.GONE);

            if (currentSearchQuery.trim().isEmpty()) {
                emptySessionsMessageTextView.setText(
                        R.string.empty_sessions_message
                );
            } else {
                emptySessionsMessageTextView.setText(
                        R.string.search_sessions_no_results
                );
            }
        } else {
            emptySessionsLayout.setVisibility(View.GONE);
            sessionListLayout.setVisibility(View.VISIBLE);

            for (Session session : sessions) {
                sessionListLayout.addView(createSessionCard(session));
            }
        }
    }

    /**
     * Creates a display card for an individual saved session.
     *
     * @param session The session to display.
     * @return A LinearLayout containing the session details and actions.
     */
    private LinearLayout createSessionCard(Session session) {

        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));

        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(Color.WHITE);
        cardBackground.setCornerRadius(dp(12));

        card.setBackground(cardBackground);
        card.setElevation(dp(3));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        cardParams.bottomMargin = dp(16);
        card.setLayoutParams(cardParams);

        // Session name.
        TextView nameView = new TextView(this);
        nameView.setText(session.getName());
        nameView.setTextColor(COLOR_HEADING);
        nameView.setTextSize(18);
        nameView.setTypeface(null, Typeface.BOLD);

        card.addView(nameView);

        // On the all-sessions screen, identify the event that owns this session.
        // When viewing sessions for one selected event, the page heading already
        // identifies the event, so do not repeat the event name on each card.
        if (selectedEventId <= 0) {
            Event parentEvent =
                    databaseHelper.getEventById(session.getEventId());

            if (parentEvent != null && hasValue(parentEvent.getName())) {
                addSessionDetail(
                        card,
                        getString(
                                R.string.session_card_event,
                                parentEvent.getName()
                        )
                );
            }
        }

        // Automatically generated session ID.
        addSessionDetail(
                card,
                getString(
                        R.string.session_card_id,
                        session.getId()
                )
        );

        // Required session time.
        addSessionDetail(
                card,
                getString(
                        R.string.session_card_time,
                        session.getTime()
                )
        );

        // Session type.
        addSessionDetail(
                card,
                getString(
                        R.string.session_card_type,
                        session.getType()
                )
        );

        // Optional speaker.
        if (hasValue(session.getSpeaker())) {
            addSessionDetail(
                    card,
                    getString(
                            R.string.session_card_speaker,
                            session.getSpeaker()
                    )
            );
        }

        // Optional room.
        if (hasValue(session.getRoom())) {
            addSessionDetail(
                    card,
                    getString(
                            R.string.session_card_room,
                            session.getRoom()
                    )
            );
        }

        // Optional description.
        if (hasValue(session.getDescription())) {
            addSessionDetail(
                    card,
                    getString(
                            R.string.session_card_description,
                            session.getDescription()
                    )
            );
        }

        // Row containing the View Details, Edit and Delete buttons.
        // Keeping all three actions in one horizontal row matches the event cards.
        LinearLayout actionsLayout = new LinearLayout(this);
        actionsLayout.setOrientation(LinearLayout.HORIZONTAL);
        actionsLayout.setGravity(android.view.Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams actionsParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        actionsParams.topMargin = dp(16);
        actionsLayout.setLayoutParams(actionsParams);

        // View Details button opens a complete read-only view of this session.
        Button viewDetailsButton = new Button(this);
        viewDetailsButton.setText(R.string.view_details_button);
        viewDetailsButton.setAllCaps(false);
        viewDetailsButton.setTextSize(12);
        viewDetailsButton.setMinHeight(dp(44));
        viewDetailsButton.setMinimumHeight(dp(44));

        LinearLayout.LayoutParams viewDetailsParams =
                new LinearLayout.LayoutParams(
                        0,
                        dp(48),
                        1
                );

        viewDetailsParams.rightMargin = dp(8);
        viewDetailsButton.setLayoutParams(viewDetailsParams);

        viewDetailsButton.setOnClickListener(
                view -> showSessionDetails(session)
        );

        // Edit Session button.
        Button editButton = new Button(this);
        editButton.setText(R.string.edit_session_button);
        editButton.setAllCaps(false);
        editButton.setTextSize(13);
        editButton.setMinHeight(dp(44));
        editButton.setMinimumHeight(dp(44));

        LinearLayout.LayoutParams editParams =
                new LinearLayout.LayoutParams(
                        0,
                        dp(48),
                        1
                );

        editParams.rightMargin = dp(8);
        editButton.setLayoutParams(editParams);

        editButton.setOnClickListener(view -> editSession(session));

        // Delete Session button.
        Button deleteButton = new Button(this);
        deleteButton.setText(R.string.delete_session_button);
        deleteButton.setAllCaps(false);
        deleteButton.setTextSize(13);
        deleteButton.setMinHeight(dp(44));
        deleteButton.setMinimumHeight(dp(44));

        deleteButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        Color.rgb(190, 45, 45)
                )
        );

        deleteButton.setTextColor(Color.WHITE);

        LinearLayout.LayoutParams deleteParams =
                new LinearLayout.LayoutParams(
                        0,
                        dp(48),
                        1
                );

        deleteButton.setLayoutParams(deleteParams);

        deleteButton.setOnClickListener(
                view -> confirmDeleteSession(session)
        );

        // Add all three actions to the same horizontal row.
        actionsLayout.addView(viewDetailsButton);
        actionsLayout.addView(editButton);
        actionsLayout.addView(deleteButton);

        card.addView(actionsLayout);

        return card;
    }

    /**
     * Displays all saved details for the selected session using a
     * professionally styled modal matching the Event Details modal.
     *
     * @param session The session whose complete details should be displayed.
     */
    private void showSessionDetails(Session session) {

        // Main modal container.
        LinearLayout modalContent = new LinearLayout(this);
        modalContent.setOrientation(LinearLayout.VERTICAL);
        modalContent.setPadding(dp(22), dp(4), dp(22), dp(12));
        modalContent.setBackgroundColor(COLOR_SURFACE);

        // Session Details heading.
        TextView header = new TextView(this);
        header.setText(R.string.session_details_title);
        header.setTextColor(COLOR_PRIMARY);
        header.setTextSize(20);
        header.setTypeface(null, Typeface.BOLD);
        header.setPadding(0, dp(12), 0, dp(12));

        modalContent.addView(header);

        // Divider under the modal heading.
        View headerDivider = new View(this);
        headerDivider.setBackgroundColor(COLOR_DIVIDER);

        modalContent.addView(
                headerDivider,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1)
                )
        );

        // Session name.
        TextView sessionName = new TextView(this);
        sessionName.setText(session.getName());
        sessionName.setTextColor(COLOR_HEADING);
        sessionName.setTextSize(17);
        sessionName.setTypeface(null, Typeface.BOLD);
        sessionName.setPadding(0, dp(14), 0, dp(10));

        modalContent.addView(sessionName);

        // Container for session information.
        LinearLayout detailsContainer = new LinearLayout(this);
        detailsContainer.setOrientation(LinearLayout.VERTICAL);
        detailsContainer.setPadding(dp(12), dp(10), dp(12), dp(10));

        GradientDrawable detailsBackground = new GradientDrawable();
        detailsBackground.setColor(COLOR_LIGHT_BACKGROUND);
        detailsBackground.setCornerRadius(dp(10));
        detailsBackground.setStroke(dp(1), COLOR_DIVIDER);
        detailsContainer.setBackground(detailsBackground);

        // Include the parent event name when the linked event still exists.
        Event parentEvent =
                databaseHelper.getEventById(session.getEventId());

        if (parentEvent != null && hasValue(parentEvent.getName())) {
            addModalDetail(
                    detailsContainer,
                    R.string.session_card_event,
                    parentEvent.getName()
            );
        }

        // IMPORTANT: Format the numeric ID using its original numeric type.
        // This avoids a runtime formatting exception if the resource uses %1$d.
        addModalDetailText(
                detailsContainer,
                getString(
                        R.string.session_card_id,
                        session.getId()
                )
        );

        addModalDetail(
                detailsContainer,
                R.string.session_card_time,
                session.getTime()
        );

        addModalDetail(
                detailsContainer,
                R.string.session_card_type,
                session.getType()
        );

        if (hasValue(session.getSpeaker())) {
            addModalDetail(
                    detailsContainer,
                    R.string.session_card_speaker,
                    session.getSpeaker()
            );
        }

        if (hasValue(session.getRoom())) {
            addModalDetail(
                    detailsContainer,
                    R.string.session_card_room,
                    session.getRoom()
            );
        }

        if (hasValue(session.getDescription())) {
            addModalDetail(
                    detailsContainer,
                    R.string.session_card_description,
                    session.getDescription()
            );
        }

        modalContent.addView(
                detailsContainer,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                )
        );

        // Footer with the Close button aligned to the right.
        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        buttonRow.setPadding(0, dp(14), 0, 0);

        // Spacer pushes Close to the far right.
        View spacer = new View(this);

        buttonRow.addView(
                spacer,
                new LinearLayout.LayoutParams(
                        0,
                        1,
                        1
                )
        );

        Button closeButton = new Button(this);
        closeButton.setText(R.string.search_events_details_close);
        closeButton.setAllCaps(false);
        closeButton.setTextSize(13);
        closeButton.setTextColor(COLOR_PRIMARY);
        closeButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        Color.rgb(235, 240, 250)
                )
        );
        closeButton.setMinHeight(dp(44));
        closeButton.setMinimumHeight(dp(44));

        buttonRow.addView(
                closeButton,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dp(44)
                )
        );

        modalContent.addView(buttonRow);

        // Build the dialog without the default title and button bar.
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(modalContent)
                .create();

        closeButton.setOnClickListener(view -> dialog.dismiss());

        dialog.show();

        // Keep the modal width comfortable on smaller devices.
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent
            );

            dialog.getWindow().setLayout(
                    Math.min(
                            getResources().getDisplayMetrics().widthPixels
                                    - dp(40),
                            dp(420)
                    ),
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
        }
    }

    /**
     * Adds an already formatted detail line to the modal.
     *
     * Use this for resources containing numeric placeholders, such as
     * the session ID, so formatting is completed before display.
     *
     * @param container The container receiving the detail.
     * @param formattedDetail The fully formatted detail text.
     */
    private void addModalDetailText(
            LinearLayout container,
            String formattedDetail) {

        if (!hasValue(formattedDetail)) {
            return;
        }

        TextView detailView = new TextView(this);
        detailView.setText(formattedDetail);
        detailView.setTextColor(COLOR_BODY);
        detailView.setTextSize(13);
        detailView.setLineSpacing(dp(2), 1.0f);
        detailView.setPadding(0, dp(3), 0, dp(3));

        container.addView(
                detailView,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                )
        );
    }

    /**
     * Adds a labelled session detail to the modal when the value is available.
     *
     * The existing formatted strings in strings.xml are reused so that
     * labels remain consistent with the session cards.
     *
     * @param container The container receiving the detail.
     * @param labelResource The formatted label string resource.
     * @param value The session detail value.
     */
    private void addModalDetail(
            LinearLayout container,
            int labelResource,
            String value) {

        if (!hasValue(value)) {
            return;
        }

        TextView detailView = new TextView(this);

        // The text resources used here contain string placeholders.
        detailView.setText(
                getString(labelResource, value.trim())
        );

        detailView.setTextColor(COLOR_BODY);
        detailView.setTextSize(13);
        detailView.setLineSpacing(dp(2), 1.0f);
        detailView.setPadding(0, dp(3), 0, dp(3));

        container.addView(
                detailView,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                )
        );
    }

    /**
     * Opens the Add/Edit Session form with the selected session loaded.
     *
     * @param session The session to edit.
     */
    private void editSession(Session session) {

        Intent intent = new Intent(
                ManageSessionsActivity.this,
                AddEditSessionActivity.class
        );

        intent.putExtra(
                AddEditSessionActivity.EXTRA_SESSION_ID,
                session.getId()
        );

        sessionFormLauncher.launch(intent);
    }

    /**
     * Displays a confirmation dialog before deleting a session.
     *
     * @param session The session selected for deletion.
     */
    private void confirmDeleteSession(Session session) {

        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_session_confirmation_title)
                .setMessage(
                        getString(
                                R.string.delete_session_confirmation_message,
                                session.getName()
                        )
                )
                .setPositiveButton(
                        R.string.delete_session_button,
                        (dialog, which) -> deleteSession(session)
                )
                .setNegativeButton(
                        R.string.cancel_button,
                        (dialog, which) -> dialog.dismiss()
                )
                .show();
    }

    /**
     * Deletes a session from SQLite and refreshes the screen.
     *
     * @param session The session to delete.
     */
    private void deleteSession(Session session) {

        boolean deleted = databaseHelper.deleteSession(session.getId());

        if (deleted) {
            Toast.makeText(
                    this,
                    R.string.session_deleted_successfully,
                    Toast.LENGTH_SHORT
            ).show();

            // Refresh the count, empty state and remaining cards.
            loadSessions();
        } else {
            Toast.makeText(
                    this,
                    R.string.session_delete_failed,
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    /**
     * Adds a formatted detail line to a session card.
     *
     * @param card The card receiving the detail.
     * @param detail The formatted detail text.
     */
    private void addSessionDetail(LinearLayout card, String detail) {

        TextView detailView = new TextView(this);

        detailView.setText(detail);
        detailView.setTextColor(Color.rgb(102, 112, 133));
        detailView.setTextSize(14);
        detailView.setLineSpacing(dp(2), 1.0f);

        LinearLayout.LayoutParams detailParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        detailParams.topMargin = dp(8);
        detailView.setLayoutParams(detailParams);

        card.addView(detailView);
    }

    /**
     * Checks whether an optional text value contains useful content.
     *
     * @param value The value to check.
     * @return True when the value is not null, empty or whitespace.
     */
    private boolean hasValue(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /**
     * Converts density-independent pixels to physical pixels.
     *
     * @param value The size in dp.
     * @return The corresponding pixel value.
     */
    private int dp(int value) {
        return (int) (
                value * getResources().getDisplayMetrics().density + 0.5f
        );
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (databaseHelper != null) {
            databaseHelper.close();
        }
    }
}
