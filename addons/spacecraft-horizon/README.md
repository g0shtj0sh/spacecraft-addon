# SpaceCraft Horizon

*Addon non officiel pour SpaceCraft.*

Les vaisseaux restent visibles de très loin (jusqu'à 4 000 blocs), avec leur forme et leur peinture. Et ton vaisseau ne disparaît plus quand tu voles plus vite que l'arrivée du terrain.

- **Côté** : client **et** serveur (les deux doivent l'avoir pour voir au loin).
- **Dépend de** : Fabric API, Minecraft 26.2 et SpaceCraft : 0.4.0 ou 0.4.1 à partir de Horizon 1.0.5, 0.3.0 pour Horizon 1.0.3, 0.2.0 pour Horizon 1.0.2 et avant. Distant Horizons est facultatif, SpaceCraft Painter aussi (avec la 0.2.0 seulement : SpaceCraft a sa propre peinture depuis la 0.3.0).
- **Launcher officiel de SpaceCraft** : il fournit déjà sa propre version de Horizon, la 1.0.2 adaptée à chaque version. Pour essayer celle-ci, **remplace** son fichier `sc-horizon…jar`, n'ajoute pas le nôtre à côté : c'est le même mod.
- **Serveur officiel** : pas essayé. Son contrôle des mods (« SpaceCraft Garde ») peut refuser cette version, parce que le fichier n'est pas celui du launcher officiel. Pour y jouer, garde la version du launcher.
- **Serveur sans Horizon** : les vaisseaux lointains ne s'affichent pas.

## Voir de loin
- La vraie forme du vaisseau, avec ses couleurs, son orientation et son mouvement. Quand tu approches, le vrai vaisseau prend sa place.
- Un vaisseau garé dans une zone que personne ne charge reste visible, à sa dernière position.

## Voler vite
Minecraft cache un vaisseau et son pilote tant que le terrain autour d'eux n'est pas chargé. Horizon les garde à l'écran, en vue extérieure comme en cockpit. Sur un serveur qui n'a pas Horizon, la correction est partielle : le serveur peut encore retirer le vaisseau le temps d'envoyer le terrain.

Avec Distant Horizons et sans shader, ses paysages recouvraient aussi un grand vaisseau en vol rapide, vu de l'extérieur. Depuis la 1.0.2, Horizon repousse cet effacement derrière le vaisseau que tu pilotes. Les paysages ne changent pas.

## Grands vaisseaux
Depuis la 1.0.3, un grand vaisseau reste entier à l'écran au lieu de perdre son avant ou son arrière : avec Distant Horizons, sans lui, et avec un shader comme BSL. Le serveur compte aussi la distance depuis la coque et non depuis le centre : il lui faut la 1.0.3 pour cette partie. Au-delà d'environ 250 blocs de long, SpaceCraft peut figer le vaisseau en vol ; Horizon n'y change rien.

## Terrain lointain, avec Distant Horizons
Depuis la 1.0.5, si le serveur a aussi Distant Horizons (3.4.1 ou 3.5.0), Horizon lui fabrique le terrain au loin là où personne n'est encore allé, sur Terre et dans l'espace. En solo aussi. Rien n'est écrit dans le monde, et les constructions des joueurs ne sont pas remplacées.

**Depuis la 1.0.8, ce qui est miné se voit de loin.** Un astéroïde creusé à la foreuse, un cratère, une tour posée ou enlevée : le paysage lointain suit, sur Terre comme dans l'espace. Si le serveur n'a pas Distant Horizons, un changement fait loin de toi apparaît quand tu repasses à côté. Avec Distant Horizons sur le serveur, une grotte fermée ou une mine à une seule entrée peut paraître bouchée de loin.

**Depuis la 1.0.8, le relief arrive vite.** Un relief simplifié s'affiche d'abord, puis les vrais détails le remplacent peu à peu. Dans un monde neuf en solo, tout était couvert jusqu'à 128 chunks en 3 minutes, contre 5 % avec la 1.0.7.

**Ce que ça coûte.** Plus de paysage à l'écran, donc un peu moins d'images par seconde. Mesuré sur une RTX 5060 Ti, sans shader, avec 256 chunks de paysage :

- presque aucun relief affiché : 311 images par seconde ;
- relief complet, détails encore en fabrication : 265 ;
- relief complet, fabrication arrêtée : 285.

Pas mesuré avec 512 chunks une fois le relief complet, ni sur un PC plus modeste. Si ton jeu ralentit, baisse la distance de rendu de Distant Horizons.

### Le réglage à vérifier
Le relief rapide demande le réglage `generatorPlan` de Distant Horizons sur `SURFACE_THEN_CHUNKS`. C'est sa valeur d'origine : si tu n'y as jamais touché, il n'y a rien à faire. Certains modpacks le changent. Pour vérifier :

1. Ferme le jeu, ou arrête le serveur.
2. Ouvre `config/DistantHorizons.toml` avec le Bloc-notes.
3. Cherche la ligne `generatorPlan` et mets `generatorPlan = "SURFACE_THEN_CHUNKS"`.

En multijoueur, le serveur et le joueur doivent l'avoir tous les deux. Pour revenir à l'ancien fonctionnement, plus lent mais tout de suite détaillé : `"CHUNKS_ONLY"`. Le suivi des blocs minés marche avec les deux.

## Vie privée
Depuis la 1.0.7, Horizon ne montre plus aucun joueur au loin : le serveur n'envoie plus ni leur position ni leur pseudo, quel que soit l'ancien réglage. Les joueurs s'affichent à la distance normale de Minecraft.
Les vaisseaux, eux, restent visibles de loin, avec quelqu'un à bord ou non. Un serveur peut réduire cette distance ou la couper : `/horizon vaisseaux <blocs>` (0 = coupé).

## Réglages
- **Joueur** : `/horizonclient`, ou une touche à choisir dans Options > Commandes (catégorie SpaceCraft) : distance et détail des vaisseaux.
- **Serveur** (op) : `/horizon vaisseaux <blocs>` (0 = coupé), `/horizon endormis <true|false>` (vaisseaux garés dans une zone non chargée). `/horizon` seul : état et mesures. `/horizon lointain` : état du terrain lointain, `off` pour le couper, `on` pour le remettre.

## Comment c'est fait
Le serveur envoie une fois la coque du vaisseau (jamais l'intérieur), puis seulement sa position quand il bouge. Le client la dessine à la limite de la distance de vue, réduite d'autant : à l'écran, la taille est la bonne. Aucun chunk n'est chargé pour ça.
## Compiler
Il faut Java 25. Depuis la racine du dépôt https://github.com/g0shtj0sh/spacecraft-addon : `bash outils/recuperer-libs.sh` télécharge Minecraft, Fabric et Distant Horizons dans `libs/` ; copie toi-même le jar de SpaceCraft 0.4.0 ou 0.4.1 depuis ton dossier `mods` dans `libs/` ; puis `bash outils/compiler.sh spacecraft-horizon`.
