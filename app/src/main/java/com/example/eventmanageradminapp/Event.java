package com.example.eventmanageradminapp;

/**
 * Represents an event managed by the Event Manager application.
 * Supports SQLite persistence, event status, contact details and optional GPS data.
 */
public class Event {

    private final long id;
    private final String name;
    private final String date;
    private final String location;
    private final String organiser;
    private final String type;
    private final String status;
    private final String description;
    private final String contactEmail;
    private final String contactPhone;
    private final Double latitude;
    private final Double longitude;
    private final String gpsAddress;

    /** Full constructor including optional GPS details. */
    public Event(long id, String name, String date, String location,
                 String organiser, String type, String status,
                 String description, String contactEmail, String contactPhone,
                 Double latitude, Double longitude, String gpsAddress) {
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
        this.latitude = latitude;
        this.longitude = longitude;
        this.gpsAddress = gpsAddress == null ? "" : gpsAddress;
    }

    /** Backward-compatible constructor with all pre-GPS event fields. */
    public Event(long id, String name, String date, String location,
                 String organiser, String type, String status,
                 String description, String contactEmail, String contactPhone) {
        this(id, name, date, location, organiser, type, status,
                description, contactEmail, contactPhone, null, null, "");
    }

    /** Backward-compatible constructor for the original event fields. */
    public Event(long id, String name, String date, String location,
                 String organiser, String type, String status) {
        this(id, name, date, location, organiser, type, status,
                "", "", "", null, null, "");
    }

    /** Creates a new event before SQLite assigns its ID. */
    public Event(String name, String date, String location, String organiser,
                 String type, String status, String description,
                 String contactEmail, String contactPhone) {
        this(0, name, date, location, organiser, type, status,
                description, contactEmail, contactPhone, null, null, "");
    }

    /** Creates a new event with GPS details before SQLite assigns its ID. */
    public Event(String name, String date, String location, String organiser,
                 String type, String status, String description,
                 String contactEmail, String contactPhone,
                 Double latitude, Double longitude, String gpsAddress) {
        this(0, name, date, location, organiser, type, status,
                description, contactEmail, contactPhone, latitude, longitude, gpsAddress);
    }

    /** Backward-compatible constructor for new events using original fields. */
    public Event(String name, String date, String location, String organiser,
                 String type, String status) {
        this(0, name, date, location, organiser, type, status,
                "", "", "", null, null, "");
    }

    /** Creates a new event with the default Upcoming status. */
    public Event(String name, String date, String location, String organiser,
                 String type) {
        this(0, name, date, location, organiser, type, "Upcoming",
                "", "", "", null, null, "");
    }

    public long getId() { return id; }
    public String getName() { return name; }
    public String getDate() { return date; }
    public String getLocation() { return location; }
    public String getOrganiser() { return organiser; }
    public String getType() { return type; }
    public String getStatus() { return status; }
    public String getDescription() { return description; }
    public String getContactEmail() { return contactEmail; }
    public String getContactPhone() { return contactPhone; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public String getGpsAddress() { return gpsAddress; }
}
