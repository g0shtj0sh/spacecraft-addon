# SpaceCraft Painter

*Addon non officiel pour SpaceCraft.*

Peins les blocs d'armure et teinte les vitres de SpaceCraft : couleur libre et 16 matériaux, comme dans Space Engineers.
Ajoute aussi des vitres en 12 formes (pentes, coins, demi-bloc) qui s'assemblent avec les vaisseaux.

- **Côté** : client **et** serveur (les deux doivent l'avoir).
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2.
- **Serveur officiel** : compatible. L'addon ne change rien à SpaceCraft (même empreinte que le mod seul) :
  tu peux le garder installé pour jouer sur `play.spacecraftmc.fr`. Ses fonctions marchent sur les serveurs qui l'ont (solo, ton serveur).

## Le pistolet de peinture
Dans l'onglet créatif SpaceCraft, ou `/give @s sc_painter:paint_gun`.
- Clic droit sur un bloc d'armure ou une vitre (au sol ou sur un vaisseau) : peindre.
- **Ctrl maintenu** : la roue des couleurs, avec la gomme, tes 16 premières couleurs enregistrées et les récentes. Molette : changer de matériau.
- **Clic au centre de la roue** : le sélecteur complet (carré, teinte, HEX, RVB, TSL, avant/après).
- Maj + clic droit sur un bloc : pipette (prend sa couleur), jusqu'à 64 blocs.
- Clic droit dans le vide : échanger couleur principale et couleur secondaire.

## Couleurs enregistrées
33 au plus, gardées sur ton PC. Clic : prendre ; Maj + clic : remplacer ; clic droit : supprimer ; glisser : ranger ;
« + » : ajouter. Copier et Coller échangent une palette en texte (`#D9480F #2A6FC9`).

## Les 16 matériaux
Standard, mat, satiné, brillant, métal brossé, chromé, métal poli, carbone, caoutchouc, céramique, anodisé, nacré,
rouillé, camouflage, bandes de danger, néon. Chacun se combine avec n'importe quelle couleur, sur l'armure terminée.

## Commandes (op)
- `/paint couleur <c> [matériau]` : réglage du pistolet tenu
- `/paint bloc <x y z> <c> [matériau]`, `/paint zone <de> <à> <c> [matériau]` (65 536 blocs au plus)
- `/paint vaisseau <c> [matériau] [id]` : tout le vaisseau visé (128 m) ou celui de cet id
- `/paint bloc-vaisseau <id> <x y z locaux> <c> [matériau]`

Couleur : `#D9480F`, `none`, ou un nom (white, orange, magenta, light_blue, yellow, lime, pink, gray, light_gray, cyan,
purple, blue, brown, green, red, black).
Matériau : standard, mat, satine, brillant, brosse, chrome, poli, carbone, caoutchouc, ceramique, anodise, nacre,
rouille, camouflage, danger, neon.

## Comment c'est fait
Aucun bloc de SpaceCraft n'est modifié. La couleur est une « marque » rangée à part par le socle embarqué dans l'addon,
dans le chunk ou dans le vaisseau : elle suit l'assemblage, le désassemblage et la sauvegarde, et elle s'efface
quand le bloc est cassé ou remplacé. La teinte est appliquée au rendu.
Les mondes peints avec une version d'avant la 0.4.0 sont repris tout seuls au chargement.
Les vitres en formes réutilisent les gabarits de forme de SpaceCraft (par dépendance, sans les recopier).

## Limites
- Seulement l'armure et les vitres (pas la verrière du cockpit ni les blocs fonctionnels).
- Les vitres prennent la couleur, pas le matériau. Un bloc peint cassé redonne l'objet sans couleur.
- Sans shader, les reflets du chromé et du poli sont dessinés. Le néon n'éclaire pas les blocs autour.
- L'hologramme du projecteur montre les couleurs exactes, pas les matériaux.
- Un joueur resté en 0.6 voit l'armure en couleur libre comme non peinte.
- Les vitres en formes se posent en créatif ou par `/give` (pas dans la palette de construction de SpaceCraft).

## Remerciements
Le principe de la roue vient de celui d'Orbital Laser (Stink-O, code sous licence MIT) ;
le code a été réécrit, aucune image n'a été reprise.
