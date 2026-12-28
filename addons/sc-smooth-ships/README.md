# SC Smooth Ships

*Addon non officiel pour SpaceCraft. English below.*

SC Smooth Ships garde les vaisseaux dans la carte graphique au lieu de les recalculer à chaque image. **Près d'un gros vaisseau, à bord ou devant, tu gagnes beaucoup d'images par seconde**, et l'image reste la même.

## Ce que ça change
Sur un seul PC : RTX 5060 Ti 16 Go, i5-12400F, 32 Go, écran 1440p, SpaceCraft 0.4.1, seul en local, sans shader, avec Distant Horizons et les mods de notre pack. Vaisseau : un Caterpillar de 15 709 blocs, sauf les deux dernières lignes. Images par seconde :

| Scène | Sans | Avec |
|---|---|---|
| 1 vaisseau, dehors | 18 | 160 |
| 1 vaisseau, dans la soute | 24 | 179 |
| 3 vaisseaux, dehors | 7 | 111 |
| 3 vaisseaux, dans la soute | 10 | 122 |
| 6 vaisseaux, dehors | 4 | 80 |
| 6 vaisseaux, dans la soute | 6 | 93 |
| 1 X-wing, bien plus petit | 122 | 190 |
| 5 X-wing | 51 | 167 |

Chez toi les chiffres seront différents. Avec un petit vaisseau, ou loin des vaisseaux, le gain est plus faible ou nul.

## Installation
Mets le .jar dans ton dossier `mods`, avec Fabric API et SpaceCraft 0.4.1. **Chez le joueur seulement** : rien à installer sur le serveur.

Il marche tout seul. Pour le couper ou le rallumer : options vidéo de Sodium, page « Vaisseaux », ou une touche à choisir dans les options, catégorie SpaceCraft.

## À savoir
- **Avec un shader allumé, le mod ne fait rien** : les vaisseaux sont dessinés comme d'habitude.
- **Les vitres des vaisseaux** sont toujours dessinées par SpaceCraft : pas de gain sur elles.
- Il utilise de la mémoire de la carte graphique : 53 Mo pour un gros vaisseau, 317 Mo pour six.
- Au premier regard sur plusieurs gros vaisseaux, une image peut durer un tiers de seconde.
- Si SpaceCraft change sa façon de dessiner les vaisseaux, ou en cas d'erreur, le mod se coupe seul jusqu'au redémarrage du jeu.
- Essayé en local, et sur un serveur avec un seul joueur : l'image est la même avec et sans le mod.
- Essayé avec les shaders Photon et BSL, allumés puis éteints en pleine partie : le mod se met de côté, puis reprend.
- Pas encore essayé avec un deuxième joueur, ni sur une carte AMD ou Intel.

**Lien avec SpaceCraft** : le mod appelle la fonction de SpaceCraft qui écrit les blocs d'un vaisseau et lit une de ses valeurs internes, l'ombrage des faces. Pour garder la même image, il applique la même règle de lumière, réécrite par nous. Il ne contient aucune copie du code de SpaceCraft.

**Serveur officiel de SpaceCraft** : nous n'avons pas d'accord pour ce mod, ne l'utilise pas là-bas.

Merci à Oxilac pour SpaceCraft. Code ouvert, licence MIT.

---

# English

*Unofficial addon for SpaceCraft.*

SC Smooth Ships keeps ships in the graphics card instead of rebuilding them every frame. **Near a big ship, on board or in front of it, you get many more frames per second**, and the picture stays the same.

## What it changes
On a single PC: RTX 5060 Ti 16 GB, i5-12400F, 32 GB, 1440p screen, SpaceCraft 0.4.1, single player, no shader, with Distant Horizons and the mods of our pack. Ship: a Caterpillar of 15,709 blocks, except in the last two rows. Frames per second:

| Scene | Without | With |
|---|---|---|
| 1 ship, outside | 18 | 160 |
| 1 ship, in the cargo bay | 24 | 179 |
| 3 ships, outside | 7 | 111 |
| 3 ships, in the cargo bay | 10 | 122 |
| 6 ships, outside | 4 | 80 |
| 6 ships, in the cargo bay | 6 | 93 |
| 1 X-wing, much smaller | 122 | 190 |
| 5 X-wings | 51 | 167 |

Your numbers will differ. With a small ship, or far from any ship, the gain is smaller or zero.

## Installation
Put the .jar in your `mods` folder, with Fabric API and SpaceCraft 0.4.1. **Client only**: nothing to install on the server.

It works on its own. To turn it off or on: Sodium video settings, "Ships" page, or a key of your choice in the controls, SpaceCraft category.

## Good to know
- **With a shader on, the mod does nothing**: ships are drawn as usual.
- **Ship windows** are still drawn by SpaceCraft: no gain on them.
- It uses graphics card memory: 53 MB for one big ship, 317 MB for six.
- The first time several big ships come into view, one frame can take a third of a second.
- If SpaceCraft changes the way it draws ships, or if something goes wrong, the mod turns itself off until the game restarts.
- Tested in single player, and on a server with one player: the picture is the same with and without the mod.
- Tested with the Photon and BSL shaders, turned on and off while playing: the mod steps aside, then resumes.
- Not tested yet with a second player, nor on an AMD or Intel graphics card.

**Link with SpaceCraft**: the mod calls the SpaceCraft function that writes the blocks of a ship and reads one of its internal values, face shading. To keep the same picture, it applies the same lighting rule, rewritten by us. It contains no copy of SpaceCraft code.

**Official SpaceCraft server**: we have no permission for this mod there, so do not use it on that server.

Thanks to Oxilac for SpaceCraft. Open source, MIT license.

## Compiler
Pas de Gradle : `build.sh` appelle directement `javac`. Il faut Java 25, `zip`, et un dossier `libs/` à côté de `build.sh`, avec les jars ci-dessous. Ils servent à compiler seulement : ils ne sont ni dans le mod, ni ici.
- Minecraft 26.2 (client) et ses bibliothèques, Fabric Loader, Sponge Mixin, ASM et les modules de Fabric API : `outils/recuperer-libs.sh`, à la racine du dépôt, les télécharge depuis Mojang et Fabric.
- LWJGL 3.4.1 : https://repo1.maven.org/maven2/org/lwjgl
- Sodium 0.9.2 et Iris 1.11.4 pour Minecraft 26.2 : https://modrinth.com
- SpaceCraft 0.4.1 : copie son jar depuis ton dossier `mods`.

Puis `bash build.sh`, qui crée `sc-smooth-ships-0.1.1.jar`.
