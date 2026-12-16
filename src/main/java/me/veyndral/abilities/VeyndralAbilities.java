package me.veyndral.abilities;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Objects;

public final class VeyndralAbilities extends JavaPlugin implements Listener {
    private NamespacedKey relicKey;
    private NamespacedKey luckKey;
    private NamespacedKey assignedKey;
    private final Random random = new Random();

    private enum Rarity {
        RARE(ChatColor.BLUE),
        EPIC(ChatColor.DARK_PURPLE),
        LEGENDARY(ChatColor.GOLD),
        MYTHIC(ChatColor.RED);

        private final ChatColor color;
        Rarity(ChatColor color) { this.color = color; }
    }

    private record Relic(String name, Rarity rarity, Material icon, String modelKey) {}

    private final List<Relic> relics = List.of(
        new Relic("Bloodbound Heart", Rarity.RARE, Material.REDSTONE, "bloodbound_heart"),
        new Relic("Voidwalker", Rarity.RARE, Material.ENDER_EYE, "voidwalker"),
        new Relic("Cinderheart", Rarity.RARE, Material.MAGMA_CREAM, "cinderheart"),
        new Relic("Umbracrown", Rarity.EPIC, Material.WITHER_SKELETON_SKULL, "umbracrown"),
        new Relic("Stormcall", Rarity.EPIC, Material.LIGHTNING_ROD, "stormcall"),
        new Relic("Verdant Oath", Rarity.EPIC, Material.EMERALD, "verdant_oath"),
        new Relic("Frostwake", Rarity.LEGENDARY, Material.PACKED_ICE, "frostwake"),
        new Relic("Tempest Core", Rarity.LEGENDARY, Material.HEART_OF_THE_SEA, "tempest_core"),
        new Relic("Dawnspire", Rarity.LEGENDARY, Material.NETHER_STAR, "dawnspire"),
        new Relic("Chronoshard", Rarity.MYTHIC, Material.AMETHYST_SHARD, "chronoshard")
    );

    @Override
    public void onEnable() {
        relicKey = new NamespacedKey(this, "relic");
        luckKey = new NamespacedKey(this, "luck");
        assignedKey = new NamespacedKey(this, "assigned");
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new AbilityManager(this), this);
        Objects.requireNonNull(getCommand("relic")).setExecutor(this);
        getLogger().info("VeyndralAbilities enabled.");
    }

    @EventHandler
    public void onFirstJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // The assigned marker prevents rerolls on every later login.
        if (player.getPersistentDataContainer().has(assignedKey, PersistentDataType.BYTE)) return;
        if (!getConfig().getBoolean("general.assign-on-first-join", true)) return;
        startRelicRoll(player);
    }

    private void startRelicRoll(Player player) {
        new BukkitRunnable() {
            private int ticks = 0;
            private final int duration = 32;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }

                List<Relic> enabled = enabledRelics();
                if (enabled.isEmpty()) {
                    cancel();
                    getLogger().severe("No relics are enabled in config.yml; roll cancelled.");
                    return;
                }
                Relic preview = enabled.get(random.nextInt(enabled.size()));
                player.sendTitle(preview.rarity().color + preview.name(),
                    ChatColor.GRAY + "Your relic is awakening...", 0, 5, 0);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f,
                    0.8f + Math.min(1.2f, ticks * 0.035f));

                ticks++;
                if (ticks >= duration) {
                    cancel();
                    int maxLuck = Math.max(0, Math.min(10000, getConfig().getInt("luck.maximum", 100)));
                    int luck = random.nextInt(maxLuck + 1);
                    player.getPersistentDataContainer().set(
                        luckKey, PersistentDataType.INTEGER, luck);
                    Relic chosen = rollRelic(luck);
                    giveRelic(player, chosen);
                    player.getPersistentDataContainer().set(
                        assignedKey, PersistentDataType.BYTE, (byte) 1);

                    player.sendMessage(ChatColor.GOLD + "Your Veyndral Luck: "
                        + ChatColor.YELLOW + "+" + luck + "%");
                    player.sendTitle(ChatColor.GOLD + "RELIC AWAKENED",
                        chosen.rarity().color + chosen.name(), 10, 70, 20);
                    player.playSound(player.getLocation(),
                        Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);

                    if (getConfig().getBoolean("general.announce-epic-or-higher", true)
                            && chosen.rarity().ordinal() >= Rarity.EPIC.ordinal()) {
                        Bukkit.broadcastMessage(ChatColor.DARK_RED + "[VEY NDRAL] "
                            + ChatColor.YELLOW + player.getName() + ChatColor.GRAY
                            + " awakened " + chosen.rarity().color + chosen.name()
                            + ChatColor.GRAY + "!");
                    }
                }
            }
        }.runTaskTimer(this, 0L, 3L);
    }

    private List<Relic> enabledRelics() {
        return relics.stream().filter(relic -> getConfig().getBoolean(
            "relics.enabled." + relic.modelKey().replace('_', '-'), true)).toList();
    }

    // One weighted roll; disabled relics and empty rarity tiers are excluded.
    private Relic rollRelic(int luck) {
        List<Relic> enabled = enabledRelics();
        if (enabled.isEmpty()) throw new IllegalStateException("No relics are enabled.");
        int configuredMaxLuck = Math.max(0, getConfig().getInt("luck.maximum", 100));
        double bonus = configuredMaxLuck == 0 ? 0.0 : Math.max(0.0, Math.min(1.0, luck / (double) configuredMaxLuck));
        double effectiveness = Math.max(0.0, getConfig().getDouble("luck.effectiveness", 1.0));
        double[] base = {
            getConfig().getDouble("rarity.weights.rare", 60.0),
            getConfig().getDouble("rarity.weights.epic", 25.0),
            getConfig().getDouble("rarity.weights.legendary", 10.0),
            getConfig().getDouble("rarity.weights.mythic", 5.0)
        };
        double[] weights = new double[4];
        for (int i = 0; i < weights.length; i++) {
            String tierName = Rarity.values()[i].name().toLowerCase(Locale.ROOT);
            double shift = getConfig().getDouble("rarity.luck-shift." + tierName, 0.0);
            weights[i] = Math.max(0.0, base[i] * (1.0 + (i < 2 ? -1.0 : 1.0) * bonus * shift * effectiveness));
            final int rarityIndex = i;
            if (enabled.stream().noneMatch(r -> r.rarity().ordinal() == rarityIndex)) weights[i] = 0.0;
        }
        double total = Arrays.stream(weights).sum();
        if (total <= 0.0) return enabled.get(random.nextInt(enabled.size()));
        double roll = random.nextDouble() * total;
        int tier = weights.length - 1;
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) { tier = i; break; }
        }
        final int selectedTier = tier;
        List<Relic> choices = enabled.stream().filter(r -> r.rarity().ordinal() == selectedTier).toList();
        return choices.isEmpty() ? enabled.get(random.nextInt(enabled.size()))
            : choices.get(random.nextInt(choices.size()));
    }

    private void giveRelic(Player player, Relic relic) {
        player.getPersistentDataContainer().set(
            relicKey, PersistentDataType.STRING, relic.name());

        ItemStack item = new ItemStack(relic.icon());
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(relic.rarity().color + "" + ChatColor.BOLD + relic.name());
        meta.setItemModel(new NamespacedKey("veyndral", "relic/" + relic.modelKey()));
        meta.setLore(RelicLore.lines(relic.name(), relic.rarity().color + relic.rarity().name(), 1, 0,
            getConfig().getInt("progression.max-level", 3),
            getConfig().getInt("progression.kills-per-level", 5),
            getConfig().getDouble("progression.ability-strength-per-level", 0.20)));
        meta.getPersistentDataContainer().set(
            relicKey, PersistentDataType.STRING, relic.name());
        item.setItemMeta(meta);

        player.getInventory().addItem(item).values().forEach(leftover ->
            player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command,
                             String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reset")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Run this command in-game as an operator.");
                return true;
            }
            if (!player.isOp()) {
                player.sendMessage(ChatColor.RED + "You need operator permission to reset a relic.");
                return true;
            }

            player.getPersistentDataContainer().remove(assignedKey);
            player.getPersistentDataContainer().remove(relicKey);
            player.getPersistentDataContainer().remove(luckKey);
            player.getPersistentDataContainer().remove(new NamespacedKey(this, "relic_level"));
            player.getPersistentDataContainer().remove(new NamespacedKey(this, "relic_kill_progress"));
            player.getPersistentDataContainer().remove(new NamespacedKey(this, "energy"));
            for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                ItemStack oldItem = player.getInventory().getItem(slot);
                if (oldItem != null && oldItem.hasItemMeta()
                        && oldItem.getItemMeta().getPersistentDataContainer().has(relicKey, PersistentDataType.STRING)) {
                    player.getInventory().setItem(slot, null);
                }
            }
            ItemStack oldOffhand = player.getInventory().getItemInOffHand();
            if (oldOffhand != null && oldOffhand.hasItemMeta()
                    && oldOffhand.getItemMeta().getPersistentDataContainer().has(relicKey, PersistentDataType.STRING)) {
                player.getInventory().setItemInOffHand(null);
            }
            player.sendMessage(ChatColor.YELLOW
                + "Your relic assignment was reset. Starting a fresh roll...");
            startRelicRoll(player);
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }

        String relicName = player.getPersistentDataContainer()
            .get(relicKey, PersistentDataType.STRING);
        int luck = player.getPersistentDataContainer()
            .getOrDefault(luckKey, PersistentDataType.INTEGER, 0);

        Inventory menu = Bukkit.createInventory(null, 27, ChatColor.DARK_RED + "Your Relic");

        ItemStack luckItem = new ItemStack(Material.GOLD_NUGGET);
        ItemMeta luckMeta = luckItem.getItemMeta();
        luckMeta.setDisplayName(ChatColor.YELLOW + "Luck: +" + luck + "%");
        luckMeta.setLore(List.of(ChatColor.GRAY + "Maximum Luck: " + getConfig().getInt("luck.maximum", 100) + "%",
            ChatColor.GRAY + "Luck affects the rarity of your first relic."));
        luckItem.setItemMeta(luckMeta);
        menu.setItem(13, luckItem);

        int energy = player.getPersistentDataContainer().getOrDefault(
            new NamespacedKey(this, "energy"), PersistentDataType.INTEGER,
            getConfig().getInt("energy.starting", 10));
        int level = player.getPersistentDataContainer().getOrDefault(
            new NamespacedKey(this, "relic_level"), PersistentDataType.INTEGER, 1);
        int progress = player.getPersistentDataContainer().getOrDefault(
            new NamespacedKey(this, "relic_kill_progress"), PersistentDataType.INTEGER, 0);

        ItemStack energyItem = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta energyMeta = energyItem.getItemMeta();
        energyMeta.setDisplayName(ChatColor.AQUA + "Energy: " + energy + "/"
            + getConfig().getInt("energy.max", 10));
        energyMeta.setLore(List.of(
            ChatColor.GRAY + "Energy is spent when using abilities.",
            ChatColor.GRAY + "Player kills: +" + getConfig().getInt("energy.gain-on-kill", 1),
            ChatColor.GRAY + "Deaths: -" + getConfig().getInt("energy.loss-on-death", 1)));
        energyItem.setItemMeta(energyMeta);
        menu.setItem(15, energyItem);

        ItemStack progressItem = new ItemStack(Material.EXPERIENCE_BOTTLE);
        ItemMeta progressMeta = progressItem.getItemMeta();
        progressMeta.setDisplayName(ChatColor.GOLD + "Relic progression");
        int configuredMaxLevel = Math.max(1, getConfig().getInt("progression.max-level", 3));
        progressMeta.setLore(level >= configuredMaxLevel
            ? List.of(ChatColor.YELLOW + "Level " + level + "/" + configuredMaxLevel,
                ChatColor.GRAY + "Your relic has reached its maximum level.")
            : List.of(ChatColor.YELLOW + "Level " + level + "/" + configuredMaxLevel,
                ChatColor.GRAY + "Progress: " + progress + "/"
                    + getConfig().getInt("progression.kills-per-level", 5) + " player kills",
                ChatColor.GRAY + "Each level increases ability strength by "
                + (getConfig().getDouble("progression.ability-strength-per-level", 0.20) * 100.0) + "%"));
        progressItem.setItemMeta(progressMeta);
        menu.setItem(22, progressItem);

        if (relicName != null) {
            relics.stream()
                .filter(candidate -> candidate.name().equals(relicName))
                .findFirst()
                .ifPresent(relic -> {
                    ItemStack icon = new ItemStack(relic.icon());
                    ItemMeta meta = icon.getItemMeta();
                    meta.setDisplayName(relic.rarity().color + relic.name());
                    meta.setItemModel(new NamespacedKey("veyndral", "relic/" + relic.modelKey()));
                    int relicLevel = player.getPersistentDataContainer().getOrDefault(
                        new NamespacedKey(this, "relic_level"), PersistentDataType.INTEGER, 1);
                    int relicProgress = player.getPersistentDataContainer().getOrDefault(
                        new NamespacedKey(this, "relic_kill_progress"), PersistentDataType.INTEGER, 0);
                    meta.setLore(RelicLore.lines(relic.name(), relic.rarity().color + relic.rarity().name(),
                        relicLevel, relicProgress,
                        getConfig().getInt("progression.max-level", 3),
                        getConfig().getInt("progression.kills-per-level", 5),
                        getConfig().getDouble("progression.ability-strength-per-level", 0.20)));
                    icon.setItemMeta(meta);
                    menu.setItem(11, icon);
                });
        } else {
            ItemStack none = new ItemStack(Material.BARRIER);
            ItemMeta meta = none.getItemMeta();
            meta.setDisplayName(ChatColor.RED + "No relic assigned yet");
            none.setItemMeta(meta);
            menu.setItem(11, none);
        }

        player.openInventory(menu);
        return true;
    }
}
