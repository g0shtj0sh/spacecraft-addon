# Josh's Utilities

*Addon non officiel pour SpaceCraft.*

Des machines pour ton vaisseau ou ta base : un champ de force qui garde l'air du hangar, un bouclier, un camouflage, un stockage central, un aspirateur, une sono et un jukebox avec ses enceintes. Tout se construit en survie, dans le menu de construction de SpaceCraft, avec ses composants.

- **Côté** : client **et** serveur.
- **Il faut** : Minecraft 26.2, Fabric, Fabric API et SpaceCraft 0.3.0.
- **Conseillé** : Simple Voice Chat, sur le serveur et chez chaque joueur. Il porte la voix de la Sono, les MP3 et les radios du jukebox. Sans lui, la Sono garde ses trois sons et le jukebox ne joue que YouTube.
- **Serveur officiel** : pas essayé. Il contrôle les mods à l'entrée et peut refuser ceux qui ne sont pas dans le launcher officiel : pour y jouer, retire cet addon.
- **Shaders** : essayé sans shader, avec BSL et avec Photon.

## Les machines
### Champ de force
Un voile de lumière ferme la porte du hangar : l'air reste dedans, toi et ton vaisseau passez à travers.
1. Forme un rectangle fermé avec les rails, 24 blocs de côté au plus.
2. Pose la commande à 12 blocs au plus : elle trouve le cadre toute seule.
3. Choisis qui passe : équipage, vaisseaux, objets, inconnus.

Sans courant, le champ tient une seconde, puis l'air s'échappe.

### Générateur de bouclier (vaisseau seulement)
Une bulle encaisse les tirs, les explosions et les collisions à la place de la coque.
- **Réserve** : 3 000 points, plus 4 par bloc du vaisseau. Elle se recharge toute seule.
- **Trois modes** : toujours levé, seulement sur menace (il consomme moins en attendant et se lève au premier choc, déjà encaissé), ou coupé.
- **S'il casse** : le choc qui le brise est absorbé en entier, puis il est en panne 15 secondes.
- À bord, un petit témoin montre la réserve et le côté touché.

### Générateur de camouflage (vaisseau seulement)
Le vaisseau devient presque invisible pendant 3 minutes au plus : il reste un léger contour. La réserve vide se remplit en 6 minutes environ. Tu choisis s'il se coupe quand tu tires ou quand tu es touché.

### Stockage central
Un seul écran pour tous les conteneurs reliés par convoyeur : cherche, trie, prends, range. Il ne garde rien lui-même, et respecte les droits de chaque conteneur.

### Aspirateur et bouches d'aspiration
Les bouches attirent les objets au sol, jusqu'à 9 blocs, et les envoient dans la soute par convoyeur. L'aspirateur leur donne le courant et choisit : tout, seulement une liste, ou tout sauf une liste (18 objets au plus).

### Sono : station et haut-parleurs
Prends le micro de la station : ta voix sort des haut-parleurs du vaisseau, de 50 à 500 blocs. Trois effets de voix (claire, légère, mégaphone), plus une sirène, un klaxon et une alarme. Ce que tu dis dans un groupe vocal privé n'est jamais diffusé.

### Jukebox et enceintes
De la musique dans tout le vaisseau, au même instant pour tout le monde.
- **Quoi jouer** : les MP3 que le propriétaire du serveur met dans un dossier, des radios, l'adresse d'un MP3 sur un site qu'il a permis, ou une musique YouTube (à lire plus bas). Aucune musique n'est fournie.
- **Écran** : lecture, pause, suivant, volume, portée (100 blocs au plus au départ) et une file de 20 musiques.
- **Qui peut changer** : toi, ton équipage, ou tout le monde (3 musiques en attente chacun).
- **Enceintes** : pose-les dans les autres pièces, elles se relient seules. Tu n'entends que la plus proche.
- **Son dans l'espace** : sourd d'une pièce étanche à l'autre (chaque pièce doit avoir une bouche d'aération), muet dehors dans le vide. Les deux se coupent.
- **Pour toi seul** : ton volume, couper ce jukebox, baisser la musique quand quelqu'un parle, et un mode streamer qui coupe tout ce qui n'est pas marqué libre de droits (une aide, pas une garantie).
- **Spotify** : jamais lu dans le jeu. Tu peux seulement coller un lien de Jam, que chacun ouvre dans son Spotify.

## Ce que ça coûte à construire
| Machine | Rubrique du menu | Composants |
|---|---|---|
| Rail de champ de force | Survie | 2 plaques d'acier, 1 petit tube d'acier, 1 supraconducteur |
| Commande de champ de force | Survie | 4 plaques d'acier, 4 ordinateurs, 1 écran, 2 supraconducteurs |
| Générateur de bouclier | Armes | 40 plaques d'acier, 20 supraconducteurs, 12 cellules d'énergie, 20 ordinateurs, 1 écran |
| Générateur de camouflage | Utilitaires | 30 plaques d'acier, 16 supraconducteurs, 12 verres pare-balles, 24 ordinateurs, 1 écran |
| Stockage central | Logistique | 10 plaques d'acier, 8 ordinateurs, 2 écrans, 2 moteurs |
| Aspirateur | Logistique | 6 plaques d'acier, 4 moteurs, 2 grands tubes d'acier, 2 ordinateurs |
| Bouche d'aspiration | Logistique | 3 plaques intérieures, 2 petits tubes d'acier, 1 moteur |
| Station Sono | Utilitaires | 3 plaques d'acier, 4 ordinateurs, 1 écran, 2 composants radio |
| Haut-parleur | Utilitaires | 3 plaques d'acier, 1 petit tube d'acier, 1 moteur, 1 composant radio |
| Jukebox | Utilitaires | 6 plaques d'acier, 4 ordinateurs, 2 écrans, 2 composants radio |
| Enceinte | Utilitaires | 2 plaques intérieures, 1 moteur, 1 composant radio |

## Ce que ça consomme
| Machine | Courant |
|---|---|
| Champ de force | 10 kW par bloc d'ouverture |
| Bouclier | 500 kW levé, 125 kW en veille, 4 MW en recharge |
| Camouflage | 4 kW par bloc du vaisseau, 1 MW au moins ; la moitié en recharge |
| Stockage central | 50 kW |
| Aspirateur | 200 kW, bouches comprises |
| Station Sono | 60 kW, plus 180 kW par haut-parleur réglé à 300 blocs pendant qu'on parle |
| Jukebox | 20 kW, plus 10 kW par enceinte |

## Musiques YouTube (facultatif)
Colle le lien d'une vidéo ou d'une playlist (20 musiques au plus) dans le jukebox : tu entends **le son seul**, sans image, placé au jukebox et à ses enceintes, au même instant pour tous. Rien d'autre à installer, même pas Simple Voice Chat.

**À savoir avant de dire Oui :**
- **Ce n'est pas officiel.** Cet addon n'a aucun lien avec YouTube ni Google. Le son est pris sans leur lecteur : c'est **en dehors des conditions d'utilisation de YouTube**. À toi de décider, et chacun est responsable des droits de ce qu'il fait jouer.
- **On te demande d'abord.** Rien n'est téléchargé et YouTube n'est pas contacté avant ton Oui. Il faut alors deux outils, une seule fois : 26 Mo sous Windows, 44 sous Linux, 40 sur Mac.
- **YouTube voit ton adresse internet**, comme sur son site, car chaque joueur va chercher le son lui-même. Le serveur Minecraft ne contacte jamais YouTube.
- **Les outils** : yt-dlp et QuickJS-ng, pris seulement à leurs publications officielles sur GitHub. Leur empreinte est vérifiée avant chaque lancement (pour yt-dlp, avec la signature de ses auteurs) ; si elle ne correspond pas, rien n'est lancé. yt-dlp se met à jour tout seul, avec le même contrôle.
- **Ce que les autres peuvent faire** : choisir une vidéo, jamais une adresse ni une commande. Aucun compte ni cookie n'est utilisé.
- **Refusés** : vidéos privées, payantes, réservées à un âge, directs, et plus de 2 heures. Le jukebox passe alors à la suite.
- **Attente** : de 4 à 30 secondes pour la première musique ; la suivante est préparée d'avance.
- **Ça peut casser** quand YouTube change. Le jukebox le dit et passe à la suite.

**Couper** : la touche du jukebox (virgule au départ, à changer dans les commandes, catégorie SpaceCraft) ou le bouton de la page « Pour moi » coupe pour toi seul. Le mode streamer coupe toujours YouTube. L'administrateur peut l'interdire sur son serveur : `"jukeboxYoutube": false` dans `config/joshs_utilities.json`.

**Tout enlever** : supprime le dossier `joshs_utilities-youtube` de ton jeu. Les sons, eux, sont effacés à chaque fermeture (300 Mo au plus).

## Pour les serveurs
Tout se règle dans `config/joshs_utilities.json` : couper une machine, sa puissance, la force du bouclier, la durée du camouflage, la portée de la sono. Relu au démarrage.
- **Musiques** : mets tes MP3 dans `config/joshs_utilities/musiques`, relu sans redémarrer ; ceux du dossier `libres` sont marqués libres de droits. Tu réponds des droits de ce que tu diffuses.
- **Au départ, aucun site n'est permis ; YouTube l'est** (chaque joueur choisit pour lui). Réglages : `jukeboxSites`, `jukeboxRadios`, `jukeboxYoutube`.
- **Sécurité** : un MP3 ou une radio est lu par le serveur, seulement en https, sur les sites permis, jamais vers un réseau privé. Fichier de 20 Mo au plus.

## Bon à savoir
- **Bouclier** : il ne protège ni du meulage, ni les joueurs, ni une base au sol. Une TNT collée à un petit vaisseau vide la réserve d'un coup.
- **Camouflage** : quelques pièces du cockpit et les joueurs à bord peuvent rester visibles de dehors. L'eau et les particules devant le vaisseau passent derrière lui.
- **Bouche d'aspiration** : sur un vaisseau, elle ne voit pas les murs entre elle et l'objet.
- **Champ de force** : un passager n'est pas contrôlé un par un, c'est son vaisseau qui l'est.
- **Sono** : si tu coupes un joueur dans le vocal, tu l'entends encore par les haut-parleurs ; baisse alors le volume « Sono des vaisseaux ».
- **Client et serveur ensemble** : un serveur qui a l'addon refuse un joueur qui ne l'a pas.
- **Avant de retirer l'addon** : démonte ses machines, sinon ces blocs disparaissent du monde.

## Ce qui est essayé, et ce qui ne l'est pas
- **Essayé** : toutes les machines sur un serveur, redémarrage compris ; écrans et effets en jeu sans shader, avec BSL et Photon ; deux vrais jeux reliés, un par ordinateur, pilotés par un programme : même musique au même instant, droits du propriétaire et d'un invité, son YouTube téléchargé et entendu, et un son envoyé dans le micro de la Sono, entendu à 120 blocs et plus du tout à 320 (portée réglée à 300).
- **Fluidité** : installé, effets éteints, aucune perte mesurable d'images par seconde sur un PC de jeu (RTX 5060 Ti). Côté serveur, 128 machines en marche prennent moins de 0,4 ms par tick, sur les 50 ms disponibles ; 16 jukebox qui jouent, environ 0,15 ms.
- **Pas essayé** : le serveur officiel ; plus de deux jeux à la fois ; un vrai combat entre deux joueurs ; une vraie voix parlée au micro ; Mac.

## Comment c'est fait
Aucun bloc ni fichier de SpaceCraft n'est modifié ou copié : l'addon ajoute ses propres blocs et se branche sur SpaceCraft pendant le jeu. Modèles, textures, sons et effets faits pour lui. Code ouvert, licence MIT.

**Merci à** : Concentus de Logan Stromberg (décodeur Opus, licence BSD, embarqué dans le jar). Téléchargés chez toi seulement si tu dis Oui, jamais fournis ici : yt-dlp (code Unlicense, programme distribué en GPLv3 ou plus) et QuickJS-ng (licence MIT).

## Compiler
Java 25, `libs/` rempli (`outils/recuperer-libs.sh`) avec `spacecraft-0.3.0.jar` copié depuis ton dossier `mods`, et ces bibliothèques publiques à y ajouter :
- `voicechat-api` 2.6.x et `lame4j` 2.1.x, dépôt Maven de leur auteur : https://maven.maxhenkel.de ;
- `lwjgl` et `lwjgl-openal` 3.4.1, les mêmes que Minecraft : https://repo1.maven.org/maven2/org/lwjgl ;
- `concentus` 1.0.2, embarqué dans le jar, pas fourni ici (aucun binaire dans le code). Depuis la racine du dépôt : `python3 addons/joshs-utilities/outils/concentus.py libs`.
  Le script le prend sur Maven Central (https://repo1.maven.org/maven2/io/github/jaredmdobson/concentus/1.0.2/concentus-1.0.2.jar, sha256 `3584da8a1ac7e0814a03ce3c1b1e70250bf7b07668bc39eea1048796d6471ce3`), vérifie l'empreinte, y ajoute sa licence et sa fiche Fabric sans toucher aux classes, puis le met dans `res/META-INF/jars/` et `libs/` (sha256 `5c38b96d923a17de9d6a3f6a043c673f2ef8b3cfa0b2dc9584183b9a54bdf442`).

Puis `bash outils/compiler.sh joshs-utilities`. Les autres servent à compiler seulement : elles ne sont ni dans le jar ni ici.
