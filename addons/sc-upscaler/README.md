# SC Upscaler

*Version bêta. Addon non officiel pour SpaceCraft.*

SC Upscaler dessine le monde plus petit, puis l'agrandit à la taille de ton écran. La carte graphique a moins de travail : **avec un shader et un grand écran, tu peux gagner des images par seconde**. Il suit les vaisseaux de SpaceCraft quand ils avancent et tournent, pour limiter les traînées.

**À savoir avant tout : il n'aide que si ta carte graphique est à la limite.** Quand c'est le processeur qui limite, ce qui arrive souvent dehors, tu ne gagnes rien. La ligne de F3 te donne ton gain, à l'endroit où tu es.

## Est-ce que ça va t'aider ?
| Tu joues… | À quoi t'attendre |
|---|---|
| **avec un shader, en 1440p, à bord** | un gain dans nos essais : +39 % dans la scène mesurée en 0.4.1 |
| avec un shader, dehors, avec un grand paysage | ça dépend : **aucun gain** dans notre essai en 0.4.1, le processeur limitait |
| **sans shader** | **laisse-le éteint** : aucun gain dans nos essais, et jusqu'à 10 % d'images par seconde en moins |
| dans un très gros vaisseau | gain sans doute plus faible : c'est souvent le processeur qui limite, et le mod n'y peut rien |

Pour savoir chez toi : allume le mod, ouvre **F3** et arrête-toi deux secondes. Une ligne affiche tes images par seconde avec et sans le mod.

## Nos mesures, avec SpaceCraft 0.4.1
Sur un seul PC : RTX 5060 Ti 16 Go, i5-12400F, 32 Go, écran 1440p, avec Distant Horizons et les mods de notre pack. Méthode Intégré, qualité « Qualité (67 %) », sans bouger. Photon dans nos réglages, avec des lampes en plus. Images par seconde, moyenne de trois passages de 15 secondes.

| Scène | Sans | Avec |
|---|---|---|
| Grande pièce à bord, dans l'espace, Photon | 73 | 102 |
| Dehors, devant un X-wing, Photon * | 41 | 41 |
| Dehors, devant un X-wing, sans shader | 110 | 108 |
| Grande pièce à bord, dans l'espace, sans shader | 201 | 181 |

\* Mesuré pendant que le paysage lointain se chargeait encore, ce qui occupe le processeur : à prendre comme un ordre d'idée. Les trois autres lignes sont mesurées après le chargement.

Nos anciennes mesures, avec SpaceCraft 0.3.0 : 80 puis 138 dans une petite cabine sous Photon, 57 puis 107 sous BSL.

## Utilisation
Le mod est **éteint à l'installation**. Tape `/sc_upscaler` pour ouvrir ses réglages, ou choisis une touche dans les options, catégorie SpaceCraft.
1. Clique sur **Réglage conseillé** : il regarde ta carte et ton écran, puis explique son choix.
2. Sinon, commence par **Intégré** et **Qualité (67 %)**.
3. Plus la qualité est basse, plus c'est rapide et flou. **Automatique** l'ajuste pour tenir les images par seconde que tu vises.

« Taille réelle » lisse les bords, sans gain d'images par seconde.

## Les méthodes
| Méthode | Téléchargement | État |
|---|---|---|
| **Intégré** (conseillé) | aucun | essayé avec Photon et BSL |
| **FSR 1**, la plus légère | aucun | essayé avec Photon et BSL |
| **DLSS**, carte NVIDIA RTX | oui | **expérimental** ; plus lent qu'Intégré dans notre essai en 0.3.0 |
| **FSR 4.1**, carte AMD récente | oui | **expérimental, jamais essayé en jeu** : nous n'avons pas de carte AMD |
| **Génération d'images**, intégrée ou DLSS | DLSS seulement | **expérimental** |

**Les fichiers NVIDIA et AMD ne sont pas dans le mod.** Rien n'est téléchargé sans ton clic. L'écran indique la source et la taille : NVIDIA et AMD, sur leurs pages GitHub officielles, avec leur propre licence à accepter, et de petits fichiers de liaison sur la page de PureScale. Un fichier différent de celui prévu est refusé. DLSS et FSR 4.1 demandent Windows.

Ce téléchargement est le seul accès du mod à internet. Ces fichiers sont des bibliothèques Windows (`.dll`), rangées dans le dossier `sc_upscaler_natifs` du jeu, contrôlées puis chargées par le mod. Avec Intégré ou FSR 1, sans génération DLSS, tu n'en as pas besoin.

**La génération d'images** ajoute des images calculées entre les vraies. C'est plus fluide à l'œil, mais le jeu ne répond pas plus vite. Avec DLSS ×2 sous Photon, en Taille réelle, une ancienne mesure donnait 60 images par seconde sans, et 80 affichées avec, dont **40 vraies** seulement. Pas refaite en 0.4.1.

## Défauts connus
- Avec la génération DLSS, un **éclair très bref** peut apparaître quand elle s'arrête, par exemple à l'ouverture d'un menu.
- Dans F3, la mesure coupe le mod moins de deux secondes : l'image peut sursauter.
- Flammes des propulseurs et roues qui tournent : leur mouvement n'est pas suivi, elles peuvent être moins nettes.
- Avec Photon, l'image s'assombrit un court instant quand tu changes la qualité. Le shader fait pareil sans le mod, quand tu redimensionnes la fenêtre.
- Sur une petite fenêtre, le bouton « Télécharger » cache la fin de deux textes dans « Fichiers DLSS et FSR ».
- Après un plantage avec DLSS allumé, le mod coupe DLSS au lancement suivant. C'est voulu.

## Ce qui est essayé, et ce qui ne l'est pas
**Essayé avec SpaceCraft 0.4.1**, seul sur un serveur, avec les mods de notre pack :
- Sur un PC avec une carte graphique RTX : les images par seconde, sans shader et avec Photon dans sa version normale, dehors et à bord. Le paysage lointain de Distant Horizons, identique avec et sans le mod.

Sur une machine sans carte graphique :
- Sans shader : les cinq qualités, Intégré et FSR 1, un vaisseau qui avance et qui tourne, le mod éteint et rallumé plusieurs fois, la fenêtre redimensionnée.
- Le soleil, la lune et les étoiles, sans shader. Le ciel et le sol du vaisseau, avec BSL.
- Le ciel et le sol du vaisseau avec Photon, dans une copie allégée du shader.
- Le menu, la ligne de F3, et le message quand les fichiers DLSS ou FSR 4.1 manquent.

**Pas encore essayé avec SpaceCraft 0.4.1** :
- Les images par seconde avec BSL.
- DLSS et la génération d'images avec leurs fichiers.
- La qualité « Automatique ».
- Les autres shaders que Photon et BSL.
- Une partie à plusieurs joueurs.

FSR 4.1 n'a jamais été essayé, quelle que soit la version.

- **Serveurs** : le mod s'installe chez toi seulement. Nous n'avons pas d'accord pour le serveur officiel de SpaceCraft : ne l'utilise pas là-bas.

**Il faut** : Minecraft 26.2, Fabric et Fabric API. Ne l'installe pas avec PureScale.

## Crédits
Moteur repris de **PureScale 1.4.0 de XsoraS** (CC0), modifié. FSR 1 et la netteté viennent d'AMD FidelityFX (MIT). Notre code est sous licence MIT. NVIDIA, DLSS, RTX, AMD et FidelityFX sont des marques de leurs propriétaires ; ce mod n'a aucun lien avec eux.

## Compiler
Ce projet n'utilise pas Gradle : `build.sh` appelle directement `javac`. Il faut Java 25, `zip`, et un dossier `libs/` à côté de `build.sh`, avec les jars ci-dessous. Ils servent à compiler seulement : ils ne sont ni dans le mod, ni ici.
- Minecraft 26.2 (client) et ses bibliothèques, Fabric Loader, Sponge Mixin, MixinExtras et les modules de Fabric API : `outils/recuperer-libs.sh`, à la racine du dépôt, les télécharge depuis Mojang et Fabric. Ajoute `fabric-resource-loader-v0` 3.3.21, pris au même endroit.
- `lwjgl` et `lwjgl-glfw` 3.4.1 : https://repo1.maven.org/maven2/org/lwjgl
- Sodium 0.9.2 et Iris 1.11.4 pour Minecraft 26.2 : https://modrinth.com
- SpaceCraft : copie son jar depuis ton dossier `mods`.

Puis `bash build.sh`, qui crée `sc-upscaler-0.3.6.jar`.
