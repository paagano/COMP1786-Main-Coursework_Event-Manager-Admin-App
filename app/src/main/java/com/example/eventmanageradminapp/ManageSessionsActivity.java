package com.example.eventmanageradminapp;

import android.content.Intent;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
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

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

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
    private TextView sessionsWithSpeakerTextView;
    private TextView sessionsWithRoomTextView;
    private TextView sessionsLinkedEventsTextView;

    private LinearLayout emptySessionsLayout;
    private LinearLayout sessionListLayout;
    private Button expandCollapseAllSessionsButton;

    // References to each session card's collapsible content and arrow.
    // These are rebuilt whenever the visible session list is refreshed.
    private final List<View> sessionCardContents = new java.util.ArrayList<>();
    private final List<TextView> sessionCardArrows = new java.util.ArrayList<>();

    private Button addSessionButton;
    private Button backToDashboardButton;
    private EditText searchSessionsEditText;
    private Button clearSessionSearchButton;
    private TextView emptySessionsMessageTextView;
    private String currentSearchQuery = "";


    // The exact sessions currently shown after search/event filtering.
    // Export uses this list so the exported schedule matches the visible results.
    private final List<Session> currentlyDisplayedSessions = new ArrayList<>();

    // Android system document pickers save exported files without broad storage permissions.
    private ActivityResultLauncher<String> pdfExportLauncher;
    private ActivityResultLauncher<String> csvExportLauncher;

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


        // Let the user choose where to save each exported schedule.
        pdfExportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/pdf"),
                uri -> {
                    if (uri != null) {
                        writePdfExport(uri);
                    }
                }
        );

        csvExportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"),
                uri -> {
                    if (uri != null) {
                        writeCsvExport(uri);
                    }
                }
        );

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
        sessionsWithSpeakerTextView = findViewById(R.id.sessionsWithSpeakerTextView);
        sessionsWithRoomTextView = findViewById(R.id.sessionsWithRoomTextView);
        sessionsLinkedEventsTextView = findViewById(R.id.sessionsLinkedEventsTextView);

        emptySessionsLayout = findViewById(R.id.emptySessionsLayout);
        sessionListLayout = findViewById(R.id.sessionListLayout);
        expandCollapseAllSessionsButton =
                findViewById(R.id.expandCollapseAllSessionsButton);

        addSessionButton = findViewById(R.id.addSessionButton);
        backToDashboardButton = findViewById(R.id.backToDashboardButton);

        Button exportScheduleButton = findViewById(R.id.exportScheduleButton);
        exportScheduleButton.setOnClickListener(view -> showExportOptions());
        searchSessionsEditText = findViewById(R.id.searchSessionsEditText);
        clearSessionSearchButton = findViewById(R.id.clearSessionSearchButton);
        emptySessionsMessageTextView =
                findViewById(R.id.emptySessionsMessageTextView);


        // Configure the collapsible page header. It starts expanded, while the
        // event/session sub-heading remains fixed outside the scrolling list.
        configureCollapsibleHeader();

        // Expand or collapse every currently displayed session card.
        expandCollapseAllSessionsButton.setOnClickListener(view -> {
            boolean expandAll = !areAllSessionCardsExpanded();
            setAllSessionCardsExpanded(expandAll);
        });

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
     * Configures the Manage Sessions page header to behave like the dashboard
     * header: the title remains visible and the remaining header content can
     * be collapsed or expanded. The header is expanded by default.
     */
    private void configureCollapsibleHeader() {
        LinearLayout headerTitleRow = findViewById(R.id.manageSessionsTitleRow);
        LinearLayout headerDetails = findViewById(R.id.manageSessionsHeaderDetails);
        TextView title = findViewById(R.id.manageSessionsTitleTextView);
        TextView arrow = findViewById(R.id.manageSessionsHeaderArrow);

        if (headerTitleRow == null || headerDetails == null
                || title == null || arrow == null) {
            return;
        }

        headerDetails.setVisibility(View.VISIBLE);
        arrow.setText("⌃");
        title.setText(R.string.manage_sessions_title);

        headerTitleRow.setOnClickListener(view -> {
            boolean collapse = headerDetails.getVisibility() == View.VISIBLE;
            headerDetails.setVisibility(collapse ? View.GONE : View.VISIBLE);
            arrow.setText(collapse ? "⌄" : "⌃");
        });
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

        // Update the total session count and supporting metadata for the current view.
        // These metrics follow the same search/event filters as the visible session cards.
        int sessionCount = sessions.size();
        int sessionsWithSpeaker = 0;
        int sessionsWithRoom = 0;
        java.util.Set<Long> linkedEventIds = new java.util.HashSet<>();

        for (Session session : sessions) {
            if (hasValue(session.getSpeaker())) {
                sessionsWithSpeaker++;
            }
            if (hasValue(session.getRoom())) {
                sessionsWithRoom++;
            }
            if (session.getEventId() > 0) {
                linkedEventIds.add(session.getEventId());
            }
        }

        sessionCountTextView.setText(String.valueOf(sessionCount));
        sessionsWithSpeakerTextView.setText(String.valueOf(sessionsWithSpeaker));
        sessionsWithRoomTextView.setText(String.valueOf(sessionsWithRoom));
        sessionsLinkedEventsTextView.setText(String.valueOf(linkedEventIds.size()));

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

        // Keep a snapshot of exactly the sessions currently represented on screen.
        currentlyDisplayedSessions.clear();
        currentlyDisplayedSessions.addAll(sessions);

        // Remove previously displayed cards and their toggle references before refreshing.
        sessionListLayout.removeAllViews();
        sessionCardContents.clear();
        sessionCardArrows.clear();

        // Show either the empty state or the saved session cards.
        if (sessions.isEmpty()) {
            emptySessionsLayout.setVisibility(View.VISIBLE);
            sessionListLayout.setVisibility(View.GONE);
            expandCollapseAllSessionsButton.setEnabled(false);
            expandCollapseAllSessionsButton.setText("Expand All");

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
            expandCollapseAllSessionsButton.setEnabled(true);

            for (Session session : sessions) {
                // Every session card starts collapsed when the list is loaded.
                sessionListLayout.addView(createSessionCard(session));
            }

            updateExpandCollapseAllButton();
        }
    }

    /**
     * Creates a display card for an individual saved session.
     *
     * @param session The session to display.
     * @return A LinearLayout containing the session details and actions.
     */
    private LinearLayout createSessionCard(Session session) {

        // Main white card with rounded corners and a subtle elevation.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        GradientDrawable cardBackground = new GradientDrawable();
        cardBackground.setColor(Color.WHITE);
        cardBackground.setCornerRadius(dp(14));
        cardBackground.setStroke(dp(1), Color.rgb(232, 237, 244));
        card.setBackground(cardBackground);
        card.setElevation(dp(2));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dp(14);
        card.setLayoutParams(cardParams);

        // The session title remains visible when the whole card is collapsed.
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        titleRow.setClickable(true);
        titleRow.setFocusable(true);

        TextView nameView = new TextView(this);
        nameView.setText(session.getName());
        nameView.setTextColor(COLOR_HEADING);
        nameView.setTextSize(16);
        nameView.setTypeface(null, Typeface.BOLD);
        nameView.setMaxLines(3);

        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        nameView.setLayoutParams(nameParams);

        TextView detailsArrow = new TextView(this);
        detailsArrow.setText("⌃");
        detailsArrow.setTextColor(COLOR_PRIMARY);
        detailsArrow.setTextSize(22);
        detailsArrow.setTypeface(null, Typeface.BOLD);
        detailsArrow.setGravity(android.view.Gravity.CENTER);
        detailsArrow.setPadding(dp(10), 0, dp(2), 0);

        titleRow.addView(nameView);
        titleRow.addView(detailsArrow);
        card.addView(titleRow);

        // Everything beneath the title belongs to the same collapsible section.
        // This includes details, divider, Manage Session toggle and action buttons.
        LinearLayout expandedContent = new LinearLayout(this);
        expandedContent.setOrientation(LinearLayout.VERTICAL);
        expandedContent.setVisibility(View.GONE);
        sessionCardContents.add(expandedContent);
        sessionCardArrows.add(detailsArrow);
        detailsArrow.setText("⌄");

        LinearLayout detailsLayout = new LinearLayout(this);
        detailsLayout.setOrientation(LinearLayout.VERTICAL);

        if (selectedEventId <= 0) {
            Event parentEvent = databaseHelper.getEventById(session.getEventId());
            if (parentEvent != null && hasValue(parentEvent.getName())) {
                addSessionDetail(detailsLayout, "▦",
                        getString(R.string.session_card_event, parentEvent.getName()));
            }
        }

        addSessionDetail(detailsLayout, "＃",
                getString(R.string.session_card_id, session.getId()));
        addSessionDetail(detailsLayout, "◷",
                getString(R.string.session_card_time, session.getTime()));
        addSessionDetail(detailsLayout, "◇",
                getString(R.string.session_card_type, session.getType()));

        if (hasValue(session.getSpeaker())) {
            addSessionDetail(detailsLayout, "♬",
                    getString(R.string.session_card_speaker, session.getSpeaker()));
        }
        if (hasValue(session.getRoom())) {
            addSessionDetail(detailsLayout, "⌖",
                    getString(R.string.session_card_room, session.getRoom()));
        }
        if (hasValue(session.getDescription())) {
            addSessionDetail(detailsLayout, "▤",
                    getString(R.string.session_card_description, session.getDescription()));
        }

        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        detailsParams.topMargin = dp(8);
        expandedContent.addView(detailsLayout, detailsParams);

        // Divider separates the information from its management actions.
        View divider = new View(this);
        divider.setBackgroundColor(COLOR_DIVIDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.topMargin = dp(14);
        dividerParams.bottomMargin = dp(8);
        expandedContent.addView(divider, dividerParams);

        // Manage Session is inside expandedContent, so it collapses with the card.
        LinearLayout manageToggle = new LinearLayout(this);
        manageToggle.setOrientation(LinearLayout.HORIZONTAL);
        manageToggle.setGravity(android.view.Gravity.CENTER_VERTICAL);
        manageToggle.setPadding(dp(2), dp(4), dp(2), dp(4));
        manageToggle.setClickable(true);
        manageToggle.setFocusable(true);

        TextView manageLabel = new TextView(this);
        manageLabel.setText("Manage Session");
        manageLabel.setTextColor(COLOR_PRIMARY);
        manageLabel.setTextSize(14);
        manageLabel.setTypeface(null, Typeface.BOLD);

        TextView manageArrow = new TextView(this);
        manageArrow.setText("⌄");
        manageArrow.setTextColor(COLOR_PRIMARY);
        manageArrow.setTextSize(20);
        manageArrow.setTypeface(null, Typeface.BOLD);

        LinearLayout.LayoutParams manageLabelParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        manageToggle.addView(manageLabel, manageLabelParams);
        manageToggle.addView(manageArrow);
        expandedContent.addView(manageToggle);

        LinearLayout actionsLayout = new LinearLayout(this);
        actionsLayout.setOrientation(LinearLayout.HORIZONTAL);
        actionsLayout.setGravity(android.view.Gravity.CENTER_VERTICAL);
        actionsLayout.setVisibility(View.GONE);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(8);
        actionsLayout.setLayoutParams(actionsParams);

        Button viewDetailsButton = new Button(this);
        viewDetailsButton.setText(R.string.view_details_button);
        viewDetailsButton.setAllCaps(false);
        viewDetailsButton.setTextSize(11);
        viewDetailsButton.setMinHeight(dp(44));
        viewDetailsButton.setMinimumHeight(dp(44));
        viewDetailsButton.setPadding(dp(3), 0, dp(3), 0);
        LinearLayout.LayoutParams viewDetailsParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f);
        viewDetailsParams.rightMargin = dp(5);
        viewDetailsButton.setLayoutParams(viewDetailsParams);
        viewDetailsButton.setOnClickListener(view -> showSessionDetails(session));

        Button editButton = new Button(this);
        editButton.setText(R.string.edit_session_button);
        editButton.setAllCaps(false);
        editButton.setTextSize(12);
        editButton.setMinHeight(dp(44));
        editButton.setMinimumHeight(dp(44));
        editButton.setPadding(dp(3), 0, dp(3), 0);
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f);
        editParams.rightMargin = dp(5);
        editButton.setLayoutParams(editParams);
        editButton.setOnClickListener(view -> editSession(session));

        Button deleteButton = new Button(this);
        deleteButton.setText(R.string.delete_session_button);
        deleteButton.setAllCaps(false);
        deleteButton.setTextSize(12);
        deleteButton.setMinHeight(dp(44));
        deleteButton.setMinimumHeight(dp(44));
        deleteButton.setPadding(dp(3), 0, dp(3), 0);
        deleteButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(190, 45, 45)));
        deleteButton.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f);
        deleteButton.setLayoutParams(deleteParams);
        deleteButton.setOnClickListener(view -> confirmDeleteSession(session));

        actionsLayout.addView(viewDetailsButton);
        actionsLayout.addView(editButton);
        actionsLayout.addView(deleteButton);
        expandedContent.addView(actionsLayout);

        // Generate QR
        Button generateQrButton = new Button(this);
        generateQrButton.setText("Generate QR Code");
        generateQrButton.setAllCaps(false);
        generateQrButton.setTextSize(13);
        generateQrButton.setMinHeight(dp(44));
        generateQrButton.setMinimumHeight(dp(44));
        generateQrButton.setTextColor(COLOR_PRIMARY);
        generateQrButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(235, 242, 255)));
        LinearLayout.LayoutParams generateQrParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        generateQrParams.topMargin = dp(8);
        generateQrButton.setLayoutParams(generateQrParams);
        generateQrButton.setOnClickListener(view -> showSessionQrCode(session));

        // View Photos is a separate card-level action, matching the event
        // gallery access pattern. Keep it outside the nested Manage Session
        // actions so it is available without opening that collapsible section.
        ArrayList<DatabaseHelper.PhotoRecord> sessionPhotos =
                databaseHelper.getPhotos(
                        DatabaseHelper.PHOTO_ENTITY_SESSION,
                        session.getId());

        Button viewPhotosButton = new Button(this);
        viewPhotosButton.setText("View Photos (" + sessionPhotos.size() + ")");
        viewPhotosButton.setAllCaps(false);
        viewPhotosButton.setTextSize(13);
        viewPhotosButton.setMinHeight(dp(44));
        viewPhotosButton.setMinimumHeight(dp(44));
        viewPhotosButton.setTextColor(COLOR_PRIMARY);
        viewPhotosButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(235, 242, 255)));

        LinearLayout.LayoutParams viewPhotosParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(44));
        viewPhotosParams.topMargin = dp(8);
        viewPhotosButton.setLayoutParams(viewPhotosParams);
        viewPhotosButton.setOnClickListener(view ->
                PhotoGalleryHelper.showGallery(
                        ManageSessionsActivity.this,
                        databaseHelper,
                        DatabaseHelper.PHOTO_ENTITY_SESSION,
                        session.getId(),
                        "Session Photos",
                        this::loadSessions));

        expandedContent.addView(viewPhotosButton);
        expandedContent.addView(generateQrButton);

        manageToggle.setOnClickListener(view -> {
            boolean expandActions = actionsLayout.getVisibility() != View.VISIBLE;
            actionsLayout.setVisibility(expandActions ? View.VISIBLE : View.GONE);
            manageArrow.setText(expandActions ? "⌃" : "⌄");
        });

        card.addView(expandedContent);

        titleRow.setOnClickListener(view -> {
            boolean collapse = expandedContent.getVisibility() == View.VISIBLE;
            expandedContent.setVisibility(collapse ? View.GONE : View.VISIBLE);
            detailsArrow.setText(collapse ? "⌄" : "⌃");
            updateExpandCollapseAllButton();
        });

        return card;
    }

    /**
     * Returns true only when at least one session card is displayed and every
     * displayed session card is expanded.
     */
    private boolean areAllSessionCardsExpanded() {
        if (sessionCardContents.isEmpty()) {
            return false;
        }

        for (View content : sessionCardContents) {
            if (content.getVisibility() != View.VISIBLE) {
                return false;
            }
        }

        return true;
    }

    /**
     * Expands or collapses all currently displayed session cards together.
     * The nested Manage Session actions remain independently collapsed.
     */
    private void setAllSessionCardsExpanded(boolean expanded) {
        for (int index = 0; index < sessionCardContents.size(); index++) {
            sessionCardContents.get(index).setVisibility(
                    expanded ? View.VISIBLE : View.GONE);
            sessionCardArrows.get(index).setText(expanded ? "⌃" : "⌄");
        }

        updateExpandCollapseAllButton();
    }

    /**
     * The button always describes the next bulk action. If every visible card
     * is expanded it offers Collapse All; otherwise it offers Expand All.
     */
    private void updateExpandCollapseAllButton() {
        if (expandCollapseAllSessionsButton == null) {
            return;
        }

        expandCollapseAllSessionsButton.setText(
                areAllSessionCardsExpanded() ? "Collapse All" : "Expand All");
    }

    /**
     * Generates and displays a QR code for a saved session.
     *
     * The QR code contains a stable session reference and useful session
     * details. Generation happens locally on the device and does not require
     * network access or changes to the SQLite schema.
     *
     * @param session The session for which to generate a QR code.
     */
    private void showSessionQrCode(Session session) {
        if (session.getId() <= 0) {
            Toast.makeText(
                    this,
                    "Save this session before generating its QR code.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        StringBuilder qrPayload = new StringBuilder();
        qrPayload.append("EVENT MANAGER SESSION\n");
        qrPayload.append("Session ID: ").append(session.getId()).append("\n");
        qrPayload.append("Session: ").append(session.getName()).append("\n");
        qrPayload.append("Time: ").append(session.getTime()).append("\n");
        qrPayload.append("Type: ").append(session.getType()).append("\n");

        if (hasValue(session.getSpeaker())) {
            qrPayload.append("Speaker: ").append(session.getSpeaker()).append("\n");
        }
        if (hasValue(session.getRoom())) {
            qrPayload.append("Room: ").append(session.getRoom()).append("\n");
        }
        if (session.getEventId() > 0) {
            qrPayload.append("Event ID: ").append(session.getEventId()).append("\n");
        }
        if (hasValue(session.getDescription())) {
            qrPayload.append("Description: ").append(session.getDescription());
        }

        try {
            BitMatrix matrix = new QRCodeWriter().encode(
                    qrPayload.toString(),
                    BarcodeFormat.QR_CODE,
                    720,
                    720
            );

            Bitmap qrBitmap = Bitmap.createBitmap(
                    matrix.getWidth(),
                    matrix.getHeight(),
                    Bitmap.Config.ARGB_8888
            );

            for (int x = 0; x < matrix.getWidth(); x++) {
                for (int y = 0; y < matrix.getHeight(); y++) {
                    qrBitmap.setPixel(
                            x,
                            y,
                            matrix.get(x, y) ? Color.BLACK : Color.WHITE
                    );
                }
            }

            LinearLayout qrContent = new LinearLayout(this);
            qrContent.setOrientation(LinearLayout.VERTICAL);
            qrContent.setGravity(android.view.Gravity.CENTER);
            qrContent.setPadding(dp(20), dp(8), dp(20), dp(12));

            TextView sessionName = new TextView(this);
            sessionName.setText(session.getName());
            sessionName.setTextColor(COLOR_HEADING);
            sessionName.setTextSize(16);
            sessionName.setTypeface(null, Typeface.BOLD);
            sessionName.setGravity(android.view.Gravity.CENTER);
            sessionName.setPadding(0, dp(4), 0, dp(8));
            qrContent.addView(sessionName);

            TextView sessionReference = new TextView(this);
            sessionReference.setText("Session ID: " + session.getId());
            sessionReference.setTextColor(COLOR_BODY);
            sessionReference.setTextSize(13);
            sessionReference.setGravity(android.view.Gravity.CENTER);
            sessionReference.setPadding(0, 0, 0, dp(10));
            qrContent.addView(sessionReference);

            ImageView qrImageView = new ImageView(this);
            qrImageView.setImageBitmap(qrBitmap);
            qrImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            qrImageView.setAdjustViewBounds(true);
            qrImageView.setContentDescription("QR code for " + session.getName());

            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(
                    dp(260), dp(260));
            qrImageView.setLayoutParams(imageParams);
            qrContent.addView(qrImageView);

            TextView scanHint = new TextView(this);
            scanHint.setText("Scan this code to read the session details.");
            scanHint.setTextColor(COLOR_BODY);
            scanHint.setTextSize(12);
            scanHint.setGravity(android.view.Gravity.CENTER);
            scanHint.setPadding(0, dp(10), 0, 0);
            qrContent.addView(scanHint);

            new AlertDialog.Builder(this)
                    .setTitle("Session QR Code")
                    .setView(qrContent)
                    .setPositiveButton(R.string.search_events_details_close, null)
                    .show();

        } catch (WriterException exception) {
            Toast.makeText(
                    this,
                    "Unable to generate the session QR code.",
                    Toast.LENGTH_LONG
            ).show();
        }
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

        // Session photo gallery, including private-cloud retrieval and individual deletion.
        ArrayList<DatabaseHelper.PhotoRecord> sessionPhotos =
                databaseHelper.getPhotos(DatabaseHelper.PHOTO_ENTITY_SESSION, session.getId());
        Button viewSessionPhotosButton = new Button(this);
        viewSessionPhotosButton.setText(
                "View Photos (" + sessionPhotos.size() + ")");
        viewSessionPhotosButton.setAllCaps(false);
        viewSessionPhotosButton.setTextSize(13);
        viewSessionPhotosButton.setTextColor(COLOR_PRIMARY);
        viewSessionPhotosButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(235, 242, 255)));
        viewSessionPhotosButton.setMinHeight(dp(44));
        viewSessionPhotosButton.setMinimumHeight(dp(44));
        LinearLayout.LayoutParams sessionPhotoButtonParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        sessionPhotoButtonParams.topMargin = dp(12);
        detailsContainer.addView(viewSessionPhotosButton, sessionPhotoButtonParams);
        viewSessionPhotosButton.setOnClickListener(view ->
                PhotoGalleryHelper.showGallery(
                        ManageSessionsActivity.this,
                        databaseHelper,
                        DatabaseHelper.PHOTO_ENTITY_SESSION,
                        session.getId(),
                        "Session Photos",
                        this::loadSessions
                ));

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
    private void addSessionDetail(
            LinearLayout container,
            String iconSymbol,
            String detail) {

        // A compact pale-blue icon tile mirrors the dashboard event cards.
        LinearLayout detailRow = new LinearLayout(this);
        detailRow.setOrientation(LinearLayout.HORIZONTAL);
        detailRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rowParams.topMargin = dp(7);
        detailRow.setLayoutParams(rowParams);

        TextView iconView = new TextView(this);
        iconView.setText(iconSymbol);
        iconView.setTextColor(COLOR_PRIMARY);
        iconView.setTextSize(15);
        iconView.setGravity(android.view.Gravity.CENTER);

        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(Color.rgb(239, 246, 255));
        iconBackground.setCornerRadius(dp(8));
        iconView.setBackground(iconBackground);

        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                dp(30), dp(30)
        );
        iconParams.rightMargin = dp(9);
        iconView.setLayoutParams(iconParams);

        TextView detailView = new TextView(this);
        // Keep the existing field labels and formatted text unchanged.
        detailView.setText(detail);
        detailView.setTextColor(Color.rgb(71, 84, 103));
        detailView.setTextSize(13);
        detailView.setLineSpacing(dp(2), 1.0f);

        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        detailView.setLayoutParams(textParams);

        detailRow.addView(iconView);
        detailRow.addView(detailView);
        container.addView(detailRow);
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

    /**
     * Shows the available export formats without changing the current session list.
     */
    private void showExportOptions() {
        if (currentlyDisplayedSessions.isEmpty()) {
            Toast.makeText(
                    this,
                    "There are no sessions to export.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        // Build a custom export dialog with clearer hierarchy and selectable format cards.
        LinearLayout modalContent = new LinearLayout(this);
        modalContent.setOrientation(LinearLayout.VERTICAL);
        modalContent.setPadding(dp(22), dp(20), dp(22), dp(16));

        GradientDrawable modalBackground = new GradientDrawable();
        modalBackground.setColor(Color.WHITE);
        modalBackground.setCornerRadius(dp(18));
        modalContent.setBackground(modalBackground);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView titleIcon = new TextView(this);
        titleIcon.setText("⇩");
        titleIcon.setTextColor(COLOR_PRIMARY);
        titleIcon.setTextSize(25);
        titleIcon.setTypeface(null, Typeface.BOLD);
        titleIcon.setGravity(android.view.Gravity.CENTER);

        GradientDrawable titleIconBackground = new GradientDrawable();
        titleIconBackground.setColor(Color.rgb(235, 242, 255));
        titleIconBackground.setCornerRadius(dp(12));
        titleIcon.setBackground(titleIconBackground);
        titleRow.addView(titleIcon, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout titleTextContainer = new LinearLayout(this);
        titleTextContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleTextParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleTextParams.leftMargin = dp(12);
        titleTextContainer.setLayoutParams(titleTextParams);

        TextView title = new TextView(this);
        title.setText("Export Session Schedule");
        title.setTextColor(COLOR_HEADING);
        title.setTextSize(18);
        title.setTypeface(null, Typeface.BOLD);

        TextView subtitle = new TextView(this);
        subtitle.setText("Choose your preferred format");
        subtitle.setTextColor(Color.rgb(100, 116, 139));
        subtitle.setTextSize(13);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = dp(3);
        subtitle.setLayoutParams(subtitleParams);

        titleTextContainer.addView(title);
        titleTextContainer.addView(subtitle);
        titleRow.addView(titleTextContainer);
        modalContent.addView(titleRow);

        View headerDivider = new View(this);
        headerDivider.setBackgroundColor(COLOR_DIVIDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.topMargin = dp(18);
        dividerParams.bottomMargin = dp(14);
        modalContent.addView(headerDivider, dividerParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(modalContent)
                .create();

        LinearLayout pdfOption = createExportOptionRow(
                "PDF Document",
                "Formatted for printing and sharing",
                "PDF",
                Color.rgb(3, 105, 161),
                Color.rgb(224, 242, 254));
        LinearLayout.LayoutParams pdfParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pdfOption.setLayoutParams(pdfParams);
        pdfOption.setOnClickListener(view -> {
            String timestamp = new SimpleDateFormat(
                    "yyyyMMdd_HHmm", Locale.getDefault()
            ).format(new Date());
            dialog.dismiss();
            pdfExportLauncher.launch("session_schedule_" + timestamp + ".pdf");
        });
        modalContent.addView(pdfOption);

        LinearLayout csvOption = createExportOptionRow(
                "CSV Spreadsheet",
                "Easy to open and analyse in Excel",
                "CSV",
                Color.rgb(21, 128, 61),
                Color.rgb(220, 252, 231));
        LinearLayout.LayoutParams csvParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        csvParams.topMargin = dp(10);
        csvOption.setLayoutParams(csvParams);
        csvOption.setOnClickListener(view -> {
            String timestamp = new SimpleDateFormat(
                    "yyyyMMdd_HHmm", Locale.getDefault()
            ).format(new Date());
            dialog.dismiss();
            csvExportLauncher.launch("session_schedule_" + timestamp + ".csv");
        });
        modalContent.addView(csvOption);

        Button closeButton = new Button(this);
        closeButton.setText(R.string.search_events_details_close);
        closeButton.setAllCaps(false);
        closeButton.setTextSize(13);
        closeButton.setTextColor(COLOR_PRIMARY);
        closeButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(Color.rgb(235, 240, 250)));
        closeButton.setMinHeight(dp(44));
        closeButton.setMinimumHeight(dp(44));

        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44));
        closeParams.gravity = android.view.Gravity.END;
        closeParams.topMargin = dp(16);
        closeButton.setLayoutParams(closeParams);
        modalContent.addView(closeButton);
        closeButton.setOnClickListener(view -> dialog.dismiss());

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(
                    Math.min(
                            getResources().getDisplayMetrics().widthPixels - dp(40),
                            dp(420)),
                    LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    /**
     * Creates a selectable export-format row with an icon tile and supporting description.
     */
    private LinearLayout createExportOptionRow(
            String titleText,
            String descriptionText,
            String iconText,
            int iconColor,
            int iconBackgroundColor) {

        LinearLayout optionRow = new LinearLayout(this);
        optionRow.setOrientation(LinearLayout.HORIZONTAL);
        optionRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        optionRow.setPadding(dp(12), dp(12), dp(10), dp(12));
        optionRow.setClickable(true);
        optionRow.setFocusable(true);
        optionRow.setForeground(
                android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_DIP,
                        1,
                        getResources().getDisplayMetrics()) > 0
                        ? getDrawable(android.R.drawable.list_selector_background)
                        : null);

        GradientDrawable optionBackground = new GradientDrawable();
        optionBackground.setColor(Color.rgb(248, 250, 252));
        optionBackground.setCornerRadius(dp(12));
        optionBackground.setStroke(dp(1), COLOR_DIVIDER);
        optionRow.setBackground(optionBackground);

        TextView icon = new TextView(this);
        icon.setText(iconText);
        icon.setTextColor(iconColor);
        icon.setTextSize(11);
        icon.setTypeface(null, Typeface.BOLD);
        icon.setGravity(android.view.Gravity.CENTER);

        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(iconBackgroundColor);
        iconBackground.setCornerRadius(dp(10));
        icon.setBackground(iconBackground);

        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        iconParams.rightMargin = dp(12);
        optionRow.addView(icon, iconParams);

        LinearLayout textContainer = new LinearLayout(this);
        textContainer.setOrientation(LinearLayout.VERTICAL);
        textContainer.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView optionTitle = new TextView(this);
        optionTitle.setText(titleText);
        optionTitle.setTextColor(COLOR_HEADING);
        optionTitle.setTextSize(14);
        optionTitle.setTypeface(null, Typeface.BOLD);

        TextView optionDescription = new TextView(this);
        optionDescription.setText(descriptionText);
        optionDescription.setTextColor(Color.rgb(100, 116, 139));
        optionDescription.setTextSize(12);
        optionDescription.setPadding(0, dp(3), 0, 0);

        textContainer.addView(optionTitle);
        textContainer.addView(optionDescription);
        optionRow.addView(textContainer);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(Color.rgb(100, 116, 139));
        chevron.setTextSize(25);
        chevron.setGravity(android.view.Gravity.CENTER);
        optionRow.addView(chevron);

        return optionRow;
    }

    /**
     * Writes the currently displayed session schedule as a CSV file.
     * Values are escaped according to CSV rules so commas, quotes and new lines
     * inside session descriptions do not corrupt the exported columns.
     */
    private void writeCsvExport(Uri uri) {
        try (OutputStream outputStream = getContentResolver().openOutputStream(uri)) {
            if (outputStream == null) {
                throw new IOException("Unable to open the selected file.");
            }

            StringBuilder csv = new StringBuilder();
            csv.append("Session ID,Session Name,Time,Type,Speaker,Room,Description,Event ID,Event Name\n");

            for (Session session : currentlyDisplayedSessions) {
                Event parentEvent = session.getEventId() > 0
                        ? databaseHelper.getEventById(session.getEventId()) : null;

                appendCsvRow(csv,
                        String.valueOf(session.getId()),
                        safeText(session.getName()),
                        safeText(session.getTime()),
                        safeText(session.getType()),
                        safeText(session.getSpeaker()),
                        safeText(session.getRoom()),
                        safeText(session.getDescription()),
                        (session.getEventId() > 0 ? String.valueOf(session.getEventId()) : ""),
                        parentEvent == null ? "" : safeText(parentEvent.getName())
                );
            }

            outputStream.write(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            outputStream.flush();

            Toast.makeText(
                    this,
                    "CSV schedule exported successfully.",
                    Toast.LENGTH_LONG
            ).show();
        } catch (IOException | RuntimeException exception) {
            Toast.makeText(
                    this,
                    "Could not export the CSV file. Please try again.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    /**
     * Writes a simple, clean multi-page PDF using Android's built-in PdfDocument API.
     * No additional PDF library or storage permission is required.
     */
    private void writePdfExport(Uri uri) {
        PdfDocument document = new PdfDocument();
        OutputStream outputStream = null;

        final int pageWidth = 595;
        final int pageHeight = 842;
        final int margin = 42;
        final int contentWidth = pageWidth - (margin * 2);
        final int bottomLimit = pageHeight - margin;

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.rgb(23, 70, 162));
        titlePaint.setTextSize(22);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subtitlePaint.setColor(Color.rgb(71, 84, 103));
        subtitlePaint.setTextSize(10);

        Paint headingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headingPaint.setColor(Color.rgb(23, 43, 77));
        headingPaint.setTextSize(13);
        headingPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.rgb(51, 65, 85));
        bodyPaint.setTextSize(10);

        Paint mutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mutedPaint.setColor(Color.rgb(100, 116, 139));
        mutedPaint.setTextSize(9);

        Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dividerPaint.setColor(Color.rgb(226, 232, 240));
        dividerPaint.setStrokeWidth(1);

        int pageNumber = 0;
        PdfDocument.Page page = null;
        Canvas canvas = null;
        int y = margin;
        try {
            outputStream = getContentResolver().openOutputStream(uri);
            if (outputStream == null) {
                throw new IOException("Unable to open the selected file.");
            }

            for (int index = 0; index < currentlyDisplayedSessions.size(); index++) {
                Session session = currentlyDisplayedSessions.get(index);

                // Each session is rendered as a heading followed by readable detail rows.
                List<String> detailLines = new ArrayList<>();
                detailLines.add("Time: " + safeText(session.getTime()));
                detailLines.add("Type: " + safeText(session.getType()));
                if (hasValue(session.getSpeaker())) detailLines.add("Speaker: " + session.getSpeaker());
                if (hasValue(session.getRoom())) detailLines.add("Room: " + session.getRoom());
                if (session.getEventId() > 0) {
                    Event parentEvent = databaseHelper.getEventById(session.getEventId());
                    detailLines.add("Event: " +
                            (parentEvent == null ? "Event ID " + session.getEventId()
                                    : parentEvent.getName()));
                }
                if (hasValue(session.getDescription())) {
                    detailLines.add("Description: " + session.getDescription());
                }

                List<String> wrappedLines = new ArrayList<>();
                for (String line : detailLines) {
                    wrappedLines.addAll(wrapPdfText(line, bodyPaint, contentWidth));
                }
                List<String> wrappedName = wrapPdfText(session.getName(), headingPaint, contentWidth);

                int estimatedHeight = 26 + (wrappedName.size() * 16)
                        + (wrappedLines.size() * 14) + 18;

                if (page == null || y + estimatedHeight > bottomLimit) {
                    if (page != null) {
                        drawPdfFooter(canvas, pageNumber, pageWidth, pageHeight, margin, mutedPaint);
                        document.finishPage(page);
                    }

                    pageNumber++;
                    PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(
                            pageWidth, pageHeight, pageNumber
                    ).create();
                    page = document.startPage(pageInfo);
                    canvas = page.getCanvas();
                    y = margin;

                    canvas.drawText("EVENT MANAGER", margin, y, mutedPaint);
                    y += 24;
                    canvas.drawText("Session Schedule", margin, y, titlePaint);
                    y += 20;

                    String contextName = selectedEventId > 0 && hasValue(selectedEventName)
                            ? "Event: " + selectedEventName : "All saved / filtered sessions";
                    canvas.drawText(contextName, margin, y, subtitlePaint);
                    y += 15;

                    String generatedAt = "Generated: " + new SimpleDateFormat(
                            "dd MMM yyyy, HH:mm", Locale.getDefault()
                    ).format(new Date());
                    canvas.drawText(generatedAt, margin, y, subtitlePaint);
                    y += 16;

                    canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint);
                    y += 22;
                }

                canvas.drawText("Session " + session.getId(), margin, y, mutedPaint);
                y += 15;

                for (String nameLine : wrappedName) {
                    canvas.drawText(nameLine, margin, y, headingPaint);
                    y += 16;
                }

                for (String detailLine : wrappedLines) {
                    canvas.drawText(detailLine, margin, y, bodyPaint);
                    y += 14;
                }

                y += 8;
                canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint);
                y += 16;
            }

            if (page != null) {
                drawPdfFooter(canvas, pageNumber, pageWidth, pageHeight, margin, mutedPaint);
                document.finishPage(page);
            }

            document.writeTo(outputStream);
            outputStream.flush();

            Toast.makeText(
                    this,
                    "PDF schedule exported successfully.",
                    Toast.LENGTH_LONG
            ).show();
        } catch (IOException | RuntimeException exception) {
            Toast.makeText(
                    this,
                    "Could not export the PDF file. Please try again.",
                    Toast.LENGTH_LONG
            ).show();
        } finally {
            try {
                if (outputStream != null) outputStream.close();
            } catch (IOException ignored) {
                // Nothing else can be done if closing the output stream fails.
            }
            document.close();
        }
    }

    private void drawPdfFooter(
            Canvas canvas,
            int pageNumber,
            int pageWidth,
            int pageHeight,
            int margin,
            Paint paint
    ) {
        canvas.drawText(
                "Event Manager • Page " + pageNumber,
                margin,
                pageHeight - 18,
                paint
        );
    }

    /**
     * Wraps PDF text to fit within the printable content width.
     */
    private List<String> wrapPdfText(String text, Paint paint, int maxWidth) {
        List<String> lines = new ArrayList<>();
        String value = safeText(text).trim();

        if (value.isEmpty()) {
            lines.add("-");
            return lines;
        }

        StringBuilder line = new StringBuilder();
        for (String word : value.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (paint.measureText(candidate) > maxWidth && line.length() > 0) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }

        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    private void appendCsvRow(StringBuilder csv, String... values) {
        for (int index = 0; index < values.length; index++) {
            if (index > 0) csv.append(',');
            String value = values[index] == null ? "" : values[index];
            csv.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        csv.append('\n');
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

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