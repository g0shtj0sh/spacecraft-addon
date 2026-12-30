# Creatif SpaceCraft

*Addon non officiel pour SpaceCraft.*

Des objets créatifs pour construire et tester SpaceCraft vite. Les blocs sont violets pour qu'on les repère
d'un coup d'œil, et ils restent créatifs une fois posés, assemblés dans un vaisseau ou imprimés depuis un plan.

- **Côté** : client **et** serveur.
- **Dépend de** : SpaceCraft 0.4.1, Fabric API, Minecraft 26.2. Avec SpaceCraft 0.4.0, garde la version 0.9.4 ; avec la 0.3.0, la 0.9.2 ; avec la 0.2.0, la 0.7.2.
- **Serveur officiel** : pas essayé avec la 0.10.1. Il contrôle les mods à l'entrée et peut refuser ceux qui ne sont pas dans le launcher officiel :
  pour y jouer, retire cet addon. Ses fonctions marchent en solo et sur les serveurs qui l'ont.
- **Shaders** : le Dépanneur et le Bâton à vaisseaux sont essayés avec BSL 10.1.10 et Photon 1.4, le reste de l’addon ne l’est pas.

## Venir de SpaceCraft 0.3.0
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

## Le Dépanneur (0.10.1)
En mode créatif, ou pour un opérateur. Il vérifie un vaisseau assemblé ou une base au sol, et dit ce qui ne va pas, pourquoi, et quoi faire. Il peut aussi assembler le vaisseau.

| Geste | Effet |
|---|---|
| Clic droit | vérifier tout le vaisseau, ou revérifier |
| Clic gauche | ouvrir la fiche de la panne (Échap la ferme) |
| Maj + molette | panne suivante |
| Maj + clic droit | le menu : **Décollage**, ou une des 12 familles de pannes |

- **Décollage** : avant de partir, une réponse nette sur tout le vaisseau, pièces mobiles comprises, même s'il n'est pas encore assemblé.
  - Cinq réponses : « Prêt à décoller », « Décolle, mais… », « Ne décolle pas », « À assembler d'abord », « Pas tout vérifié ». Chaque point en faute ouvre sa fiche.
  - Il compare la poussée au poids, là où est le vaisseau, avec le courant et l'hydrogène du moment, et dit le temps de vol à fond et la hauteur atteinte.
  - Il lit seulement : il ne démarre aucun moteur. Comme dans SpaceCraft, la cargaison ne pèse rien.
  - Les blocs violets de cet addon comptent comme inépuisables.
- **12 familles** : air, énergie, gaz et tubes, propulsion, assemblage, machines, commandes, programmes, armement, plans, droits et limites, poids pour le serveur.
- **Me guider** montre la case où poser le bloc. En survie, prends le bloc toi-même ; avec l'outil de construction, il attend que tu aies fini de souder. **Réparer** montre ce qui va changer, demande de confirmer, et s'annule quand un bouton « Annuler » apparaît.
- Il pose aussi les blocs qui manquent, 64 au plus d'un coup : rien n'est pris en créatif, un opérateur en survie paie les composants.
- **Remarques** : quand rien n'est cassé, il signale quand même ce qui peut expliquer un souci (train verrouillé, armes coupées sur le serveur…).
- **Droits** : ceux de SpaceCraft. Il vérifie et répare ton vaisseau et ceux de ton équipe, rien chez les autres. Un opérateur a accès à tout, et tout le monde aussi si la protection des vaisseaux est coupée (cas du solo). Il montre des lignes d'un programme seulement à qui peut déjà l'ouvrir dans le jeu, et ne propose de les corriger qu'à son propriétaire.
- Assembler oublie les réparations faites avant sur la base : elles restent en place, mais ne s'annulent plus.
- Essayé avec deux clients du jeu connectés au même serveur, sur le même PC : chacun son vaisseau, puis les deux sur le même. Pas encore essayé : deux personnes à distance, plus de deux joueurs.
- Une panne qu'il ne connaît pas est dite inconnue, avec un rapport à copier, sans pseudo ni position.
- Il ne travaille que quand on clique, une demi-milliseconde par tick au plus visée, pour tous les joueurs ensemble.

### The Troubleshooter (0.10.1)
For creative mode and operators. It checks an assembled ship or a ground base and tells you what is wrong, why, and what to do. It can also assemble the ship.
- **Right click**: check the whole ship. **Left click**: open the fault card. **Shift + wheel**: next fault. **Shift + right click**: the menu, with **Takeoff** or one of the 12 families.
- **Takeoff** answers one question for the whole ship, assembled or not: can it leave and work? It compares thrust and weight where the ship is, with its current power and hydrogen, and never starts an engine. This addon's purple blocks count as endless.
- **Guide me** shows where to place the block. In survival, take the block yourself; with the construction tool, it waits until you finish welding. **Fix** shows the change and asks first; use "Undo" when the button appears. It can also place missing blocks, 64 at most at a time: free in creative, an operator in survival pays the components.
- When nothing is broken, it still lists remarks that may explain a problem (landing gear locked, weapons turned off on the server…).
- It follows SpaceCraft's own rights: your ships and your team's. Operators can use it on everything, and so can everyone when ship protection is off (single player). Program lines are only shown to players who can already open that program, and only its owner is offered a fix.
- Tested with BSL 10.1.10 and Photon 1.4. Also tested with two game clients on the same server, both on the same PC. Not tested yet: two people playing from different places, more than two players. Assembling a base forgets the repairs made on it before: they stay, but can no longer be undone.

## Le Bâton à vaisseaux (0.9.5)
En mode créatif seulement. Il attrape un vaisseau assemblé situé à 48 blocs de toi au plus, le porte au bout d'un rayon, le tourne, le fige en l'air ou le lance.

| Geste | Effet |
|---|---|
| Clic droit maintenu sur un vaisseau | l'attraper et le porter ; relâché, il descend doucement jusqu'au sol (dans l'espace, il reste où il est) |
| Clic gauche bref en le portant | le figer en l'air |
| Clic gauche maintenu en le portant | le lancer devant toi : 10 m/s au plus, sur 24 blocs au plus, puis il se fige |
| Clic gauche sur un vaisseau figé | le libérer |
| Molette | l'approcher ou l'éloigner |
| CTRL + molette, ou touches de rotation de SpaceCraft | le tourner |

- Un vaisseau lancé s'arrête avant un mur, le sol ou un autre vaisseau.
- Impossible de lancer un vaisseau amarré, ou avec quelqu'un à bord.
- Si tu te déconnectes, changes d'objet ou ouvres un menu en le portant, il reste figé sur place.
- La nuit ou à l'abri, le rayon éclaire le sol, les murs et la coque autour (effet visuel).
- Pour le prendre, il doit être déverrouillé du sol ou de la base (touche P) et sans pilote, tu ne dois être ni à bord ni assis, et il te faut le droit de le modifier.
- Essayé avec un X-wing (1 299 blocs) et un cargo de 15 314 blocs à 17 pièces mobiles.
- **Pas encore essayé avec deux vraies personnes connectées.** Le second joueur de nos essais était simulé.

Idée de Billiwa25 (Discord SpaceCraft).

### The Ship Staff (0.9.5)
Creative mode only. It grabs an assembled ship up to 48 blocks away, carries it on a beam, turns it, freezes it in the air or throws it.

| Input | Effect |
|---|---|
| Hold right click on a ship | grab and carry it; once released, it is gently lowered to the ground (in space, it stays where it is) |
| Short left click while carrying | freeze it in the air |
| Hold left click while carrying | throw it ahead of you: 10 m/s at most, over 24 blocks at most, then it freezes |
| Left click on a frozen ship | release it |
| Scroll | bring it closer or push it away |
| CTRL + scroll, or SpaceCraft rotation keys | turn it |

- A thrown ship stops before a wall, the ground or another ship.
- A docked ship, or one with someone aboard, cannot be thrown.
- If you disconnect, switch items or open a menu while carrying it, it stays frozen in place.
- At night or indoors, the beam lights up the ground, walls and hull around it (visual effect).
- To grab it, it must be unlocked from the ground or base (P key) and have no pilot, you must not be aboard or seated, and you need the right to modify it.
- Tested with an X-wing (1,299 blocks) and a 15,314-block hauler with 17 moving parts.
- **Not tested yet with two real people connected.** The second player in our tests was simulated.

Idea by Billiwa25 (SpaceCraft Discord).

## Les objets
| Objet | Effet |
|---|---|
| Blueprint créatif | écris un plan dessus comme sur un plan normal ; clic droit = les blocs du vaisseau sont posés d'un coup (non assemblés), avec un aperçu en hologramme ; Maj + clic droit = tourner de 90° ; Maj + clic droit dans le vide = décharger le plan ; CTRL + clic droit sur un vaisseau assemblé = le supprimer ; plan vierge : Maj + clic droit le supprime aussi |
| Batterie / batterie avancée | toujours pleines, sortie illimitée |
| Petit / grand réacteur | 10 fois leur puissance, sans uranium |
| Réservoirs H2 / O2 | toujours pleins |
| Petit / grand conteneur | ce qu'on y prend ne diminue jamais |
| Dépanneur | cherche ce qui ne va pas sur un vaisseau et le répare (voir plus haut) |
| Bâton à vaisseaux | attrape, porte, tourne, fige ou lance un vaisseau (voir plus haut) |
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