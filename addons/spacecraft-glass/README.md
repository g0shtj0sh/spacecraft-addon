# SpaceCraft Glass

*Addon non officiel pour SpaceCraft.*

La vitre de SpaceCraft dans les 12 formes de l'armure : pentes, coins, coins inversés, demi-vitre et formes 2×1.

- **Côté** : client **et** serveur.
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2. Rien d'autre : l'addon marche seul.
- Aucun bloc de SpaceCraft n'est modifié (même empreinte que le mod seul).
- **Serveur officiel** : pas encore essayé. Avec l'addon, on entre bien sur un serveur d'essai qui n'a que SpaceCraft.

## Utiliser
- Onglet créatif SpaceCraft : les 12 formes sont juste après la vitre d'origine. Ou `/give @s sc_glass:glass_corner`.
- Elles se tournent et se posent comme l'armure, s'assemblent avec les vaisseaux et passent dans les plans.
- Sans l'addon, un plan qui en contient reste lisible par SpaceCraft : elles y deviennent de l'armure légère de même forme.

## Avec SpaceCraft Painter
- Le pistolet les teinte comme la vitre d'origine. Il faut Painter **0.9.0 ou plus**.
- Les vitres en formes étaient dans Painter jusqu'à la 0.8. Celles déjà posées sont gardées, avec leur sens et leur couleur,
  en passant à Glass, à Painter 0.9 seul, ou en revenant en arrière. Les anciens noms `sc_painter:glass_*` marchent toujours.

## Limites
- En créatif ou par `/give` seulement : pas de recette, pas dans la palette de construction de SpaceCraft.
- Sans Painter, une vitre déjà peinte en couleur libre s’affiche dans la plus proche des 16 couleurs ; la couleur exacte revient avec Painter.
- Entre deux formes qui ne se recouvrent qu'en partie, la cloison reste dessinée.

## Pour les développeurs
- Compiler : `bash outils/compiler.sh spacecraft-glass` depuis la racine du dépôt, après `outils/textures_derivees.py`.
- `outils/formes.py` fabrique les fichiers des blocs et contrôle leur rotation (`--controle <jar> <espace> <jar SpaceCraft>`).
- Les classes des blocs sont dans `socle/` (`fr.scaddons.socle.verre`), pour que Painter puisse reprendre les vitres si Glass est absent.
