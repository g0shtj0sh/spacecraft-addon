# SpaceCraft Addons

Addons **non officiels** pour [SpaceCraft](https://spacecraftmc.fr), le mod Fabric d'Oxilac qui fait entrer
l'ingénierie spatiale dans Minecraft. Code source ouvert, sous licence MIT.

Site : **https://addons-spacecraftmc.fr** (bibliothèque, guide d'installation, support).

> Ce dépôt n'est pas affilié à SpaceCraft. Le site officiel est [spacecraftmc.fr](https://spacecraftmc.fr).
> Il ne contient **aucun** code, texture ni modèle de SpaceCraft (tous droits réservés à son auteur) :
> les addons en dépendent, comme n'importe quel mod dépend d'un autre.
> Les jars des Releases de SpaceCraft Painter, SpaceCraft Glass et Creatif SpaceCraft contiennent des textures dérivées de SpaceCraft
> (recolorées), avec l'accord d'Oxilac.

## Les addons

| Addon | Côté | Ce qu'il fait |
|---|---|---|
| [SpaceCraft Custom HUD](addons/spacecraft-custom-hud) | client | déplacer, agrandir, masquer les panneaux du HUD de SpaceCraft ; thème de couleurs |
| [SpaceCraft Painter](addons/spacecraft-painter) | client + serveur | pistolet de peinture (couleur libre, 16 matériaux, textures connectées) pour l'armure et les vitres |
| [SpaceCraft Glass](addons/spacecraft-glass) | client + serveur | la vitre de SpaceCraft en 12 formes (pentes, coins, demi-vitre), à teinter avec Painter |
| [Creatif SpaceCraft](addons/creatif-spacecraft) | client + serveur | Blueprint créatif, batteries, réacteurs, réservoirs, conteneurs et soudeuse infinis |
| [SpaceCraft Horizon](addons/spacecraft-horizon) | client + serveur | vaisseaux et joueurs visibles de très loin ; ton vaisseau reste affiché en vol rapide |
| [SpaceCraft Medical Room](addons/spacecraft-medical-room) | client + serveur | salle médicale en deux blocs : soin, recharges et réapparition, vestiaire ; comprend [SpaceCraft Suit](communaute/spacecraft-suit) de Maxou (MIT) |

Tous demandent **Minecraft 26.2**, **Fabric Loader 0.20.1** ou plus, **SpaceCraft 0.2.0** et **Fabric API**.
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

SpaceCraft Painter et Creatif SpaceCraft ne changent rien à SpaceCraft (même empreinte que le mod seul) : tu peux les garder installés pour jouer sur le serveur officiel `play.spacecraftmc.fr`.
Leurs fonctions marchent sur les serveurs qui les ont (ton monde solo, ton serveur à toi).

## Compiler
Il faut Java 25 (JDK), `curl`, `zip`, Python 3 et [uv](https://docs.astral.sh/uv/) (pour Pillow).

```bash
bash outils/recuperer-libs.sh                 # Minecraft 26.2, Fabric Loader et Fabric API dans libs/
cp <ton instance>/mods/spacecraft-0.2.0.jar libs/
uv run --with pillow python -I outils/textures_derivees.py libs/spacecraft-0.2.0.jar
bash outils/compiler.sh                       # tous les addons -> dist/
bash outils/compiler.sh spacecraft-custom-hud            # ou un seul
```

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
socle/           SpaceCraft Addons Core (sc_addons_core) : code commun, EMBARQUÉ dans Painter, Glass, Creatif et
                 Medical Room (jar-in-jar, compilé et ajouté par compiler.sh). Ce n'est pas un mod à installer.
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
