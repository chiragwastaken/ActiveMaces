package dev.activemaces.config;

public enum NotificationEvent {
    FORGED("Forged", "MACE_FORGED", "A new mace is forged or minted"),
    ENCHANT_CLAIMED("Enchant Claimed", "ENCHANT_CLAIMED", "A mace claims an enchantment quota"),
    ASCENSION_PURGE("Ascension Purge", "ASCENSION_PURGE", "Legendary maces ascend and lesser maces shatter"),
    DESTROYED("Destroyed", "MACE_DESTROYED", "A tracked mace is destroyed, expires or is revoked"),
    STOLEN_ON_KILL("Stolen on Kill", "STOLEN_ON_KILL", "A mace changes hands through a kill"),
    HOLDER_JOIN_LEAVE("Holder Join / Leave", "HOLDER_JOIN_LEAVE", "An Active Mace holder joins or leaves"),
    EXPIRED("Expired", "MACE_EXPIRED", "An inactive holder's mace expired"),
    DUPE_ALERT("Dupe Alert", "DUPE_DETECTED", "A duplicate mace UUID was detected"),
    BOUNTY_CLAIMED("Bounty Claimed", "BOUNTY_CLAIMED", "A bounty was paid for killing a mace holder");

    private final String label;
    private final String auditType;
    private final String description;

    NotificationEvent(String label, String auditType, String description) {
        this.label = label;
        this.auditType = auditType;
        this.description = description;
    }

    public String label() {
        return label;
    }

    public String auditType() {
        return auditType;
    }

    public String description() {
        return description;
    }
}
