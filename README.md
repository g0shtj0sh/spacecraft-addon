# SpaceCraft Addons

Addons **non officiels** pour [SpaceCraft](https://spacecraftmc.fr), le mod Fabric d'Oxilac qui fait entrer
l'ingénierie spatiale dans Minecraft. Code source ouvert, sous licence MIT.

Site : **https://addons-spacecraftmc.fr** (bibliothèque, guide d'installation, support).

> Ce dépôt n'est pas affilié à SpaceCraft. Le site officiel est [spacecraftmc.fr](https://spacecraftmc.fr).
> Il ne contient **aucun** code, texture ni modèle de SpaceCraft (tous droits réservés à son auteur) :
> les addons en dépendent, comme n'importe quel mod dépend d'un autre.
> Les jars des Releases de SpaceCraft Painter et Creatif SpaceCraft contiennent des textures dérivées de SpaceCraft
> (recolorées), avec l'accord d'Oxilac.

## Les addons

| Addon | Côté | Ce qu'il fait |
|---|---|---|
| [SpaceCraft Custom HUD](addons/spacecraft-custom-hud) | client | déplacer, agrandir, masquer les panneaux du HUD de SpaceCraft ; thème de couleurs |
| [SpaceCraft Painter](addons/spacecraft-painter) | client + serveur | pistolet de peinture (couleur libre, 16 matériaux, textures connectées) pour l'armure et les vitres |
| [Creatif SpaceCraft](addons/creatif-spacecraft) | client + serveur | Blueprint créatif, batteries, réacteurs, réservoirs, conteneurs et soudeuse infinis |
| [Robot Printer](addons/robot-printer) | client + serveur | une station et ses robots construisent un plan bloc par bloc, puis assemblent le vaisseau |
| [SpaceCraft Horizon](addons/spacecraft-horizon) | client + serveur | vaisseaux visibles de très loin ; ton vaisseau reste affiché en vol rapide |
| [Josh's Utilities](addons/joshs-utilities) | client + serveur | camouflage, stockage central, aspirateur, sono avec micro, et jukebox avec enceintes |
| [SC Resizer](addons/sc-resizer) | client + serveur | pentes, coins et escaliers réglés à la taille voulue, puis posés en une seule pièce ([fiche](https://addons-spacecraftmc.fr/bibliotheque/sc-resizer)) |
| [SC Smooth Render](addons/sc-smooth-ships) | client | plus d'images par seconde près des gros vaisseaux, avec la même image : ils sont gardés dans la carte graphique ([fiche](https://addons-spacecraftmc.fr/bibliotheque/sc-smooth-ships)) |
| [SC Upscaler](addons/sc-upscaler) (bêta) | client | avec un shader et un grand écran : le monde est dessiné plus petit, puis agrandi, pour gagner des images par seconde quand la carte graphique est à la limite. À laisser éteint sans shader. Moteur repris de PureScale 1.4.0 de XsoraS (CC0), modifié ([fiche](https://addons-spacecraftmc.fr/bibliotheque/sc-upscaler)) |

Tous demandent **Minecraft 26.2**, **Fabric Loader 0.20.1** ou plus, **Fabric API** et **SpaceCraft 0.2.0**,
sauf SpaceCraft Custom HUD 0.4.0 et plus, Creatif SpaceCraft 0.8.0 et plus, SpaceCraft Horizon 1.0.3 et Robot Printer : **SpaceCraft 0.3.0**,
et Josh's Utilities 0.2.2, SC Resizer 0.1.2 et plus, SC Smooth Render et SpaceCraft Horizon 1.0.5 et plus : **SpaceCraft 0.4.0**.
SC Upscaler est essayé avec la 0.4.1 et ne demande pas SpaceCraft ; ne l'installe pas avec PureScale.
Chaque addon marche seul : rien d'autre à installer.

## Texture pack

| Texture pack | Ce qu'il fait |
|---|---|
| [SpaceCraft Interfaces](texture-packs/spacecraft-interfaces) | toutes les interfaces de Minecraft 26.2 façon poste de pilotage ; aucun mod nécessaire, licence [CC BY 4.0](texture-packs/spacecraft-interfaces/LICENSE) |

Le dossier contient les scripts qui dessinent les images. Le pack prêt à installer se télécharge sur
[le site](https://addons-spacecraftmc.fr/bibliotheque?type=textures).

## Communauté
Le dossier [`communaute/`](communaute) contient le code source des addons déposés par les membres sur
[addons-spacecraftmc.fr](https://addons-spacecraftmc.fr), publié après validation (un dossier par addon, un
sous-dossier par version). Il est rempli automatiquement par le site : pour proposer ton addon, passe par
[la page Publier](https://addons-spacecraftmc.fr/publier).

**Chaque addon de la communauté a sa propre licence**, choisie par son auteur : la licence MIT de la racine
ne couvre pas `communaute/`.

## Installer
1. Télécharge le jar de l'addon dans les [Releases](https://github.com/g0shtj0sh/spacecraft-addon/releases)
   (ou sur le site).
2. Mets-le dans le dossier `mods/` de ton instance SpaceCraft (et sur le serveur pour les addons « client + serveur »).
3. Lance le jeu.

Le serveur officiel `play.spacecraftmc.fr` contrôle les mods à l'entrée et peut refuser ceux qui ne sont pas dans le launcher officiel.
Les fonctions des addons « client + serveur » marchent en solo et sur les serveurs qui les ont.

## Compiler
Il faut Java 25 (JDK), `curl`, `zip`, Python 3 et [uv](https://docs.astral.sh/uv/) (pour Pillow).

```bash
bash outils/recuperer-libs.sh                 # Minecraft 26.2, Fabric Loader et Fabric API dans libs/
cp <ton instance>/mods/spacecraft-0.2.0.jar libs/   # 0.3.0 pour Custom HUD, Creatif, Horizon et Robot Printer, 0.4.0 pour Josh's Utilities (un seul à la fois)
uv run --with pillow python -I outils/textures_derivees.py libs/spacecraft-0.2.0.jar   # le même jar qu'au-dessus
bash outils/compiler.sh                       # tous les addons -> dist/
bash outils/compiler.sh spacecraft-custom-hud            # ou un seul
```

SC Resizer et SC Upscaler ont leur propre script : la marche à suivre est dans le README de leur dossier.

`textures_derivees.py` fabrique sur ta machine les textures recolorées à partir de celles de SpaceCraft
(blocs créatifs violets, vitre neutre). Elles ne sont pas rangées dans les sources : le script les recrée
à partir de ton propre jar SpaceCraft. Textures dérivées de SpaceCraft, avec l'accord d'Oxilac.

## Organisation
```
addons/<addon>/
  addon.json     fiche lue par le site (nom, résumé, côté, captures)
  README.md      présentation et utilisation
  src/           code Java
  res/           fabric.mod.json, mixins, modèles, langues, textures à nous
  captures/      captures d'écran
socle/           SpaceCraft Addons Core (sc_addons_core) : code commun, EMBARQUÉ dans Painter
                 (jar-in-jar, compilé et ajouté par compiler.sh). Ce n'est pas un mod à installer.
texture-packs/   scripts de nos texture packs (chacun avec SA licence)
communaute/      codes sources des addons des membres (rempli par le site, chacun avec SA licence)
outils/          récupérer les bibliothèques, textures dérivées, compiler
```

## Versions
Une Release par version d'addon, nommée `<addon>-v<version>` (exemple : `spacecraft-custom-hud-v0.3.0`), avec le jar.

## Contribuer
Idées, bugs : ouvre une issue, ou passe par la page Support du site. Les pull requests sont les bienvenues.

## Licence
Code et ressources de ce dépôt, **sauf `communaute/` et `texture-packs/`** : [MIT](LICENSE). SpaceCraft Interfaces est
sous [CC BY 4.0](texture-packs/spacecraft-interfaces/LICENSE). Dans `communaute/`, chaque addon garde la
licence choisie par son auteur (fichier `LICENSE` de chaque version). SpaceCraft reste la propriété de son auteur.
