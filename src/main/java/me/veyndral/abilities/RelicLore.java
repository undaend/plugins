package me.veyndral.abilities;

import org.bukkit.ChatColor;
import java.util.ArrayList;
import java.util.List;

public final class RelicLore {
    private RelicLore() {}

    public static List<String> lines(String relic, String rarity, int level) {
        return lines(relic, rarity, level, 0, 3, 5, 0.20);
    }

    public static List<String> lines(String relic, String rarity, int level, int kills) {
        return lines(relic, rarity, level, kills, 3, 5, 0.20);
    }

    public static List<String> lines(String relic, String rarity, int level, int kills,
                                     int maxLevel, int killsPerLevel, double strengthPerLevel) {
        List<String> lines = new ArrayList<>();
        int safeMaxLevel = Math.max(1, maxLevel);
        int safeLevel = Math.max(1, Math.min(level, safeMaxLevel));
        int safeKillsPerLevel = Math.max(1, killsPerLevel);
        lines.add(ChatColor.GRAY + "Veyndral Relic");
        lines.add(ChatColor.GRAY + "Rarity: " + rarity);
        lines.add(ChatColor.GOLD + "Level: " + safeLevel + "/" + safeMaxLevel);
        lines.add(ChatColor.DARK_GRAY + " ");
        lines.add(ChatColor.YELLOW + "PASSIVE: " + ChatColor.GRAY + passive(relic));
        lines.add(ChatColor.AQUA + "RIGHT-CLICK - ABILITY I: " + ChatColor.GRAY + ability(relic, 1)
            + ChatColor.DARK_GREEN + " [UNLOCKED]");
        lines.add(safeLevel >= 2
            ? ChatColor.AQUA + "F - ABILITY II: " + ChatColor.GRAY + ability(relic, 2) + ChatColor.DARK_GREEN + " [UNLOCKED]"
            : ChatColor.DARK_GRAY + "F - ABILITY II: " + ChatColor.GRAY + "Unlocks at Level 2");
        lines.add(ChatColor.GRAY + "Your relic works in either hand for right-click abilities.");
        lines.add(safeLevel >= 3
            ? ChatColor.LIGHT_PURPLE + "SHIFT + F / SHIFT + RIGHT-CLICK - ULTIMATE: "
                + ChatColor.GRAY + ability(relic, 3) + ChatColor.DARK_GREEN + " [UNLOCKED]"
            : ChatColor.DARK_GRAY + "ULTIMATE: " + ChatColor.GRAY + "Unlocks at Level 3");
        if (safeLevel < safeMaxLevel) {
            double percent = Math.max(0.0, strengthPerLevel) * 100.0;
            lines.add(ChatColor.GREEN + "Level progress: " + ChatColor.GRAY
                + Math.max(0, Math.min(kills, safeKillsPerLevel - 1)) + "/" + safeKillsPerLevel
                + " player kills.");
            lines.add(ChatColor.GRAY + "Next level increases ability strength by "
                + ChatColor.YELLOW + formatPercent(percent) + ChatColor.GRAY + ".");
        } else {
            lines.add(ChatColor.GOLD + "MAX LEVEL REACHED");
        }
        return lines;
    }

    private static String formatPercent(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.000001) return String.valueOf((int) Math.rint(value)) + "%";
        return String.format(java.util.Locale.ROOT, "%.1f%%", value);
    }

    private static String passive(String r) {
        return switch(r.toLowerCase(java.util.Locale.ROOT)) {
            case "bloodbound heart" -> "Resistance below half health.";
            case "voidwalker" -> "Sneaking grants slow falling.";
            case "cinderheart" -> "Fire cannot burn you.";
            case "umbracrown" -> "Night vision during nighttime.";
            case "stormcall" -> "Speed in rain or water.";
            case "verdant oath" -> "Regeneration while standing on grass.";
            case "frostwake" -> "Freeze buildup is removed.";
            case "tempest core" -> "Jump boost while grounded.";
            case "dawnspire" -> "Absorption at low health.";
            case "chronoshard" -> "Constant haste.";
            default -> "Unknown passive.";
        };
    }

    private static String ability(String r, int n) {
        return switch(r.toLowerCase(java.util.Locale.ROOT)) {
            case "bloodbound heart" -> n==1?"Strength and regeneration.":n==2?"Damage nearby enemies and gain absorption.":"Area burst, weakness, regeneration and resistance.";
            case "voidwalker" -> n==1?"Blink forward.":n==2?"Pull nearby enemies toward you.":"Damage and slow nearby enemies, then turn invisible.";
            case "cinderheart" -> n==1?"Flame burst that ignites nearby enemies.":n==2?"Gain speed and strength, and extinguish yourself.":"Large inferno around you.";
            case "umbracrown" -> n==1?"Become invisible and faster.":n==2?"Blind nearby enemies.":"Wither and darken enemies in a wide area.";
            case "stormcall" -> n==1?"Lightning strike on the target you look at.":n==2?"Damage and launch nearby enemies.":"Lightning storm against nearby enemies.";
            case "verdant oath" -> n==1?"Regeneration and saturation.":n==2?"Give nearby players regeneration.":"Heal and protect allies; hinder nearby enemies.";
            case "frostwake" -> n==1?"Chill and slow nearby enemies.":n==2?"Damage and slow enemies; gain resistance.":"Freeze and damage enemies in a wide area.";
            case "tempest core" -> n==1?"Launch yourself forward.":n==2?"Blast nearby enemies away.":"Powerful storm knockback.";
            case "dawnspire" -> n==1?"Heal yourself and gain absorption.":n==2?"Heal nearby players.":"Heal and protect allies; damage nearby foes.";
            case "chronoshard" -> n==1?"Gain speed and haste.":n==2?"Slow nearby enemies.":"Greatly slow enemies and empower yourself.";
            default -> "Unknown ability.";
        };
    }
}