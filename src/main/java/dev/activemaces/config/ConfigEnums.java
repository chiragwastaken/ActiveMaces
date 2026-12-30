package dev.activemaces.config;

/**
 * Small, GUI-friendly enums used by the configuration model.
 */
public final class ConfigEnums {
    private ConfigEnums() {
    }

    public enum UntrackedPolicy {
        REGISTER_IF_SPACE("Register if space", "Adopt untracked maces while a slot and enchant quota are free; otherwise delete."),
        DELETE("Delete", "Delete any untracked mace on sight."),
        STRIP_ENCHANTS("Strip enchants", "Strip all enchantments, then register as a plain mace if space allows."),
        IGNORE("Ignore", "Leave untracked maces completely alone (legacy / admin items).");

        public final String label;
        public final String description;

        UntrackedPolicy(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum StoragePolicy {
        INVENTORY_ONLY("Inventory Only", "Strict carry-only. No chests, ender chests, shulkers, bundles, frames, stands or mobs."),
        ENDER_CHEST_ONLY("Ender Chest Only", "Personal inventory and personal Ender Chest only. No world containers or bundles."),
        WORLD_CHESTS_ONLY("World Chests Only", "Normal, trapped and copper chests plus barrels are allowed; Ender Chests, shulkers and bundles are blocked."),
        UNRESTRICTED("Unrestricted", "Maces may be stored in every supported container."),
        CUSTOM("Custom", "Use the individual container and entity toggles below.");

        public final String label;
        public final String description;

        StoragePolicy(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum OnDeathPolicy {
        DROP("Drop", "Drop the mace at the death location."),
        KEEP("Keep", "Keep the mace through death, even if keepInventory is off."),
        DELETE_AND_FREE_SLOT("Delete & Free Slot", "Destroy the mace on death and immediately reopen its slot."),
        DIRECT_TO_KILLER("Direct to Killer", "Hand the mace straight to the killer if they have inventory space.");

        public final String label;
        public final String description;

        OnDeathPolicy(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum VoidSpiteMode {
        TRANSFER_OR_BOUNCE("Transfer or Bounce", "Transfer to the last PvP attacker within 15s, otherwise bounce to the nearest solid block."),
        BOUNCE_ONLY("Bounce Only", "Always bounce the mace safely to the nearest solid block.");

        public final String label;
        public final String description;

        VoidSpiteMode(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum InactivityAction {
        REVOKE_AND_FREE_SLOT("Revoke & Free Slot", "Lazily revoke the mace and reopen its slot."),
        DROP_AT_LAST_LOCATION("Drop at Last Location", "Drop the mace at the holder's last recorded location.");

        public final String label;
        public final String description;

        InactivityAction(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum CooldownScope {
        SMASH_ONLY("Smash Only", "Only falling smash attacks trigger the mace cooldown."),
        PVP_HITS_ONLY("PvP Hits Only", "All hits on players trigger the cooldown; PvE hits do not."),
        ALL_HITS("All Hits", "Every mace hit triggers the cooldown.");

        public final String label;
        public final String description;

        CooldownScope(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum GrindstonePolicy {
        ALLOW_AND_FREE_SLOT("Allow & Free Slot", "Allow disenchanting and immediately release the enchantment quota."),
        ALLOW_KEEP_LOCKED("Allow, Keep Locked", "Allow disenchanting, but the mace keeps its original quota claim."),
        BLOCK_ON_CLAIMED_MACES("Block Claimed Maces", "Block the grindstone whenever a tracked mace has claimed enchants.");

        public final String label;
        public final String description;

        GrindstonePolicy(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum EffectScope {
        CARRIED("Carried Anywhere", "Effects apply while the mace is anywhere in the inventory."),
        HELD("Held in Hand", "Effects apply only while the mace is in the main hand.");

        public final String label;
        public final String description;

        EffectScope(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum TrackMode {
        COMPASS("Locator Compass", "Give a tracked compass that points toward the nearest holder."),
        ACTIONBAR("ActionBar Radar", "Show direction and fuzzed coordinates on the ActionBar."),
        BOTH("Compass + ActionBar", "Use both the locator compass and the ActionBar radar.");

        public final String label;
        public final String description;

        TrackMode(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum BossBarMode {
        GLOBAL("Global", "All players see one BossBar while any Active Mace holder is online."),
        PROXIMITY("Proximity", "Players see a BossBar only near an Active Mace holder.");

        public final String label;
        public final String description;

        BossBarMode(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum BountyType {
        VAULT_MONEY("Vault Money", "Pay the killer through Vault economy (requires Vault + an economy plugin)."),
        ITEM_REWARD("Item Reward", "Give the killer a configured item reward (works with zero dependencies).");

        public final String label;
        public final String description;

        BountyType(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }

    public enum RestartMode {
        AUTO("Auto", "Replace the jar and restart automatically using the detected launch command; if the server is managed by a panel/systemd it falls back to a clean shutdown."),
        SUPERVISOR("Supervisor / Panel", "Replace the jar, then stop cleanly and let your panel, systemd or container supervisor start the server again."),
        COMMAND("Custom Command", "Always use the configured Restart Command to launch the server after the jar swap."),
        DISABLED("Disabled", "Download and stage updates only; never restart automatically. Apply manually when convenient.");

        public final String label;
        public final String description;

        RestartMode(String label, String description) {
            this.label = label;
            this.description = description;
        }
    }
}
