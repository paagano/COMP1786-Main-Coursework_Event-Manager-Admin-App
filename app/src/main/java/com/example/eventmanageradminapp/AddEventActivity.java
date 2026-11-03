package com.example.eventmanageradminapp;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Patterns;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Calendar;
import java.util.Locale;

public class AddEventActivity extends AppCompatActivity {

    // Required event form controls.
    private EditText eventNameEditText;
    private EditText eventDateEditText;
    private EditText eventLocationEditText;
    private EditText eventOrganiserEditText;

    // Optional event form controls.
    private EditText eventDescriptionEditText;
    private EditText eventContactEmailEditText;
    private EditText eventContactPhoneEditText;

    private Spinner eventTypeSpinner;

    private RadioGroup eventStatusRadioGroup;
    private RadioButton statusUpcomingRadioButton;
    private RadioButton statusCompletedRadioButton;
    private RadioButton statusCancelledRadioButton;

    private TextView formErrorTextView;
    private TextView titleView;
    private TextView descriptionView;

    private Button saveEventButton;
    private Button cancelEventButton;

    private ScrollView formScrollView;

    // Multiple event photos selected through Android's system photo picker.
    private Button selectEventPhotosButton;
    private Button takeEventPhotoButton;
    private TextView selectedEventPhotosCountTextView;
    private LinearLayout eventPhotoPreviewContainer;
    private final ArrayList<Uri> selectedEventPhotoUris = new ArrayList<>();
    private final ArrayList<DatabaseHelper.PhotoRecord> existingEventPhotos = new ArrayList<>();
    private DatabaseHelper databaseHelper;
    private ActivityResultLauncher<String> eventPhotoPickerLauncher;
    private ActivityResultLauncher<Uri> eventCameraLauncher;
    private Uri pendingCameraPhotoUri;
    private File pendingCameraPhotoFile;

    // Activity state.
    private String selectedDate;
    private long eventId = 0;
    private boolean isEditMode = false;

    // Optional venue coordinates captured from the device.
    private Double eventLatitude;
    private Double eventLongitude;
    private String eventGpsAddress = "";
    private Button detectEventLocationButton;
    private TextView eventGpsAddressTextView;
    private GpsLocationHelper gpsLocationHelper;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Resize the available form area when the keyboard opens.
        getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        );

        setContentView(R.layout.activity_add_event);

        initialiseViews();
        configureGpsLocationCapture();
        databaseHelper = new DatabaseHelper(this);
        configureWindowInsets();
        configureEventPhotoPicker();

        Intent intent = getIntent();
        isEditMode = intent.hasExtra("event_id");

        if (isEditMode) {
            eventId = intent.getLongExtra("event_id", 0);

            // Restore the existing event's details, including optional fields.
            populateFormForEditing(intent);
            loadExistingEventPhotos();

            titleView.setText(R.string.edit_event_title);
            descriptionView.setText(R.string.edit_event_description);
            saveEventButton.setText(R.string.update_event_button);

        } else {
            titleView.setText(R.string.add_event_title);
            descriptionView.setText(R.string.add_event_description);
            saveEventButton.setText(R.string.save_event_button);

            // Require an explicit status selection for a new event.
            eventStatusRadioGroup.clearCheck();
        }

        // Restore the user's photo selections when MainActivity returns the form
        // for review after the event confirmation dialog.
        ArrayList<String> restoredPhotoUris =
                intent.getStringArrayListExtra("event_photo_uris");
        if (restoredPhotoUris != null) {
            for (String uriString : restoredPhotoUris) {
                if (uriString != null && !uriString.trim().isEmpty()) {
                    Uri restoredUri = Uri.parse(uriString);
                    if (!selectedEventPhotoUris.contains(restoredUri)) {
                        selectedEventPhotoUris.add(restoredUri);
                    }
                }
            }
            renderEventPhotoPreviews();
        }

        eventDateEditText.setOnClickListener(view -> {
            clearFieldError(eventDateEditText);
            showDatePicker();
        });

        eventStatusRadioGroup.setOnCheckedChangeListener(
                (group, checkedId) -> hideValidationError()
        );

        eventTypeSpinner.setOnTouchListener((view, motionEvent) -> {
            hideValidationError();
            return false;
        });

        saveEventButton.setOnClickListener(
                view -> validateAndReturnEvent()
        );

        cancelEventButton.setOnClickListener(view -> {
            setResult(RESULT_CANCELED);
            finish();
        });
    }

    // ---------------------------------------------------------------
    // WINDOW INSETS
    // ---------------------------------------------------------------

    /**
     * Keeps the header below the status bar and the bottom action bar
     * clear of the system navigation area.
     */
    private void configureWindowInsets() {

        View rootView = findViewById(R.id.addEventRoot);
        View headerView = findViewById(R.id.addEventHeader);
        View actionBarView = findViewById(R.id.addEventActionBar);

        final int headerTopPadding = headerView.getPaddingTop();
        final int actionBarBottomPadding =
                actionBarView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (view, insets) -> {

            Insets systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
            );

            headerView.setPadding(
                    headerView.getPaddingLeft(),
                    headerTopPadding + systemBars.top,
                    headerView.getPaddingRight(),
                    headerView.getPaddingBottom()
            );

            actionBarView.setPadding(
                    actionBarView.getPaddingLeft(),
                    actionBarView.getPaddingTop(),
                    actionBarView.getPaddingRight(),
                    actionBarBottomPadding + systemBars.bottom
            );

            return insets;
        });

        ViewCompat.requestApplyInsets(rootView);
    }

    // ---------------------------------------------------------------
    // INITIALISE VIEWS
    // ---------------------------------------------------------------

    private void initialiseViews() {

        titleView = findViewById(R.id.addEventTitleTextView);
        descriptionView =
                findViewById(R.id.addEventDescriptionTextView);

        eventNameEditText =
                findViewById(R.id.eventNameEditText);

        eventDateEditText =
                findViewById(R.id.eventDateEditText);

        eventLocationEditText =
                findViewById(R.id.eventLocationEditText);

        detectEventLocationButton = findViewById(R.id.detectEventLocationButton);
        eventGpsAddressTextView = findViewById(R.id.eventGpsAddressTextView);

        eventOrganiserEditText =
                findViewById(R.id.eventOrganiserEditText);

        eventDescriptionEditText =
                findViewById(R.id.eventDescriptionEditText);

        eventContactEmailEditText =
                findViewById(R.id.eventContactEmailEditText);

        eventContactPhoneEditText =
                findViewById(R.id.eventContactPhoneEditText);

        eventTypeSpinner =
                findViewById(R.id.eventTypeSpinner);

        eventStatusRadioGroup =
                findViewById(R.id.eventStatusRadioGroup);

        statusUpcomingRadioButton =
                findViewById(R.id.statusUpcomingRadioButton);

        statusCompletedRadioButton =
                findViewById(R.id.statusCompletedRadioButton);

        statusCancelledRadioButton =
                findViewById(R.id.statusCancelledRadioButton);

        formErrorTextView =
                findViewById(R.id.formErrorTextView);

        saveEventButton =
                findViewById(R.id.saveEventButton);

        cancelEventButton =
                findViewById(R.id.cancelEventButton);

        formScrollView =
                findViewById(R.id.addEventFormScrollView);

        selectEventPhotosButton = findViewById(R.id.selectEventPhotosButton);
        takeEventPhotoButton = findViewById(R.id.takeEventPhotoButton);
        selectedEventPhotosCountTextView = findViewById(R.id.selectedEventPhotosCountTextView);
        eventPhotoPreviewContainer = findViewById(R.id.eventPhotoPreviewContainer);

        // Keep the legacy feedback view hidden. Text fields use setError().
        hideValidationError();
    }

    // ---------------------------------------------------------------
    // OPTIONAL GPS LOCATION CAPTURE
    // ---------------------------------------------------------------

    private void configureGpsLocationCapture() {
        gpsLocationHelper = new GpsLocationHelper(this);
        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean granted = Boolean.TRUE.equals(
                            result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                            || Boolean.TRUE.equals(
                            result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if (granted) {
                        captureEventLocation();
                    } else {
                        eventGpsAddressTextView.setText(R.string.gps_permission_denied);
                    }
                });

        detectEventLocationButton.setOnClickListener(view -> {
            boolean fineGranted = ContextCompat.checkSelfPermission(this,
                    Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
            boolean coarseGranted = ContextCompat.checkSelfPermission(this,
                    Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
            if (fineGranted || coarseGranted) {
                captureEventLocation();
            } else {
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
        });
        updateEventGpsFeedback();
    }

    private void captureEventLocation() {
        eventGpsAddressTextView.setText(R.string.gps_location_detecting);
        detectEventLocationButton.setEnabled(false);
        gpsLocationHelper.fetchLocation(new GpsLocationHelper.Callback() {
            @Override
            public void onLocationDetected(double latitude, double longitude, String address) {
                eventLatitude = latitude;
                eventLongitude = longitude;
                eventGpsAddress = address == null ? "" : address;

                // TEMPORARY GPS diagnostic: inspect these values in Logcat.
                Log.d("GPS_DEBUG", "Latitude: " + latitude
                        + ", Longitude: " + longitude
                        + ", Reverse-geocoded address: " + eventGpsAddress);

                // Auto-fill the existing editable Event Location field.
                // Prefer the reverse-geocoded address; fall back to coordinates.
                String locationValue = eventGpsAddress.trim().isEmpty()
                        ? String.format(Locale.getDefault(), "%.6f, %.6f", latitude, longitude)
                        : eventGpsAddress;
                eventLocationEditText.setText(locationValue);
                eventLocationEditText.setSelection(eventLocationEditText.getText().length());

                eventGpsAddressTextView.setText(
                        getString(R.string.gps_location_detected, locationValue));
                detectEventLocationButton.setEnabled(true);
            }

            @Override
            public void onError(String message) {
                eventGpsAddressTextView.setText(getString(
                        "permission".equals(message)
                                ? R.string.gps_permission_denied
                                : R.string.gps_location_unavailable));
                detectEventLocationButton.setEnabled(true);
            }
        });
    }

    private void updateEventGpsFeedback() {
        if (eventGpsAddressTextView == null) return;
        if (eventLatitude != null && eventLongitude != null) {
            String display = eventGpsAddress == null || eventGpsAddress.trim().isEmpty()
                    ? String.format(Locale.getDefault(), "%.6f, %.6f",
                    eventLatitude, eventLongitude) : eventGpsAddress;
            eventGpsAddressTextView.setText(
                    getString(R.string.gps_location_detected, display));
        } else {
            eventGpsAddressTextView.setText(R.string.gps_location_not_detected);
        }
    }

    // ---------------------------------------------------------------
    // EVENT PHOTO SELECTION
    // ---------------------------------------------------------------

    /** Opens Android's system photo picker; no broad storage permission is needed. */
    private void configureEventPhotoPicker() {
        eventPhotoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetMultipleContents(), uris -> {
                    if (uris == null || uris.isEmpty()) return;
                    for (Uri uri : uris) {
                        if (!selectedEventPhotoUris.contains(uri)) {
                            selectedEventPhotoUris.add(uri);
                        }
                    }
                    renderEventPhotoPreviews();
                });

        selectEventPhotosButton.setOnClickListener(view ->
                eventPhotoPickerLauncher.launch("image/*"));

        // Capture a full-resolution image directly into app-specific storage.
        // FileProvider grants the camera app temporary access without broad storage permissions.
        eventCameraLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(), success -> {
                    if (success && pendingCameraPhotoUri != null) {
                        if (!selectedEventPhotoUris.contains(pendingCameraPhotoUri)) {
                            selectedEventPhotoUris.add(pendingCameraPhotoUri);
                        }
                        renderEventPhotoPreviews();
                    } else if (pendingCameraPhotoUri != null) {
                        // Remove an empty file if the user cancels the camera.
                        try {
                            if (pendingCameraPhotoFile != null
                                    && pendingCameraPhotoFile.exists()
                                    && pendingCameraPhotoFile.length() == 0) {
                                //noinspection ResultOfMethodCallIgnored
                                pendingCameraPhotoFile.delete();
                            }
                        } catch (Exception ignored) {
                            // Cancellation should not prevent the form from remaining usable.
                        }
                    }
                    pendingCameraPhotoUri = null;
                    pendingCameraPhotoFile = null;
                });

        takeEventPhotoButton.setOnClickListener(view -> launchEventCamera());
    }

    /** Creates a private app-specific photo file and launches the system camera. */
    private void launchEventCamera() {
        try {
            File picturesDirectory = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (picturesDirectory == null) {
                picturesDirectory = new File(getFilesDir(), "pictures");
            }
            File eventPhotosDirectory = new File(picturesDirectory, "event_photos");
            if (!eventPhotosDirectory.exists() && !eventPhotosDirectory.mkdirs()) {
                throw new IOException("Could not create the event photo directory.");
            }

            File photoFile = File.createTempFile("event_photo_", ".jpg", eventPhotosDirectory);
            pendingCameraPhotoFile = photoFile;
            pendingCameraPhotoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    photoFile);
            eventCameraLauncher.launch(pendingCameraPhotoUri);
        } catch (Exception exception) {
            pendingCameraPhotoUri = null;
            pendingCameraPhotoFile = null;
            Toast.makeText(this, R.string.event_camera_open_failed, Toast.LENGTH_LONG).show();
        }
    }

    /** Renders a thumbnail and a remove control for every selected photo. */
    private void renderEventPhotoPreviews() {
        eventPhotoPreviewContainer.removeAllViews();
        int totalPhotos = existingEventPhotos.size() + selectedEventPhotoUris.size();
        selectedEventPhotosCountTextView.setText(getResources().getQuantityString(
                R.plurals.event_photos_selected_count, totalPhotos, totalPhotos));

        // Existing SQLite photos are displayed first and are not re-inserted on save.
        for (DatabaseHelper.PhotoRecord photo : new ArrayList<>(existingEventPhotos)) {
            File file = new File(photo.getLocalPath());
            if (file.exists()) {
                addEventPhotoPreview(Uri.fromFile(file), null);
            } else {
                addEventPhotoPreview(null, null);
            }
        }

        for (Uri photoUri : new ArrayList<>(selectedEventPhotoUris)) {
            addEventPhotoPreview(photoUri, () -> {
                selectedEventPhotoUris.remove(photoUri);
                renderEventPhotoPreviews();
            });
        }
    }

    private void addEventPhotoPreview(Uri photoUri, Runnable removeAction) {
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
        eventPhotoPreviewContainer.addView(photoItem);
    }

    private void loadExistingEventPhotos() {
        existingEventPhotos.clear();
        if (eventId > 0 && databaseHelper != null) {
            existingEventPhotos.addAll(databaseHelper.getPhotos(
                    DatabaseHelper.PHOTO_ENTITY_EVENT, eventId));
        }
        renderEventPhotoPreviews();
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    // ---------------------------------------------------------------
    // POPULATE EXISTING EVENT
    // ---------------------------------------------------------------

    private void populateFormForEditing(Intent intent) {

        eventNameEditText.setText(intent.getStringExtra("event_name"));

        selectedDate = intent.getStringExtra("event_date");
        eventDateEditText.setText(selectedDate);

        eventLocationEditText.setText(
                intent.getStringExtra("event_location")
        );

        if (intent.hasExtra("event_latitude")) {
            eventLatitude = intent.getDoubleExtra("event_latitude", 0);
        }
        if (intent.hasExtra("event_longitude")) {
            eventLongitude = intent.getDoubleExtra("event_longitude", 0);
        }
        eventGpsAddress = getOptionalExtra(intent, "event_gps_address");
        updateEventGpsFeedback();

        eventOrganiserEditText.setText(
                intent.getStringExtra("event_organiser")
        );

        // Restore optional fields when editing an existing event.
        eventDescriptionEditText.setText(
                getOptionalExtra(intent, "event_description")
        );

        eventContactEmailEditText.setText(
                getOptionalExtra(intent, "event_contact_email")
        );

        eventContactPhoneEditText.setText(
                getOptionalExtra(intent, "event_contact_phone")
        );

        String type = intent.getStringExtra("event_type");
        if (type != null) {
            selectEventType(type);
        }

        String status = intent.getStringExtra("event_status");
        if (status != null) {
            selectEventStatus(status);
        }
    }

    private String getOptionalExtra(Intent intent, String key) {
        String value = intent.getStringExtra(key);
        return value == null ? "" : value;
    }

    private void selectEventType(String eventType) {

        if (eventTypeSpinner.getAdapter() == null) {
            return;
        }

        for (int i = 0;
             i < eventTypeSpinner.getAdapter().getCount();
             i++) {

            Object item = eventTypeSpinner.getAdapter().getItem(i);

            if (item != null && item.toString().equals(eventType)) {
                eventTypeSpinner.setSelection(i);
                return;
            }
        }
    }

    private void selectEventStatus(String status) {

        if (status.equalsIgnoreCase(
                getString(R.string.event_status_upcoming))) {

            statusUpcomingRadioButton.setChecked(true);

        } else if (status.equalsIgnoreCase(
                getString(R.string.event_status_completed))) {

            statusCompletedRadioButton.setChecked(true);

        } else if (status.equalsIgnoreCase(
                getString(R.string.event_status_cancelled))) {

            statusCancelledRadioButton.setChecked(true);
        }
    }

    // ---------------------------------------------------------------
    // DATE PICKER
    // ---------------------------------------------------------------

    private void showDatePicker() {

        Calendar calendar = Calendar.getInstance();

        if (selectedDate != null && !selectedDate.isEmpty()) {
            try {
                String[] parts = selectedDate.split("/");

                if (parts.length == 3) {
                    calendar.set(
                            Integer.parseInt(parts[2]),
                            Integer.parseInt(parts[1]) - 1,
                            Integer.parseInt(parts[0])
                    );
                }

            } catch (NumberFormatException ignored) {
                calendar = Calendar.getInstance();
            }
        }

        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH);
        int day = calendar.get(Calendar.DAY_OF_MONTH);

        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (datePicker, selectedYear, selectedMonth, selectedDay) -> {

                    selectedDate = String.format(
                            Locale.UK,
                            getString(R.string.date_format),
                            selectedDay,
                            selectedMonth + 1,
                            selectedYear
                    );

                    eventDateEditText.setText(selectedDate);
                    clearFieldError(eventDateEditText);
                },
                year,
                month,
                day
        );

        dialog.show();
    }

    // ---------------------------------------------------------------
    // VALIDATION AND RESULT
    // ---------------------------------------------------------------

    private void validateAndReturnEvent() {

        // Clear old errors before validating again.
        clearAllFieldErrors();
        hideValidationError();

        String name = eventNameEditText.getText()
                .toString().trim();

        String location = eventLocationEditText.getText()
                .toString().trim();

        String organiser = eventOrganiserEditText.getText()
                .toString().trim();

        String description = eventDescriptionEditText.getText()
                .toString().trim();

        String contactEmail = eventContactEmailEditText.getText()
                .toString().trim();

        String contactPhone = eventContactPhoneEditText.getText()
                .toString().trim();

        // Event name.
        if (name.isEmpty()) {
            showFieldError(
                    eventNameEditText,
                    R.string.error_event_name_required
            );
            return;
        }

        if (name.length() > 100) {
            showFieldError(
                    eventNameEditText,
                    R.string.error_event_name_too_long
            );
            return;
        }

        // Event date.
        if (selectedDate == null || selectedDate.isEmpty()) {
            showFieldError(
                    eventDateEditText,
                    R.string.error_event_date_required
            );
            return;
        }

        if (!isValidDate(selectedDate)) {
            showFieldError(
                    eventDateEditText,
                    R.string.error_event_date_invalid
            );
            return;
        }

        // Event location.
        if (location.isEmpty()) {
            showFieldError(
                    eventLocationEditText,
                    R.string.error_event_location_required
            );
            return;
        }

        if (location.length() > 150) {
            showFieldError(
                    eventLocationEditText,
                    R.string.error_event_location_too_long
            );
            return;
        }

        // Event organiser.
        if (organiser.isEmpty()) {
            showFieldError(
                    eventOrganiserEditText,
                    R.string.error_event_organiser_required
            );
            return;
        }

        if (organiser.length() > 100) {
            showFieldError(
                    eventOrganiserEditText,
                    R.string.error_event_organiser_too_long
            );
            return;
        }

        // Optional description.
        if (description.length() > 1000) {
            showFieldError(
                    eventDescriptionEditText,
                    R.string.error_event_description_too_long
            );
            return;
        }

        // Optional email: validate only when supplied.
        if (!contactEmail.isEmpty()) {

            if (contactEmail.length() > 254) {
                showFieldError(
                        eventContactEmailEditText,
                        R.string.error_event_contact_email_too_long
                );
                return;
            }

            if (!Patterns.EMAIL_ADDRESS.matcher(contactEmail).matches()) {
                showFieldError(
                        eventContactEmailEditText,
                        R.string.error_event_contact_email_invalid
                );
                return;
            }
        }

        // Optional phone: validate only when supplied.
        if (!contactPhone.isEmpty()) {

            if (contactPhone.length() > 20) {
                showFieldError(
                        eventContactPhoneEditText,
                        R.string.error_event_contact_phone_too_long
                );
                return;
            }

            if (!isValidPhone(contactPhone)) {
                showFieldError(
                        eventContactPhoneEditText,
                        R.string.error_event_contact_phone_invalid
                );
                return;
            }
        }

        // Event type.
        if (eventTypeSpinner.getSelectedItemPosition() <= 0) {
            showControlError(
                    eventTypeSpinner,
                    R.string.error_event_type_required
            );
            return;
        }

        Object selectedItem = eventTypeSpinner.getSelectedItem();

        if (selectedItem == null) {
            showControlError(
                    eventTypeSpinner,
                    R.string.error_event_type_required
            );
            return;
        }

        String type = selectedItem.toString();

        if (!isValidEventType(type)) {
            showControlError(
                    eventTypeSpinner,
                    R.string.error_event_type_invalid
            );
            return;
        }

        // Event status.
        int checkedId =
                eventStatusRadioGroup.getCheckedRadioButtonId();

        if (checkedId == -1) {
            showControlError(
                    eventStatusRadioGroup,
                    R.string.error_event_status_required
            );
            return;
        }

        RadioButton selectedRadioButton = findViewById(checkedId);

        if (selectedRadioButton == null) {
            showControlError(
                    eventStatusRadioGroup,
                    R.string.error_event_status_required
            );
            return;
        }

        String status =
                selectedRadioButton.getText().toString().trim();

        if (!isValidEventStatus(status)) {
            showControlError(
                    eventStatusRadioGroup,
                    R.string.error_event_status_invalid
            );
            return;
        }

        // Return event details to MainActivity.
        // MainActivity will persist the returned values.
        Intent resultIntent = new Intent();

        resultIntent.putExtra("event_id", eventId);
        resultIntent.putExtra("is_edit_mode", isEditMode);
        resultIntent.putExtra("event_name", name);
        resultIntent.putExtra("event_date", selectedDate);
        resultIntent.putExtra("event_location", location);
        resultIntent.putExtra("event_organiser", organiser);
        resultIntent.putExtra("event_type", type);
        resultIntent.putExtra("event_status", status);

        // Return the three optional fields.
        resultIntent.putExtra("event_description", description);
        resultIntent.putExtra("event_contact_email", contactEmail);
        resultIntent.putExtra("event_contact_phone", contactPhone);

        if (eventLatitude != null && eventLongitude != null) {
            resultIntent.putExtra("event_latitude", eventLatitude);
            resultIntent.putExtra("event_longitude", eventLongitude);
            resultIntent.putExtra("event_gps_address",
                    eventGpsAddress == null ? "" : eventGpsAddress);
        }

        ArrayList<String> selectedPhotoUriStrings = new ArrayList<>();
        for (Uri uri : selectedEventPhotoUris) {
            selectedPhotoUriStrings.add(uri.toString());
        }
        resultIntent.putStringArrayListExtra("event_photo_uris", selectedPhotoUriStrings);

        setResult(RESULT_OK, resultIntent);
        finish();
    }

    // ---------------------------------------------------------------
    // FIELD-SPECIFIC VALIDATION FEEDBACK
    // ---------------------------------------------------------------

    /**
     * Displays the error against the relevant EditText and scrolls
     * the field into view. The bottom feedback view is never used here.
     */
    private void showFieldError(EditText field, int messageResourceId) {

        hideValidationError();

        field.setError(getString(messageResourceId));
        field.requestFocus();

        scrollFieldIntoView(field);
    }

    /**
     * Shows feedback for Spinner and RadioGroup controls beside the
     * corresponding control rather than at the bottom of the form.
     */
    private void showControlError(View control, int messageResourceId) {

        hideValidationError();

        TextView localErrorView = findOrCreateControlErrorView(control);
        localErrorView.setText(messageResourceId);
        localErrorView.setVisibility(View.VISIBLE);

        scrollFieldIntoView(control);
    }

    /**
     * Finds or creates a small validation message directly after the
     * Spinner or RadioGroup. This avoids using the old bottom message.
     */
    private TextView findOrCreateControlErrorView(View control) {

        int errorViewId;

        if (control.getId() == R.id.eventTypeSpinner) {
            errorViewId = R.id.eventTypeErrorTextView;
        } else {
            errorViewId = R.id.eventStatusErrorTextView;
        }

        View existingView = findViewById(errorViewId);

        if (existingView instanceof TextView) {
            return (TextView) existingView;
        }

        TextView errorView = new TextView(this);
        errorView.setId(errorViewId);
        errorView.setTextColor(
                getResources().getColor(android.R.color.holo_red_dark)
        );
        errorView.setTextSize(12);
        errorView.setPadding(
                dpToPixels(4),
                dpToPixels(4),
                dpToPixels(4),
                dpToPixels(4)
        );

        android.view.ViewGroup parent =
                (android.view.ViewGroup) control.getParent();

        int index = parent.indexOfChild(control);
        parent.addView(errorView, index + 1);

        return errorView;
    }

    /**
     * Scrolls the selected field or control into view.
     */
    private void scrollFieldIntoView(View field) {

        if (formScrollView == null || field == null) {
            return;
        }

        field.post(() -> {

            Rect bounds = new Rect();
            field.getDrawingRect(bounds);

            formScrollView.offsetDescendantRectToMyCoords(
                    field,
                    bounds
            );

            int topMargin = dpToPixels(32);

            int desiredScrollY = Math.max(
                    0,
                    bounds.top - topMargin
            );

            formScrollView.smoothScrollTo(0, desiredScrollY);
        });
    }

    private int dpToPixels(int dp) {
        return Math.round(
                dp * getResources().getDisplayMetrics().density
        );
    }

    /**
     * Clears validation errors from all text fields.
     */
    private void clearAllFieldErrors() {

        eventNameEditText.setError(null);
        eventDateEditText.setError(null);
        eventLocationEditText.setError(null);
        eventOrganiserEditText.setError(null);
        eventDescriptionEditText.setError(null);
        eventContactEmailEditText.setError(null);
        eventContactPhoneEditText.setError(null);

        clearControlError(R.id.eventTypeErrorTextView);
        clearControlError(R.id.eventStatusErrorTextView);
    }

    private void clearControlError(int viewId) {
        View view = findViewById(viewId);

        if (view instanceof TextView) {
            view.setVisibility(View.GONE);
        }
    }

    private void clearFieldError(EditText field) {
        field.setError(null);
        hideValidationError();
    }

    // ---------------------------------------------------------------
    // VALIDATION HELPERS
    // ---------------------------------------------------------------

    private boolean isValidEventType(String type) {

        return type.equals(getString(R.string.event_type_conference))
                || type.equals(getString(R.string.event_type_workshop))
                || type.equals(getString(R.string.event_type_seminar))
                || type.equals(getString(R.string.event_type_social))
                || type.equals(getString(R.string.event_type_other));
    }

    private boolean isValidEventStatus(String status) {

        return status.equals(
                getString(R.string.event_status_upcoming))
                || status.equals(
                getString(R.string.event_status_completed))
                || status.equals(
                getString(R.string.event_status_cancelled));
    }

    /**
     * Validates a date using DD/MM/YYYY and rejects impossible dates.
     */
    private boolean isValidDate(String date) {

        if (date == null || !date.matches("\\d{2}/\\d{2}/\\d{4}")) {
            return false;
        }

        try {
            String[] parts = date.split("/");

            int day = Integer.parseInt(parts[0]);
            int month = Integer.parseInt(parts[1]);
            int year = Integer.parseInt(parts[2]);

            Calendar calendar = Calendar.getInstance();
            calendar.setLenient(false);
            calendar.clear();
            calendar.set(year, month - 1, day);

            calendar.getTimeInMillis();
            return true;

        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    /**
     * Accepts common international phone-number characters.
     * Requires 7 to 15 digits.
     */
    private boolean isValidPhone(String phone) {

        if (phone == null || !phone.matches("[0-9+()\\-\\s]+")) {
            return false;
        }

        String digitsOnly = phone.replaceAll("\\D", "");

        return digitsOnly.length() >= 7
                && digitsOnly.length() <= 15;
    }

    /**
     * Kept for compatibility with existing listeners.
     * It deliberately never displays errors at the bottom of the form.
     */
    private void showValidationError(int messageResourceId) {
        hideValidationError();
    }

    private void hideValidationError() {
        if (formErrorTextView != null) {
            formErrorTextView.setText("");
            formErrorTextView.setVisibility(View.GONE);
        }
    }
    @Override
    protected void onDestroy() {
        if (gpsLocationHelper != null) {
            gpsLocationHelper.close();
        }
        if (databaseHelper != null) {
            databaseHelper.close();
        }
        super.onDestroy();
    }

}
