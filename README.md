# VeyndralAbilities

Paper plugin for Minecraft 1.21.10 / Java 21.

## Player progression
- First join assigns one permanent random relic and Luck value (0–100).
- Luck changes rarity weights; it does not grant extra rolls.
- Right-click: Ability I. F: Ability II. Shift+F or Shift+right-click: Ultimate.
- Abilities use energy and cooldowns from config.yml.
- Player kills grant energy and count toward relic leveling: five kills per level, up to Level 3.
- Relic lore displays its passive, abilities, current level, and kill progress.
- /relic opens the information menu. /relic reset is operator-only and clears test progression and the old relic item.

## Resource pack
The resource pack is in resource-pack/. It supplies the ten item-model definitions referenced by the plugin. It targets Java 1.21.9–1.21.10 (format 69). Initial icons use vanilla item sprites as placeholders.

## Build
GitHub Actions builds the plugin JAR and resource pack together as the Veyndral-Release artifact.
