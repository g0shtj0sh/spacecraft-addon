# SpaceCrash : code source

Addon Fabric pour **SpaceCraft 0.3.0** (Minecraft 26.2, Java 25) : des épaves fixes sur Terre et dans l'espace.

## Où changer quoi
- `src/main/java/fr/spacecrash/wreck/Designs.java` : les 10 modèles d'épaves (chasseur, navette, cargo, station, débris, sonde, capsule, foreuse, corvette, avant-poste).
- `src/main/java/fr/spacecrash/wreck/Damage.java` : les trous, la coque cassée en deux, les blocs endommagés.
- `src/main/java/fr/spacecrash/wreck/WreckPlacer.java` : la pose (cratère, sillon, fumée, débris, usure, butin).
- `src/main/java/fr/spacecrash/WreckSites.java` : où et à quelle fréquence les épaves apparaissent (taille des cases, chances, poids de chaque modèle).
- `src/main/java/fr/spacecrash/SpaceCrash.java` : les commandes `/spacecrash spawn` et `/spacecrash locate`.
- `src/main/resources/data/spacecrash/loot_table/wreck/` : les 6 tables de butin.
- `src/gametest/` : le test qui joue une vraie partie (solo, serveur dédié, photos).

## Compiler
1. Mettre `spacecraft-0.3.0.jar` dans `libs/`.
2. Lancer `gradlew build` : le jar arrive dans `build/libs/`.

Tests en jeu : `gradlew runClientGameTest` (variable `CRASH_TEST=multi` pour le serveur dédié, `CRASH_TEST=photo` pour les images).
Le test multijoueur écrit `eula=true` dans son dossier de test : ne le lancez que si vous acceptez l'EULA de Mojang.
