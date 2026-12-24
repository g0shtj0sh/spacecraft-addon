# SpaceCraft Camera

*Addon non officiel pour SpaceCraft.*

Une 4e vue à **F5** : la caméra tourne librement autour de ton personnage, ou du vaisseau que tu pilotes, jusqu'à la vue
de dessus exacte. Les trois vues du jeu ne changent pas.

- **Côté** : client seulement. Rien à installer sur le serveur ; il ne reçoit que les messages habituels du jeu.
- **Dépend de** : Fabric API, Minecraft 26.2. Fait pour SpaceCraft 0.3.0, marche aussi sans.

## Ce que ça fait
- **F5** : 1re personne, derrière, devant, puis **vue libre**.
- La **souris** tourne la caméra, jamais le personnage : à pied, à la nage, en élytres, au jetpack ou en selle, il garde sa direction.
  **ZQSD** gardent leur sens par rapport à lui. Pour le tourner à la souris, reviens à une autre vue avec F5.
- **Miner, poser, utiliser** : l'action vise le centre de l'image ; le bloc entouré est celui qui sera touché, et ta marche ne dévie pas.
  Pendant l'action, les autres joueurs peuvent te voir regarder de ce côté (avec un plan en main, tant que tu le tiens).
- **Alt gauche + molette** (la touche « tourner la caméra » de SpaceCraft) : en vue libre, règle la distance, qui est retenue ;
  en **1re personne**, grossit l'image tant que tu tiens Alt. Derrière et devant, SpaceCraft garde son propre réglage de distance.
- **Touche de zoom** (`U` au départ, à changer dans Options > Commandes > SpaceCraft) : maintiens-la pour grossir l'image, dans
  toutes les vues, 1re personne comprise ; la molette règle le zoom.
- Pendant un zoom, la souris ralentit d'autant et la barre d'objets ne bouge pas ; tout revient quand tu lâches.
- **Aux commandes d'un vaisseau** : la caméra tourne autour du vaisseau sans le faire dévier ; distance adaptée à sa taille.
  Les touches de poussée gardent leur sens ; pour diriger à la souris, reviens à une autre vue.
- **Debout dans un vaisseau** et **en apesanteur** : l'image suit le pont ou le corps.
- La caméra s'arrête aux blocs et aux autres vaisseaux : elle ne montre rien à travers les murs.

Réglages (`/sc_camera`, ou une touche à choisir dans Contrôles, catégorie SpaceCraft) : vue libre active ou non, sensibilité, distance.

Un vaisseau se voit en entier, sous tous les angles, jusqu'à 360 blocs de long (assis près du centre pour les plus grands).
Pendant une vue de bloc caméra ou de drone de SpaceCraft, la vue libre s'efface, puis revient.

## Pas encore essayé
Essayé avec SpaceCraft 0.3.0 sur un vrai PC, avec les shaders Photon et BSL. Pas encore essayé :
- à plusieurs joueurs en même temps ;
- les vrais blocs caméra et drones de SpaceCraft (seulement simulés) ;
- les missiles, les tourelles et la soudure d'une projection en vue libre ;
- le serveur officiel de SpaceCraft : il contrôle les mods à l'entrée et peut refuser celui-ci.

## Comment c'est fait
Rien n'est recopié de SpaceCraft ni d'un autre mod de caméra. Le jeu et SpaceCraft calculent leur caméra comme d'habitude ;
l'addon remplace seulement le résultat dans la 4e vue. Le personnage n'est jamais tourné : pour viser le centre de l'image, le regard
de la caméra lui est prêté le temps d'un calcul ou d'un envoi au serveur, puis rendu.
