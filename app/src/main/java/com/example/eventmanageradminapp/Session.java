package com.example.eventmanageradminapp;

/** Represents a session activity within the Event Manager application. */
public class Session {

    private final long id;
    private final String name;
    private final String time;
    private final String speaker;
    private final String room;
    private final String type;
    private final String description;
    private final long eventId;
    private final Double latitude;
    private final Double longitude;
    private final String gpsAddress;

    /** Full constructor including optional GPS details. */
    public Session(long id, String name, String time, String speaker,
                   String room, String type, String description, long eventId,
                   Double latitude, Double longitude, String gpsAddress) {
        this.id = id;
        this.name = name;
        this.time = time;
        this.speaker = speaker;
        this.room = room;
        this.type = type;
        this.description = description;
        this.eventId = eventId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.gpsAddress = gpsAddress == null ? "" : gpsAddress;
    }

    /** Backward-compatible constructor used by existing application code. */
    public Session(long id, String name, String time, String speaker,
                   String room, String type, String description, long eventId) {
        this(id, name, time, speaker, room, type, description, eventId,
                null, null, "");
    }

    /** Creates a new unlinked session before SQLite assigns its ID. */
    public Session(String name, String time, String speaker, String room,
                   String type, String description) {
        this(0, name, time, speaker, room, type, description, 0,
                null, null, "");
    }

    /** Creates a new session with GPS details and an optional parent event. */
    public Session(String name, String time, String speaker, String room,
                   String type, String description, long eventId,
                   Double latitude, Double longitude, String gpsAddress) {
        this(0, name, time, speaker, room, type, description, eventId,
                latitude, longitude, gpsAddress);
    }

    public long getId() { return id; }
    public String getName() { return name; }
    public String getTime() { return time; }
    public String getSpeaker() { return speaker; }
    public String getRoom() { return room; }
    public String getType() { return type; }
    public String getDescription() { return description; }
    public long getEventId() { return eventId; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public String getGpsAddress() { return gpsAddress; }
}
