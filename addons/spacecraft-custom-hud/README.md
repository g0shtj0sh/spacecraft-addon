# SpaceCraft Custom HUD

*Addon non officiel pour SpaceCraft.*

Règle l'interface de SpaceCraft comme tu veux : chaque panneau du HUD se déplace, s'agrandit ou se masque,
ligne par ligne, et un thème change les couleurs de toutes les interfaces du mod.

- **Côté** : client seulement (rien à installer sur le serveur).
- **Dépend de** : SpaceCraft 0.4.0 ou 0.4.1, Fabric API, Minecraft 26.2. Avec SpaceCraft 0.3.0, garde la version 0.4.1 ; avec la 0.2.0, la 0.3.1.

## Ce que ça fait
- **Mode édition** (touche **F6**, ou `/hud`) : glisser un panneau = le déplacer, molette = changer sa taille,
  clic droit = le masquer ou le réafficher.
  Un panneau peut être posé sur un autre ; recliquer au même endroit prend celui du dessous.
- Panneaux pris en charge : combinaison (SUIT), vaisseau, siège, alertes, navigation spatiale, outil de build,
  soudeuse et meuleuse, projection, panneau de boutons, barre du siège, messages d'action, GPS, réticule d'orbite,
  pilotage à distance et vue de la caméra (son viseur reste au centre).
- La taille du HUD de SpaceCraft (Options > SpaceCraft) est prise en compte.
- **Bouclier** (SpaceCraft 0.4) : son panneau suit le panneau Vaisseau, à la même taille, et se masque avec lui. Il ne se règle pas à part.
- Lignes à cocher dans les panneaux SUIT, vaisseau et siège (les suivantes remontent).
- Infos à ajouter : position XYZ, chunk, direction, vitesse, altitude, dimension, biome, heure, FPS ;
  et des panneaux « INFOS » en plus, du même style.
- **Thème** (`/hud theme`) : couleur d'accent, couleur et opacité du fond, aperçu en direct ;
  appliqué au HUD et aux écrans des blocs SpaceCraft (seules les couleurs changent).
- `/hud reset` remet tout comme à l'origine. Réglages dans le dossier `config` du jeu, un profil par compte.

La touche se change dans Options > Contrôles, catégorie SpaceCraft.

## Comment c'est fait
Rien n'est recopié de SpaceCraft : l'addon enveloppe ses éléments de HUD (API Fabric `HudElementRegistry`)
et rejoue leurs ordres de dessin à la position, à l'échelle et avec les couleurs choisies.
Toute la logique (valeurs, alertes, clignotements) reste celle de SpaceCraft.

## Compiler
Cette version se compile avec `spacecraft-0.4.0.jar` à la place de `spacecraft-0.3.0.jar` dans `libs/` (un seul des deux à la fois).
