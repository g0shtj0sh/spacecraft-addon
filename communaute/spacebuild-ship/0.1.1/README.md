# SpaceBuilder : code source

Addon Fabric pour **SpaceCraft 0.2.0** (Minecraft 26.2, Java 25) : le Crafteur de vaisseaux.

## Où changer quoi
- `CrafterBlocks.java` : la liste de matériaux du Crafteur et son temps de fabrication.
- `ShipCrafterBlockEntity.java` : la construction par étapes, l'énergie, les droits.
- `PlanScan.java` : la comparaison du plan avec le monde (matériaux, temps).
- `NearbySource.java` : quels conteneurs voisins sont utilisés.
- `client/ArmMotion.java` : les mouvements du bras. `client/ShipCrafterRenderer.java` : sa forme et le faisceau.
- `client/ShipCrafterScreen.java` : l'écran.
- `src/gametest/` : le test en jeu (`CRAFT_TEST=photo` pour les gros plans).

## Réglages
`config/spacebuilder.json` : `timeMultiplier` (1.5 par défaut) et `powerMW` (0.15).

## Compiler
Mettre `spacecraft-0.2.0.jar` dans `libs/`, puis `gradlew build`.
