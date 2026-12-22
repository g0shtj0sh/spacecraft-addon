# SpaceCraft Painter

*Addon non officiel pour SpaceCraft.*

Peins les blocs d'armure et teinte les vitres de SpaceCraft : couleur libre et 16 matériaux, comme dans Space Engineers.
Les vitres en 12 formes (pentes, coins, demi-vitre) sont maintenant dans un addon à part, [SpaceCraft Glass](../spacecraft-glass) : le pistolet les teinte aussi.
Celles déjà posées avec une version d'avant la 0.9 sont gardées, même sans Glass.

- **Côté** : client **et** serveur (les deux doivent l'avoir).
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2.
- **Serveur officiel** : compatible. L'addon ne change rien à SpaceCraft (même empreinte que le mod seul) :
  tu peux le garder installé pour jouer sur `play.spacecraftmc.fr`. Ses fonctions marchent sur les serveurs qui l'ont (solo, ton serveur).

## Le pistolet de peinture
**Obtenir le pistolet**
- En survie : à fabriquer dans l'Assembleur (3 s) ou le Kit de survie (6 s) avec 3 lingots de fer, 1 lingot de nickel, 1 plaquette de silicium, 1 teinture rouge, 1 teinture jaune et 1 teinture bleue. Dans le Kit de survie, videz d'abord les emplacements d'ingrédients : la recette les utilise tous les six.
- En créatif : dans l'onglet SpaceCraft, ou `/give @s sc_painter:paint_gun`.

**Énergie**
- En survie, peindre utilise l'énergie de la combinaison, au même rythme que la foreuse : environ 3 000 blocs par charge, soit 10 minutes de peinture sans arrêt. La gomme en utilise autant.
- Gratuit : la pipette, l'interface, et repasser sur un bloc déjà de la bonne couleur.
- Plus d'énergie : le bloc n'est pas peint et le jeu l'affiche. Rechargez la combinaison pour continuer.
- En créatif, peindre ne coûte rien.

**Utiliser le pistolet**
- Clic droit sur un bloc d'armure ou une vitre (au sol ou sur un vaisseau) : peindre.
- Maj + clic droit sur un bloc : pipette (prend sa couleur), jusqu'à 64 blocs.
- **Ctrl**, pistolet en main : ouvre l'interface Peinture (couleur libre en carré, teinte, HEX, RVB ou TSL, couleurs
  enregistrées et récentes, 16 matériaux, gomme). Ctrl, Échap ou la croix : fermer et appliquer.
- En vol : l'interface ne s'ouvre pas aux commandes d'un vaisseau. Au jetpack, si « Descendre » est aussi réglé sur Ctrl,
  appui bref = interface, appui long = descendre.
- Vaisseau d'un autre joueur : peinture et gomme refusées, sauf aux membres de son groupe SpaceCraft et aux
  opérateurs. La pipette reste permise.
- Double-clic sur une couleur enregistrée ou récente : la prendre et fermer. Molette : changer de matériau.
- Bouton « Inverser » : échanger couleur principale et couleur secondaire.

## Textures connectées
Les blocs voisins de même couleur et de même matériau forment une seule surface, sans bord entre eux : murs, pentes,
demi-blocs, coins et vitres teintées, au sol, sur les vaisseaux et dans l'hologramme du projecteur.
10 matériaux sont concernés : mat, satiné, brillant, brossé, chromé, poli, anodisé, nacré, rouillé et néon.
C'est automatique, sans réglage. Le standard garde l'aspect des blocs non peints, avec leurs joints.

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

## Limites
- Seulement l'armure et les vitres (pas la verrière du cockpit ni les blocs fonctionnels).
- Les vitres prennent la couleur, pas le matériau. Un bloc peint cassé redonne l'objet sans couleur.
- Sans shader, les reflets du chromé et du poli sont dessinés. Le néon n'éclaire pas les blocs autour.
- Avec le shader Photon, les vitres d'un vaisseau (peintes ou non) paraissent presque invisibles : celles de SpaceCraft font pareil.
- Un joueur resté en 0.6 voit l'armure en couleur libre comme non peinte.
