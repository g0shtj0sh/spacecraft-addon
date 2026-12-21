# SpaceCraft Suit

Addon cosmétique pour SpaceCraft 0.2.0 (Fabric, Minecraft 26.2). Il ajoute un onglet « Scaphandre » dans l'inventaire.

## Ce qu'on peut faire
- Choisir chaque pièce sur des vignettes, à gauche, à droite ou des deux côtés, et porter jusqu'à 14 accessoires à la fois.
  Il y a 15 casques, dont celui de Star-Lord qui se replie façon nanotechnologie, et 12 modèles pour chaque autre partie du corps. La page défile à la molette ou avec la barre.
- Peindre avec la palette libre ou un code couleur, en mat, métal, usé ou camouflage. Écrire un nom ou un numéro.
- Lumières qui passent à l'orange puis au rouge, buée quand l'air manque, flammes du jetpack, souffle de la visière.
- Vol au jetpack animé, avec ou sans scaphandre : le corps penche dans le sens du mouvement, se balance en vol stationnaire, jambes et bras bougent. Réglages dans `JetpackPose.java`.
- Garder 12 tenues dans « Mes tenues ». Elles sont dans `config/spacecraft_suit_outfits.json`.
- Porte-scaphandre : clic droit pour exposer sa tenue, puis pour enfiler celle qui est exposée. Accroupi + clic droit pour la remplacer.
  Fabrication : une porte-armure au centre, une vitre au-dessus, 7 lingots de fer autour.

## Installer
Mettre `spacecraft-suit-0.6.1.jar` dans le dossier `mods`, à côté de SpaceCraft et de Fabric API.
En multijoueur, il faut l'addon en version 0.6.1 sur le serveur et chez chaque joueur qui veut voir les scaphandres.

## Construire
Copier `spacecraft-0.2.0.jar` dans `libs/`, puis `./gradlew build`. Le jar sort dans `build/libs/`.
`./gradlew runClientGameTest` joue une partie de test et range ses captures dans `build/run/clientGameTest/screenshots/`.

## Où changer quoi
- Modèles 3D : `SuitModels.java` et `SuitSeries.java`, `StarLord.java` (son repli : `NanoFold.java`) (et le nombre de modèles dans `SuitSlot.java`, les noms dans `lang/`)
- Finitions : `SuitAtlas.java`
- Couleurs toutes prêtes : `PRESETS` dans `ColorPicker.java`
- Lumières, buée, flammes et marquage : `SuitRender.java`
- Armure, élytres et cape masquées : `AvatarRendererMixin.java`

SpaceCraft appartient à Oxilac : son code n'est pas inclus ici. Lui demander avant de publier cet addon.
