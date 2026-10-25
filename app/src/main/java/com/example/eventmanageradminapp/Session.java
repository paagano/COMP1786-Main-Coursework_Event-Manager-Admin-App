package com.example.eventmanageradminapp;

/**
 * Represents a session activity within the Event Manager application.
 *
 * Responsibilities:
 * 1. Store session details.
 * 2. Support automatically generated SQLite session IDs.
 * 3. Support optional speaker, room and description fields.
 * 4. Retain an event ID for the Event-Session relationship
 *    to be implemented in Part A(c).
 *
 * A new session has an ID of 0 until SQLite assigns its database ID.
 */
public class Session {

    // ---------------------------------------------------------------
    // SESSION FIELDS
    // ---------------------------------------------------------------

    private final long id;
    private final String name;
    private final String time;
    private final String speaker;
    private final String room;
    private final String type;
    private final String description;

    // Zero means the session has not yet been linked to an event.
    private final long eventId;

    // ---------------------------------------------------------------
    // CONSTRUCTOR
    // ---------------------------------------------------------------

    /**
     * Creates a session with its database ID and optional event link.
     *
     * @param id          SQLite-generated session ID; 0 for a new session
     * @param name        required session name
     * @param time        required session time
     * @param speaker     optional speaker name
     * @param room        optional room or venue
     * @param type        required session type
     * @param description optional session description
     * @param eventId     linked event ID; 0 if not yet linked
     */
    public Session(
            long id,
            String name,
            String time,
            String speaker,
            String room,
            String type,
            String description,
            long eventId
    ) {
        this.id = id;
        this.name = name;
        this.time = time;
        this.speaker = speaker;
        this.room = room;
        this.type = type;
        this.description = description;
        this.eventId = eventId;
    }

    // ---------------------------------------------------------------
    // CONVENIENCE CONSTRUCTOR FOR A NEW SESSION
    // ---------------------------------------------------------------

    /**
     * Creates a new, unlinked session before it is saved to SQLite.
     *
     * The database will generate its ID when the session is inserted.
     */
    public Session(
            String name,
            String time,
            String speaker,
            String room,
            String type,
            String description
    ) {
        this(
                0,
                name,
                time,
                speaker,
                room,
                type,
                description,
                0
        );
    }

    // ---------------------------------------------------------------
    // GETTERS
    // ---------------------------------------------------------------

    /**
     * Returns the unique SQLite session ID.
     */
    public long getId() {
        return id;
    }

    /**
     * Returns the session name.
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the session time.
     */
    public String getTime() {
        return time;
    }

    /**
     * Returns the optional speaker name.
     */
    public String getSpeaker() {
        return speaker;
    }

    /**
     * Returns the optional room or venue.
     */
    public String getRoom() {
        return room;
    }

    /**
     * Returns the session type.
     */
    public String getType() {
        return type;
    }

    /**
     * Returns the optional session description.
     */
    public String getDescription() {
        return description;
    }

    /**
     * Returns the linked event ID, or 0 if the session is unlinked.
     */
    public long getEventId() {
        return eventId;
    }
}
