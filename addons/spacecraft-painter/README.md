# SpaceCraft Painter

*Addon non officiel pour SpaceCraft.*

Peins les blocs d'armure et teinte les vitres de SpaceCraft en 16 couleurs, comme dans Space Engineers.
Ajoute aussi des vitres en 12 formes (pentes, coins, demi-bloc) qui s'assemblent avec les vaisseaux.

- **Côté** : client **et** serveur (les deux doivent l'avoir).
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2.
- **Serveur officiel** : compatible. L'addon ne change rien à SpaceCraft (même empreinte que le mod seul) :
  tu peux le garder installé pour jouer sur `play.spacecraftmc.fr`. Ses fonctions marchent sur les serveurs qui l'ont (solo, ton serveur).

## Le pistolet de peinture
Dans l'onglet créatif SpaceCraft, ou `/give @s sc_painter:paint_gun`.
- Clic droit sur un bloc d'armure ou une vitre (au sol ou sur un vaisseau) : peindre.
- **Ctrl maintenu** : menu radial des 16 couleurs et de la gomme ; viser puis relâcher pour choisir.
- Maj + clic droit sur un bloc : pipette (prend sa couleur).
- Clic droit dans le vide : couleur suivante ; Maj + clic droit dans le vide : précédente.

## Commandes (op)
- `/paint couleur <c>` : couleur du pistolet tenu
- `/paint bloc <x y z> <c>`, `/paint zone <de> <à> <c>` (65 536 blocs au plus)
- `/paint vaisseau <c> [id]` : tout le vaisseau visé (128 m) ou celui de cet id
- `/paint bloc-vaisseau <id> <x y z locaux> <c>`

Couleurs : none, white, orange, magenta, light_blue, yellow, lime, pink, gray, light_gray, cyan, purple,
blue, brown, green, red, black.

## Comment c'est fait
Aucun bloc de SpaceCraft n'est modifié. La couleur est une « marque » rangée à part par le socle embarqué dans l'addon,
dans le chunk ou dans le vaisseau : elle suit l'assemblage, le désassemblage et la sauvegarde, et elle s'efface
quand le bloc est cassé ou remplacé. La teinte est appliquée au rendu.
Les mondes peints avec une version d'avant la 0.4.0 sont repris tout seuls au chargement.
Les vitres en formes réutilisent les gabarits de forme de SpaceCraft (par dépendance, sans les recopier).

## Limites
- Seulement l'armure et les vitres (pas la verrière du cockpit ni les blocs fonctionnels).
- 16 couleurs fixes. Un bloc peint cassé redonne l'objet sans couleur.
- Les vitres en formes se posent en créatif ou par `/give` (pas dans la palette de construction de SpaceCraft).

## Remerciements
Le principe du menu radial vient de celui d'Orbital Laser (Stink-O, code sous licence MIT) ;
le code a été réécrit, aucune image n'a été reprise.
