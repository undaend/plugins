# VeyndralAbilities

Paper plugin project for the Veyndral SMP.

## Build
Targets Paper 1.21.10 and Java 21 using Gradle.

Each new player receives one random Luck value from 0 to 100 and exactly one permanent relic roll on their first join. Luck changes the rarity weights; it does not grant extra rolls. Existing players are not rerolled.

## GitHub Actions
Every push starts the **Build VeyndralAbilities** workflow. When it succeeds, download the `VeyndralAbilities` artifact from the workflow run.

## Current scope
This first version includes first-join assignment, rarity weighting, a relic item, and `/relic` to view the result. Individual relic powers and active/passive abilities are not implemented yet.
