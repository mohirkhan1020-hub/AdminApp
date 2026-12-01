package com.example.adminapp.models;

public class CallLogItem {
    private String id;
    private String number;
    private String name;
    private String type; // "INCOMING", "OUTGOING", "MISSED", "BLOCKED"
    private long durationSeconds;
    private long timestamp;

    public CallLogItem() {}

    public CallLogItem(String id, String number, String name, String type, long durationSeconds, long timestamp) {
        this.id = id;
        this.number = number;
        this.name = name;
        this.type = type;
        this.durationSeconds = durationSeconds;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getNumber() { return number != null ? number : ""; }
    public void setNumber(String number) { this.number = number; }

    public String getName() { return name != null ? name : "Unknown"; }
    public void setName(String name) { this.name = name; }

    public String getType() { return type != null ? type : "INCOMING"; }
    public void setType(String type) { this.type = type; }

    public long getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(long durationSeconds) { this.durationSeconds = durationSeconds; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
}
