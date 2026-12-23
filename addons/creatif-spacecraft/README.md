# Creatif SpaceCraft

*Addon non officiel pour SpaceCraft.*

Des objets créatifs pour construire et tester SpaceCraft vite. Ils sont violets pour qu'on les repère
d'un coup d'œil, et ils restent créatifs une fois posés, assemblés dans un vaisseau ou imprimés depuis un plan.

- **Côté** : client **et** serveur.
- **Dépend de** : SpaceCraft 0.3.0 exactement, Fabric API, Minecraft 26.2. Avec SpaceCraft 0.2.0, garde la version 0.7.2.
- **Serveur officiel** : pas essayé avec la 0.8.0. Il contrôle les mods à l'entrée et peut refuser ceux qui ne sont pas dans le launcher officiel :
  pour y jouer, retire cet addon. Ses fonctions marchent en solo et sur les serveurs qui l'ont.
- **Shaders** : BSL et Photon pas essayés avec la 0.8.0.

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
| Blueprint créatif | écris un plan dessus comme sur un plan normal ; clic droit = les blocs du vaisseau sont posés d'un coup (non assemblés), avec un aperçu en hologramme ; Maj + clic droit = tourner de 90° ; Maj + clic droit dans le vide = décharger le plan ; CTRL + clic droit sur un vaisseau assemblé = le supprimer |
| Batterie / batterie avancée | toujours pleines, sortie illimitée |
| Petit / grand réacteur | 10 fois leur puissance, sans uranium |
| Réservoirs H2 / O2 | toujours pleins |
| Petit / grand conteneur | ce qu'on y prend ne diminue jamais |
| Soudeuse de vaisseau | composants infinis, soude 1 000 fois plus vite |

## La bibliothèque des plans
Clic droit dans le vide avec le Blueprint créatif : liste des plans du PC (dossier `blueprints`),
recherche, aperçu 3D qui tourne, charger, décharger, renommer, supprimer, ouvrir le dossier.
Blueprint vierge + clic droit sur un de tes vaisseaux : l'enregistrer en plan, avec son nom.

**Décharger le plan (0.7.1)** : Maj + clic droit dans le vide, ou le bouton « Décharger » de la bibliothèque. Le Blueprint redevient vierge ;
le fichier du plan et les vaisseaux déjà posés ne changent pas. Le serveur doit avoir la 0.7.1 (sinon le bouton est grisé).

**Supprimer un vaisseau (0.7.2)** : CTRL + clic droit sur un vaisseau assemblé. Il disparaît sans débris ni objets, **sans retour en arrière**.
Ce qui y tient par un rotor, un piston ou une charnière part avec lui ; un vaisseau seulement amarré reste. Il faut le mode créatif et le droit
de démonter ce vaisseau. Refusé si un autre joueur est à bord, si tu es assis ou si tu cours. Le serveur doit avoir la 0.7.2.

## Un vaisseau enregistré garde ses réglages (0.7.0)
Un plan retient maintenant les noms, les groupes, les barres d'actions (siège, cockpit, boutons), les minuteries, capteurs,
contrôleurs d'événements, filtres de trieurs, portes de hangar, articulations, roues, gravité, connecteurs et programmes.
Une fois posé, dans n'importe quel sens, le vaisseau retrouve ses commandes, et chaque copie ne commande que ses propres blocs.
Ça marche avec le Blueprint créatif, l'impression et la construction en survie au Projecteur.

- **Jamais copiés** : contenu des conteneurs, énergie, gaz, carburant, munitions, propriétaire, case « tout le monde peut appuyer ».
- **Programmes** : posés à l'arrêt. Lis-les, puis lance-les.
- **Plan d'un autre joueur** : capteurs et contrôleurs sont posés éteints, un message te le dit.
- **Action vers un bloc hors du vaisseau** (ta base, par exemple) : retirée, un message te le dit.
- **Plans enregistrés avant la 0.7.0** : ils se posent comme avant, mais leurs réglages n'ont jamais été dans le fichier.
  Réenregistre le vaisseau d'origine.
- **Réglages de SpaceCraft 0.3.0 (0.8.0)** : puissance des propulseurs, demandes du trieur, mode et vitesse du pilote automatique sont gardés
  aussi. Les points du parcours ne sont pas copiés : ce sont des positions de ton monde.
- L'addon doit être à jour sur le serveur **et** chez toi. Sans lui, SpaceCraft lit le même plan, sans les réglages, et un plan
  réenregistré sans Creatif les perd (le fichier d'origine reste bon).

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
La 0.8.0 reprend les marques écrites par la 0.7. Les mondes d'avant la 0.4.0 ne sont plus repris directement : ouvre-les d'abord avec la 0.7.2.
