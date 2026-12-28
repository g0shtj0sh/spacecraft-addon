# SC Resizer

*Addon non officiel pour SpaceCraft.*

Une pente trop courte ? Un escalier trop bas ? Avec SC Resizer, tu choisis une forme dans l'outil de construction, tu appuies sur **O** et tu tires sur les flèches jusqu'à la bonne taille. Un clic droit, et la pièce entière est posée.

**Bientôt compatible avec mon mod de meubles**, en préparation. L'Escalier de bord que tu vois dans la vidéo fait partie de cette collection ; il est déjà inclus dans SC Resizer, rien d'autre à installer.

## Comment ça marche
1. Prends le Construction Tool et choisis une pente, un coin ou l'**Escalier de bord**.
2. Vise l'endroit où tu veux le poser, puis appuie sur **O**.
3. Règle la longueur (bleu), la hauteur (vert) et la largeur (violet). La pièce s'affiche en vrai devant toi ; ses tailles, son prix et sa masse sont écrits au-dessus de ta barre d'objets.
4. **Clic droit** pour la poser. Soude-la ensuite, comme n'importe quel bloc de SpaceCraft.

## Les commandes
| Touche | Effet |
|---|---|
| **O** | ouvrir ou fermer le réglage (modifiable dans les options, catégorie SpaceCraft) |
| Viser une flèche + **molette** | un cran de plus ou de moins |
| Viser une flèche + **clic gauche gardé** | tirer la flèche |
| **←** **→** | longueur |
| **↑** **↓** | hauteur |
| **Maj** + **←** **→** | largeur |
| **Retour arrière** | revenir à la petite taille |
| **Clic droit** | poser la pièce |
| **Échap** | fermer le réglage |

## Les formes
| Forme | Taille la plus grande |
|---|---|
| **Pente** d'armure, légère ou lourde | 8 de long sur 2 de haut, 2 sur 8, ou 4 sur 4 ; jusqu'à 8 de large |
| **Coin** d'armure, léger ou lourd | 4 blocs dans un sens, ou dans deux sens égaux |
| **Escalier de bord** | 8 de long, 6 de haut, 4 de large ; jamais plus haut que long |

L'escalier a des marches de 25 cm, sans exception : tu le montes à pied, sans sauter.

## Bon à savoir en jeu
- **Survie** : chaque bloc de la pièce se paie, se soude et se meule comme un bloc de SpaceCraft. Pour poser, il faut de quoi commencer tous les blocs de la pièce ; sinon rien n'est posé et rien n'est pris.
- **Si ça ne rentre pas**, le jeu te dit pourquoi et montre ce qui gêne.
- **Au sol et sur les vaisseaux.** Le vaisseau d'un autre joueur est protégé, comme dans SpaceCraft.
- **La collision suit la forme**, par petites marches de 12 cm, comme les pentes de SpaceCraft.
- **La peinture** de SpaceCraft marche sur les pentes et les coins, pas sur l'escalier.

## À savoir avant d'installer
- **Client et serveur** : il faut l'addon des deux côtés. Un serveur qui l'a refuse un joueur qui ne l'a pas.
- **Avec un très gros pack d'addons à blocs** (plus de 131 072 états de blocs au total), prends la 0.1.3 ou plus récent. Avec la 0.1.2, tu pouvais être déconnecté (« Erreur de protocole réseau ») d'un serveur qui n'a pas le Resizer. La correction agit chez celui qui l'installe : un joueur qui n'a pas le Resizer reste refusé par un serveur qui l'a.
- **Si tu retires l'addon**, les pièces réglées disparaissent de ton monde. Retire-les d'abord.
- Une grande pièce est faite de plusieurs blocs : pour enlever une pente de 8, il faut meuler 8 blocs.
- Les tailles avancent bloc par bloc, pas au centimètre.
- Les vitres et les autres formes d'armure ne sont pas réglables pour l'instant.
- Avec une pièce réglée en main, le clic droit la pose même si tu vises un bloc qui s'ouvre (cockpit, conteneur).
- L'escalier est livré sans rambarde.
- Sur un grand écran avec une interface réglée petite (échelle 2 en 1440p), les textes du réglage sont très petits. À l'échelle 4 avec le chat ouvert, le bandeau peut passer sur l'outil tenu en main.
- En armure lourde, il faut aussi des grilles métalliques : l'affichage ne compte que l'acier.
- Dans l'aperçu 3D d'un plan, les pentes et coins réglés apparaissent sans leur peinture.

## Ce qui est essayé, et ce qui ne l'est pas
- **Essayé** : en créatif et en survie, au sol et sur un vaisseau, avec BSL et Photon ; pose, refus, soudure, meulage, peinture, assemblage et désassemblage. Par essai automatique sur serveur : dégâts, réparation, plans enregistrés puis imprimés, projecteur de blocs, étanchéité à l'air. Un joueur qui a le mod peut entrer sur un serveur qui ne l'a pas : il y joue normalement, sans les pièces réglées. Avec 160 blocs d'escalier à l'écran, les images par seconde sont les mêmes qu'avec 160 pentes de SpaceCraft.
- **Essayé pour la 0.1.3**, avec SpaceCraft 0.4.1 et 145 463 états de blocs : zones très variées et vaisseau relus bloc par bloc, sans une erreur, sur un serveur sans le Resizer puis sur un serveur qui l'a, avant et après redémarrage.
- **À savoir** : l'escalier et un coin seul ne ferment pas l'air d'une pièce ; dans un projecteur, l'escalier ne marche que debout.
- **Pas rejoué avec SpaceCraft 0.4.1** : le réglage, la pose et la soudure à la main, essayés en 0.4.0 ; ce code n'a pas changé.
- **Pas mesuré** : les images par seconde et la mémoire dans un très gros pack.
- **Pas essayé** : deux vrais joueurs ensemble, le serveur officiel, un très grand nombre de pièces dans le même monde, le pilotage d'un vaisseau qui en contient, une petite fenêtre de jeu, une barre d'objets déplacée par Custom HUD.

**Il faut** : Minecraft 26.2, Fabric, Fabric API et SpaceCraft 0.4.0 ou 0.4.1 (la version 0.1.0 reste là pour SpaceCraft 0.3.0). Rien d'autre.

## Construire le jar
`python3 construire.py <dossier des bibliothèques> <dossier de sortie>` refait le jar publié, à l'octet près (JDK 25, SpaceCraft 0.4.0 ; détails en tête du fichier). `sections/` est le petit mod embarqué qui corrige la lecture des zones variées.
