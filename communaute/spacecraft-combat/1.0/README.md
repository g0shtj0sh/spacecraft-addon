# SpaceCraft Combat 1.0

Addon de **SpaceCraft** qui refait le combat de vaisseaux : 20 armes en 9 types de dégâts, impulsions EMP et tourelle anti-IEM, avaries progressives, gestion de l'énergie, groupes de tir et trois ordinateurs de visée.

Le jar de SpaceCraft n'est ni modifié, ni recopié, ni embarqué.

![Viseur militaire](docs/captures/05_viseur_3_military.png)

- [Réglages, coûts, munitions et PV](docs/configuration.md)
- [Branchement sur SpaceCraft et limites](docs/compatibilite.md)

## Versions

| Élément | Version |
|---|---|
| Minecraft | 26.2 |
| Java | 25 |
| Fabric Loader | 0.19.5 ou plus (essayé avec 0.20.1) |
| Fabric API | 0.161.0+26.2 |
| SpaceCraft | 0.4.1 (essayé avec `8411857a`) |

## Installation

**Client et serveur ont besoin des mêmes fichiers.** Mets dans `mods` :

1. Fabric API ;
2. `spacecraft-0.4.1.jar` ;
3. `spacecraft-combat-1.0.jar`.

Sauvegarde le monde avant la première utilisation.

### Sur un serveur : armes actives d'office

SpaceCraft seul coupe toutes les armes en multijoueur. Avec l'addon, **elles tirent sans rien configurer**, celles de SpaceCraft comprises. Les chocs et les explosions de réacteurs peuvent alors aussi abîmer les vaisseaux et les bases des autres joueurs.

Un administrateur (niveau 3) peut les couper :

```
/spacecraft weapons mode off
```

`mode auto` les réactive. Pour retrouver la règle de SpaceCraft, mets `multiplayerWeapons` à `false` dans `reglages.json`.

Un vaisseau doit aussi avoir un propriétaire ou un pilote pour blesser un vaisseau adverse.

## Prise en main

1. Pose les armes, soude-les et relie-les au réseau d'énergie. Les blocs sont dans l'outil de construction de SpaceCraft, les munitions à l'assembleur.
2. Assieds-toi au poste de pilotage et ouvre le terminal de combat (**M**).
3. Dans **Armes**, range chaque arme dans un ou plusieurs groupes, puis active les groupes voulus.
4. Tire avec le **clic d'attaque** maintenu.
5. Pour l'aide à la visée, ajoute un ordinateur de visée, puis désigne un vaisseau avec **V**.

### Essayer sans rien fabriquer

Le **générateur créatif** (onglet créatif de SpaceCraft, apparence du petit réacteur) fournit une énergie infinie sans carburant dès qu'il est posé en créatif. Il n'a aucune recette, et les impulsions EMP ne l'arrêtent pas.

### Touches par défaut

| Touche | Action |
|---|---|
| Clic d'attaque | Tirer avec les groupes actifs |
| M | Terminal de combat |
| V / H | Désigner la cible / la lâcher |
| U | Axes de tir |
| Y | Points d'avance |
| ² (à gauche du 1) | Arme suivante : allume le groupe suivant, coupe les autres |
| Pavé 1 à 6 | Activer ou couper un groupe |
| Pavé + | Suivre le groupe suivant |
| Pavé * | Profil d'énergie suivant |
| Pavé 0 (maintenu) | Forcer la réserve |

Elles se changent dans Options, Commandes, « SpaceCraft Combat ». Une seconde touche de tir et une touche par profil y sont aussi, sans touche par défaut.

### Groupes

Il y a 6 groupes, que l'on peut renommer. Chacun tire en salve ou en alternance et a son poids dans le partage de l'énergie. Une arme inscrite dans deux groupes ne tire qu'une fois.

### Cible et ordinateurs de visée

La cible se désigne jusqu'à 1 500 m, en vue directe. Une cible perdue ne revient jamais seule : il faut la désigner de nouveau.

| Ordinateur | Énergie | Ce qu'il apporte |
|---|---:|---|
| Aucun | – | Axes de tir |
| Basique | 25 kW | Cadre, distance et mouvement de la cible |
| Avancé | 100 kW | Plus le point d'avance du groupe suivi |
| Militaire | 250 kW | Plus un point d'avance par groupe et l'estimation du bouclier |

Un seul ordinateur sert à la fois ; les autres sont des secours. **Le point d'avance est une aide** : il ne dévie jamais un tir. Oriente le vaisseau pour amener l'axe de l'arme sur le repère.

### Projectiles et explosions

Chaque arme à projectile a son modèle ; les lasers restent des rayons instantanés. Un tir lointain est affiché plus gros pour rester visible, mais **sa zone de touche ne change pas**.

Les missiles, la torpille et l'obus d'artillerie explosent sur le rayon réel de leurs dégâts, et l'explosion suit le vaisseau touché. Si un bouclier arrête le tir, l'anneau cyan la remplace.

### Sons

Les murs étouffent les armes : chaque bloc plein entre toi et le tir, dans le monde ou dans un vaisseau, enlève 30 % du son et ses aigus. Une vitre arrête moins, la laine deux fois plus, et une ouverture proche laisse passer le son.

Chaque arme a son propre son de départ, en trois variantes. Le railgun monte en charge pendant 2 s et se tait si tu lâches. Les missiles, la torpille et l'artillerie ont chacun leur explosion, plus grave et plus longue selon la puissance. Le son suit le vaisseau qui tire et porte de 64 à 192 blocs selon l'arme. Le volume se règle dans Options, Musique et sons, **Blocs**.

### Énergie

Un tir disparaît en quittant les chunks chargés par le serveur : avec 10 chunks de distance de vue, compter environ 160 m autour d'un joueur, quelle que soit la portée de l'arme.

Le **répartiteur de puissance** ouvre les profils : Équilibré, Offensif, Défensif, Poursuite, Fuite et Perso. *Fuite* coupe les armes, même un tir déjà chargé. Il gère aussi une réserve de batterie de 0, 10, 25 ou 40 %. Les valeurs affichées suivent le profil choisi ; en modifier une passe en Perso.

Le **relais de délestage** fonctionne sans le répartiteur. Quand l'énergie manque, il coupe dans l'ordre l'industrie, les armes secondaires, puis les armes primaires.

## Droits

| Personne | Peut faire |
|---|---|
| Pilote autorisé par SpaceCraft | Tirer, désigner, régler groupes et énergie |
| Joueur qui a le droit natif de configurer le bloc | En plus : changer les groupes d'une arme, le mode anti-IEM |
| Passager | Rien, et il ne reçoit aucun état interne du vaisseau |
| Opérateur, niveau 2 | `/spacecraftcombat status` et `reload` |
| Administrateur, niveau 3 | `/spacecraft weapons …` (commande de SpaceCraft) |

Le serveur revérifie chaque ordre.

## Réglages et migration

Les fichiers sont dans `config/spacecraft_combat/`, voir [configuration.md](docs/configuration.md). Un `armement.json` des schémas 2 à 5 passe tout seul au schéma 6, et l'original est gardé à côté en `.bak`. Un schéma plus récent est refusé sans toucher au fichier.

## Désinstallation

1. Sauvegarde le monde.
2. Démonte les blocs de l'addon, sinon Minecraft les efface.
3. Retire le jar.

La Gatling et le lance-missiles natifs restent en place et reprennent leurs valeurs d'origine. Pour retrouver ces valeurs **sans** désinstaller, mets `rebalanceNativeWeapons` et `strictTurrets` à `false`.

## En cas de problème

| Symptôme | Cause probable |
|---|---|
| Le jeu refuse de démarrer et cite `spacecraft` | SpaceCraft absent ou autre version que 0.4.x |
| Erreur qui cite `spacecraft_combat.mixins.json` | SpaceCraft a changé : l'addon doit être adapté |
| Connexion au serveur refusée | Versions différentes entre client et serveur |
| Aucune arme ne tire en multijoueur | Armes coupées par un administrateur : `/spacecraft weapons mode auto` |
| Une arme ne tire pas | Regarde son état dans le terminal : groupe coupé, énergie, munitions, avarie ou profil Fuite |
| Un réglage ne change rien | `/spacecraftcombat reload` indique l'erreur |

## Compiler

Il faut un JDK 25 et `libs/spacecraft-0.4.1.jar`. Commandes vérifiées sous Windows :

```powershell
.\gradlew test
```

```powershell
.\gradlew build
```

`build` lance aussi les essais serveur. Le jar sort dans `build/libs/spacecraft-combat-1.0.jar`.

## Reproduire les essais de visée

```powershell
.\gradlew runClientGameTest
```

Cette commande démarre un serveur dédié et un vrai client, monte la scène du § 11 (cible à 200 m, 40 m/s de travers), essaie les trois ordinateurs, tire, puis range les captures dans `build/run/clientGameTest/screenshots`.

| Tir | Orientation | Résultat attendu |
|---|---:|---|
| Ionique | 5,7° | Touche |
| Plasma moyen | 5,7° | Manque |
| Plasma moyen | 15,5° | Touche |

| Basique | Avancé | Militaire |
|---|---|---|
| ![](docs/captures/05_viseur_1_basic.png) | ![](docs/captures/05_viseur_2_advanced.png) | ![](docs/captures/05_viseur_3_military.png) |

## Licence

SpaceCraft Combat est sous [licence MIT](LICENSE) : tu peux le réutiliser et le modifier en gardant la mention de l'auteur. Cette licence ne couvre pas SpaceCraft, qui reste « tous droits réservés » et n'est pas fourni ici.
