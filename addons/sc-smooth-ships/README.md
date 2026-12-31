# SC Smooth Render

*Addon non officiel pour SpaceCraft. English below.*

SC Smooth Render (anciennement SC Smooth Ships) garde les vaisseaux dans la carte graphique au lieu de les recalculer à chaque image. **Près d'un gros vaisseau, à bord ou devant, tu gagnes beaucoup d'images par seconde**, et l'image reste la même.

Nouveau dans la 0.4.0 : **le terrain lointain de Distant Horizons coûte moins cher à dessiner**, sans shader seulement.

## Ce que ça change
Sur un seul PC : RTX 5060 Ti 16 Go, i5-12400F, 32 Go, écran 1440p, SpaceCraft 0.4.1, seul en local, avec Distant Horizons et les mods de notre pack. Vaisseau : un Caterpillar de 15 709 blocs, sauf les deux dernières lignes. Images par seconde, sans shader, mesurées avec la version 0.1.1 du mod :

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

Avec la version 0.3.0, dans une autre partie, 1 Caterpillar vu de dehors : 20 sans le mod, 193 à 240 avec.

Avec un seul petit vaisseau, le gain change d'une partie à l'autre : si le jeu tourne déjà vers 180 images par seconde, il peut être nul.

Avec un shader, même PC et mêmes mods, dans une autre partie, version 0.2.0 du mod :

| Scène | BSL sans | BSL avec | Photon sans | Photon avec |
|---|---|---|---|---|
| 1 Caterpillar, dehors | 4 | 70 | 4 | 68 |
| 1 Caterpillar, dans la soute | 5 | 82 | 5 | 74 |
| 3 Caterpillar, dehors | 2 | 38 | 2 | 47 |
| 3 Caterpillar, dans la soute | 2 | 50 | 2 | 49 |
| 1 X-wing | 43 | 106 | 43 | 108 |
| 5 X-wing | 13 | 78 | 13 | 78 |

Avec six Caterpillar dehors et le mod : 23 images par seconde sous BSL, 30 sous Photon. Sans le mod, nous n'avons pas pu mesurer : le jeu prenait trop de mémoire.

Chez toi les chiffres seront différents. Avec un petit vaisseau, ou loin des vaisseaux, le gain est plus faible ou nul.

## Terrain lointain (nouveau, 0.4.0)
Avec Distant Horizons 3.5.0 et sans shader, le mod dessine le terrain lointain avec moins de travail pour le processeur : environ 307 images par seconde sans, 340 avec, comptées sur quatre mesures de chaque. Le temps de l'image médiane passe de 3,16 à 2,75 millisecondes.

- **Une seule vue mesurée**, sur ce même PC, avec SC Horizon : écran 1440p, distance de 256 chunks, terrain lointain en partie rempli, sans vaisseau SpaceCraft assemblé à l'écran. Ailleurs, le gain peut être plus petit ; il est petit ou nul si c'est déjà ta carte graphique qui limite le jeu.
- **Le gain varie** : sur quatre comparaisons à la suite, trois gagnent nettement. Dans la première, l'image médiane est presque égale et le jeu a affiché un peu moins d'images avec le mod. Une version d'essai, avec plus de terrain lointain affiché, était passée de 280 à 333 images par seconde.
- L'image comparée dans cette vue est la même avec et sans, l'anticrénelage de Distant Horizons coupé pour pouvoir comparer.
- **Avec un shader, pas de gain** : Distant Horizons dessine lui-même son terrain. L'accélération des vaisseaux, elle, marche toujours avec les shaders.
- **Avec une autre version de Distant Horizons, ou sans lui** : cette partie ne s'active pas, le reste du mod marche.
- En cas d'erreur, il est prévu que Distant Horizons reprenne son dessin et qu'une ligne te le dise dans le chat. Aucune erreur n'est arrivée pendant nos essais, donc ce retour n'a pas encore servi.
- Pas essayé sur une carte AMD ou Intel, ni sur Mac. Avec Vulkan, cette partie ne sert pas.

## Installation
Mets le .jar dans ton dossier `mods`, avec Fabric API et SpaceCraft 0.4.1. **Chez le joueur seulement** : rien à installer sur le serveur. Si tu avais SC Smooth Ships, retire son ancien .jar : c'est le même mod.

Il marche tout seul. Pour le couper ou le rallumer : options vidéo de Sodium, page « Rendu », ou une touche à choisir dans les options, catégorie SpaceCraft. La touche ne coupe que les vaisseaux ; le terrain lointain a son propre réglage.

## Quelles cartes graphiques ?
Depuis la 0.3.0, le mod est pensé pour toutes les cartes : NVIDIA, AMD, Intel et Mac. Au premier vaisseau, il dessine une petite image cachée et la compare à celle du jeu. Si elle est différente, il se retire et rien n'est perdu. S'il n'arrive pas à relire cette image après plusieurs essais, il continue sans ce contrôle.

| Matériel | Où on en est |
|---|---|
| NVIDIA, OpenGL (réglage normal du jeu) | essayé en jeu, sans shader et avec |
| NVIDIA, Vulkan | essayé en jeu sans shader, sans Distant Horizons ni SC Horizon |
| Mac | seulement simulé sur un PC NVIDIA, jamais sur un vrai Mac. Le shader Photon ne s'est pas chargé dans cette simulation |
| AMD, Intel | pas essayé sur une vraie carte |

Avec Vulkan, Distant Horizons et Iris installés ensemble ferment le jeu, avec ou sans ce mod : garde OpenGL si tu as les deux.

Un souci sur ta carte ? Tape `/smoothrender` dans le chat et copie le rapport dans les commentaires : carte, pilote et versions, rien de personnel.

## À savoir
- **Avec un shader** : le mod est allumé avec tous les shaders. Essayé avec BSL et Photon, pour la vue et pour les ombres. Bliss marche aussi (version 0.2.1). Body Camera : regardé seulement à l'œil. Les autres n'ont pas été essayés.
- **Si les vaisseaux s'affichent mal avec un shader** : décoche « Tous les shaders » (options vidéo de Sodium, page « Rendu »). Le mod ne sert alors qu'avec BSL et Photon, et SpaceCraft dessine lui-même les vaisseaux avec les autres. Si ça ne suffit pas, décoche aussi « Vaisseaux fluides ».
- **Avec Horizon et BSL** : depuis la 0.2.2, le gain reste quand le vaisseau dépasse ta distance de rendu. Un Caterpillar dont un bout dépasse : 4 images par seconde sans le mod, 81 à 101 avec. Tout le vaisseau au-delà : 76 à 92 sans, 107 à 130 avec (deux parties).
- **Avec Horizon et Photon** : le mod sert aussi quand un bout du vaisseau dépasse ta distance de rendu, comme avant la 0.2.2. Gain pas mesuré à cette distance. Autres shaders : pas essayé dans ce cas.
- **Les vitres des vaisseaux** sont toujours dessinées par SpaceCraft : pas de gain sur elles.
- Il utilise de la mémoire de la carte graphique : 53 Mo pour un gros vaisseau et 317 Mo pour six sans shader, 98 Mo pour un et 589 Mo pour six avec un shader.
- Au premier regard sur plusieurs gros vaisseaux, une image peut durer un tiers de seconde.
- Si SpaceCraft change sa façon de dessiner les vaisseaux, si l'image n'est pas bonne sur ta carte ou en cas d'erreur, le mod se retire seul et SpaceCraft reprend le dessin. Une ligne te le dit dans le chat. Avec un shader en panne, il ne se retire que pour ce shader. Pour réessayer : décoche puis recoche « Vaisseaux fluides ».
- Essayé en local, et sur un serveur avec un seul joueur : l'image est la même avec et sans le mod.
- Essayé avec BSL v10.1.10 et Photon v1.4, changés en pleine partie : le mod reprend en une à deux secondes. L'image est la même, aux scintillements du shader près.
- Essayé à deux joueurs sur un serveur, avec deux jeux ouverts sur le même PC : l'image est la même.

**Lien avec SpaceCraft** : le mod appelle la fonction de SpaceCraft qui écrit les blocs d'un vaisseau et lit une de ses valeurs internes, l'ombrage des faces. Pour garder la même image, il applique la même règle de lumière, réécrite par nous. Il ne contient aucune copie du code de SpaceCraft.

**Serveur officiel de SpaceCraft** : nous n'avons pas d'accord pour ce mod, ne l'utilise pas là-bas.

Merci à Oxilac pour SpaceCraft. Code ouvert, licence MIT.

---

# English

*Unofficial addon for SpaceCraft.*

SC Smooth Render (formerly SC Smooth Ships) keeps ships in the graphics card instead of rebuilding them every frame. **Near a big ship, on board or in front of it, you get many more frames per second**, and the picture stays the same.

New in 0.4.0: **the far terrain of Distant Horizons costs less to draw**, without shaders only.

## What it changes
On a single PC: RTX 5060 Ti 16 GB, i5-12400F, 32 GB, 1440p screen, SpaceCraft 0.4.1, single player, with Distant Horizons and the mods of our pack. Ship: a Caterpillar of 15,709 blocks, except in the last two rows. Frames per second, no shader, measured with version 0.1.1 of the mod:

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

With version 0.3.0, in another session, 1 Caterpillar seen from outside: 20 without the mod, 193 to 240 with it.

With a single small ship, the gain varies from one session to the next: if the game already runs at around 180 frames per second, there may be none.

With a shader, same PC and same mods, in another session, version 0.2.0 of the mod:

| Scene | BSL without | BSL with | Photon without | Photon with |
|---|---|---|---|---|
| 1 Caterpillar, outside | 4 | 70 | 4 | 68 |
| 1 Caterpillar, in the cargo bay | 5 | 82 | 5 | 74 |
| 3 Caterpillars, outside | 2 | 38 | 2 | 47 |
| 3 Caterpillars, in the cargo bay | 2 | 50 | 2 | 49 |
| 1 X-wing | 43 | 106 | 43 | 108 |
| 5 X-wings | 13 | 78 | 13 | 78 |

With six Caterpillars outside and the mod: 23 frames per second with BSL, 30 with Photon. Without the mod we could not measure it: the game used too much memory.

Your numbers will differ. With a small ship, or far from any ship, the gain is smaller or zero.

## Far terrain (new, 0.4.0)
With Distant Horizons 3.5.0 and no shader, the mod draws the far terrain with less work for the processor: about 307 frames per second without, 340 with, counted over four measurements of each. The median frame time goes from 3.16 to 2.75 milliseconds.

- **Only one view was measured**, on this same PC, with SC Horizon: 1440p screen, distance of 256 chunks, far terrain partly filled, no assembled SpaceCraft ship on screen. Elsewhere the gain may be smaller; it is small or zero if your graphics card is already what limits the game.
- **The gain varies**: out of four comparisons in a row, three are clearly faster. In the first one, the median frame is almost equal and the game showed slightly fewer frames with the mod. A test version, with more far terrain on screen, had gone from 280 to 333 frames per second.
- The picture compared in that view is the same with and without, with the anti-aliasing of Distant Horizons turned off so that it could be compared.
- **With a shader, no gain**: Distant Horizons draws its own terrain. Ships are still faster with shaders.
- **With another version of Distant Horizons, or without it**: this part stays off, the rest of the mod works.
- If something goes wrong, Distant Horizons is meant to take over again, with one line in the chat to tell you. No error came up in our tests, so this fallback has not been used yet.
- Not tested on an AMD or Intel card, nor on a Mac. With Vulkan, this part is not used.

## Installation
Put the .jar in your `mods` folder, with Fabric API and SpaceCraft 0.4.1. **Client only**: nothing to install on the server. If you had SC Smooth Ships, remove its old .jar: it is the same mod.

It works on its own. To turn it off or on: Sodium video settings, "Rendering" page, or a key of your choice in the controls, SpaceCraft category. The key only affects ships; far terrain has its own setting.

## Which graphics cards?
Since 0.3.0, the mod is designed with every graphics card in mind: NVIDIA, AMD, Intel and Mac. At the first ship, it draws a small hidden picture and compares it with the game's own. If they differ, it steps aside and nothing is lost. If it cannot read that picture back after several tries, it carries on without this check.

| Hardware | Where we are |
|---|---|
| NVIDIA, OpenGL (the game's normal setting) | tested in game, without and with shaders |
| NVIDIA, Vulkan | tested in game without shaders, without Distant Horizons or SC Horizon |
| Mac | only simulated on an NVIDIA PC, never on a real Mac. The Photon shader did not load in that simulation |
| AMD, Intel | not tested on a real card |

With Vulkan, Distant Horizons and Iris installed together close the game, with or without this mod: keep OpenGL if you have both.

A problem on your card? Type `/smoothrender` in the chat and paste the report in the comments: card, driver and versions, nothing personal.

## Good to know
- **With a shader**: the mod is on with every shader. Tested with BSL and Photon, for the view and for the shadows. Bliss works too (version 0.2.1). Body Camera was only checked by eye. The others have not been tested.
- **If ships look wrong with a shader**: untick "Every shader pack" (Sodium video settings, "Rendering" page). The mod then only runs with BSL and Photon, and SpaceCraft draws the ships itself with the others. If that is not enough, untick "Smooth ships" too.
- **With Horizon and BSL**: since 0.2.2, the gain stays when the ship goes past your render distance. A Caterpillar with one end past it: 4 frames per second without the mod, 81 to 101 with it. The whole ship past it: 76 to 92 without, 107 to 130 with (two sessions).
- **With Horizon and Photon**: the mod also works when one end of the ship is past your render distance, as it did before 0.2.2. Gain not measured at that distance. Other shaders: not tested in this case.
- **Ship windows** are still drawn by SpaceCraft: no gain on them.
- It uses graphics card memory: 53 MB for one big ship and 317 MB for six without a shader, 98 MB for one and 589 MB for six with a shader.
- The first time several big ships come into view, one frame can take a third of a second.
- If SpaceCraft changes the way it draws ships, if the picture is not right on your graphics card, or if something goes wrong, the mod steps aside by itself and SpaceCraft draws the ships again. One line in the chat tells you. If only one shader fails, it steps aside for that shader only. To try again: untick then tick "Smooth ships".
- Tested in single player, and on a server with one player: the picture is the same with and without the mod.
- Tested with BSL v10.1.10 and Photon v1.4, switched while playing: the mod resumes within one or two seconds. The picture is the same, apart from the shader's own flicker.
- Tested with two players on a server, with two games open on the same PC: the picture is the same.

**Link with SpaceCraft**: the mod calls the SpaceCraft function that writes the blocks of a ship and reads one of its internal values, face shading. To keep the same picture, it applies the same lighting rule, rewritten by us. It contains no copy of SpaceCraft code.

**Official SpaceCraft server**: we have no permission for this mod there, so do not use it on that server.

Thanks to Oxilac for SpaceCraft. Open source, MIT license.

## Compiler
Pas de Gradle : `build.sh` appelle directement `javac`. Il faut Java 25, `zip`, et un dossier `libs/` à côté de `build.sh`, avec les jars ci-dessous. Ils servent à compiler seulement : ils ne sont ni dans le mod, ni ici.
- Minecraft 26.2 (client) et ses bibliothèques, Fabric Loader, Sponge Mixin, ASM et les modules de Fabric API : `outils/recuperer-libs.sh`, à la racine du dépôt, les télécharge depuis Mojang et Fabric.
- LWJGL 3.4.1 : https://repo1.maven.org/maven2/org/lwjgl
- Sodium 0.9.2, Iris 1.11.4 et Distant Horizons 3.5.0 pour Minecraft 26.2 : https://modrinth.com
- SpaceCraft 0.4.1 : copie son jar depuis ton dossier `mods`.

Puis `bash build.sh`, qui crée `sc-smooth-render-0.4.0.jar`.
