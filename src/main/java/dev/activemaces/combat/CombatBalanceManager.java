package dev.activemaces.combat;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.CooldownScope;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deep combat balance engine: damage multipliers and caps, anti-one-shot floor, Breach cap,
 * totem overflow, fall physics, AoE knockback, shield disable, cooldowns, anti-swap windows and
 * durability rules.
 */
public final class CombatBalanceManager {

    private record FallCredit(long at, double reductionPercent) {
    }

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;
    private final CombatTagger tagger;
    private final Map<UUID, FallCredit> fallCredits = new ConcurrentHashMap<>();
    private final Map<UUID, Long> antiElytraUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> antiRiptideUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> windBurstBounces = new ConcurrentHashMap<>();
    private final Map<UUID, Long> windBurstLastBounce = new ConcurrentHashMap<>();
    private BukkitTask actionBarTask;

    public CombatBalanceManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
        this.tagger = plugin.combatTagger();
    }

    public void startTasks() {
        if (actionBarTask != null) actionBarTask.cancel();
        actionBarTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickCooldownActionBar, 10L, 10L);
    }

    public void shutdown() {
        if (actionBarTask != null) actionBarTask.cancel();
        actionBarTask = null;
    }

    private void tickCooldownActionBar() {
        ActiveMacesConfig cfg = plugin.config().get();
        if (!cfg.combat.maceCooldownActionbar || cfg.combat.maceCooldownSeconds <= 0) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.scarcity() != null && plugin.scarcity().canBypass(player)) continue;
            int ticks = player.getCooldown(Material.MACE);
            if (ticks <= 0) continue;
            // Do not overwrite a forging ritual or tracking bar for unrelated item cooldowns.
            if (plugin.recipeRitual() != null && plugin.recipeRitual().isRitualActive(player)) continue;
            player.sendActionBar(Text.parse("<gold>Mace cooldown:</gold> <yellow>" + Text.number(ticks / 20.0) + "s</yellow>"));
        }
    }

    // ------------------------------------------------------------------
    // Mace attack handling
    // ------------------------------------------------------------------

    public void handleAttack(EntityDamageByEntityEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof LivingEntity victim)) return;
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        if (weapon.getType() != Material.MACE) return;
        MaceRecord record = tracker.heldActiveMace(attacker);
        if ((record == null || !record.isActive()) && tracker.trackedUuid(weapon) == null) {
            // Just-in-time adoption for untracked /give or creative maces used before the next scan.
            tracker.scanPlayer(attacker, false);
            weapon = attacker.getInventory().getItemInMainHand();
            if (weapon.getType() != Material.MACE) return;
            record = tracker.heldActiveMace(attacker);
        }
        if (record == null || !record.isActive()) return;

        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Combat combat = cfg.combat;
        ActiveMacesConfig.Balance balance = cfg.balance;
        ActiveMacesConfig.Notifications notif = cfg.notifications;

        if (combat.disabledCombatWorlds.stream().anyMatch(world -> world.equalsIgnoreCase(attacker.getWorld().getName()))) {
            event.setCancelled(true);
            attacker.sendActionBar(Text.parse(cfg.prefix + "<red>Active Mace combat is disabled in this world.</red>"));
            return;
        }
        if (plugin.hooks() != null && !plugin.hooks().isMaceCombatAllowed(attacker, victim)) {
            event.setCancelled(true);
            attacker.sendActionBar(Text.parse(cfg.prefix + "<red>Active Mace combat is blocked in this region.</red>"));
            return;
        }

        boolean victimIsPlayer = victim instanceof Player;
        if (victimIsPlayer && combat.disablePvpDamage) {
            event.setCancelled(true);
            attacker.sendActionBar(Text.parse(cfg.prefix + "<red>Mace PvP damage is disabled.</red>"));
            return;
        }

        double fallDistance = Math.max(0.0f, attacker.getFallDistance());
        boolean smash = fallDistance >= combat.minFallDistanceForSmash;

        boolean cooldownApplies = switch (combat.maceCooldownScope) {
            case SMASH_ONLY -> smash;
            case PVP_HITS_ONLY -> victimIsPlayer;
            case ALL_HITS -> true;
        };
        boolean bypassCooldowns = plugin.scarcity() != null && plugin.scarcity().canBypass(attacker);
        if (!bypassCooldowns && combat.maceCooldownSeconds > 0 && cooldownApplies) {
            int remaining = attacker.getCooldown(Material.MACE);
            if (remaining > 0) {
                event.setCancelled(true);
                attacker.sendActionBar(Text.parse(cfg.prefix + "<red>Mace cooldown: <yellow>" + Text.number(remaining / 20.0) + "s</yellow></red>"));
                return;
            }
        }

        // Fall bonus cap: remove vanilla smash bonus above max-fall-distance-counted.
        double base = event.getDamage();
        double maxFall = Math.max(0.0, combat.maxFallDistanceCounted);
        if (fallDistance > maxFall && maxFall >= 0.0) {
            double excess = bonusAt(fallDistance) - bonusAt(Math.min(fallDistance, maxFall));
            if (excess > 0) base = Math.max(0.1, base - excess);
        }

        double multiplier = combat.baseDamageMultiplier * (victimIsPlayer ? combat.pvpDamageMultiplier : combat.pveDamageMultiplier);
        base = Math.max(0.0, base * multiplier);
        event.setDamage(base);

        // Breach armor bypass cap (approximation based on vanilla 15% armor-effectiveness reduction per level).
        if (victimIsPlayer) {
            int breachLevel = weapon.getEnchantmentLevel(Enchantment.BREACH);
            if (breachLevel > 0) {
                double vanillaBypass = Math.min(1.0, breachLevel * 0.15);
                double allowedBypass = Math.min(vanillaBypass, Math.max(0.0, combat.breachArmorBypassCapPercent) / 100.0);
                if (vanillaBypass > allowedBypass + 0.0001) {
                    double armor = 0.0;
                    Attribute armorType = dev.activemaces.util.AttributeCompat.armor();
                    AttributeInstance armorAttribute = armorType == null ? null : victim.getAttribute(armorType);
                    if (armorAttribute != null) armor = armorAttribute.getValue();
                    double armorReduction = Math.min(0.8, Math.max(0.0, armor * 0.04));
                    double denominator = 1.0 - armorReduction * (1.0 - vanillaBypass);
                    if (denominator > 0.0001) {
                        double factor = (1.0 - armorReduction * (1.0 - allowedBypass)) / denominator;
                        if (factor < 1.0) event.setDamage(event.getDamage() * factor);
                    }
                }
            }
        }

        double finalDamage = event.getFinalDamage();
        if (combat.hardMaxDamageCap > 0 && finalDamage > combat.hardMaxDamageCap && finalDamage > 0) {
            double factor = combat.hardMaxDamageCap / finalDamage;
            event.setDamage(event.getDamage() * factor);
            finalDamage = event.getFinalDamage();
        }

        // Anti-one-shot / anti-D-tap floor: never drop a player below X hearts in one hit if they were above it.
        if (victimIsPlayer && combat.leaveTargetMinHearts > 0) {
            Player target = (Player) victim;
            double floorHp = combat.leaveTargetMinHearts * 2.0;
            double health = target.getHealth();
            if (health > floorHp && finalDamage > 0) {
                double maxAllowed = health - floorHp;
                if (finalDamage > maxAllowed) {
                    double factor = maxAllowed / finalDamage;
                    event.setDamage(event.getDamage() * factor);
                    finalDamage = event.getFinalDamage();
                    if (finalDamage > maxAllowed && finalDamage > 0) {
                        event.setDamage(event.getDamage() * (maxAllowed / finalDamage) * 0.999);
                        finalDamage = event.getFinalDamage();
                    }
                }
            }
        }

        // Totem overflow cap: when a totem will pop, cap excess lethal overflow.
        if (victimIsPlayer && combat.preventTotemBypassOverflow) {
            Player target = (Player) victim;
            boolean hasTotem = target.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                    || target.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
            if (hasTotem && finalDamage >= target.getHealth() && finalDamage > 0) {
                double cap = target.getHealth() + Math.max(0.0, combat.totemOverflowCap);
                if (finalDamage > cap) {
                    event.setDamage(event.getDamage() * (cap / finalDamage));
                    finalDamage = event.getFinalDamage();
                }
            }
        }

        if (finalDamage <= 0) return;
        boolean lethal = finalDamage >= victim.getHealth();

        // Shield disable (smash attacks only, matching the configured smash-shield rule).
        if (smash && victimIsPlayer && combat.shieldDisableEnabled) {
            Player target = (Player) victim;
            ItemStack main = target.getInventory().getItemInMainHand();
            ItemStack off = target.getInventory().getItemInOffHand();
            if (target.isBlocking() && (main.getType() == Material.SHIELD || off.getType() == Material.SHIELD)) {
                target.clearActiveItem();
                int ticks = (int) Math.round(Math.max(0.0, combat.shieldDisableSeconds) * 20.0);
                if (ticks > 0) target.setCooldown(Material.SHIELD, ticks);
                target.sendActionBar(Text.parse(cfg.prefix + "<red>Your shield was smashed!</red>"));
                target.playSound(target.getLocation(), "minecraft:item.shield.break", SoundCategory.PLAYERS, 1.0f, 0.9f);
            }
        }

        // Combat tag, last attacker and anti-swap windows.
        if (victimIsPlayer) {
            tagger.recordPvp(attacker, (Player) victim, cfg.death.combatTagSeconds);
        }
        applyAntiSwapWindows(attacker, victim);

        if (smash) {
            // AoE shockwave knockback.
            if (combat.aoeKnockbackMultiplier > 0) {
                double radius = Math.max(0.5, combat.aoeKnockbackRadius);
                for (Entity nearby : victim.getWorld().getNearbyEntities(victim.getLocation(), radius, radius, radius)) {
                    if (!(nearby instanceof LivingEntity living) || living == attacker || living == victim || living.isDead()) continue;
                    Vector direction = living.getLocation().toVector().subtract(victim.getLocation().toVector());
                    direction.setY(0);
                    if (direction.lengthSquared() < 0.001) {
                        direction = attacker.getLocation().getDirection().setY(0);
                    }
                    if (direction.lengthSquared() < 0.001) continue;
                    direction.normalize().multiply(0.55 * combat.aoeKnockbackMultiplier);
                    direction.setY(Math.min(0.55, 0.28 * combat.aoeKnockbackMultiplier));
                    living.setVelocity(living.getVelocity().add(direction));
                }
            }

            // Smash VFX / SFX and lethal cosmetic lightning.
            Location hitLocation = victim.getLocation().add(0, victim.getHeight() * 0.5, 0);
            World world = victim.getWorld();
            if (notif.smashParticleEnabled && notif.smashParticleCount > 0) {
                Particle particle = parseParticle(notif.smashParticle);
                world.spawnParticle(particle, hitLocation, notif.smashParticleCount, 0.45, 0.25, 0.45, 0.08);
            }
            if (notif.smashSoundEnabled && notif.smashSound != null && !notif.smashSound.isBlank()) {
                world.playSound(hitLocation, notif.smashSound, SoundCategory.PLAYERS, 1.0f, (float) notif.smashSoundPitch);
            }
            if (lethal && notif.lethalSmashLightning) {
                world.strikeLightningEffect(victim.getLocation());
            }

            // Fall-damage credit for the attacker.
            fallCredits.put(attacker.getUniqueId(), new FallCredit(System.currentTimeMillis(), combat.fallDamageReductionOnSmashPercent));

            // Extra durability cost on smash (cost 1 == vanilla wear, values above 1 add extra wear).
            int extraWear = Math.max(0, balance.smashDurabilityCost - 1);
            if (extraWear > 0) applyExtraDurability(attacker, record, extraWear);

            // Best smash stat.
            if (finalDamage > record.maxSmashDamage) {
                record.maxSmashDamage = finalDamage;
                record.lastSeenAt = System.currentTimeMillis();
                plugin.database().saveMace(record);
                tracker.refreshOnlineItemsLater();
            }

            // Anti-Wind-Burst loop.
            int windLevel = weapon.getEnchantmentLevel(Enchantment.WIND_BURST);
            if (windLevel > 0) handleWindBurstBounce(attacker, balance, cfg);
        }

        // Native persistent cooldown (bypassed by activemaces.bypass while enabled in config).
        if (!bypassCooldowns && combat.maceCooldownSeconds > 0 && cooldownApplies) {
            int ticks = (int) Math.round(combat.maceCooldownSeconds * 20.0);
            if (ticks > 0) attacker.setCooldown(Material.MACE, ticks);
        }
    }

    private static double bonusAt(double fall) {
        if (fall <= 0) return 0;
        double first = 4.0 * Math.min(fall, 3.0);
        double second = 2.0 * Math.max(0.0, Math.min(fall - 3.0, 5.0));
        double third = 1.0 * Math.max(0.0, fall - 8.0);
        return first + second + third;
    }

    private static Particle parseParticle(String raw) {
        if (raw != null) {
            try {
                return Particle.valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('.', '_'));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return Particle.CRIT;
    }

    private void applyAntiSwapWindows(Player attacker, LivingEntity victim) {
        ActiveMacesConfig.Balance balance = plugin.config().get().balance;
        long now = System.currentTimeMillis();
        if (balance.antiElytraSwap) {
            long until = now + Math.max(0, Math.round(balance.antiElytraWindowSeconds * 1000.0));
            antiElytraUntil.put(attacker.getUniqueId(), until);
            if (victim instanceof Player target) antiElytraUntil.put(target.getUniqueId(), until);
        }
        if (balance.antiRiptideSwap) {
            long until = now + Math.max(0, Math.round(balance.antiRiptideWindowSeconds * 1000.0));
            antiRiptideUntil.put(attacker.getUniqueId(), until);
            if (victim instanceof Player target) antiRiptideUntil.put(target.getUniqueId(), until);
        }
    }

    private void applyExtraDurability(Player attacker, MaceRecord record, int extraWear) {
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        if (weapon.getType() != Material.MACE) return;
        ItemMeta meta = weapon.getItemMeta();
        if (meta == null || meta.isUnbreakable()) return;
        if (!(meta instanceof Damageable damageable)) return;
        int max = damageable.getMaxDamage();
        if (max <= 0) return;
        int updated = damageable.getDamage() + extraWear;
        if (updated >= max) {
            attacker.getInventory().setItemInMainHand(null);
            plugin.scarcity().markDestroyed(record, "durability", attacker.getName(), true);
        } else {
            damageable.setDamage(updated);
            weapon.setItemMeta(meta);
            attacker.getInventory().setItemInMainHand(weapon);
        }
    }

    private void handleWindBurstBounce(Player attacker, ActiveMacesConfig.Balance balance, ActiveMacesConfig cfg) {
        if (!balance.antiWindBurstLoop) return;
        long now = System.currentTimeMillis();
        long window = Math.max(1, Math.round(balance.antiWindBurstCooldownSeconds * 1000.0));
        Long last = windBurstLastBounce.get(attacker.getUniqueId());
        int count = last != null && now - last <= window ? windBurstBounces.getOrDefault(attacker.getUniqueId(), 0) + 1 : 1;
        windBurstLastBounce.put(attacker.getUniqueId(), now);
        if (count > balance.antiWindBurstLoopMaxBounces) {
            windBurstBounces.put(attacker.getUniqueId(), 0);
            int cooldownTicks = (int) Math.max(20, Math.round(balance.antiWindBurstCooldownSeconds * 20.0));
            attacker.setCooldown(Material.MACE, Math.max(attacker.getCooldown(Material.MACE), cooldownTicks));
            attacker.sendActionBar(Text.parse(cfg.prefix + "<red>Wind Burst loop limited — mace cooldown applied.</red>"));
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!attacker.isOnline()) return;
                Vector velocity = attacker.getVelocity();
                if (velocity.getY() > 0.25) {
                    attacker.setVelocity(velocity.setY(0.25));
                }
            });
        } else {
            windBurstBounces.put(attacker.getUniqueId(), count);
        }
    }

    // ------------------------------------------------------------------
    // Fall damage reduction after a successful smash
    // ------------------------------------------------------------------

    public void handleFallDamage(EntityDamageEvent event) {
        if (event.isCancelled()) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (!(event.getEntity() instanceof Player player)) return;
        FallCredit credit = fallCredits.remove(player.getUniqueId());
        if (credit == null) return;
        if (System.currentTimeMillis() - credit.at > 5000L) return;
        double percent = Math.max(0.0, Math.min(100.0, credit.reductionPercent));
        if (percent <= 0) return;
        if (percent >= 100.0) {
            event.setCancelled(true);
            return;
        }
        event.setDamage(event.getDamage() * (1.0 - percent / 100.0));
    }

    // ------------------------------------------------------------------
    // Anti-swap, riptide, cooldowns and durability listeners
    // ------------------------------------------------------------------

    public void handleElytraToggle(EntityToggleGlideEvent event) {
        if (!event.isGliding()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        ActiveMacesConfig cfg = plugin.config().get();
        if (!cfg.balance.antiElytraSwap) return;
        Long until = antiElytraUntil.get(player.getUniqueId());
        if (until == null) return;
        if (until <= System.currentTimeMillis()) {
            antiElytraUntil.remove(player.getUniqueId());
            return;
        }
        event.setCancelled(true);
        player.sendActionBar(Text.parse(cfg.prefix + "<red>Elytra swap is locked for " + Text.number((until - System.currentTimeMillis()) / 1000.0) + "s after mace combat.</red>"));
    }

    public void handleRiptide(PlayerRiptideEvent event) {
        Player player = event.getPlayer();
        ActiveMacesConfig cfg = plugin.config().get();
        if (!cfg.balance.antiRiptideSwap) return;
        Long until = antiRiptideUntil.get(player.getUniqueId());
        if (until == null) return;
        if (until <= System.currentTimeMillis()) {
            antiRiptideUntil.remove(player.getUniqueId());
            return;
        }
        try {
            event.getVelocity().zero();
        } catch (Exception ignored) {
        }
        // PlayerRiptideEvent became Cancellable in newer Paper builds; call it reflectively so the
        // same jar still compiles against the 1.21 baseline API.
        try {
            java.lang.reflect.Method cancel = event.getClass().getMethod("setCancelled", boolean.class);
            cancel.invoke(event, true);
        } catch (Throwable ignored) {
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) player.setVelocity(new Vector(0, Math.min(0, player.getVelocity().getY()), 0));
        });
        player.sendActionBar(Text.parse(cfg.prefix + "<red>Riptide is locked for " + Text.number((until - System.currentTimeMillis()) / 1000.0) + "s after mace combat.</red>"));
    }

    public void handleWindCharge(PlayerInteractEvent event) {
        // RIGHT_CLICK_AIR events are marked "cancelled" by Bukkit because there is no clicked block,
        // even though the item is still used; useItemInHand() is the authoritative denial flag here.
        if (event.useItemInHand() == org.bukkit.event.Event.Result.DENY) return;
        if (!event.getAction().name().startsWith("RIGHT_CLICK")) return;
        EquipmentSlot hand = event.getHand();
        if (hand == null) return;
        Player player = event.getPlayer();
        ItemStack item = hand == EquipmentSlot.OFF_HAND ? player.getInventory().getItemInOffHand() : player.getInventory().getItemInMainHand();
        if (item.getType() != Material.WIND_CHARGE) return;
        ActiveMacesConfig.Combat combat = plugin.config().get().combat;
        if (combat.windChargeCooldownSeconds <= 0) return;
        if (combat.windChargeCooldownOnlyWithMace && !tracker.isCarryingActiveMace(player)) return;
        if (plugin.scarcity() != null && plugin.scarcity().canBypass(player)) return;
        if (player.getCooldown(Material.WIND_CHARGE) > 0) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>Wind Charge cooldown: " + Text.number(player.getCooldown(Material.WIND_CHARGE) / 20.0) + "s</red>"));
            return;
        }
        int ticks = (int) Math.round(combat.windChargeCooldownSeconds * 20.0);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && ticks > 0) player.setCooldown(Material.WIND_CHARGE, ticks);
        });
    }

    public void handlePearlTeleport(PlayerTeleportEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL) return;
        Player player = event.getPlayer();
        ActiveMacesConfig cfg = plugin.config().get();
        double penalty = cfg.combat.enderPearlCooldownPenaltySeconds;
        if (penalty <= 0 || !tracker.isCarryingActiveMace(player)) return;
        if (plugin.scarcity().canBypass(player)) return;
        int ticks = (int) Math.round(penalty * 20.0);
        if (player.getCooldown(Material.ENDER_PEARL) < ticks) {
            player.setCooldown(Material.ENDER_PEARL, ticks);
        }
    }

    public void handleItemDamage(PlayerItemDamageEvent event) {
        MaceRecord record = tracker.recordForStack(event.getItem());
        if (record == null || !record.isActive()) return;
        ItemMeta meta = event.getItem().getItemMeta();
        if (plugin.config().get().balance.indestructibleMaces || (meta != null && meta.isUnbreakable())) {
            event.setCancelled(true);
        }
    }

    public void handleItemMend(PlayerItemMendEvent event) {
        MaceRecord record = tracker.recordForStack(event.getItem());
        if (record == null || !record.isActive()) return;
        if (plugin.config().get().balance.indestructibleMaces || !plugin.config().get().enchanting.allowMendingRepair) {
            event.setCancelled(true);
        }
    }

    public void handleBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (plugin.scarcity().canBypass(player)) return;
        if (!plugin.config().get().balance.disableMaceBlockBreaking) return;
        if (player.getInventory().getItemInMainHand().getType() == Material.MACE) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>Maces cannot be used to break blocks.</red>"));
        }
    }

    public void handleSwapHands(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        ActiveMacesConfig.Balance balance = plugin.config().get().balance;
        if (balance.blockOffhandMace) {
            ItemStack resultingOffhand = event.getMainHandItem();
            if (tracker.isActiveTrackedMace(resultingOffhand)) {
                event.setCancelled(true);
                player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>Active Maces cannot be placed in the offhand.</red>"));
            }
        }
    }

    public void handleOffhandDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ActiveMacesConfig.Balance balance = plugin.config().get().balance;
        if (!balance.blockOffhandMace && !balance.blockTotemOrShieldInOffhandWhileWielding) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() != null && top.getHolder().getClass().getName().startsWith("dev.activemaces.gui.")) return;
        int offhandRawSlot = top.getSize() + 40;
        boolean touchesOffhand = false;
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot == offhandRawSlot) {
                touchesOffhand = true;
                break;
            }
        }
        if (!touchesOffhand) return;
        ItemStack cursor = event.getOldCursor();
        if (balance.blockOffhandMace && tracker.isActiveTrackedMace(cursor)) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>Active Maces cannot be placed in the offhand.</red>"));
            return;
        }
        if (balance.blockTotemOrShieldInOffhandWhileWielding && tracker.isWieldingActiveMace(player)
                && (cursor.getType() == Material.TOTEM_OF_UNDYING || cursor.getType() == Material.SHIELD)) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>You cannot hold a Totem or Shield in your offhand while wielding an Active Mace.</red>"));
        }
    }

    public void handleOffhandClick(InventoryClickEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ActiveMacesConfig.Balance balance = plugin.config().get().balance;
        if (!balance.blockOffhandMace && !balance.blockTotemOrShieldInOffhandWhileWielding) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() != null && top.getHolder().getClass().getName().startsWith("dev.activemaces.gui.")) return;
        int offhandRawSlot = top.getSize() + 40;
        boolean clickedOffhand = event.getRawSlot() == offhandRawSlot;
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        ClickType click = event.getClick();

        if (balance.blockOffhandMace) {
            boolean swapsMaceIntoOffhand = (clickedOffhand && tracker.isActiveTrackedMace(cursor))
                    || (click == ClickType.SWAP_OFFHAND && tracker.isActiveTrackedMace(current));
            if (swapsMaceIntoOffhand) {
                event.setCancelled(true);
                player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>Active Maces cannot be placed in the offhand.</red>"));
                return;
            }
        }

        if (balance.blockTotemOrShieldInOffhandWhileWielding && tracker.isWieldingActiveMace(player)) {
            boolean totemOrShield = cursor.getType() == Material.TOTEM_OF_UNDYING || cursor.getType() == Material.SHIELD
                    || current.getType() == Material.TOTEM_OF_UNDYING || current.getType() == Material.SHIELD;
            if (!totemOrShield) return;
            boolean putsIntoOffhand = (clickedOffhand && (cursor.getType() == Material.TOTEM_OF_UNDYING || cursor.getType() == Material.SHIELD))
                    || (click == ClickType.SWAP_OFFHAND && (current.getType() == Material.TOTEM_OF_UNDYING || current.getType() == Material.SHIELD));
            if (putsIntoOffhand) {
                event.setCancelled(true);
                player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>You cannot hold a Totem or Shield in your offhand while wielding an Active Mace.</red>"));
            }
        }
    }

    public void handleQuit(Player player) {
        if (player == null) return;
        UUID uuid = player.getUniqueId();
        fallCredits.remove(uuid);
        antiElytraUntil.remove(uuid);
        antiRiptideUntil.remove(uuid);
        windBurstBounces.remove(uuid);
        windBurstLastBounce.remove(uuid);
        tagger.clear(uuid);
    }
}
