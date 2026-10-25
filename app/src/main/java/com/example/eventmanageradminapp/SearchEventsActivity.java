package com.example.eventmanageradminapp;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * SearchEventsActivity
 *
 * Allows users to search saved events by name or description and apply
 * advanced date and organiser filters. Each result has a View Details button.
 *
 * The Advanced Search section can be expanded or collapsed independently
 * of the basic search and results list.
 */
public class SearchEventsActivity extends AppCompatActivity {

    private EditText eventSearchEditText;
    private EditText organiserSearchEditText;
    private TextView selectedDateTextView;
    private TextView searchResultsSummaryTextView;
    private TextView searchEmptyStateTextView;
    private TextView advancedSearchToggleIndicator;
    private ListView searchResultsListView;

    private View advancedSearchHeader;
    private View advancedSearchContent;

    private Button searchBackButton;
    private Button clearSearchButton;
    private Button selectDateButton;
    private Button clearDateButton;

    private DatabaseHelper databaseHelper;
    private ArrayList<Event> matchingEvents = new ArrayList<>();
    private SearchEventsAdapter resultsAdapter;

    private String selectedDate = "";
    private boolean isUpdatingFilters = false;
    private boolean advancedSearchExpanded = false;

    // Modal design colours.
    private static final int COLOR_PRIMARY = Color.rgb(29, 78, 216);
    private static final int COLOR_HEADING = Color.rgb(23, 43, 77);
    private static final int COLOR_BODY = Color.rgb(71, 84, 103);
    private static final int COLOR_MUTED = Color.rgb(102, 112, 133);
    private static final int COLOR_SURFACE = Color.WHITE;
    private static final int COLOR_DIVIDER = Color.rgb(226, 232, 240);
    private static final int COLOR_LIGHT_BACKGROUND = Color.rgb(248, 250, 252);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search_events);

        databaseHelper = new DatabaseHelper(this);

        eventSearchEditText = findViewById(R.id.eventSearchEditText);
        organiserSearchEditText = findViewById(R.id.organiserSearchEditText);
        selectedDateTextView = findViewById(R.id.selectedDateTextView);
        searchResultsSummaryTextView =
                findViewById(R.id.searchResultsSummaryTextView);
        searchEmptyStateTextView =
                findViewById(R.id.searchEmptyStateTextView);
        searchResultsListView =
                findViewById(R.id.searchResultsListView);

        searchBackButton = findViewById(R.id.searchBackButton);
        clearSearchButton = findViewById(R.id.clearSearchButton);
        selectDateButton = findViewById(R.id.selectDateButton);
        clearDateButton = findViewById(R.id.clearDateButton);

        advancedSearchHeader = findViewById(R.id.advancedSearchHeader);
        advancedSearchContent = findViewById(R.id.advancedSearchContent);
        advancedSearchToggleIndicator =
                findViewById(R.id.advancedSearchToggleIndicator);

        resultsAdapter = new SearchEventsAdapter();
        searchResultsListView.setAdapter(resultsAdapter);

        // Start with the advanced filters collapsed.
        setAdvancedSearchExpanded(false);

        // Expand or collapse the advanced filters when the heading is tapped.
        advancedSearchHeader.setOnClickListener(view ->
                setAdvancedSearchExpanded(!advancedSearchExpanded));

        // Refresh results whenever either text filter changes.
        configureTextSearch(eventSearchEditText);
        configureTextSearch(organiserSearchEditText);

        // Select an event date.
        selectDateButton.setOnClickListener(view -> showDatePicker());

        // Clear only the selected date.
        clearDateButton.setOnClickListener(view -> {
            selectedDate = "";
            selectedDateTextView.setText(
                    R.string.advanced_search_no_date_selected
            );
            updateSearchResults();
        });

        // Reset the basic search and every advanced filter.
        // This button remains visible when Advanced Search is collapsed.
        clearSearchButton.setOnClickListener(view -> resetAllFilters());

        // Return to the dashboard.
        searchBackButton.setOnClickListener(view -> finish());

        // Support submitting the basic search from the keyboard.
        eventSearchEditText.setOnEditorActionListener(
                (view, actionId, event) -> {
                    if (actionId == EditorInfo.IME_ACTION_SEARCH
                            || actionId == EditorInfo.IME_ACTION_DONE) {
                        updateSearchResults();
                        return true;
                    }
                    return false;
                }
        );

        // Display all events when the screen first opens.
        updateSearchResults();
    }

    /**
     * Expands or collapses the advanced date and organiser filters.
     *
     * @param expanded true to show the filters; false to hide them
     */
    private void setAdvancedSearchExpanded(boolean expanded) {
        advancedSearchExpanded = expanded;

        advancedSearchContent.setVisibility(
                expanded ? View.VISIBLE : View.GONE
        );

        advancedSearchToggleIndicator.setText(
                expanded
                        ? R.string.advanced_search_collapse_indicator
                        : R.string.advanced_search_expand_indicator
        );

        advancedSearchHeader.setContentDescription(
                getString(
                        expanded
                                ? R.string.advanced_search_collapse_description
                                : R.string.advanced_search_expand_description
                )
        );
    }

    /**
     * Clears the basic search, organiser filter and selected date.
     * Refreshes the results while leaving the current expand/collapse state
     * unchanged.
     */
    private void resetAllFilters() {
        isUpdatingFilters = true;

        eventSearchEditText.setText("");
        organiserSearchEditText.setText("");

        selectedDate = "";
        selectedDateTextView.setText(
                R.string.advanced_search_no_date_selected
        );

        isUpdatingFilters = false;

        updateSearchResults();

        eventSearchEditText.clearFocus();
        organiserSearchEditText.clearFocus();
    }

    /**
     * Configures a text input to refresh the search results as the user types.
     *
     * @param input the search input to observe
     */
    private void configureTextSearch(EditText input) {
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(
                    CharSequence s, int start, int count, int after) {
                // No action is required before the text changes.
            }

            @Override
            public void onTextChanged(
                    CharSequence s, int start, int before, int count) {
                if (!isUpdatingFilters) {
                    updateSearchResults();
                }
            }

            @Override
            public void afterTextChanged(Editable editable) {
                // Results are refreshed in onTextChanged.
            }
        });
    }

    /**
     * Opens a native date picker and stores the chosen date in DD/MM/YYYY
     * format.
     */
    private void showDatePicker() {
        Calendar calendar = Calendar.getInstance();

        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH);
        int day = calendar.get(Calendar.DAY_OF_MONTH);

        // Reopen the picker at the previously selected date when available.
        if (!selectedDate.isEmpty()) {
            try {
                String[] parts = selectedDate.split("/");
                day = Integer.parseInt(parts[0]);
                month = Integer.parseInt(parts[1]) - 1;
                year = Integer.parseInt(parts[2]);
            } catch (RuntimeException ignored) {
                // If the selected date cannot be parsed, use today's date.
            }
        }

        DatePickerDialog picker = new DatePickerDialog(
                this,
                (datePicker, chosenYear, chosenMonth, chosenDay) -> {
                    selectedDate = String.format(
                            Locale.getDefault(),
                            "%02d/%02d/%04d",
                            chosenDay,
                            chosenMonth + 1,
                            chosenYear
                    );

                    selectedDateTextView.setText(
                            getString(
                                    R.string.advanced_search_selected_date,
                                    selectedDate
                            )
                    );

                    updateSearchResults();
                },
                year,
                month,
                day
        );

        // Allow the user to remove the date directly from the picker.
        picker.setButton(
                DatePickerDialog.BUTTON_NEUTRAL,
                getString(R.string.advanced_search_remove_date),
                (dialog, which) -> {
                    selectedDate = "";

                    selectedDateTextView.setText(
                            R.string.advanced_search_no_date_selected
                    );

                    updateSearchResults();
                }
        );

        picker.show();
    }

    /**
     * Queries SQLite using the basic search and optional advanced filters.
     */
    private void updateSearchResults() {
        matchingEvents = databaseHelper.searchEvents(
                eventSearchEditText.getText().toString(),
                selectedDate,
                organiserSearchEditText.getText().toString()
        );

        resultsAdapter.notifyDataSetChanged();

        if (matchingEvents.isEmpty()) {
            searchEmptyStateTextView.setVisibility(View.VISIBLE);
            searchResultsListView.setVisibility(View.GONE);
            searchResultsSummaryTextView.setText(
                    R.string.search_events_no_results
            );
        } else {
            searchEmptyStateTextView.setVisibility(View.GONE);
            searchResultsListView.setVisibility(View.VISIBLE);

            searchResultsSummaryTextView.setText(
                    getResources().getQuantityString(
                            R.plurals.search_events_result_count,
                            matchingEvents.size(),
                            matchingEvents.size()
                    )
            );
        }
    }

    /**
     * Displays a professionally styled Event Details modal.
     * View Sessions is left-aligned and Close is right-aligned.
     *
     * @param event The event whose details should be displayed.
     */
    private void showEventDetails(Event event) {
        // Main modal container.
        LinearLayout modalContent = new LinearLayout(this);
        modalContent.setOrientation(LinearLayout.VERTICAL);
        modalContent.setPadding(dp(22), dp(4), dp(22), dp(12));
        modalContent.setBackgroundColor(COLOR_SURFACE);

        // Event Details heading.
        TextView header = new TextView(this);
        header.setText(R.string.event_details_title);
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

        // Event name.
        TextView eventName = new TextView(this);
        eventName.setText(event.getName());
        eventName.setTextColor(COLOR_HEADING);
        eventName.setTextSize(17);
        eventName.setTypeface(null, Typeface.BOLD);
        eventName.setPadding(0, dp(14), 0, dp(10));

        modalContent.addView(eventName);

        // Event details in a clean, readable section.
        LinearLayout detailsContainer = new LinearLayout(this);
        detailsContainer.setOrientation(LinearLayout.VERTICAL);
        detailsContainer.setPadding(dp(12), dp(10), dp(12), dp(10));

        GradientDrawable detailsBackground = new GradientDrawable();
        detailsBackground.setColor(COLOR_LIGHT_BACKGROUND);
        detailsBackground.setCornerRadius(dp(10));
        detailsBackground.setStroke(dp(1), COLOR_DIVIDER);
        detailsContainer.setBackground(detailsBackground);

        addModalDetail(
                detailsContainer,
                R.string.event_card_date,
                event.getDate()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_location,
                event.getLocation()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_organiser,
                event.getOrganiser()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_type,
                event.getType()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_status,
                event.getStatus()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_description,
                event.getDescription()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_contact_email,
                event.getContactEmail()
        );

        addModalDetail(
                detailsContainer,
                R.string.event_card_contact_phone,
                event.getContactPhone()
        );

        modalContent.addView(
                detailsContainer,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                )
        );

        // Footer with buttons aligned to opposite ends.
        LinearLayout buttonRow = new LinearLayout(this);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        buttonRow.setPadding(0, dp(14), 0, 0);

        Button viewSessionsButton = new Button(this);
        viewSessionsButton.setText(R.string.view_sessions_button);
        viewSessionsButton.setAllCaps(false);
        viewSessionsButton.setTextSize(13);
        viewSessionsButton.setTextColor(Color.WHITE);
        viewSessionsButton.setPadding(dp(12), 0, dp(12), 0);
        viewSessionsButton.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(COLOR_PRIMARY)
        );
        viewSessionsButton.setMinHeight(dp(44));
        viewSessionsButton.setMinimumHeight(dp(44));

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

        // View Sessions stays at the left edge.
        buttonRow.addView(
                viewSessionsButton,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dp(44)
                )
        );

        // Flexible space pushes Close to the right edge.
        View spacer = new View(this);
        buttonRow.addView(
                spacer,
                new LinearLayout.LayoutParams(
                        0,
                        1,
                        1
                )
        );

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

        viewSessionsButton.setOnClickListener(view -> {
            dialog.dismiss();
            openSessionsForEvent(event);
        });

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
     * Adds a labelled event detail to the modal when the value is available.
     *
     * @param container The container receiving the detail.
     * @param labelResource The formatted label string resource.
     * @param value The event detail value.
     */
    private void addModalDetail(
            LinearLayout container,
            int labelResource,
            String value) {

        if (value == null || value.trim().isEmpty()) {
            return;
        }

        TextView detailView = new TextView(this);
        detailView.setText(getString(labelResource, value.trim()));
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
     * Opens ManageSessionsActivity for the selected event only.
     *
     * @param event The event whose sessions should be displayed.
     */
    private void openSessionsForEvent(Event event) {
        Intent intent = new Intent(
                SearchEventsActivity.this,
                ManageSessionsActivity.class
        );

        // Pass the stable database ID so sessions can be filtered correctly.
        intent.putExtra(
                ManageSessionsActivity.EXTRA_EVENT_ID,
                event.getId()
        );

        // Pass the event name for the Manage Sessions page heading.
        intent.putExtra(
                ManageSessionsActivity.EXTRA_EVENT_NAME,
                event.getName()
        );

        startActivity(intent);
    }

    /**
     * Provides a separate event card and View Details button for every result.
     */
    private class SearchEventsAdapter extends BaseAdapter {

        private final LayoutInflater inflater =
                LayoutInflater.from(SearchEventsActivity.this);

        @Override
        public int getCount() {
            return matchingEvents.size();
        }

        @Override
        public Event getItem(int position) {
            return matchingEvents.get(position);
        }

        @Override
        public long getItemId(int position) {
            // Use the stable SQLite event ID rather than the row position.
            return getItem(position).getId();
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }

        @Override
        public View getView(
                int position,
                View convertView,
                ViewGroup parent) {

            View row = convertView;

            if (row == null) {
                row = inflater.inflate(
                        R.layout.item_search_event,
                        parent,
                        false
                );
            }

            Event event = getItem(position);

            TextView name = row.findViewById(
                    R.id.searchResultEventNameTextView
            );

            TextView date = row.findViewById(
                    R.id.searchResultDateTextView
            );

            TextView organiser = row.findViewById(
                    R.id.searchResultOrganiserTextView
            );

            TextView descriptionView = row.findViewById(
                    R.id.searchResultDescriptionTextView
            );

            Button detailsButton = row.findViewById(
                    R.id.viewEventDetailsButton
            );

            name.setText(event.getName());

            date.setText(
                    getString(
                            R.string.event_card_date,
                            event.getDate()
                    )
            );

            organiser.setText(
                    getString(
                            R.string.event_card_organiser,
                            event.getOrganiser()
                    )
            );

            String description = event.getDescription();

            if (description != null && !description.trim().isEmpty()) {
                descriptionView.setText(description.trim());
                descriptionView.setVisibility(View.VISIBLE);
            } else {
                descriptionView.setText("");
                descriptionView.setVisibility(View.GONE);
            }

            // Open details for the event belonging to this specific card.
            detailsButton.setOnClickListener(
                    view -> showEventDetails(event)
            );

            return row;
        }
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
