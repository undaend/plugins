# VeyndralAbilities

Paper plugin for Minecraft Java 26.3 / Java 25.

## Player progression
- First join assigns one permanent random relic and Luck value (0–100).
- Luck changes rarity weights; it does not grant extra rolls.
- Right-click: Ability I. F: Ability II. Shift+F or Shift+right-click: Ultimate.
- Abilities use energy and cooldowns from config.yml.
- Player kills grant energy and count toward relic leveling: five kills per level, up to Level 3.
- Relic lore displays its passive, abilities, current level, and kill progress.
- /relic opens the information menu. /relic reset is operator-only and clears test progression and the old relic item.

## Java resource pack
The resource pack is in resource-pack/. It supplies all ten item-model definitions used by the plugin and targets Java 26.3 (resource pack format 97.1). The icons currently use vanilla item sprites as placeholders, not original custom artwork.

## Bedrock / Geyser
The Java pack does not automatically work on Bedrock. Bedrock custom-item support needs matching Geyser custom-item mappings and a Bedrock pack; this is not included in the Java pack.

## Build
GitHub Actions builds the Paper 26.3 plugin JAR and Java resource pack together as the Veyndral-26.3-Release artifact.
