# Robot Printer

*Addon non officiel pour SpaceCraft.*

Pose une station, choisis un plan, donne les matériaux : tes robots construisent le vaisseau bloc par bloc, devant toi, puis il est assemblé.

## Comment ça marche
1. Construis la station avec le Construction Tool, comme une machine de SpaceCraft, sur le sol ou sur une base.
2. Fabrique ton premier robot dans l'onglet **Améliorations**. Sans robot, rien ne se construit.
3. Choisis un plan : ceux de ton dossier `blueprints`, avec un aperçu en 3D.
4. Place l'hologramme : tu peux le décaler et le tourner.
5. Clique sur **PRINT**. Les matériaux sont pris en une fois. S'il en manque un, il s'affiche en rouge et rien n'est pris.

## Tes robots
- **6 robots au plus** par station : plus il y en a, plus ça va vite.
- Deux modèles, **Boulon** et **Costaud** : même prix, même vitesse. Tu peux leur donner un nom.
- Leur visage change : content, concentré, fier, endormi…

## Pratique
- **Coffre** : trois niveaux pour garder tes matériaux dans la station.
- **File d'attente** : 5 plans au plus. Les suivants prennent leurs matériaux dans la station, à leur tour.
- **Liste épinglée** : garde à l'écran ce qu'il te manque.
- **Annuler** : ce qui n'a pas servi t'est rendu.
- **Blocs de Minecraft** : ceux que SpaceCraft accepte sur un vaisseau (fer, verre, planches, laine…) sont construits aussi.
- En **créatif**, les matériaux sont gratuits.

## À savoir avant d'installer
- **Client et serveur** : il faut l'addon des deux côtés. Un serveur qui l'a refuse un joueur qui ne l'a pas.
- **Avec l'addon, tu peux rejoindre un serveur qui ne l'a pas** : la station n'y existe pas, le reste marche. Mais un serveur qui contrôle les mods peut te refuser.
- **Serveur officiel** : pas essayé.
- Les noms et les réglages des blocs ne sont pas repris du plan : SpaceCraft 0.3.0 ne les y met pas.
- La station ne construit pas quand elle est posée sur un vaisseau.
- Batterie, réparation et recyclage sont affichés « bientôt » : ils ne marchent pas encore.

## Ce qui est essayé, et ce qui ne l'est pas
- Essayé avec SpaceCraft 0.3.0, Sodium, Iris (shaders éteints), Distant Horizons et JEI : construction en survie au matériau près, annulation, file, coupure du serveur en plein chantier, X-wing de 1 304 blocs en entier.
- **Pas essayé** : les sons à l'oreille, les shaders, l'effet sur les images par seconde, plusieurs vrais joueurs ensemble.

**Il faut** : Minecraft 26.2, Fabric, Fabric API et SpaceCraft 0.3.0.

## Compiler
Java 25, `libs/` rempli (`outils/recuperer-libs.sh`) avec `spacecraft-0.3.0.jar` copié depuis ton dossier `mods`, puis `bash outils/compiler.sh robot-printer`.
Aucun autre mod n'est embarqué et aucun fichier de SpaceCraft n'est copié ici. Licence MIT.
