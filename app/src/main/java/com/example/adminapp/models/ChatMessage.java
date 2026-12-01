package com.example.adminapp.models;

public class ChatMessage {
    private String id;
    private String app;
    private String packageName;
    private String sender;
    private String message;
    private String direction; // "INCOMING" বা "OUTGOING"
    private long timestamp;

    public ChatMessage() {
        // Firebase deserialization
    }

    public ChatMessage(String id, String app, String packageName, String sender, String message, String direction, long timestamp) {
        this.id = id;
        this.app = app;
        this.packageName = packageName;
        this.sender = sender;
        this.message = message;
        this.direction = direction;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getApp() { return app != null ? app : "Unknown"; }
    public void setApp(String app) { this.app = app; }

    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }

    public String getSender() { return sender != null ? sender : "Unknown"; }
    public void setSender(String sender) { this.sender = sender; }

    public String getMessage() { return message != null ? message : ""; }
    public void setMessage(String message) { this.message = message; }

    public String getDirection() { return direction != null ? direction : "INCOMING"; }
    public void setDirection(String direction) { this.direction = direction; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public boolean isOutgoing() {
        return "OUTGOING".equalsIgnoreCase(direction);
    }
}