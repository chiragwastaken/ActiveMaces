package dev.activemaces.storage;

public enum ContainerKind {
    ENDER_CHEST("Ender Chest", "ender-chests"),
    SHULKER_BOX("Shulker Boxes", "shulker-boxes"),
    BUNDLE("Bundles", "bundles"),
    CHEST("Chests", "chests"),
    TRAPPED_CHEST("Trapped Chests", "trapped-chests"),
    COPPER_CHEST("Copper Chests", "copper-chests"),
    BARREL("Barrels", "barrels"),
    HOPPER("Hoppers", "hoppers"),
    DROPPER_DISPENSER("Droppers & Dispensers", "droppers-dispensers"),
    AUTO_CRAFTER("Auto-Crafters", "auto-crafters"),
    ITEM_FRAME("Item Frames", "item-frames"),
    ARMOR_STAND("Armor Stands", "armor-stands"),
    DECORATED_POT("Decorated Pots", "decorated-pots"),
    WOODEN_SHELF("Wooden Shelves (1.21.9+)", "wooden-shelves"),
    MINECART("Chest / Hopper Minecarts", "minecarts"),
    CHEST_BOAT("Chest Boats", "chest-boats"),
    DONKEY_MULE_LLAMA("Donkey / Mule / Llama", "donkey-mule-llama"),
    ANVIL("Anvil", null),
    ENCHANTING_TABLE("Enchanting Table", null),
    GRINDSTONE("Grindstone", null),
    SMITHING_TABLE("Smithing Table", null),
    NONE("None", null);

    private final String label;
    private final String configKey;

    ContainerKind(String label, String configKey) {
        this.label = label;
        this.configKey = configKey;
    }

    public String label() {
        return label;
    }

    public String configKey() {
        return configKey;
    }

    public boolean isWorkstation() {
        return this == ANVIL || this == ENCHANTING_TABLE || this == GRINDSTONE || this == SMITHING_TABLE;
    }

    public boolean isStorage() {
        return configKey != null && this != NONE && !isWorkstation();
    }

    public boolean isContainerOrStorage() {
        return isStorage() || isWorkstation();
    }
}
