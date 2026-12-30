package dev.activemaces.data;

public final class CustomPreset {
    public final String name;
    public final String yaml;
    public final long createdAt;
    public final long updatedAt;

    public CustomPreset(String name, String yaml, long createdAt, long updatedAt) {
        this.name = name;
        this.yaml = yaml;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
