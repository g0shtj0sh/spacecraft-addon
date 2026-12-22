# SpaceCraft Glass

*Addon non officiel pour SpaceCraft.*

La vitre de SpaceCraft dans les 12 formes de l'armure : pentes, coins, coins inversés, demi-vitre et formes 2×1.

- **Côté** : client **et** serveur.
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2. Rien d'autre : l'addon marche seul.
- Aucun bloc de SpaceCraft n'est modifié (même empreinte que le mod seul).
- **Serveur officiel** : pas encore essayé. Avec l'addon, on entre bien sur un serveur d'essai qui n'a que SpaceCraft.

## Utiliser
- **En survie** (depuis la 1.1.0) : outil de construction en main, ouvre la palette de construction (G), catégorie Armure, et choisis une forme
  parmi celles de la fenêtre blindée. Elle se construit et se soude avec des poutrelles et du verre pare-balles, comme les blocs de SpaceCraft.
- Le serveur **et** le joueur doivent avoir Glass 1.1.0 : si le serveur ne l'a pas, la palette ne montre pas ces formes.
- **En créatif** : onglet SpaceCraft, juste après la vitre d'origine. Ou `/give @s sc_glass:glass_corner`.
- Elles se tournent et se posent comme l'armure, s'assemblent avec les vaisseaux et passent dans les plans.
- Sans l'addon, un plan qui en contient reste lisible par SpaceCraft : elles y deviennent de l'armure légère de même forme.

## Avec SpaceCraft Painter
- Le pistolet les teinte comme la vitre d'origine. Il faut Painter **0.9.0 ou plus**.
- Les vitres en formes étaient dans Painter jusqu'à la 0.8. Celles déjà posées sont gardées, avec leur sens et leur couleur,
  en passant à Glass, à Painter 0.9 seul, ou en revenant en arrière. Les anciens noms `sc_painter:glass_*` marchent toujours.

## Coût en survie
La fenêtre blindée pleine de SpaceCraft coûte 1 poutrelle et 2 verres pare-balles (3 s, 400 kg). Les formes suivent leur volume, comme l'armure :

| Forme | Poutrelle | Verre pare-balles | Soudure | Masse |
|---|---|---|---|---|
| Vitre en pente | 1 | 1 | 1,5 s | 210 kg |
| Vitre en coin | 1 | 1 | 1,5 s | 60 kg |
| Vitre en coin inversé | 1 | 2 | 2,5 s | 340 kg |
| Demi-vitre | 1 | 1 | 1,5 s | 200 kg |
| Vitre en pente 2×1 (base) | 1 | 2 | 2,5 s | 300 kg |
| Vitre en pente 2×1 (pointe) | 1 | 1 | 1,5 s | 110 kg |
| Vitre en coin 2×1 (base) | 1 | 1 | 1,5 s | 120 kg |
| Vitre en coin 2×1 (pointe) | 1 | 1 | 1,5 s | 20 kg |
| Vitre en coin inversé 2×1 (base) | 1 | 2 | 3 s | 380 kg |
| Vitre en coin inversé 2×1 (pointe) | 1 | 1 | 2 s | 280 kg |
| Vitre en coin pentu | 1 | 1 | 1,5 s | 130 kg |
| Vitre en coin pentu inversé | 1 | 1 | 2 s | 270 kg |

## Limites
- Sans Painter, une vitre déjà peinte en couleur libre s’affiche dans la plus proche des 16 couleurs ; la couleur exacte revient avec Painter.
- Entre deux formes qui ne se recouvrent qu'en partie, la cloison reste dessinée.

## Pour les développeurs
- Compiler : `bash outils/compiler.sh spacecraft-glass` depuis la racine du dépôt, après `outils/textures_derivees.py`.
- `outils/formes.py` fabrique les fichiers des blocs et contrôle leur rotation (`--controle <jar> <espace> <jar SpaceCraft>`).
- Les classes des blocs sont dans `socle/` (`fr.scaddons.socle.verre`), pour que Painter puisse reprendre les vitres si Glass est absent.
