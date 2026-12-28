# Creatif SpaceCraft

*Addon non officiel pour SpaceCraft.*

Des objets créatifs pour construire et tester SpaceCraft vite. Ils sont violets pour qu'on les repère
d'un coup d'œil, et ils restent créatifs une fois posés, assemblés dans un vaisseau ou imprimés depuis un plan.

- **Côté** : client **et** serveur.
- **Dépend de** : SpaceCraft 0.4.0, Fabric API, Minecraft 26.2. Avec SpaceCraft 0.3.0, garde la version 0.9.2 ; avec la 0.2.0, la 0.7.2.
- **Serveur officiel** : pas essayé avec la 0.9.4. Il contrôle les mods à l'entrée et peut refuser ceux qui ne sont pas dans le launcher officiel :
  pour y jouer, retire cet addon. Ses fonctions marchent en solo et sur les serveurs qui l'ont.
- **Shaders** : BSL et Photon pas essayés avec la 0.9.4.

## Passer à SpaceCraft 0.4.0
- Les blocs créatifs et les plans d'un monde ou d'un dossier 0.3.0 sont repris.
- Le grand conteneur, les deux réservoirs et la soudeuse de vaisseau posent maintenant les nouveaux blocs de la 0.4.0. Les anciens, déjà posés, restent créatifs.
- SpaceCraft enregistre lui-même les parties mobiles dans un plan ; Creatif y ajoute leurs réglages et leurs marques violettes.

## Passer de la 0.7 à la 0.8.0
- **Aucun module commun** : si l'ancien « SpaceCraft Addons Core » (`sc_addons_core`) est dans ton dossier `mods`, seul ou dans un autre
  addon, retire-le, sinon le jeu refuse de démarrer.
- **Ouvre ton monde avec la 0.8.0 dès le premier lancement en SpaceCraft 0.3.0** : les blocs violets et les plans de la 0.7 sont repris.
  Un monde déjà ouvert en 0.3.0 sans Creatif a perdu ses marques violettes : les blocs posés avec un objet créatif redeviennent violets
  tout seuls, ceux venus d'un plan imprimé redeviennent des blocs normaux.
- **Hologramme** : tout bleu, les blocs créatifs n'y sont plus teintés en violet. Ils redeviennent violets une fois posés.

## Les objets
| Objet | Effet |
|---|---|
| Blueprint créatif | écris un plan dessus comme sur un plan normal ; clic droit = les blocs du vaisseau sont posés d'un coup (non assemblés), avec un aperçu en hologramme ; Maj + clic droit = tourner de 90° ; Maj + clic droit dans le vide = décharger le plan ; CTRL + clic droit sur un vaisseau assemblé = le supprimer ; plan vierge : Maj + clic droit le supprime aussi |
| Batterie / batterie avancée | toujours pleines, sortie illimitée |
| Petit / grand réacteur | 10 fois leur puissance, sans uranium |
| Réservoirs H2 / O2 | toujours pleins |
| Petit / grand conteneur | ce qu'on y prend ne diminue jamais |
| Soudeuse de vaisseau | composants infinis, soude 1 000 fois plus vite |

## La bibliothèque des plans
Clic droit dans le vide avec le Blueprint créatif : liste des plans du PC (dossier `blueprints`),
recherche, aperçu 3D qui tourne, charger, décharger, renommer, supprimer, ouvrir le dossier.
Blueprint vierge + clic droit sur un de tes vaisseaux : l'enregistrer en plan, avec son nom.

**Aperçu des gros plans (0.9.1)** : un plan trop détaillé affiche un aperçu simplifié au lieu de « Trop détaillé pour l'aperçu ».
Les petits plans ne changent pas. Les écrans propres à SpaceCraft (projecteur) gardent leur message.

**Écran des plans réécrit (0.9.2)** : mêmes boutons aux mêmes places. Un renommage raté dit maintenant pourquoi, et un texte coupé se lit en entier au survol.

**Décharger le plan (0.7.1)** : Maj + clic droit dans le vide, ou le bouton « Décharger » de la bibliothèque. Le Blueprint redevient vierge ;
le fichier du plan et les vaisseaux déjà posés ne changent pas. Le serveur doit avoir la 0.7.1 (sinon le bouton est grisé).

**Supprimer un vaisseau** : CTRL + clic droit sur un vaisseau assemblé ou, avec un Blueprint vierge, Maj + clic droit (0.9.4). Il disparaît sans débris ni objets, **sans retour en arrière**.
Ce qui y tient par un rotor, un piston ou une charnière part avec lui ; un vaisseau seulement amarré reste. Il faut le mode créatif et le droit
de démonter ce vaisseau. Refusé si un autre joueur est à bord, si tu es assis ou si tu cours. Le serveur doit avoir la 0.7.2, et la 0.9.4 pour Maj.
En vol, Maj sert aussi à descendre : le premier Maj + clic droit prévient, le second sur le même vaisseau dans les 3 secondes le supprime.
Avec un plan chargé, Maj + clic droit garde son rôle : tourner ou décharger. Le clic droit simple avec un plan vierge enregistre toujours le vaisseau.

## Un plan garde le vaisseau entier (0.9.0)
SpaceCraft seul n'écrit que les blocs dans un plan. Creatif y ajoute tout le reste :

| Quoi | Exemples | Qui le retrouve |
|---|---|---|
| Réglages | noms, groupes, barres d'actions, boutons, minuteries, capteurs, trieurs, portes, puissance, articulations, roues, texte des programmes | tout le monde |
| États | programme en marche et sa mémoire, minuterie en cours, points de route, plan d'un projecteur | l'auteur du plan |
| Contenus | objets, énergie, gaz, carburant, munitions | l'auteur, en mode créatif, avec le Blueprint créatif |
| Parties mobiles | tout ce qui est construit sur les charnières, rotors et pistons, même l'une sur l'autre, avec l'angle, la peinture et les réglages | avec le Blueprint créatif |

Le vaisseau se pose dans n'importe quel sens, et chaque copie ne commande que ses propres blocs.
À l'enregistrement, le jeu dit combien de parties mobiles sont gardées, et ce qui ne l'est pas.

- **Réenregistre tes vaisseaux à parties mobiles** : un plan enregistré avant la 0.9.0 ne les contient pas.
- **Projecteur et soudeuse** : ils gardent le fonctionnement de SpaceCraft et ne reposent pas les parties mobiles.
- **Hologramme** : il ne montre que la coque. S'il n'y a pas la place pour une partie mobile, rien n'est posé et le jeu dit où ça bloque.
- **À qui est ce plan** : le serveur signe chaque plan avec sa propre clé (`config/sc_creatif-signature.key`, à ne pas partager).
  Un ancien plan, ou un plan d'un autre serveur, demande un clic pour être reconnu comme le tien.
- **Plan d'un autre joueur** : programmes à l'arrêt, capteurs et contrôleurs éteints, tourelles sans cible, aucun contenu.
- **Avant de partager un plan** : contenus, mémoires de programmes et points de route sont écrits dans le fichier.
- **Action vers un bloc hors du vaisseau** (ta base, par exemple) : retirée, un message te le dit.
- **Jamais gardés** : le propriétaire (c'est celui qui pose), un pilote automatique en route, un vaisseau amarré par connecteur,
  le contenu des blocs de Minecraft (coffre, panneau).
- **Limites** : 32 parties mobiles, 512 Kio par plan, et la limite de blocs du serveur.
- **Tout le monde doit passer en 0.9.0 ou plus récent**, serveur compris : un joueur resté en 0.8.0 perd les parties mobiles quand il renvoie un plan.

## Commandes (op)
- `/sccreatif vider` en visant un conteneur : le vide (Maj + clic et les touches 1 à 9 donnent une copie, la case reste pleine).
- `/sccreatif` : donne tous les objets ; `/sccreatif plan` : rend créatif le premier plan écrit du sac.
- `/sccreatif remplir` en visant un conteneur : une pile de chaque composant de construction et des munitions.
- `/sccreatif violet [rayon]` : passe en violet les blocs créatifs d'un ancien monde.
- `/sccreatif verif` : vérifie que tout est bien chargé.

## Comment c'est fait
Aucun nouveau bloc et aucun bloc de SpaceCraft modifié : un objet créatif est l'objet normal de SpaceCraft
avec une marque, et le bloc posé reçoit une marque « créatif » rangée à part par l'addon (au sol ou dans
le vaisseau). Des mixins changent seulement le comportement et la couleur des blocs marqués.
La 0.8.0 reprend les marques écrites par la 0.7.