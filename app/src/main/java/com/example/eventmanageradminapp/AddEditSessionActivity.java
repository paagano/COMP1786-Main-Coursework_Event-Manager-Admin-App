package com.example.eventmanageradminapp;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;

import java.util.ArrayList;
import java.io.File;
import java.io.IOException;

/**
 * AddEditSessionActivity
 *
 * Responsibilities:
 * 1. Add a new session.
 * 2. Edit an existing session when a session ID is supplied.
 * 3. Validate required fields and field lengths.
 * 4. Link each session to its corresponding event.
 * 5. Save session details to SQLite.
 * 6. Return to Manage Sessions when saving or cancelling.
 * 7. Keep Save and Cancel accessible while form fields scroll.
 */
public class AddEditSessionActivity extends AppCompatActivity {

    public static final String EXTRA_SESSION_ID = "session_id";

    private DatabaseHelper databaseHelper;

    private EditText sessionNameEditText;
    private TextView sessionStartTimeTextView;
    private TextView sessionEndTimeTextView;

    private int startHour = -1;
    private int startMinute = -1;
    private int endHour = -1;
    private int endMinute = -1;
    private EditText sessionSpeakerEditText;
    private EditText sessionRoomEditText;
    private EditText sessionDescriptionEditText;

    private Spinner sessionTypeSpinner;
    private Spinner sessionEventSpinner;

    private TextView sessionFormTitleTextView;
    private TextView sessionFormDescriptionTextView;

    private Button saveSessionButton;
    private Button cancelSessionButton;

    // Optional session photos selected from the gallery or captured by camera.
    private Button selectSessionPhotosButton;
    private Button takeSessionPhotoButton;
    private TextView selectedSessionPhotosCountTextView;
    private LinearLayout sessionPhotoPreviewContainer;
    private final ArrayList<Uri> selectedSessionPhotoUris = new ArrayList<>();
    private final ArrayList<DatabaseHelper.PhotoRecord> existingSessionPhotos = new ArrayList<>();
    private ActivityResultLauncher<String> sessionPhotoPickerLauncher;
    private ActivityResultLauncher<Uri> sessionCameraLauncher;
    private Uri pendingSessionCameraUri;
    private File pendingSessionCameraFile;

    private final ArrayList<Event> availableEvents = new ArrayList<>();

    private long sessionId = 0;
    private boolean isEditMode = false;

    // Optional GPS coordinates for the session venue.
    private Double sessionLatitude;
    private Double sessionLongitude;
    private String sessionGpsAddress = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);

        // Allow the available window height to adjust when the keyboard opens.
        getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        );

        setContentView(R.layout.activity_add_edit_session);

        // Apply system-bar insets to the form container.
        View rootView = findViewById(R.id.addEditSessionRoot);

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

        // Connect Java variables to their XML views.
        initialiseViews();
        configureSessionPhotoPicker();

        // Populate the dropdowns.
        configureSessionTypeSpinner();
        configureEventSpinner();

        // Determine whether this is an add or edit operation.
        sessionId = getIntent().getLongExtra(EXTRA_SESSION_ID, 0);
        isEditMode = sessionId > 0;

        if (isEditMode) {
            loadSessionForEditing();
        } else {
            configureAddMode();
        }

        // Configure the form actions.
        saveSessionButton.setOnClickListener(view -> saveSession());

        cancelSessionButton.setOnClickListener(view -> {
            setResult(RESULT_CANCELED);
            finish();
        });
    }

    /**
     * Connects the Java fields to their XML views.
     */
    private void initialiseViews() {

        sessionFormTitleTextView =
                findViewById(R.id.sessionFormTitleTextView);

        sessionFormDescriptionTextView =
                findViewById(R.id.sessionFormDescriptionTextView);

        sessionNameEditText =
                findViewById(R.id.sessionNameEditText);

        sessionStartTimeTextView =
                findViewById(R.id.sessionStartTimeTextView);

        sessionEndTimeTextView =
                findViewById(R.id.sessionEndTimeTextView);

        // Open native time pickers when either time field is tapped.
        sessionStartTimeTextView.setOnClickListener(view -> showTimePicker(true));
        sessionEndTimeTextView.setOnClickListener(view -> showTimePicker(false));

        sessionSpeakerEditText =
                findViewById(R.id.sessionSpeakerEditText);

        sessionRoomEditText =
                findViewById(R.id.sessionRoomEditText);


        sessionDescriptionEditText =
                findViewById(R.id.sessionDescriptionEditText);

        sessionTypeSpinner =
                findViewById(R.id.sessionTypeSpinner);

        // New control for linking a session to its parent event.
        sessionEventSpinner =
                findViewById(R.id.sessionEventSpinner);

        saveSessionButton =
                findViewById(R.id.saveSessionButton);

        cancelSessionButton =
                findViewById(R.id.cancelSessionButton);

        selectSessionPhotosButton = findViewById(R.id.selectSessionPhotosButton);
        takeSessionPhotoButton = findViewById(R.id.takeSessionPhotoButton);
        selectedSessionPhotosCountTextView =
                findViewById(R.id.selectedSessionPhotosCountTextView);
        sessionPhotoPreviewContainer = findViewById(R.id.sessionPhotoPreviewContainer);
    }

    /**
     * Populates the dropdown using the session_types string array.
     */
    private void configureSessionTypeSpinner() {

        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                R.array.session_types,
                android.R.layout.simple_spinner_item
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        sessionTypeSpinner.setAdapter(adapter);
    }

    /**
     * Loads saved events into the event selector.
     *
     * The first entry is a prompt rather than a real event.
     * Each remaining spinner position maps to an Event object so that
     * the database ID, rather than the event name, is saved.
     */
    private void configureEventSpinner() {

        availableEvents.clear();

        ArrayList<String> eventNames = new ArrayList<>();
        eventNames.add(getString(R.string.select_event_for_session));

        availableEvents.addAll(databaseHelper.getAllEvents());

        for (Event event : availableEvents) {
            eventNames.add(event.getName());
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                eventNames
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        sessionEventSpinner.setAdapter(adapter);
        sessionEventSpinner.setSelection(0);

        if (availableEvents.isEmpty()) {
            Toast.makeText(
                    this,
                    R.string.no_events_available_for_sessions,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    /**
     * Configures the form for creating a new session.
     */
    private void configureAddMode() {

        sessionFormTitleTextView.setText(R.string.add_session_title);

        sessionFormDescriptionTextView.setText(
                R.string.add_session_description
        );

        saveSessionButton.setText(R.string.save_session_button);
    }

    /**
     * Loads the selected session and populates the form for editing.
     */
    private void loadSessionForEditing() {

        Session sessionToEdit = null;

        for (Session session : databaseHelper.getAllSessions()) {
            if (session.getId() == sessionId) {
                sessionToEdit = session;
                break;
            }
        }

        if (sessionToEdit == null) {
            Toast.makeText(
                    this,
                    R.string.session_not_found,
                    Toast.LENGTH_LONG
            ).show();

            finish();
            return;
        }

        sessionFormTitleTextView.setText(R.string.edit_session_title);

        sessionFormDescriptionTextView.setText(
                R.string.edit_session_description
        );

        saveSessionButton.setText(R.string.update_session_button);

        sessionNameEditText.setText(sessionToEdit.getName());
        populateTimePickersFromSavedValue(sessionToEdit.getTime());
        sessionSpeakerEditText.setText(sessionToEdit.getSpeaker());
        sessionRoomEditText.setText(sessionToEdit.getRoom());

        sessionLatitude = sessionToEdit.getLatitude();
        sessionLongitude = sessionToEdit.getLongitude();
        sessionGpsAddress = sessionToEdit.getGpsAddress();
        sessionDescriptionEditText.setText(sessionToEdit.getDescription());

        // Select the saved session type in the dropdown.
        String savedType = sessionToEdit.getType();

        for (int position = 1;
             position < sessionTypeSpinner.getCount();
             position++) {

            if (sessionTypeSpinner.getItemAtPosition(position)
                    .toString().equals(savedType)) {

                sessionTypeSpinner.setSelection(position);
                break;
            }
        }

        // Select the event already linked to this session.
        selectLinkedEvent(sessionToEdit.getEventId());

        loadExistingSessionPhotos();
    }

    /**
     * Selects the event matching the session's saved event ID.
     *
     * Position zero is the selection prompt. The event at array index
     * zero therefore corresponds to spinner position one.
     */
    private void selectLinkedEvent(long eventId) {

        // Leave the prompt selected for sessions that were previously
        // saved without an event association.
        sessionEventSpinner.setSelection(0);

        if (eventId <= 0) {
            return;
        }

        for (int i = 0; i < availableEvents.size(); i++) {

            Event event = availableEvents.get(i);

            if (event.getId() == eventId) {
                sessionEventSpinner.setSelection(i + 1);
                return;
            }
        }
    }

    /**
     * Opens the native Android time picker for the start or end time.
     *
     * @param isStartTime True when choosing the start time.
     */
    private void showTimePicker(boolean isStartTime) {
        int initialHour;
        int initialMinute;

        if (isStartTime) {
            initialHour = startHour >= 0 ? startHour : 9;
            initialMinute = startMinute >= 0 ? startMinute : 0;
        } else {
            initialHour = endHour >= 0 ? endHour : 10;
            initialMinute = endMinute >= 0 ? endMinute : 0;
        }

        TimePickerDialog dialog = new TimePickerDialog(
                this,
                (timePicker, hourOfDay, minute) -> {
                    if (isStartTime) {
                        startHour = hourOfDay;
                        startMinute = minute;
                        sessionStartTimeTextView.setText(
                                formatTime(startHour, startMinute));
                    } else {
                        endHour = hourOfDay;
                        endMinute = minute;
                        sessionEndTimeTextView.setText(
                                formatTime(endHour, endMinute));
                    }
                },
                initialHour,
                initialMinute,
                false
        );

        dialog.show();
    }

    /**
     * Loads a previously saved time range into the two picker fields.
     * Expected saved format: h:mm AM - h:mm PM.
     */
    private void populateTimePickersFromSavedValue(String savedTime) {
        if (savedTime == null) {
            return;
        }

        String[] parts = savedTime.split("\\s+-\\s+", 2);
        if (parts.length != 2) {
            // A legacy value that cannot be parsed remains unselected;
            // the user can select both times again before saving.
            return;
        }

        int[] parsedStart = parseTime(parts[0]);
        int[] parsedEnd = parseTime(parts[1]);

        if (parsedStart == null || parsedEnd == null) {
            return;
        }

        startHour = parsedStart[0];
        startMinute = parsedStart[1];
        endHour = parsedEnd[0];
        endMinute = parsedEnd[1];

        sessionStartTimeTextView.setText(formatTime(startHour, startMinute));
        sessionEndTimeTextView.setText(formatTime(endHour, endMinute));
    }

    /**
     * Parses a time such as 9:00 AM or 09:30 PM.
     */
    private int[] parseTime(String value) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?i)^\\s*(\\d{1,2}):(\\d{2})\\s*(AM|PM)\\s*$")
                .matcher(value);

        if (!matcher.matches()) {
            return null;
        }

        int hour = Integer.parseInt(matcher.group(1));
        int minute = Integer.parseInt(matcher.group(2));
        String period = matcher.group(3).toUpperCase(java.util.Locale.US);

        if (hour < 1 || hour > 12 || minute < 0 || minute > 59) {
            return null;
        }

        hour = hour % 12;
        if ("PM".equals(period)) {
            hour += 12;
        }

        return new int[]{hour, minute};
    }

    /**
     * Formats a 24-hour picker value in the existing 12-hour display format.
     */
    private String formatTime(int hour, int minute) {
        java.text.SimpleDateFormat formatter = new java.text.SimpleDateFormat(
                "hh:mm a", java.util.Locale.US);
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.set(java.util.Calendar.HOUR_OF_DAY, hour);
        calendar.set(java.util.Calendar.MINUTE, minute);
        return formatter.format(calendar.getTime());
    }

    private int toMinutes(int hour, int minute) {
        return hour * 60 + minute;
    }

    /**
     * Validates the form and saves a new or updated session.
     */
    // ---------------------------------------------------------------
    // SESSION PHOTO SELECTION AND CAMERA CAPTURE
    // ---------------------------------------------------------------

    private void configureSessionPhotoPicker() {
        sessionPhotoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetMultipleContents(), uris -> {
                    if (uris == null || uris.isEmpty()) return;
                    for (Uri uri : uris) {
                        if (!selectedSessionPhotoUris.contains(uri)) {
                            selectedSessionPhotoUris.add(uri);
                        }
                    }
                    renderSessionPhotoPreviews();
                });

        selectSessionPhotosButton.setOnClickListener(view ->
                sessionPhotoPickerLauncher.launch("image/*"));

        sessionCameraLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(), success -> {
                    if (success && pendingSessionCameraUri != null) {
                        if (!selectedSessionPhotoUris.contains(pendingSessionCameraUri)) {
                            selectedSessionPhotoUris.add(pendingSessionCameraUri);
                        }
                        renderSessionPhotoPreviews();
                    } else if (pendingSessionCameraFile != null
                            && pendingSessionCameraFile.exists()
                            && pendingSessionCameraFile.length() == 0) {
                        //noinspection ResultOfMethodCallIgnored
                        pendingSessionCameraFile.delete();
                    }
                    pendingSessionCameraUri = null;
                    pendingSessionCameraFile = null;
                });

        takeSessionPhotoButton.setOnClickListener(view -> launchSessionCamera());
    }

    private void launchSessionCamera() {
        try {
            File picturesDirectory = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (picturesDirectory == null) {
                picturesDirectory = new File(getFilesDir(), "pictures");
            }
            File sessionPhotosDirectory = new File(picturesDirectory, "session_photos");
            if (!sessionPhotosDirectory.exists() && !sessionPhotosDirectory.mkdirs()) {
                throw new IOException("Could not create the session photo directory.");
            }

            pendingSessionCameraFile = File.createTempFile(
                    "session_photo_", ".jpg", sessionPhotosDirectory);
            pendingSessionCameraUri = FileProvider.getUriForFile(
                    this, getPackageName() + ".fileprovider", pendingSessionCameraFile);
            sessionCameraLauncher.launch(pendingSessionCameraUri);
        } catch (Exception exception) {
            pendingSessionCameraUri = null;
            pendingSessionCameraFile = null;
            Toast.makeText(this, R.string.event_camera_open_failed,
                    Toast.LENGTH_LONG).show();
        }
    }

    private void renderSessionPhotoPreviews() {
        sessionPhotoPreviewContainer.removeAllViews();
        int totalPhotos = existingSessionPhotos.size() + selectedSessionPhotoUris.size();
        selectedSessionPhotosCountTextView.setText(getResources().getQuantityString(
                R.plurals.event_photos_selected_count, totalPhotos, totalPhotos));

        for (DatabaseHelper.PhotoRecord photo : new ArrayList<>(existingSessionPhotos)) {
            File file = new File(photo.getLocalPath());
            addSessionPhotoPreview(file.exists() ? Uri.fromFile(file) : null, null);
        }

        for (Uri photoUri : new ArrayList<>(selectedSessionPhotoUris)) {
            addSessionPhotoPreview(photoUri, () -> {
                selectedSessionPhotoUris.remove(photoUri);
                renderSessionPhotoPreviews();
            });
        }
    }

    private void addSessionPhotoPreview(Uri photoUri, Runnable removeAction) {
        LinearLayout photoItem = new LinearLayout(this);
        photoItem.setOrientation(LinearLayout.VERTICAL);
        photoItem.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(
                getResources().getDimensionPixelSize(R.dimen.event_photo_preview_size),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        itemParams.setMargins(0, 0, dpToPx(10), 0);
        photoItem.setLayoutParams(itemParams);

        ImageView thumbnail = new ImageView(this);
        int previewSize = getResources().getDimensionPixelSize(R.dimen.event_photo_preview_size);
        thumbnail.setLayoutParams(new LinearLayout.LayoutParams(previewSize, previewSize));
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setContentDescription(getString(R.string.event_photo_preview_description));
        try {
            if (photoUri == null) {
                thumbnail.setImageResource(android.R.drawable.ic_menu_report_image);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                thumbnail.setImageBitmap(ImageDecoder.decodeBitmap(
                        ImageDecoder.createSource(getContentResolver(), photoUri)));
            } else {
                thumbnail.setImageBitmap(MediaStore.Images.Media.getBitmap(
                        getContentResolver(), photoUri));
            }
        } catch (Exception ignored) {
            thumbnail.setImageResource(android.R.drawable.ic_menu_report_image);
        }
        photoItem.addView(thumbnail);

        if (removeAction != null) {
            Button removeButton = new Button(this);
            removeButton.setText(R.string.remove_event_photo_button);
            removeButton.setTextSize(11);
            removeButton.setMinHeight(0);
            removeButton.setMinimumHeight(0);
            removeButton.setPadding(dpToPx(6), 0, dpToPx(6), 0);
            LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dpToPx(34));
            removeParams.topMargin = dpToPx(2);
            removeButton.setLayoutParams(removeParams);
            removeButton.setOnClickListener(view -> removeAction.run());
            photoItem.addView(removeButton);
        }
        sessionPhotoPreviewContainer.addView(photoItem);
    }

    private void loadExistingSessionPhotos() {
        existingSessionPhotos.clear();
        if (sessionId > 0) {
            existingSessionPhotos.addAll(databaseHelper.getPhotos(
                    DatabaseHelper.PHOTO_ENTITY_SESSION, sessionId));
        }
        renderSessionPhotoPreviews();
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    /** Copies new session photos into private storage and records their SQLite metadata. */
    private int persistSessionPhotos(long savedSessionId) {
        int failedCount = 0;
        for (Uri uri : new ArrayList<>(selectedSessionPhotoUris)) {
            File copiedFile = null;
            try {
                copiedFile = PhotoStorageHelper.copyToPrivateStorage(
                        getApplicationContext(), uri, DatabaseHelper.PHOTO_ENTITY_SESSION);
                long photoId = databaseHelper.insertPhoto(
                        DatabaseHelper.PHOTO_ENTITY_SESSION, savedSessionId,
                        copiedFile.getAbsolutePath());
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
        selectedSessionPhotoUris.clear();
        return failedCount;
    }

    private void saveSession() {

        String name = sessionNameEditText.getText().toString().trim();
        String speaker = sessionSpeakerEditText.getText().toString().trim();
        String room = sessionRoomEditText.getText().toString().trim();
        String description =
                sessionDescriptionEditText.getText().toString().trim();

        // Validate the required session name.
        if (name.isEmpty()) {
            sessionNameEditText.setError(
                    getString(R.string.error_session_name_required)
            );
            sessionNameEditText.requestFocus();
            return;
        }

        // Validate that both session times have been selected.
        if (startHour < 0 || endHour < 0) {
            Toast.makeText(
                    this,
                    R.string.error_session_time_required,
                    Toast.LENGTH_SHORT
            ).show();

            if (startHour < 0) {
                sessionStartTimeTextView.requestFocus();
            } else {
                sessionEndTimeTextView.requestFocus();
            }
            return;
        }

        // Require the end time to be later than the start time.
        // Overnight sessions are not supported by this simple time-range model.
        if (toMinutes(endHour, endMinute) <= toMinutes(startHour, startMinute)) {
            Toast.makeText(
                    this,
                    R.string.error_session_end_must_follow_start,
                    Toast.LENGTH_LONG
            ).show();
            sessionEndTimeTextView.requestFocus();
            return;
        }

        String time = formatTime(startHour, startMinute)
                + " - " + formatTime(endHour, endMinute);

        // Validate the session type.
        if (sessionTypeSpinner.getSelectedItemPosition() <= 0) {
            Toast.makeText(
                    this,
                    R.string.error_session_type_required,
                    Toast.LENGTH_SHORT
            ).show();

            sessionTypeSpinner.requestFocus();
            return;
        }

        // Validate that an event has been selected.
        int selectedEventPosition =
                sessionEventSpinner.getSelectedItemPosition();

        if (selectedEventPosition <= 0
                || selectedEventPosition > availableEvents.size()) {

            Toast.makeText(
                    this,
                    R.string.error_session_event_required,
                    Toast.LENGTH_SHORT
            ).show();

            sessionEventSpinner.requestFocus();
            return;
        }

        // Validate maximum field lengths.
        if (name.length() > 150) {
            sessionNameEditText.setError(
                    getString(R.string.error_session_name_too_long)
            );
            sessionNameEditText.requestFocus();
            return;
        }

        // The formatted time range is generated by the app, so no manual
        // time-length validation is required here.

        if (speaker.length() > 150) {
            sessionSpeakerEditText.setError(
                    getString(R.string.error_session_speaker_too_long)
            );
            sessionSpeakerEditText.requestFocus();
            return;
        }

        if (room.length() > 100) {
            sessionRoomEditText.setError(
                    getString(R.string.error_session_room_too_long)
            );
            sessionRoomEditText.requestFocus();
            return;
        }

        if (description.length() > 1000) {
            sessionDescriptionEditText.setError(
                    getString(R.string.error_session_description_too_long)
            );
            sessionDescriptionEditText.requestFocus();
            return;
        }

        String type = sessionTypeSpinner.getSelectedItem().toString();

        // Resolve the selected Event object and store its database ID.
        Event selectedEvent =
                availableEvents.get(selectedEventPosition - 1);

        long selectedEventId = selectedEvent.getId();

        // Ensure the selected event still exists before saving.
        if (!databaseHelper.eventExists(selectedEventId)) {
            Toast.makeText(
                    this,
                    R.string.error_session_event_no_longer_exists,
                    Toast.LENGTH_LONG
            ).show();

            configureEventSpinner();
            return;
        }

        // Create the session with its selected event relationship.
        Session session = new Session(
                isEditMode ? sessionId : 0,
                name,
                time,
                speaker,
                room,
                type,
                description,
                selectedEventId,
                sessionLatitude,
                sessionLongitude,
                sessionGpsAddress
        );

        if (isEditMode) {

            boolean updated = databaseHelper.updateSession(session);

            if (updated) {
                int failedPhotos = persistSessionPhotos(sessionId);
                if (failedPhotos > 0) {
                    Toast.makeText(this, failedPhotos + " photo(s) could not be saved locally.",
                            Toast.LENGTH_LONG).show();
                }
                Toast.makeText(
                        this,
                        R.string.session_updated_successfully,
                        Toast.LENGTH_SHORT
                ).show();

                setResult(RESULT_OK);
                finish();

            } else {
                Toast.makeText(
                        this,
                        R.string.session_update_failed,
                        Toast.LENGTH_LONG
                ).show();
            }

        } else {

            long insertedId = databaseHelper.insertSession(session);

            if (insertedId != -1) {
                int failedPhotos = persistSessionPhotos(insertedId);
                if (failedPhotos > 0) {
                    Toast.makeText(this, failedPhotos + " photo(s) could not be saved locally.",
                            Toast.LENGTH_LONG).show();
                }
                Toast.makeText(
                        this,
                        R.string.session_saved_successfully,
                        Toast.LENGTH_SHORT
                ).show();

                setResult(RESULT_OK);
                finish();

            } else {
                Toast.makeText(
                        this,
                        R.string.session_save_failed,
                        Toast.LENGTH_LONG
                ).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (databaseHelper != null) {
            databaseHelper.close();
        }
    }
}
