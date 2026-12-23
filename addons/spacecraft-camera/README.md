# SpaceCraft Camera

*Addon non officiel pour SpaceCraft.*

Une 4e vue à **F5** : la caméra tourne librement autour de ton personnage, ou du vaisseau que tu pilotes, jusqu'à la vue
de dessus exacte. Les trois vues du jeu ne changent pas.

- **Côté** : client seulement. Rien à installer sur le serveur, aucun message en plus envoyé au serveur.
- **Dépend de** : Fabric API, Minecraft 26.2. Fait pour SpaceCraft 0.3.0, marche aussi sans.

## Ce que ça fait
- **F5** : 1re personne, derrière, devant, puis **vue libre**.
- La **souris** tourne la caméra, pas le personnage. **ZQSD** le fait aller par rapport à ce que montre l'image.
- **Miner, poser, utiliser** : au clic, le personnage se tourne vers le centre de l'image ; le bloc entouré est celui qui sera touché.
  Avec un outil ou un bloc SpaceCraft en main, il vise en continu pour que l'aperçu soit juste.
- **Alt gauche + molette** : zoom (la touche « tourner la caméra » de SpaceCraft). La distance est retenue.
- **Touche de zoom** (`U` au départ, à changer dans Options > Commandes > SpaceCraft) : maintiens-la pour grossir l'image, dans
  toutes les vues ; la molette règle le zoom. La souris ralentit d'autant et tout revient quand tu lâches.
- **Aux commandes d'un vaisseau** : la caméra tourne autour du vaisseau sans le faire dévier ; distance adaptée à sa taille.
  Les touches de poussée gardent leur sens ; pour diriger à la souris, reviens à une autre vue.
- **Debout dans un vaisseau** et **en apesanteur** : l'image suit le pont ou le corps.
- La caméra s'arrête aux blocs et aux autres vaisseaux : elle ne montre rien à travers les murs.

Réglages (`/sc_camera`, ou une touche à choisir dans Contrôles, catégorie SpaceCraft) : vue libre active ou non, sensibilité, distance.

Un vaisseau se voit en entier, sous tous les angles, jusqu'à 360 blocs de long (assis près du centre pour les plus grands).
Pendant une vue de bloc caméra ou de drone de SpaceCraft, la vue libre s'efface, puis revient.

## Pas encore essayé
Essayé avec SpaceCraft 0.3.0, avec et sans SpaceCraft Horizon, avec et sans le shader BSL, sur un ordinateur sans carte graphique. Pas encore essayé :
- le shader Photon, et l'effet sur les images par seconde ;
- les vrais blocs caméra et drones de SpaceCraft (seulement simulés) ;
- le tir des armes, la soudure et l'outil de construction en vue libre ;
- le serveur officiel de SpaceCraft : il contrôle les mods à l'entrée et peut refuser celui-ci.

## Comment c'est fait
Rien n'est recopié de SpaceCraft ni d'un autre mod de caméra. Le jeu et SpaceCraft calculent leur caméra comme d'habitude ;
l'addon remplace seulement le résultat dans la 4e vue. Le personnage est tourné par le même chemin que la souris et marche
« en avant » : pour le serveur, c'est un joueur ordinaire.
