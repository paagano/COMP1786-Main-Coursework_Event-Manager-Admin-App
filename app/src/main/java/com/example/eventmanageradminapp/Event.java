package com.example.eventmanageradminapp;

/**
 * Represents an event managed by the Event Manager application.
 *
 * This model supports:
 * - SQLite persistence using a unique database ID.
 * - Event status tracking.
 * - Editing and deletion of existing events.
 * - Optional event description, contact email and contact phone.
 *
 * A new event uses ID 0 until SQLite assigns its database ID.
 */
public class Event {

    private final long id;
    private final String name;
    private final String date;
    private final String location;
    private final String organiser;
    private final String type;
    private final String status;

    // Optional fields introduced for the main coursework.
    private final String description;
    private final String contactEmail;
    private final String contactPhone;

    /**
     * Creates an event with its database ID and all event details.
     * Used when retrieving existing events from SQLite.
     */
    public Event(
            long id,
            String name,
            String date,
            String location,
            String organiser,
            String type,
            String status,
            String description,
            String contactEmail,
            String contactPhone
    ) {
        this.id = id;
        this.name = name;
        this.date = date;
        this.location = location;
        this.organiser = organiser;
        this.type = type;
        this.status = status;
        this.description = description;
        this.contactEmail = contactEmail;
        this.contactPhone = contactPhone;
    }

    /**
     * Backward-compatible constructor for existing code that supplies
     * the database ID and the original Exercise 3 fields.
     */
    public Event(
            long id,
            String name,
            String date,
            String location,
            String organiser,
            String type,
            String status
    ) {
        this(
                id,
                name,
                date,
                location,
                organiser,
                type,
                status,
                "",
                "",
                ""
        );
    }

    /**
     * Creates a new event before it is inserted into SQLite.
     * SQLite will generate its database ID during insertion.
     */
    public Event(
            String name,
            String date,
            String location,
            String organiser,
            String type,
            String status,
            String description,
            String contactEmail,
            String contactPhone
    ) {
        this(
                0,
                name,
                date,
                location,
                organiser,
                type,
                status,
                description,
                contactEmail,
                contactPhone
        );
    }

    /**
     * Backward-compatible constructor for new events using
     * the original Exercise 3 fields.
     */
    public Event(
            String name,
            String date,
            String location,
            String organiser,
            String type,
            String status
    ) {
        this(
                0,
                name,
                date,
                location,
                organiser,
                type,
                status,
                "",
                "",
                ""
        );
    }

    /**
     * Creates a new event with the default status "Upcoming".
     * Retained for compatibility with existing code.
     */
    public Event(
            String name,
            String date,
            String location,
            String organiser,
            String type
    ) {
        this(
                0,
                name,
                date,
                location,
                organiser,
                type,
                "Upcoming",
                "",
                "",
                ""
        );
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDate() {
        return date;
    }

    public String getLocation() {
        return location;
    }

    public String getOrganiser() {
        return organiser;
    }

    public String getType() {
        return type;
    }

    public String getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }
}
