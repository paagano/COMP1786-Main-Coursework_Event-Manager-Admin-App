package com.example.eventmanageradminapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

/**
 * Manages SQLite storage for the Event Manager application.
 *
 * Responsibilities:
 * 1. Create and upgrade the events database table.
 * 2. Insert new events.
 * 3. Retrieve all saved events.
 * 4. Update existing events.
 * 5. Delete events by their database ID.
 * 6. Store optional description, contact email and contact phone.
 *
 * Existing events are preserved when the database schema is upgraded.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    // Database configuration.
    private static final String DATABASE_NAME = "event_manager.db";
    private static final int DATABASE_VERSION = 2;

    // Table name.
    private static final String TABLE_EVENTS = "events";

    // Existing table columns.
    private static final String COLUMN_ID = "id";
    private static final String COLUMN_NAME = "name";
    private static final String COLUMN_DATE = "date";
    private static final String COLUMN_LOCATION = "location";
    private static final String COLUMN_ORGANISER = "organiser";
    private static final String COLUMN_TYPE = "type";
    private static final String COLUMN_STATUS = "status";

    // New optional columns introduced for the main coursework.
    private static final String COLUMN_EVENT_DESCRIPTION = "event_description";
    private static final String COLUMN_CONTACT_EMAIL = "contact_email";
    private static final String COLUMN_CONTACT_PHONE = "contact_phone";

    /**
     * SQL statement used to create the latest version of the events table.
     */
    private static final String CREATE_EVENTS_TABLE =
            "CREATE TABLE " + TABLE_EVENTS + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_NAME + " TEXT NOT NULL, " +
                    COLUMN_DATE + " TEXT NOT NULL, " +
                    COLUMN_LOCATION + " TEXT NOT NULL, " +
                    COLUMN_ORGANISER + " TEXT NOT NULL, " +
                    COLUMN_TYPE + " TEXT NOT NULL, " +
                    COLUMN_STATUS + " TEXT NOT NULL, " +
                    COLUMN_EVENT_DESCRIPTION + " TEXT, " +
                    COLUMN_CONTACT_EMAIL + " TEXT, " +
                    COLUMN_CONTACT_PHONE + " TEXT" +
                    ")";

    /**
     * Opens or creates the application's SQLite database.
     */
    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    /**
     * Creates the events table when the database is first created.
     */
    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_EVENTS_TABLE);
    }

    /**
     * Upgrades the database schema while preserving existing event records.
     *
     * Version 1 to version 2 adds the three optional event columns.
     */
    @Override
    public void onUpgrade(
            SQLiteDatabase db,
            int oldVersion,
            int newVersion
    ) {
        if (oldVersion < 2) {
            db.execSQL(
                    "ALTER TABLE " + TABLE_EVENTS +
                            " ADD COLUMN " + COLUMN_EVENT_DESCRIPTION + " TEXT"
            );

            db.execSQL(
                    "ALTER TABLE " + TABLE_EVENTS +
                            " ADD COLUMN " + COLUMN_CONTACT_EMAIL + " TEXT"
            );

            db.execSQL(
                    "ALTER TABLE " + TABLE_EVENTS +
                            " ADD COLUMN " + COLUMN_CONTACT_PHONE + " TEXT"
            );
        }
    }

    /**
     * Inserts a new event into SQLite.
     *
     * @param event event to store
     * @return generated database ID, or -1 if insertion fails
     */
    public long insertEvent(Event event) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = eventToContentValues(event);

        return db.insert(TABLE_EVENTS, null, values);
    }

    /**
     * Retrieves all saved events from SQLite, newest first.
     *
     * @return list of saved events
     */
    public ArrayList<Event> getAllEvents() {

        ArrayList<Event> events = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        String orderBy = COLUMN_ID + " DESC";

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                null,
                null,
                null,
                null,
                orderBy
        )) {

            int idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID);
            int nameIndex = cursor.getColumnIndexOrThrow(COLUMN_NAME);
            int dateIndex = cursor.getColumnIndexOrThrow(COLUMN_DATE);
            int locationIndex = cursor.getColumnIndexOrThrow(COLUMN_LOCATION);
            int organiserIndex = cursor.getColumnIndexOrThrow(COLUMN_ORGANISER);
            int typeIndex = cursor.getColumnIndexOrThrow(COLUMN_TYPE);
            int statusIndex = cursor.getColumnIndexOrThrow(COLUMN_STATUS);
            int descriptionIndex =
                    cursor.getColumnIndexOrThrow(COLUMN_EVENT_DESCRIPTION);
            int contactEmailIndex =
                    cursor.getColumnIndexOrThrow(COLUMN_CONTACT_EMAIL);
            int contactPhoneIndex =
                    cursor.getColumnIndexOrThrow(COLUMN_CONTACT_PHONE);

            while (cursor.moveToNext()) {

                long id = cursor.getLong(idIndex);
                String name = cursor.getString(nameIndex);
                String date = cursor.getString(dateIndex);
                String location = cursor.getString(locationIndex);
                String organiser = cursor.getString(organiserIndex);
                String type = cursor.getString(typeIndex);
                String status = cursor.getString(statusIndex);

                // Optional fields may contain SQL NULL in existing records.
                String description = cursor.getString(descriptionIndex);
                String contactEmail = cursor.getString(contactEmailIndex);
                String contactPhone = cursor.getString(contactPhoneIndex);

                Event event = new Event(
                        id,
                        name,
                        date,
                        location,
                        organiser,
                        type,
                        status,
                        description == null ? "" : description,
                        contactEmail == null ? "" : contactEmail,
                        contactPhone == null ? "" : contactPhone
                );

                events.add(event);
            }
        }

        return events;
    }

    /**
     * Updates an existing event using its database ID.
     *
     * @param event event containing updated values and existing ID
     * @return true if a database record was updated
     */
    public boolean updateEvent(Event event) {

        if (event.getId() <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = eventToContentValues(event);

        int rowsUpdated = db.update(
                TABLE_EVENTS,
                values,
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(event.getId())}
        );

        return rowsUpdated > 0;
    }

    /**
     * Deletes an event by its database ID.
     *
     * @param eventId ID of the event to delete
     * @return true if a database record was deleted
     */
    public boolean deleteEvent(long eventId) {

        if (eventId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();

        int rowsDeleted = db.delete(
                TABLE_EVENTS,
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(eventId)}
        );

        return rowsDeleted > 0;
    }

    /**
     * Converts an Event object into values suitable for SQLite.
     * SQLite automatically generates the database ID.
     */
    private ContentValues eventToContentValues(Event event) {

        ContentValues values = new ContentValues();

        values.put(COLUMN_NAME, event.getName());
        values.put(COLUMN_DATE, event.getDate());
        values.put(COLUMN_LOCATION, event.getLocation());
        values.put(COLUMN_ORGANISER, event.getOrganiser());
        values.put(COLUMN_TYPE, event.getType());
        values.put(COLUMN_STATUS, event.getStatus());

        // New optional fields.
        values.put(COLUMN_EVENT_DESCRIPTION, event.getDescription());
        values.put(COLUMN_CONTACT_EMAIL, event.getContactEmail());
        values.put(COLUMN_CONTACT_PHONE, event.getContactPhone());

        return values;
    }
}
