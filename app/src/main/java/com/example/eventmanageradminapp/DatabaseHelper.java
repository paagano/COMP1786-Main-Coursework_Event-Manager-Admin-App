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
 * 1. Create and upgrade the events and sessions tables.
 * 2. Insert, retrieve, update and delete events.
 * 3. Insert, retrieve, update and delete sessions.
 * 4. Store optional event description, contact email and contact phone.
 * 5. Link sessions to their corresponding events.
 * 6. Retrieve sessions and session counts for individual events.
 * 7. Delete associated sessions when an event is deleted.
 * 8. Preserve existing records during database upgrades.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    // Database configuration.
    private static final String DATABASE_NAME = "event_manager.db";
    private static final int DATABASE_VERSION = 3;

    // ---------------------------------------------------------------
    // EVENTS TABLE
    // ---------------------------------------------------------------

    private static final String TABLE_EVENTS = "events";

    private static final String COLUMN_ID = "id";
    private static final String COLUMN_NAME = "name";
    private static final String COLUMN_DATE = "date";
    private static final String COLUMN_LOCATION = "location";
    private static final String COLUMN_ORGANISER = "organiser";
    private static final String COLUMN_TYPE = "type";
    private static final String COLUMN_STATUS = "status";

    private static final String COLUMN_EVENT_DESCRIPTION = "event_description";
    private static final String COLUMN_CONTACT_EMAIL = "contact_email";
    private static final String COLUMN_CONTACT_PHONE = "contact_phone";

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

    // ---------------------------------------------------------------
    // SESSIONS TABLE
    // ---------------------------------------------------------------

    private static final String TABLE_SESSIONS = "sessions";

    private static final String COLUMN_SESSION_ID = "session_id";
    private static final String COLUMN_SESSION_NAME = "session_name";
    private static final String COLUMN_SESSION_TIME = "session_time";
    private static final String COLUMN_SESSION_SPEAKER = "speaker";
    private static final String COLUMN_SESSION_ROOM = "room";
    private static final String COLUMN_SESSION_TYPE = "session_type";
    private static final String COLUMN_SESSION_DESCRIPTION = "session_description";
    private static final String COLUMN_SESSION_EVENT_ID = "event_id";

    private static final String CREATE_SESSIONS_TABLE =
            "CREATE TABLE " + TABLE_SESSIONS + " (" +
                    COLUMN_SESSION_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COLUMN_SESSION_NAME + " TEXT NOT NULL, " +
                    COLUMN_SESSION_TIME + " TEXT NOT NULL, " +
                    COLUMN_SESSION_SPEAKER + " TEXT, " +
                    COLUMN_SESSION_ROOM + " TEXT, " +
                    COLUMN_SESSION_TYPE + " TEXT NOT NULL, " +
                    COLUMN_SESSION_DESCRIPTION + " TEXT, " +
                    COLUMN_SESSION_EVENT_ID + " INTEGER" +
                    ")";

    // ---------------------------------------------------------------
    // DATABASE INITIALISATION AND MIGRATION
    // ---------------------------------------------------------------

    /**
     * Opens or creates the application's SQLite database.
     */
    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    /**
     * Creates both tables when the database is first created.
     */
    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_EVENTS_TABLE);
        db.execSQL(CREATE_SESSIONS_TABLE);
    }

    /**
     * Upgrades the database while preserving existing records.
     *
     * Version 1 to 2: adds optional event fields.
     * Version 2 to 3: creates the sessions table.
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

        if (oldVersion < 3) {
            db.execSQL(CREATE_SESSIONS_TABLE);
        }
    }

    // ---------------------------------------------------------------
    // EVENT DATABASE OPERATIONS
    // ---------------------------------------------------------------

    /**
     * Inserts a new event into SQLite.
     *
     * @param event event to store
     * @return generated database ID, or -1 if insertion fails
     */
    public long insertEvent(Event event) {
        if (event == null) {
            return -1;
        }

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

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                null,
                null,
                null,
                null,
                COLUMN_ID + " DESC"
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
                Event event = new Event(
                        cursor.getLong(idIndex),
                        cursor.getString(nameIndex),
                        cursor.getString(dateIndex),
                        cursor.getString(locationIndex),
                        cursor.getString(organiserIndex),
                        cursor.getString(typeIndex),
                        cursor.getString(statusIndex),
                        nullToEmpty(cursor.getString(descriptionIndex)),
                        nullToEmpty(cursor.getString(contactEmailIndex)),
                        nullToEmpty(cursor.getString(contactPhoneIndex))
                );

                events.add(event);
            }
        }

        return events;
    }

    /**
     * Searches saved events by event name or description.
     *
     * Matching is partial and case-insensitive. An empty query returns
     * all saved events, newest first.
     *
     * @param query text entered by the user
     * @return matching events, newest first
     */
    public ArrayList<Event> searchEvents(String query) {
        return searchEvents(query, "", "");
    }

    /**
     * Searches saved events using the basic text query and optional advanced filters.
     * Name/description and organiser matching are partial and case-insensitive.
     * The date filter matches the stored DD/MM/YYYY date exactly.
     * Empty filters are ignored.
     *
     * @param query partial event name or description
     * @param date exact event date in DD/MM/YYYY format, or empty
     * @param organiser partial organiser name, or empty
     * @return matching events, newest first
     */
    public ArrayList<Event> searchEvents(
            String query,
            String date,
            String organiser
    ) {
        ArrayList<Event> matchingEvents = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        String trimmedQuery = query == null ? "" : query.trim();
        String trimmedDate = date == null ? "" : date.trim();
        String trimmedOrganiser = organiser == null ? "" : organiser.trim();

        StringBuilder selection = new StringBuilder();
        ArrayList<String> selectionArgs = new ArrayList<>();

        if (!trimmedQuery.isEmpty()) {
            selection.append("(").append(COLUMN_NAME).append(" LIKE ? COLLATE NOCASE OR ")
                    .append(COLUMN_EVENT_DESCRIPTION).append(" LIKE ? COLLATE NOCASE)");
            String pattern = "%" + trimmedQuery + "%";
            selectionArgs.add(pattern);
            selectionArgs.add(pattern);
        }

        if (!trimmedDate.isEmpty()) {
            if (selection.length() > 0) selection.append(" AND ");
            selection.append(COLUMN_DATE).append(" = ?");
            selectionArgs.add(trimmedDate);
        }

        if (!trimmedOrganiser.isEmpty()) {
            if (selection.length() > 0) selection.append(" AND ");
            selection.append(COLUMN_ORGANISER).append(" LIKE ? COLLATE NOCASE");
            selectionArgs.add("%" + trimmedOrganiser + "%");
        }

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                selection.length() == 0 ? null : selection.toString(),
                selectionArgs.isEmpty() ? null : selectionArgs.toArray(new String[0]),
                null,
                null,
                COLUMN_ID + " DESC"
        )) {
            int idIndex = cursor.getColumnIndexOrThrow(COLUMN_ID);
            int nameIndex = cursor.getColumnIndexOrThrow(COLUMN_NAME);
            int dateIndex = cursor.getColumnIndexOrThrow(COLUMN_DATE);
            int locationIndex = cursor.getColumnIndexOrThrow(COLUMN_LOCATION);
            int organiserIndex = cursor.getColumnIndexOrThrow(COLUMN_ORGANISER);
            int typeIndex = cursor.getColumnIndexOrThrow(COLUMN_TYPE);
            int statusIndex = cursor.getColumnIndexOrThrow(COLUMN_STATUS);
            int descriptionIndex = cursor.getColumnIndexOrThrow(COLUMN_EVENT_DESCRIPTION);
            int contactEmailIndex = cursor.getColumnIndexOrThrow(COLUMN_CONTACT_EMAIL);
            int contactPhoneIndex = cursor.getColumnIndexOrThrow(COLUMN_CONTACT_PHONE);

            while (cursor.moveToNext()) {
                matchingEvents.add(new Event(
                        cursor.getLong(idIndex),
                        cursor.getString(nameIndex),
                        cursor.getString(dateIndex),
                        cursor.getString(locationIndex),
                        cursor.getString(organiserIndex),
                        cursor.getString(typeIndex),
                        cursor.getString(statusIndex),
                        nullToEmpty(cursor.getString(descriptionIndex)),
                        nullToEmpty(cursor.getString(contactEmailIndex)),
                        nullToEmpty(cursor.getString(contactPhoneIndex))
                ));
            }
        }

        return matchingEvents;
    }

    /**
     * Retrieves one event using its database ID.
     *
     * This supports event selection and validation when linking sessions.
     *
     * @param eventId database ID of the event
     * @return the matching Event, or null if it does not exist
     */
    public Event getEventById(long eventId) {
        if (eventId <= 0) {
            return null;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                null,
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                null,
                "1"
        )) {
            if (cursor.moveToFirst()) {
                return new Event(
                        cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NAME)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DATE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_LOCATION)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ORGANISER)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TYPE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_STATUS)),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_EVENT_DESCRIPTION))),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_CONTACT_EMAIL))),
                        nullToEmpty(cursor.getString(
                                cursor.getColumnIndexOrThrow(COLUMN_CONTACT_PHONE)))
                );
            }
        }

        return null;
    }

    /**
     * Checks whether an event with the supplied ID exists.
     *
     * @param eventId event database ID
     * @return true if the event exists
     */
    public boolean eventExists(long eventId) {
        if (eventId <= 0) {
            return false;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_EVENTS,
                new String[]{COLUMN_ID},
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                null,
                "1"
        )) {
            return cursor.moveToFirst();
        }
    }

    /**
     * Updates an existing event using its database ID.
     *
     * @param event event containing updated values and existing ID
     * @return true if a database record was updated
     */
    public boolean updateEvent(Event event) {
        if (event == null || event.getId() <= 0) {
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
     * Deletes an event and all sessions linked to it.
     *
     * Both deletions happen in one transaction. If either operation fails,
     * SQLite rolls back the transaction so the event and its sessions are
     * not left in a partially deleted state.
     *
     * Existing unlinked sessions are not affected.
     *
     * @param eventId ID of the event to delete
     * @return true if the event and its associated sessions were deleted
     */
    public boolean deleteEvent(long eventId) {
        if (eventId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        boolean deleted = false;

        db.beginTransaction();

        try {
            // Confirm the event exists before attempting deletion.
            int eventCount = 0;

            try (Cursor cursor = db.query(
                    TABLE_EVENTS,
                    new String[]{COLUMN_ID},
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(eventId)},
                    null,
                    null,
                    null,
                    "1"
            )) {
                if (cursor.moveToFirst()) {
                    eventCount = 1;
                }
            }

            if (eventCount == 0) {
                return false;
            }

            // Delete all sessions linked to this event first.
            db.delete(
                    TABLE_SESSIONS,
                    COLUMN_SESSION_EVENT_ID + " = ?",
                    new String[]{String.valueOf(eventId)}
            );

            // Delete the event itself.
            int rowsDeleted = db.delete(
                    TABLE_EVENTS,
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(eventId)}
            );

            if (rowsDeleted == 1) {
                db.setTransactionSuccessful();
                deleted = true;
            }

        } finally {
            db.endTransaction();
        }

        return deleted;
    }

    /**
     * Converts an Event object into values suitable for SQLite.
     */
    private ContentValues eventToContentValues(Event event) {
        ContentValues values = new ContentValues();

        values.put(COLUMN_NAME, event.getName());
        values.put(COLUMN_DATE, event.getDate());
        values.put(COLUMN_LOCATION, event.getLocation());
        values.put(COLUMN_ORGANISER, event.getOrganiser());
        values.put(COLUMN_TYPE, event.getType());
        values.put(COLUMN_STATUS, event.getStatus());

        values.put(COLUMN_EVENT_DESCRIPTION, event.getDescription());
        values.put(COLUMN_CONTACT_EMAIL, event.getContactEmail());
        values.put(COLUMN_CONTACT_PHONE, event.getContactPhone());

        return values;
    }

    // ---------------------------------------------------------------
    // SESSION DATABASE OPERATIONS
    // ---------------------------------------------------------------

    /**
     * Inserts a session into SQLite.
     * SQLite generates the session ID automatically.
     *
     * If an event ID is supplied, it must refer to an existing event.
     * Event ID 0 remains allowed temporarily for existing Part B workflows.
     *
     * @param session session to store
     * @return generated session ID, or -1 if insertion fails
     */
    public long insertSession(Session session) {
        if (session == null) {
            return -1;
        }

        if (session.getEventId() < 0) {
            return -1;
        }

        if (session.getEventId() > 0 && !eventExists(session.getEventId())) {
            return -1;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = sessionToContentValues(session);

        return db.insert(TABLE_SESSIONS, null, values);
    }

    /**
     * Retrieves all saved sessions, newest first.
     *
     * @return list of sessions
     */
    public ArrayList<Session> getAllSessions() {
        ArrayList<Session> sessions = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                null,
                null,
                null,
                null,
                COLUMN_SESSION_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                sessions.add(sessionFromCursor(cursor));
            }
        }

        return sessions;
    }

    /**
     * Searches saved sessions by session name or description.
     *
     * Matching is partial and case-insensitive. A blank query returns
     * all sessions, newest first.
     *
     * @param query text entered by the user
     * @return matching sessions, newest first
     */
    public ArrayList<Session> searchSessions(String query) {
        ArrayList<Session> sessions = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        String trimmedQuery = query == null ? "" : query.trim();
        String selection = null;
        String[] selectionArgs = null;

        if (!trimmedQuery.isEmpty()) {
            selection = COLUMN_SESSION_NAME + " LIKE ? COLLATE NOCASE OR "
                    + COLUMN_SESSION_DESCRIPTION + " LIKE ? COLLATE NOCASE";
            String pattern = "%" + trimmedQuery + "%";
            selectionArgs = new String[]{pattern, pattern};
        }

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                selection,
                selectionArgs,
                null,
                null,
                COLUMN_SESSION_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                sessions.add(sessionFromCursor(cursor));
            }
        }

        return sessions;
    }

    /**
     * Retrieves all sessions belonging to a specific event.
     *
     * Sessions are returned newest first.
     *
     * @param eventId database ID of the parent event
     * @return sessions linked to the event, or an empty list
     */
    public ArrayList<Session> getSessionsForEvent(long eventId) {
        ArrayList<Session> sessions = new ArrayList<>();

        if (eventId <= 0) {
            return sessions;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                COLUMN_SESSION_EVENT_ID + " = ?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                COLUMN_SESSION_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                sessions.add(sessionFromCursor(cursor));
            }
        }

        return sessions;
    }

    /**
     * Counts the sessions linked to a specific event.
     *
     * @param eventId database ID of the parent event
     * @return number of sessions linked to the event
     */
    public int getSessionCountForEvent(long eventId) {
        if (eventId <= 0) {
            return 0;
        }

        SQLiteDatabase db = getReadableDatabase();

        String sql = "SELECT COUNT(*) FROM " + TABLE_SESSIONS +
                " WHERE " + COLUMN_SESSION_EVENT_ID + " = ?";

        try (Cursor cursor = db.rawQuery(
                sql,
                new String[]{String.valueOf(eventId)}
        )) {
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }

        return 0;
    }

    /**
     * Retrieves one session by its generated database ID.
     *
     * @param sessionId database ID of the session
     * @return the matching Session, or null if not found
     */
    public Session getSessionById(long sessionId) {
        if (sessionId <= 0) {
            return null;
        }

        SQLiteDatabase db = getReadableDatabase();

        try (Cursor cursor = db.query(
                TABLE_SESSIONS,
                null,
                COLUMN_SESSION_ID + " = ?",
                new String[]{String.valueOf(sessionId)},
                null,
                null,
                null,
                "1"
        )) {
            if (cursor.moveToFirst()) {
                return sessionFromCursor(cursor);
            }
        }

        return null;
    }

    /**
     * Updates an existing session using its generated ID.
     *
     * If an event ID is supplied, it must refer to an existing event.
     *
     * @param session session containing updated values and ID
     * @return true if a database record was updated
     */
    public boolean updateSession(Session session) {
        if (session == null
                || session.getId() <= 0
                || session.getEventId() < 0) {
            return false;
        }

        if (session.getEventId() > 0 && !eventExists(session.getEventId())) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = sessionToContentValues(session);

        int rowsUpdated = db.update(
                TABLE_SESSIONS,
                values,
                COLUMN_SESSION_ID + " = ?",
                new String[]{String.valueOf(session.getId())}
        );

        return rowsUpdated > 0;
    }

    /**
     * Deletes a session by its generated ID.
     *
     * @param sessionId ID of the session to delete
     * @return true if a database record was deleted
     */
    public boolean deleteSession(long sessionId) {
        if (sessionId <= 0) {
            return false;
        }

        SQLiteDatabase db = getWritableDatabase();

        int rowsDeleted = db.delete(
                TABLE_SESSIONS,
                COLUMN_SESSION_ID + " = ?",
                new String[]{String.valueOf(sessionId)}
        );

        return rowsDeleted > 0;
    }

    /**
     * Converts a database cursor row into a Session object.
     */
    private Session sessionFromCursor(Cursor cursor) {

        int eventIdIndex =
                cursor.getColumnIndexOrThrow(COLUMN_SESSION_EVENT_ID);

        long eventId = cursor.isNull(eventIdIndex)
                ? 0
                : cursor.getLong(eventIdIndex);

        return new Session(
                cursor.getLong(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_ID)),
                cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_NAME)),
                cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_TIME)),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_SPEAKER))),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_ROOM))),
                cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_TYPE)),
                nullToEmpty(cursor.getString(
                        cursor.getColumnIndexOrThrow(COLUMN_SESSION_DESCRIPTION))),
                eventId
        );
    }

    /**
     * Converts a Session object into values suitable for SQLite.
     * The session ID is generated by SQLite and is not inserted manually.
     */
    private ContentValues sessionToContentValues(Session session) {
        ContentValues values = new ContentValues();

        values.put(COLUMN_SESSION_NAME, session.getName());
        values.put(COLUMN_SESSION_TIME, session.getTime());
        values.put(COLUMN_SESSION_SPEAKER, session.getSpeaker());
        values.put(COLUMN_SESSION_ROOM, session.getRoom());
        values.put(COLUMN_SESSION_TYPE, session.getType());
        values.put(COLUMN_SESSION_DESCRIPTION, session.getDescription());

        if (session.getEventId() > 0) {
            values.put(COLUMN_SESSION_EVENT_ID, session.getEventId());
        } else {
            values.putNull(COLUMN_SESSION_EVENT_ID);
        }

        return values;
    }

    // ---------------------------------------------------------------
    // SHARED HELPER
    // ---------------------------------------------------------------

    /**
     * Converts SQL NULL optional values into empty strings for the UI.
     */
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
