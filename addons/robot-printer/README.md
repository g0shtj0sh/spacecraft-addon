# Robot Printer

*Addon non officiel pour SpaceCraft.*

Pose une station, choisis un plan, donne les matériaux : tes robots construisent le vaisseau bloc par bloc, devant toi, puis il est assemblé. Améliore la station, et ils savent aussi le réparer et le recycler.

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

## Améliorations
Elles se fabriquent dans l'onglet **Améliorations**, une seule fois, avec des composants de SpaceCraft.

| Amélioration | Ce que ça fait | Prix |
|---|---|---|
| **Robots** (1 à 6) | plus il y en a, plus ça va vite | le premier : 2 plaques intérieures, 2 composants de construction, 1 ordinateur, 1 écran ; les suivants coûtent un peu plus à chaque fois |
| **Coffre** (3 niveaux) | 54 cases par niveau pour garder tes matériaux dans la station | niveau 1 : 6 plaques intérieures, 4 composants de construction, 1 ordinateur |
| **Batterie** | robots deux fois plus rapides tant qu'elle est chargée ; elle se recharge sur le réseau électrique ; vide, la vitesse redevient normale | 20 plaques d'acier, 6 cellules d'énergie, 4 ordinateurs |
| **Réparation** | la station reconnaît ton vaisseau abîmé, montre ce qui manque et le prix, puis les robots le remettent à neuf | 40 plaques d'acier, 8 moteurs, 12 ordinateurs |
| **Recyclage** | les robots démontent ton vaisseau et te rendent ses composants et le contenu de ses conteneurs | 40 plaques d'acier, 8 moteurs, 8 grilles métalliques |

Sans rien fabriquer :
- **Tubes** : relie la station à tes conteneurs par des tubes de convoyeur, elle s'y sert toute seule.
- **À plusieurs** : ton équipage peut déposer des matériaux. Si tu annules, chacun retrouve les siens.

### Réparer
- La station reconnaît les vaisseaux qu'elle a construits. Pour un autre, clique sur **Mémoriser** quand il est en bon état, ou choisis son plan.
- Rien n'est pris sans ta confirmation.
- Un bloc que tu as changé ou ajouté reste comme il est. Un bloc que tu as retiré exprès est proposé à la réparation : mémorise à nouveau ton vaisseau pour qu'elle l'oublie.

### Recycler
- Tu vois la liste de ce qui te sera rendu, puis tu confirmes deux fois.
- Le gaz des réservoirs et l'énergie des batteries sont perdus.
- Refusé si quelqu'un est à bord, si le vaisseau est amarré, ou s'il contient un objet usé ou renommé : sors-le d'abord.

**Seulement tes vaisseaux** : la station refuse ceux des autres joueurs.

## Pratique
- **File d'attente** : 5 plans au plus. Les suivants prennent leurs matériaux dans la station et ses conteneurs reliés, à leur tour.
- **Liste épinglée** : garde à l'écran ce qu'il te manque.
- **Annuler** : ce qui n'a pas servi t'est rendu.
- **Blocs de Minecraft** : ceux que SpaceCraft accepte sur un vaisseau (fer, verre, planches, laine…) sont construits aussi.
- En **créatif**, les matériaux sont gratuits.

## À savoir avant d'installer
- **Client et serveur** : il faut l'addon des deux côtés. Un serveur qui l'a refuse un joueur qui ne l'a pas.
- **Avec l'addon, tu peux rejoindre un serveur qui ne l'a pas** : la station n'y existe pas, le reste marche. Mais un serveur qui contrôle les mods peut te refuser.
- **Serveur officiel** : pas essayé.
- Les noms et les réglages des blocs ne sont pas repris du plan.
- **Parties mobiles** (bras de rotor, de charnière ou de piston) : les robots ne construisent que le corps du vaisseau, sans ces bras. L'aperçu les montre quand même, et la station ne te prévient pas.
- La station ne construit pas quand elle est posée sur un vaisseau.
- **Mets à jour le client et le serveur ensemble** : un jeu en 0.2.3 ou 0.2.4 marche sur un serveur en 0.3.0, et un jeu en 0.3.0 sur un serveur en 0.2.3, mais la batterie, la réparation et le recyclage demandent la 0.3.0 des deux côtés. La 0.3.0 et la 0.3.1 marchent ensemble, dans les deux sens. La 0.3.2 demande SpaceCraft 0.4 des deux côtés ; pour SpaceCraft 0.3.0, garde la 0.3.1.

## Ce qui est essayé, et ce qui ne l'est pas
- **Essayé avec la 0.3.2 (SpaceCraft 0.4.1)** : sans shader, sur un serveur ; hologramme, impression complète en survie, assemblage, puis recyclage d'un vaisseau avec champ de force allumé et nouveau train d'atterrissage.
- **Essayé avec la 0.3.1 (SpaceCraft 0.3.0)** : en survie et en créatif, sans shader, avec Photon et avec BSL, sur un serveur ; impression, réparation, recyclage, dépôts à plusieurs (joueurs simulés), arrêt brutal du serveur en plein travail ; un monde de la 0.2.4 repris avec ses chantiers, et un monde de la 0.3.0 repris en 0.3.1.
- **Sons** : écoutés et validés en jeu avec la 0.2, pas réécoutés depuis.
- **Images par seconde** : mesurées avec la 0.2.1 sur un PC de jeu (RTX 5060 Ti), 6 robots et un X-wing de 1 304 blocs. Les robots ne coûtent presque rien. L'hologramme du plan, lui, les fait nettement baisser : environ divisées par deux avec un shader. Pas remesurées depuis.
- **Pas essayé** : la réparation, les shaders et les sons avec SpaceCraft 0.4 ; le serveur officiel ; plusieurs vrais joueurs ensemble (seulement des joueurs simulés).

**Il faut** : Minecraft 26.2, Fabric, Fabric API et SpaceCraft 0.4.0 ou 0.4.1.

## Compiler
Java 25, `libs/` rempli (`outils/recuperer-libs.sh`) avec `spacecraft-0.4.0.jar` copié depuis ton dossier `mods`, puis `bash outils/compiler.sh robot-printer`.
Aucun autre mod n'est embarqué et aucun fichier de SpaceCraft n'est copié ici. Licence MIT.
