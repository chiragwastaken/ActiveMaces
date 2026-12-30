package dev.activemaces.data;

public enum MaceState {
    ACTIVE,
    REVOKED,
    DESTROYED,
    EXPIRED;

    public boolean isUsable() {
        return this == ACTIVE;
    }
}
