package me.veyndral.abilities;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class AbilityManager implements Listener {
    private final int maxEnergy;
    private final int killEnergy;
    private final int deathEnergy;
    private final VeyndralAbilities plugin;
    private final NamespacedKey relicKey;
    private final NamespacedKey energyKey;
    private final NamespacedKey levelKey;
    private final NamespacedKey killProgressKey;
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastPassive = new ConcurrentHashMap<>();
    private final Map<UUID, ItemStack> pendingSoulboundRelics = new ConcurrentHashMap<>();

    public AbilityManager(VeyndralAbilities plugin) {
        this.plugin = plugin;
        this.maxEnergy = plugin.getConfig().getInt("energy.max", 10);
        this.killEnergy = plugin.getConfig().getInt("energy.gain-on-kill", 1);
        this.deathEnergy = plugin.getConfig().getInt("energy.loss-on-death", 1);
        this.relicKey = new NamespacedKey(plugin, "relic");
        this.energyKey = new NamespacedKey(plugin, "energy");
        this.levelKey = new NamespacedKey(plugin, "relic_level");
        this.killProgressKey = new NamespacedKey(plugin, "relic_kill_progress");
        new BukkitRunnable() {
            @Override public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    String relic = getRelic(player);
                    if (relic == null) continue;
                    int energy = getEnergy(player);
                    if (energy > maxEnergy) setEnergy(player, maxEnergy);
                    applyPassive(player, relic);
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    @EventHandler
    public void onSoulboundRespawn(PlayerRespawnEvent event) {
        ItemStack relic = pendingSoulboundRelics.remove(event.getPlayer().getUniqueId());
        if (relic == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = event.getPlayer();
            if (!player.isOnline()) return;
            player.getInventory().addItem(relic).values().forEach(leftover ->
                player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        });
    }

    @EventHandler
    public void onRelicJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Refresh old relic items after updates so stale tooltips regain their
        // passive, ability descriptions, level, and kill progress.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int level = player.getPersistentDataContainer().getOrDefault(
                levelKey, PersistentDataType.INTEGER, 1);
            int progress = player.getPersistentDataContainer().getOrDefault(
                killProgressKey, PersistentDataType.INTEGER, 0);
            updateRelicLore(player, level, progress);
        }, 1L);
    }

    private String getRelic(Player player) {
        return player.getPersistentDataContainer().get(relicKey, PersistentDataType.STRING);
    }

    private int getEnergy(Player player) {
        return player.getPersistentDataContainer().getOrDefault(energyKey, PersistentDataType.INTEGER, plugin.getConfig().getInt("energy.starting", 10));
    }

    private void setEnergy(Player player, int value) {
        player.getPersistentDataContainer().set(energyKey, PersistentDataType.INTEGER,
            Math.max(0, Math.min(maxEnergy, value)));
    }

    private boolean isRelicItem(ItemStack item) {
        return item != null && item.hasItemMeta()
            && item.getItemMeta().getPersistentDataContainer().has(relicKey, PersistentDataType.STRING);
    }

    private String itemRelic(ItemStack item) {
        if (!isRelicItem(item)) return null;
        return item.getItemMeta().getPersistentDataContainer().get(relicKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        // Handle the main-hand interaction once. If the relic is in the offhand,
        // the main-hand click still activates it instead of silently doing nothing.
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!isRelicItem(item)) {
            item = player.getInventory().getItemInOffHand();
        }
        if (!isRelicItem(item)) return;

        String relic = itemRelic(item);
        if (relic == null || !relic.equals(getRelic(player))) return;

        event.setCancelled(true);
        activate(player, relic, player.isSneaking() ? "ultimate" : "ability1");
    }

    private void activate(Player p, String relic, String slot) {
        int energy = getEnergy(p);
        int cost = plugin.getConfig().getInt("energy.costs." + slot, slot.equals("ultimate") ? 10 : slot.equals("ability2") ? 4 : 2);
        if (energy < cost) {
            p.sendMessage(ChatColor.RED + "Not enough energy. " + energy + "/" + maxEnergy);
            return;
        }
        String key = relic.toLowerCase(Locale.ROOT).replace(" ", "_") + ":" + slot;
        long now = System.currentTimeMillis();
        long ready = cooldowns.getOrDefault(p.getUniqueId(), Map.of()).getOrDefault(key, 0L);
        if (ready > now) {
            p.sendMessage(ChatColor.GRAY + "Ability cooldown: " + ((ready - now + 999) / 1000) + "s");
            return;
        }

        int level = p.getPersistentDataContainer().getOrDefault(levelKey, PersistentDataType.INTEGER, 1);
        double levelBonus = plugin.getConfig().getDouble("progression.ability-strength-per-level", 0.20);
        double strength = (0.35 + (energy / (double) Math.max(1, maxEnergy)) * 0.65)
            * (1.0 + (level - 1) * levelBonus)
            * plugin.getConfig().getDouble("abilities.strength-multiplier", 1.0);
        setEnergy(p, energy - cost);
        double cooldownMultiplier = Math.max(0.0, plugin.getConfig().getDouble("cooldowns.multiplier", 1.0));
        long cooldown = Math.max(0L, (long) (plugin.getConfig().getLong("cooldowns." + slot,
            slot.equals("ultimate") ? 120L : slot.equals("ability2") ? 22L : 10L)
            * cooldownMultiplier * 1000L));
        cooldowns.computeIfAbsent(p.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(key, now + cooldown);

        switch (relic.toLowerCase(Locale.ROOT)) {
            case "bloodbound heart" -> bloodbound(p, slot, strength);
            case "voidwalker" -> voidwalker(p, slot, strength);
            case "cinderheart" -> cinderheart(p, slot, strength);
            case "umbracrown" -> umbracrown(p, slot, strength);
            case "stormcall" -> stormcall(p, slot, strength);
            case "verdant oath" -> verdant(p, slot, strength);
            case "frostwake" -> frostwake(p, slot, strength);
            case "tempest core" -> tempest(p, slot, strength);
            case "dawnspire" -> dawnspire(p, slot, strength);
            case "chronoshard" -> chronoshard(p, slot, strength);
            default -> p.sendMessage(ChatColor.RED + "Unknown relic: " + relic);
        }
        p.sendMessage(ChatColor.DARK_AQUA + "Energy: " + getEnergy(p) + "/" + maxEnergy);
    }

    private List<LivingEntity> targets(Player p, double radius) {
        radius *= Math.max(0.0, plugin.getConfig().getDouble("abilities.range-multiplier", 1.0));
        double radiusSquared = radius * radius;
        return p.getNearbyEntities(radius, radius, radius).stream()
            .filter(e -> e instanceof LivingEntity && e != p)
            .map(e -> (LivingEntity) e)
            .filter(e -> e.isValid() && !e.isDead() && !(e instanceof ArmorStand))
            .filter(e -> e.getLocation().distanceSquared(p.getLocation()) <= radiusSquared)
            .toList();
    }

    private double scaledDamage(double damage) {
        return damage * Math.max(0.0, plugin.getConfig().getDouble("abilities.damage-multiplier", 1.0));
    }

    private int scaledDuration(int duration) {
        return Math.max(1, (int) (duration * Math.max(0.0,
            plugin.getConfig().getDouble("abilities.duration-multiplier", 1.0))));
    }

    private void targetEffect(LivingEntity target, PotionEffectType type, int duration, int amp) {
        target.addPotionEffect(new PotionEffect(type, scaledDuration(duration), amp));
    }

    private boolean withinRange(Player source, Player target, double baseRange) {
        double range = baseRange * Math.max(0.0,
            plugin.getConfig().getDouble("abilities.range-multiplier", 1.0));
        return source.getWorld().equals(target.getWorld())
            && source.getLocation().distanceSquared(target.getLocation()) <= range * range;
    }

    private void hitNearby(Player p, double radius, double damage, PotionEffectType effect, int duration, int amp) {
        for (LivingEntity e : targets(p, radius)) {
            e.damage(scaledDamage(damage), p);
            if (effect != null) targetEffect(e, effect, duration, amp);
        }
    }

    private void effect(Player p, PotionEffectType type, int duration, int amp) {
        p.addPotionEffect(new PotionEffect(type, scaledDuration(duration), amp, true, true, true));
    }

    private void particles(Player p, Particle particle, int count, double spread) {
        p.getWorld().spawnParticle(particle, p.getLocation().add(0, 1, 0), count, spread, spread, spread, 0.05);
    }

    private void bloodbound(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            effect(p, PotionEffectType.STRENGTH, 100, s > .7 ? 1 : 0);
            effect(p, PotionEffectType.REGENERATION, 80, 0);
            particles(p, Particle.DAMAGE_INDICATOR, 18, 1.2);
        } else if (slot.equals("ability2")) {
            hitNearby(p, 4, 4 * s, null, 0, 0);
            effect(p, PotionEffectType.ABSORPTION, 160, 1);
            particles(p, Particle.DAMAGE_INDICATOR, 35, 2);
        } else {
            hitNearby(p, 7, 8 * s, PotionEffectType.WEAKNESS, 100, 1);
            effect(p, PotionEffectType.REGENERATION, 200, 1);
            effect(p, PotionEffectType.RESISTANCE, 200, 1);
            particles(p, Particle.HEART, 70, 3);
        }
        p.sendMessage(ChatColor.RED + "Bloodbound Heart activated.");
    }

    private void voidwalker(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            Vector direction = p.getLocation().getDirection().normalize().multiply(7 * s);
            Location destination = p.getLocation().add(direction);
            destination.setY(p.getLocation().getY());
            if (destination.getBlock().isPassable() && destination.clone().add(0,1,0).getBlock().isPassable())
                p.teleport(destination);
            effect(p, PotionEffectType.SPEED, 80, 1);
            particles(p, Particle.PORTAL, 45, 1.3);
        } else if (slot.equals("ability2")) {
            for (LivingEntity e : targets(p, 9)) {
                Vector pull = p.getLocation().toVector().subtract(e.getLocation().toVector()).normalize().multiply(1.15 * s);
                e.setVelocity(pull);
            }
            particles(p, Particle.REVERSE_PORTAL, 65, 2.5);
        } else {
            hitNearby(p, 8, 7 * s, PotionEffectType.SLOWNESS, 100, 2);
            effect(p, PotionEffectType.INVISIBILITY, 100, 0);
            particles(p, Particle.PORTAL, 120, 3.5);
        }
        p.sendMessage(ChatColor.DARK_PURPLE + "Voidwalker activated.");
    }

    private void cinderheart(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            hitNearby(p, 5, 4 * s, null, 0, 0);
            for (LivingEntity e : targets(p, 5)) e.setFireTicks(scaledDuration((int)(60 * s)));
            effect(p, PotionEffectType.FIRE_RESISTANCE, 160, 0);
            particles(p, Particle.FLAME, 50, 2);
        } else if (slot.equals("ability2")) {
            p.setFireTicks(0);
            effect(p, PotionEffectType.SPEED, 100, 1);
            effect(p, PotionEffectType.STRENGTH, 100, 0);
            particles(p, Particle.LAVA, 35, 1.5);
        } else {
            hitNearby(p, 8, 9 * s, null, 0, 0);
            for (LivingEntity e : targets(p, 8)) e.setFireTicks(scaledDuration((int)(100 * s)));
            effect(p, PotionEffectType.FIRE_RESISTANCE, 300, 0);
            particles(p, Particle.FLAME, 140, 3.5);
        }
        p.sendMessage(ChatColor.GOLD + "Cinderheart activated.");
    }

    private void umbracrown(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            effect(p, PotionEffectType.INVISIBILITY, 80, 0);
            effect(p, PotionEffectType.SPEED, 100, 1);
            particles(p, Particle.SMOKE, 40, 1.5);
        } else if (slot.equals("ability2")) {
            for (LivingEntity e : targets(p, 8)) targetEffect(e, PotionEffectType.BLINDNESS, (int)(60*s), 0);
            particles(p, Particle.ASH, 70, 2.5);
        } else {
            hitNearby(p, 9, 6 * s, PotionEffectType.WITHER, 100, 0);
            for (LivingEntity e : targets(p, 9)) targetEffect(e, PotionEffectType.DARKNESS, 100, 0);
            effect(p, PotionEffectType.RESISTANCE, 180, 1);
            particles(p, Particle.SOUL, 130, 3.5);
        }
        p.sendMessage(ChatColor.DARK_GRAY + "Umbracrown activated.");
    }

    private void stormcall(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            int targetRange = Math.max(0, (int) Math.round(18 * Math.max(0.0,
                plugin.getConfig().getDouble("abilities.range-multiplier", 1.0))));
            Entity aimed = p.getTargetEntity(targetRange);
            if (aimed instanceof LivingEntity target) {
                p.getWorld().strikeLightningEffect(target.getLocation());
                target.damage(scaledDamage(5 * s), p);
            } else particles(p, Particle.ELECTRIC_SPARK, 45, 1.5);
        } else if (slot.equals("ability2")) {
            hitNearby(p, 5, 5 * s, null, 0, 0);
            for (LivingEntity e : targets(p, 5)) e.setVelocity(e.getVelocity().add(new Vector(0, 0.8*s, 0)));
            particles(p, Particle.ELECTRIC_SPARK, 75, 2);
        } else {
            for (LivingEntity e : targets(p, 10)) {
                p.getWorld().strikeLightningEffect(e.getLocation());
                e.damage(scaledDamage(8 * s), p);
            }
            effect(p, PotionEffectType.SPEED, 180, 1);
            particles(p, Particle.ELECTRIC_SPARK, 150, 4);
        }
        p.sendMessage(ChatColor.YELLOW + "Stormcall activated.");
    }

    private void verdant(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            effect(p, PotionEffectType.REGENERATION, 160, 1);
            effect(p, PotionEffectType.SATURATION, 40, 0);
            particles(p, Particle.HAPPY_VILLAGER, 45, 1.5);
        } else if (slot.equals("ability2")) {
            for (Player ally : p.getWorld().getPlayers()) {
                if (withinRange(p, ally, 10)) {
                    targetEffect(ally, PotionEffectType.REGENERATION, (int)(100*s), 0);
                }
            }
            particles(p, Particle.COMPOSTER, 80, 2.5);
        } else {
            for (Player ally : p.getWorld().getPlayers()) {
                if (withinRange(p, ally, 15)) {
                    targetEffect(ally, PotionEffectType.REGENERATION, (int)(220*s), 1);
                    targetEffect(ally, PotionEffectType.RESISTANCE, (int)(180*s), 0);
                }
            }
            hitNearby(p, 6, 5*s, PotionEffectType.SLOWNESS, 80, 0);
            particles(p, Particle.HAPPY_VILLAGER, 160, 4);
        }
        p.sendMessage(ChatColor.GREEN + "Verdant Oath activated.");
    }

    private void frostwake(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            for (LivingEntity e : targets(p, 7)) targetEffect(e, PotionEffectType.SLOWNESS, (int)(100*s), 3);
            particles(p, Particle.SNOWFLAKE, 55, 2);
        } else if (slot.equals("ability2")) {
            hitNearby(p, 5, 5*s, PotionEffectType.SLOWNESS, 120, 2);
            effect(p, PotionEffectType.RESISTANCE, 100, 0);
            particles(p, Particle.SNOWFLAKE, 75, 2);
        } else {
            hitNearby(p, 9, 8*s, PotionEffectType.SLOWNESS, 180, 4);
            for (LivingEntity e : targets(p, 9)) e.setFreezeTicks(scaledDuration(120));
            effect(p, PotionEffectType.RESISTANCE, 200, 1);
            particles(p, Particle.SNOWFLAKE, 160, 4);
        }
        p.sendMessage(ChatColor.AQUA + "Frostwake activated.");
    }

    private void tempest(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            p.setVelocity(p.getLocation().getDirection().multiply(1.5*s).setY(0.75*s));
            particles(p, Particle.CLOUD, 50, 1.3);
        } else if (slot.equals("ability2")) {
            hitNearby(p, 6, 4*s, null, 0, 0);
            for (LivingEntity e : targets(p, 6)) e.setVelocity(e.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(1.5*s).setY(0.7*s));
            particles(p, Particle.GUST, 70, 2);
        } else {
            for (LivingEntity e : targets(p, 10)) {
                e.setVelocity(e.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(2.3*s).setY(1.2*s));
                e.damage(scaledDamage(6*s), p);
            }
            effect(p, PotionEffectType.SPEED, 180, 2);
            particles(p, Particle.GUST, 130, 4);
        }
        p.sendMessage(ChatColor.WHITE + "Tempest Core activated.");
    }

    private void dawnspire(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + 4*s));
            effect(p, PotionEffectType.ABSORPTION, 120, 0);
            particles(p, Particle.END_ROD, 40, 1.3);
        } else if (slot.equals("ability2")) {
            for (Player ally : p.getWorld().getPlayers()) {
                if (withinRange(p, ally, 10))
                    ally.setHealth(Math.min(ally.getMaxHealth(), ally.getHealth() + 3*s));
            }
            particles(p, Particle.END_ROD, 65, 2.2);
        } else {
            for (Player ally : p.getWorld().getPlayers()) {
                if (withinRange(p, ally, 14)) {
                    ally.setHealth(Math.min(ally.getMaxHealth(), ally.getHealth() + 6*s));
                    ally.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 240, 1));
                    ally.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 120, 1));
                }
            }
            hitNearby(p, 7, 5*s, PotionEffectType.BLINDNESS, 60, 0);
            particles(p, Particle.END_ROD, 180, 4);
        }
        p.sendMessage(ChatColor.YELLOW + "Dawnspire activated.");
    }

    private void chronoshard(Player p, String slot, double s) {
        if (slot.equals("ability1")) {
            effect(p, PotionEffectType.SPEED, 100, 2);
            effect(p, PotionEffectType.HASTE, 100, 1);
            particles(p, Particle.REVERSE_PORTAL, 45, 1.4);
        } else if (slot.equals("ability2")) {
            for (LivingEntity e : targets(p, 8))
                targetEffect(e, PotionEffectType.SLOWNESS, (int)(100*s), 3);
            particles(p, Particle.END_ROD, 70, 2.5);
        } else {
            for (LivingEntity e : targets(p, 10)) {
                targetEffect(e, PotionEffectType.SLOWNESS, (int)(180*s), 4);
                targetEffect(e, PotionEffectType.WEAKNESS, (int)(180*s), 1);
            }
            effect(p, PotionEffectType.SPEED, 180, 2);
            effect(p, PotionEffectType.RESISTANCE, 180, 1);
            particles(p, Particle.REVERSE_PORTAL, 160, 4);
        }
        p.sendMessage(ChatColor.LIGHT_PURPLE + "Chronoshard activated.");
    }

    private void applyPassive(Player p, String relic) {
        long now = System.currentTimeMillis();
        long last = lastPassive.getOrDefault(p.getUniqueId(), 0L);
        if (now - last < 2000L) return;
        lastPassive.put(p.getUniqueId(), now);
        if (!plugin.getConfig().getBoolean("passives.enabled", true)) return;
        String passiveKey = relic.toLowerCase(Locale.ROOT).replace(' ', '-');
        if (!plugin.getConfig().getBoolean("passives.relics." + passiveKey, true)) return;
        switch (relic.toLowerCase(Locale.ROOT)) {
            case "bloodbound heart" -> { if (p.getHealth() <= p.getMaxHealth() * .5) effect(p, PotionEffectType.RESISTANCE, 60, 0); }
            case "voidwalker" -> { if (p.isSneaking()) effect(p, PotionEffectType.SLOW_FALLING, 80, 0); }
            case "cinderheart" -> effect(p, PotionEffectType.FIRE_RESISTANCE, 60, 0);
            case "umbracrown" -> { if (p.getWorld().getTime() > 13000 && p.getWorld().getTime() < 23000) effect(p, PotionEffectType.NIGHT_VISION, 100, 0); }
            case "stormcall" -> { if (p.isInWaterOrRain()) effect(p, PotionEffectType.SPEED, 60, 0); }
            case "verdant oath" -> { if (p.isOnGround() && p.getLocation().getBlock().getType().name().contains("GRASS")) effect(p, PotionEffectType.REGENERATION, 60, 0); }
            case "frostwake" -> { if (p.getFreezeTicks() > 0) p.setFreezeTicks(0); }
            case "tempest core" -> { if (p.isOnGround()) effect(p, PotionEffectType.JUMP_BOOST, 60, 0); }
            case "dawnspire" -> { if (p.getHealth() < p.getMaxHealth() * .3) effect(p, PotionEffectType.ABSORPTION, 60, 0); }
            case "chronoshard" -> effect(p, PotionEffectType.HASTE, 60, 0);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player dead = event.getEntity();
        // If the relic would normally drop on death, hold it for the owner's respawn.
        // With keep-inventory enabled it is not in the drops list, so no duplicate is made.
        if (plugin.getConfig().getBoolean("protection.soulbound-on-death", true)) {
            Iterator<ItemStack> drops = event.getDrops().iterator();
            while (drops.hasNext()) {
                ItemStack drop = drops.next();
                if (isRelicItem(drop)) {
                    pendingSoulboundRelics.put(dead.getUniqueId(), drop.clone());
                    drops.remove();
                }
            }
        }
        setEnergy(dead, Math.max(0, getEnergy(dead) - deathEnergy));
        Player killer = dead.getKiller();
        if (killer != null && !killer.getUniqueId().equals(dead.getUniqueId())) {
            int level = killer.getPersistentDataContainer().getOrDefault(levelKey, PersistentDataType.INTEGER, 1);
            int progress = killer.getPersistentDataContainer().getOrDefault(killProgressKey, PersistentDataType.INTEGER, 0);
            int maxLevel = Math.max(1, plugin.getConfig().getInt("progression.max-level", 3));
            if (getRelic(killer) != null && level < maxLevel) {
                progress++;
                int killsPerLevel = Math.max(1, plugin.getConfig().getInt("progression.kills-per-level", 5));
                if (progress >= killsPerLevel) {
                    progress = 0;
                    level = Math.min(maxLevel, level + 1);
                    killer.getPersistentDataContainer().set(levelKey, PersistentDataType.INTEGER, level);
                    killer.sendMessage(ChatColor.GOLD + "RELIC LEVEL UP! " + ChatColor.YELLOW + "Your relic is now level " + level + "/" + maxLevel + ".");
                }
                killer.getPersistentDataContainer().set(killProgressKey, PersistentDataType.INTEGER, progress);
                updateRelicLore(killer, level, progress);
            }
            setEnergy(killer, Math.min(maxEnergy, getEnergy(killer) + killEnergy));
            killer.sendMessage(ChatColor.AQUA + "+" + killEnergy + " energy for a player kill. "
                + getEnergy(killer) + "/" + maxEnergy);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (plugin.getConfig().getBoolean("protection.prevent-drop", true)
                && isRelicItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(ChatColor.RED + "Your relic cannot be dropped.");
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (ChatColor.stripColor(event.getView().getTitle()).equals("Your Relic")) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) return;

        boolean hotbarRelic = event.getHotbarButton() >= 0
            && isRelicItem(player.getInventory().getItem(event.getHotbarButton()));
        boolean hasRelic = isRelicItem(event.getCurrentItem())
            || isRelicItem(event.getCursor())
            || hotbarRelic
            || (event.getClick() == ClickType.SWAP_OFFHAND
                && isRelicItem(player.getInventory().getItemInOffHand()));
        if (!hasRelic || !plugin.getConfig().getBoolean("protection.prevent-container-transfer", true)) return;

        // Relics can be rearranged in the owner's inventory, but cannot be
        // transferred into containers, traded, shift-clicked, or hotbar-swapped out.
        if (event.isShiftClick() || event.getClickedInventory() != player.getInventory()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (plugin.getConfig().getBoolean("protection.prevent-container-transfer", true)
                && isRelicItem(event.getOldCursor())) event.setCancelled(true);
    }

    @EventHandler
    public void onHopperMove(InventoryMoveItemEvent event) {
        if (plugin.getConfig().getBoolean("protection.prevent-container-transfer", true)
                && isRelicItem(event.getItem())) event.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        ItemStack mainHand = event.getMainHandItem();
        ItemStack offhand = event.getOffHandItem();
        ItemStack relicItem = isRelicItem(mainHand) ? mainHand : isRelicItem(offhand) ? offhand : null;
        if (relicItem == null) return;
        String relic = itemRelic(relicItem);
        if (relic == null || !relic.equals(getRelic(player))) return;
        event.setCancelled(true);
        if (player.isSneaking()) activate(player, relic, "ultimate");
        else activate(player, relic, "ability2");
    }

    @EventHandler
    public void onRelicDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        String relic = getRelic(player);
        if (relic == null || !plugin.getConfig().getBoolean("passives.enabled", true)
                || !plugin.getConfig().getBoolean("passives.relics."
                    + relic.toLowerCase(Locale.ROOT).replace(' ', '-'), true)) return;
        // Small thematic passive damage bonus, scaled by stored energy.
        double scale = 0.5 + getEnergy(player) / 200.0;
        switch (relic.toLowerCase(Locale.ROOT)) {
            case "bloodbound heart", "cinderheart", "stormcall" -> event.setDamage(event.getDamage() + 0.5 * scale);
            case "frostwake", "umbracrown" -> {
                if (event.getEntity() instanceof LivingEntity target)
                    targetEffect(target, PotionEffectType.SLOWNESS, 30, 0);
            }
            default -> { }
        }
    }

    private void updateRelicLore(Player player, int level, int progress) {
        String relic = getRelic(player);
        if (relic == null) return;
        String rarity = switch (relic.toLowerCase(Locale.ROOT)) {
            case "bloodbound heart", "voidwalker", "cinderheart" -> ChatColor.BLUE + "RARE";
            case "umbracrown", "stormcall", "verdant oath" -> ChatColor.DARK_PURPLE + "EPIC";
            case "frostwake", "tempest core", "dawnspire" -> ChatColor.GOLD + "LEGENDARY";
            case "chronoshard" -> ChatColor.RED + "MYTHIC";
            default -> "UNKNOWN";
        };
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (isRelicItem(item) && relic.equals(itemRelic(item))) {
                var meta = item.getItemMeta();
                meta.setLore(RelicLore.lines(relic, rarity, level, progress,
                    plugin.getConfig().getInt("progression.max-level", 3),
                    plugin.getConfig().getInt("progression.kills-per-level", 5),
                    plugin.getConfig().getDouble("progression.ability-strength-per-level", 0.20)));
                item.setItemMeta(meta);
            }
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (isRelicItem(offhand) && relic.equals(itemRelic(offhand))) {
            var meta = offhand.getItemMeta();
            meta.setLore(RelicLore.lines(relic, rarity, level, progress,
                plugin.getConfig().getInt("progression.max-level", 3),
                plugin.getConfig().getInt("progression.kills-per-level", 5),
                plugin.getConfig().getDouble("progression.ability-strength-per-level", 0.20)));
            offhand.setItemMeta(meta);
        }
    }

    public int getEnergyFor(Player player) { return getEnergy(player); }
}
