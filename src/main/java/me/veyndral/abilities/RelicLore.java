package me.veyndral.abilities;
import org.bukkit.ChatColor;
import java.util.ArrayList;
import java.util.List;
public final class RelicLore {
 private RelicLore() {}
 public static List<String> lines(String r, String rarity, int level) {
  return lines(r, rarity, level, 0);
 }
 public static List<String> lines(String r, String rarity, int level, int kills) {
  List<String> l=new ArrayList<>();
  l.add(ChatColor.GRAY+"Veyndral Relic");
  l.add(ChatColor.GRAY+"Rarity: "+rarity);
  l.add(ChatColor.GOLD+"Level: "+level+"/3");
  l.add(ChatColor.DARK_GRAY+" ");
  l.add(ChatColor.YELLOW+"PASSIVE: "+ChatColor.GRAY+passive(r));
  l.add(ChatColor.AQUA+"RIGHT-CLICK - ABILITY I: "+ChatColor.GRAY+ability(r,1));
  l.add(ChatColor.AQUA+"F - ABILITY II: "+ChatColor.GRAY+ability(r,2));
  l.add(ChatColor.GRAY+"Your relic works in either hand for right-click abilities.");
  l.add(ChatColor.LIGHT_PURPLE+"SHIFT + F / SHIFT + RIGHT-CLICK - ULTIMATE: "+ChatColor.GRAY+ability(r,3));
  if (level < 3) {
   l.add(ChatColor.GREEN+"Level progress: "+ChatColor.GRAY+kills+"/5 player kills.");
   l.add(ChatColor.GRAY+"Next level increases ability strength by 20%.");
  } else {
   l.add(ChatColor.GOLD+"MAX LEVEL REACHED");
  }
  return l;
 }
 private static String passive(String r) {
  return switch(r.toLowerCase()) {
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
 private static String ability(String r,int n) {
  return switch(r.toLowerCase()) {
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