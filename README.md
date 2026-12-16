# VeyndralAbilities

Paper plugin for Minecraft Java 26.3 / Java 25.

## Player progression
- First join assigns one permanent random relic and Luck value (0–100).
- Luck changes rarity weights; it does not grant extra rolls.
- Right-click: Ability I. F: Ability II. Shift+F or Shift+right-click: Ultimate.
- Abilities use energy and cooldowns from config.yml.
- Player kills grant energy and count toward relic leveling: five kills per level, up to Level 3.
- Relic lore displays its passive, abilities, current level, and kill progress.
- /relic opens the information menu. /relic reset is operator-only.

## Resource packs and Geyser
- Java pack: resource-pack/ (format 97.1).
- Bedrock pack: bedrock-pack/ (.mcpack), for Geyser custom items.
- Geyser mappings: geyser-mappings/veyndral-items.json.
- Bedrock icons are temporary shared gem placeholders; Java icons still use their Java models.

Set enable-custom-content to true in Geyser config.yml. Copy the mapping JSON into Geyser's custom_mappings folder and the Bedrock pack into Geyser's packs folder, then restart Geyser/server. See geyser-mappings/README.txt.
