# SpaceCraft Peinture Machines

Addon Fabric pour **[SpaceCraft](https://github.com/yourcalico35-source/spacecraft)** (mod d'Oxilac) : le pistolet à peinture du mod, qui ne
peignait que les armures et les vitres, peint aussi les machines, les réacteurs et les propulseurs. Créé par Feroz.

Ce projet est indépendant : SpaceCraft n'est pas inclus et reste la propriété de ses auteurs.

> **État : jouable.** La 1.0.0 a passé des essais automatiques avec SpaceCraft 0.3.0, sur un serveur d'essai et dans un vrai client. Pas
> encore essayée sur un vrai serveur public.

![Six machines peintes](apercu/1_machines.png)

## Prérequis
| | Version |
|---|---|
| Minecraft | 26.2 |
| Java | 25 |
| Fabric Loader | 0.19.5 ou plus |
| Fabric API | pour 26.2 |
| SpaceCraft | 0.3.0 ou plus |

À installer **sur le serveur et chez chaque joueur**. Un joueur qui ne l'a pas voit les machines dans leur gris d'origine.

## Peindre
Rien de nouveau à apprendre, c'est le pistolet à peinture de SpaceCraft :

| Geste | Effet |
|---|---|
| **B**, pistolet en main | choisir la couleur, la finition ou la gomme |
| Clic droit | peint **toute la machine** d'un coup, même si elle occupe plusieurs blocs |
| Accroupi + clic droit | copie la peinture de la machine visée |

- Seule la coque prend la couleur : voyants, écrans, bandes de danger, cuivre et lueurs gardent la leur.
- Les 16 finitions fonctionnent. En néon, c'est toute la coque qui luit.
- Ça marche au sol, dans une station et à bord. La peinture suit à l'assemblage, au désassemblage et dans les plans.
- Une machine coûte l'énergie d'un seul bloc.
- Les armures se peignent toujours bloc par bloc.

![Les finitions](apercu/2_finitions.png)

## Ce qui se peint
- **Énergie** : petit et grand réacteurs, moteur à hydrogène, batteries, panneaux solaires.
- **Propulsion** : propulseurs atmosphériques, ioniques et à hydrogène, petits et grands ; gyroscope.
- **Production** : raffineur, assembleur, kit de survie, générateur O2/H2, réservoirs.
- **Le reste** : conteneurs, convoyeurs, grille d'aération, salle médicale, générateur de gravité, balise, antenne, train d'atterrissage,
  foreuse, soudeuse et meuleuse de vaisseau.

Pas les cockpits, sièges, portes, armes et blocs logiques. La liste est une étiquette de blocs, qu'un datapack peut changer :
`data/spacecraft_peinture_machines/tags/block/peignables.json`.

## À savoir
- Le dôme du grand réacteur est peu éclairé dans SpaceCraft, même sans peinture : sa couleur y paraît plus sombre que sur le socle.
- La commande `/spacecraft paint area` peint une zone bloc par bloc : si elle coupe une machine, seule une partie change de couleur.
- L'addon ne contient aucune texture de SpaceCraft : il calcule les siennes au lancement, à partir de celles du mod ou du pack de textures.

## Compiler
1. Copier `spacecraft-0.3.0.jar` dans `libs/`.
2. Lancer `./gradlew build` (Windows : `.\gradlew build`).
3. Le jar est dans `build/libs/`.

Dans une copie sans `gradle/wrapper/gradle-wrapper.jar`, lancer d'abord `gradle wrapper` avec Gradle 9.7.1.

Essais : `./gradlew runGameTest` (serveur) et `./gradlew runClientGameTest` (vrai client, avec captures dans
`build/run/clientGameTest/screenshots/`).
