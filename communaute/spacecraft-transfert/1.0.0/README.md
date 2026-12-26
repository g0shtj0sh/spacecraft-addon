# SpaceCraft Transfert

Addon Fabric pour **[SpaceCraft](https://github.com/yourcalico35-source/spacecraft)** (mod d'Oxilac) : un joueur peut donner la
propriété de son vaisseau à un autre. Créé par Feroz.

Ce projet est indépendant : SpaceCraft n'est pas inclus et reste la propriété de ses auteurs.

> **État : jouable.** La 1.0.0 a passé des essais automatiques avec SpaceCraft 0.3.0, sur un serveur d'essai et dans un vrai client, avec des
> joueurs simulés. Pas encore essayée sur un vrai serveur public.

![Proposer un vaisseau](apercu/1_proposer.png)

## Prérequis
| | Version |
|---|---|
| Minecraft | 26.2 |
| Java | 25 |
| Fabric Loader | 0.19.5 ou plus |
| Fabric API | pour 26.2 |
| SpaceCraft | 0.3.0 ou plus |

Le serveur doit installer l'addon. Pour les joueurs, c'est conseillé : sans lui, pas d'écran, mais les commandes et les boutons du chat
marchent.

## Donner un vaisseau
1. Taper `/transfert`, choisir le vaisseau, puis le joueur, et cliquer sur **Proposer**.
2. L'autre joueur a deux minutes pour accepter ou refuser, dans le chat ou dans l'onglet **Reçues** de `/transfert`.

| Commande | Effet |
|---|---|
| `/transfert` | ouvre l'écran |
| `/transfert donner <joueur>` | propose le vaisseau où l'on est assis, sinon celui que l'on regarde, sinon celui qui nous porte |
| `/transfert accepter` | accepte la dernière proposition reçue |
| `/transfert refuser` | la refuse |
| `/transfert annuler` | retire sa dernière proposition |

## Ce qui change de main
Tout le vaisseau, avec son contenu et ses parties articulées (rotors, charnières, pistons). Droits, sièges, tourelles, caméras et pilotage
à distance suivent aussitôt : l'ancien propriétaire n'y a plus accès, sauf s'il est dans le groupe du nouveau.

Les programmes et réglages des blocs restent en place : à vérifier après avoir reçu un vaisseau.

## Règles
- Seul le propriétaire peut donner son vaisseau, pas les membres de son groupe.
- Rien ne se fait sans l'accord de celui qui reçoit.
- La limite de vaisseaux de SpaceCraft s'applique à celui qui reçoit.
- Le vaisseau doit être chargé et détaché de tout autre vaisseau ou base. Posé sur son train d'atterrissage, il peut être donné.
- Les deux joueurs doivent être connectés ; un départ annule la proposition.
- Trois propositions par minute au plus à un même joueur.
- Chaque transfert est écrit dans le journal du serveur : vaisseau, lieu, ancien et nouveau propriétaires.

L'addon ne gère pas de paiement, et ne concerne pas les bases.

## Compiler
1. Copier `spacecraft-0.3.0.jar` dans `libs/`.
2. Lancer `./gradlew build` (Windows : `.\gradlew build`).
3. Le jar est dans `build/libs/`.

Essais : `./gradlew runGameTest` (serveur) et `./gradlew runClientGameTest` (vrai client, avec captures dans
`build/run/clientGameTest/screenshots/`).

## Licence
[MIT](LICENSE). Voir aussi [CHANGELOG.md](CHANGELOG.md).
