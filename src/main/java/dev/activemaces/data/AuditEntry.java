package dev.activemaces.data;

public final class AuditEntry {
    public long id;
    public long timestamp;
    public String eventType;
    public String actor;
    public String maceUuid;
    public String details;

    public AuditEntry(long id, long timestamp, String eventType, String actor, String maceUuid, String details) {
        this.id = id;
        this.timestamp = timestamp;
        this.eventType = eventType;
        this.actor = actor;
        this.maceUuid = maceUuid;
        this.details = details;
    }
}
