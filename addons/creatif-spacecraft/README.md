# Creatif SpaceCraft

*Addon non officiel pour SpaceCraft.*

Des objets créatifs pour construire et tester SpaceCraft vite. Ils sont violets pour qu'on les repère
d'un coup d'œil, et ils restent créatifs une fois posés, assemblés dans un vaisseau ou imprimés depuis un plan.

- **Côté** : client **et** serveur.
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2.
- **Serveur officiel** : compatible. L'addon ne change rien à SpaceCraft (même empreinte que le mod seul) :
  tu peux le garder installé pour jouer sur `play.spacecraftmc.fr`. Ses fonctions marchent sur les serveurs qui l'ont (solo, ton serveur).

## Les objets
| Objet | Effet |
|---|---|
| Blueprint créatif | écris un plan dessus comme sur un plan normal ; clic droit = les blocs du vaisseau sont posés d'un coup (non assemblés), avec un aperçu en hologramme ; Maj + clic droit = tourner de 90° |
| Batterie / batterie avancée | toujours pleines, sortie illimitée |
| Petit / grand réacteur | 10 fois leur puissance, sans uranium |
| Réservoirs H2 / O2 | toujours pleins |
| Petit / grand conteneur | ce qu'on y prend ne diminue jamais |
| Soudeuse de vaisseau | composants infinis, soude 1 000 fois plus vite |

## La bibliothèque des plans
Clic droit dans le vide avec le Blueprint créatif : liste des plans du PC (dossier `blueprints`),
recherche, aperçu 3D qui tourne, charger, renommer, supprimer, ouvrir le dossier.
Avec [SpaceCraft Painter](../spacecraft-painter), l'aperçu montre aussi la peinture du vaisseau : couleurs, matériaux et vitres teintées.
Blueprint vierge + clic droit sur un de tes vaisseaux : l'enregistrer en plan, avec son nom.

## Commandes (op)
- `/sccreatif` : donne tous les objets ; `/sccreatif plan` : rend créatif le premier plan écrit du sac.
- `/sccreatif remplir` en visant un conteneur : une pile de chaque composant de construction et des munitions.
- `/sccreatif violet [rayon]` : passe en violet les blocs créatifs d'un ancien monde.
- `/sccreatif verif` : vérifie que tout est bien chargé.

## Comment c'est fait
Aucun nouveau bloc et aucun bloc de SpaceCraft modifié : un objet créatif est l'objet normal de SpaceCraft
avec une marque, et le bloc posé reçoit une marque « créatif » rangée à part par le socle embarqué dans l'addon (au sol ou dans
le vaisseau). Des mixins changent seulement le comportement et la couleur des blocs marqués.
Les mondes faits avec une version d'avant la 0.4.0 sont repris tout seuls au chargement.
