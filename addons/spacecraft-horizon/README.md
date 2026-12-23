# SpaceCraft Horizon

*Addon non officiel pour SpaceCraft.*

Les vaisseaux et les joueurs restent visibles de très loin (vaisseaux jusqu'à 4 000 blocs, joueurs jusqu'à 1 500), avec leur forme
et leur peinture. Et ton vaisseau ne disparaît plus quand tu voles plus vite que l'arrivée du terrain.

- **Côté** : client **et** serveur (les deux doivent l'avoir pour voir au loin).
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2. Distant Horizons et SpaceCraft Painter sont facultatifs.
- **Serveur officiel** : pas encore essayé. L'addon ne change rien à SpaceCraft (même empreinte que le mod seul). Sur un serveur
  qui n'a pas Horizon, les vaisseaux lointains ne s'affichent pas.

## Voir de loin
- La vraie forme du vaisseau, avec ses couleurs, son orientation et son mouvement. Quand tu approches, le vrai vaisseau prend sa place.
- Un vaisseau garé dans une zone que personne ne charge reste visible, à sa dernière position.
- Un joueur trop petit à l'écran devient un point lumineux.

## Voler vite
Minecraft cache un vaisseau et son pilote tant que le terrain autour d'eux n'est pas chargé. Horizon les garde à l'écran, en vue
extérieure comme en cockpit. Sur un serveur qui n'a pas Horizon, la correction est partielle : le serveur peut encore retirer le
vaisseau le temps d'envoyer le terrain.

Avec Distant Horizons et sans shader, ses paysages recouvraient aussi un grand vaisseau en vol rapide, vu de l'extérieur.
Depuis la 1.0.2, Horizon repousse cet effacement derrière le vaisseau que tu pilotes. Les paysages ne changent pas.

## Vie privée
Le serveur décide. Jamais montrés au loin : un joueur accroupi, invisible, en spectateur, mort ou à bord d'un vaisseau.
Les pseudos au loin sont cachés, sauf si le serveur les active.

## Réglages
- **Joueur** : `/horizonclient`, ou une touche à choisir dans Options > Commandes (catégorie SpaceCraft) : distances, points
  lumineux, détail des vaisseaux.
- **Serveur** (op) : `/horizon vaisseaux <blocs>`, `/horizon joueurs <blocs>` (0 = coupé), `/horizon pseudos <true|false>`,
  `/horizon endormis <true|false>` (vaisseaux garés dans une zone non chargée). `/horizon` seul : état et mesures.

## Comment c'est fait
Le serveur envoie une fois la coque du vaisseau (jamais l'intérieur), puis seulement sa position quand il bouge. Le client
la dessine à la limite de la distance de vue, réduite d'autant : à l'écran, la taille est la bonne. Aucun chunk n'est chargé pour ça.
