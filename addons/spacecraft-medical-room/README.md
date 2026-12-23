# SpaceCraft Medical Room

*Addon non officiel pour SpaceCraft.*

Une salle médicale en deux blocs, à poser au sol ou à bord d'un vaisseau. Chaque bloc marche seul ; côte à côte, ils se raccordent tout seuls et forment une seule salle.

- **Côté** : client **et** serveur. Si un serveur a l'addon, chaque joueur doit l'avoir aussi, sinon il ne peut pas entrer.
- **Dépend de** : SpaceCraft 0.2.0, Fabric API, Minecraft 26.2.
- **SpaceCraft Suit est déjà dedans** : pas besoin de l'ajouter.
- **Serveur officiel** : pas encore essayé.

## Medical (soin)
Entre dans l'alcôve et fais un clic droit : la salle te soigne et recharge l'énergie, l'oxygène et l'hydrogène de ta combinaison. Le même écran en fait ton point de réapparition. Il lui faut du courant ; les gaz arrivent par les ports du toit.

## Suit (vestiaire)
Un clic droit ouvre le vestiaire : casque, visière, torse, bras, jambes, bottes, dos, accessoires, couleurs. Il lui faut du courant. Sur un serveur qui a l'addon, la tenue se choisit ici et plus dans l'inventaire.

Les tenues viennent de **SpaceCraft Suit, de Maxou** (© 2026 Maxou, licence MIT), inclus sans modification.

## Les raccorder
Pose Suit **à gauche** de Medical (vu de face), dans le même sens et à la même hauteur. Dès que les deux sont soudés, la salle s'ouvre d'un bloc à l'autre. Retire l'un des deux : l'autre se referme et continue de marcher. À droite, ils restent côte à côte sans se raccorder.

## Construire en survie
Les deux blocs sont dans la palette de l'outil de construction, catégorie Survie.

| | Medical | Suit |
|---|---|---|
| Taille (large × haut × profond) | 3 × 3 × 2 | 1 × 3 × 2 |
| Plaque intérieure | 16 | 8 |
| Composant de construction | 6 | 2 |
| Grille métallique | 4 | 2 |
| Petit tube d'acier | 2 | 2 |
| Grand tube d'acier | 2 | 0 |
| Écran | 2 | 1 |
| Ordinateur | 2 | 1 |
| Composant médical | 3 | 0 |
| Soudure | 22 s | 8 s |
| Masse | 4 500 kg | 1 500 kg |

## Pas encore essayé
- Le serveur officiel.
- Deux vrais joueurs en même temps : l'essai à deux a été fait avec un vrai jeu et un joueur simulé.
- Un soin pendant que le vaisseau vole.

## Bon à savoir
Quand les deux blocs se raccordent ou se séparent, l'image peut cligner un court instant.
- Photos et vidéo prises avec le shader BSL.

## Pour les développeurs
- Compiler : `bash outils/recuperer-libs.sh` puis `bash outils/compiler.sh spacecraft-medical-room`, depuis la racine du dépôt.
- `recuperer-libs.sh` télécharge le jar d'origine de SpaceCraft Suit ; `compiler.sh` contrôle son empreinte et l'embarque tel quel. Son code source : [`communaute/spacecraft-suit`](../../communaute/spacecraft-suit).
- `outils/Elargir.java` ouvre quelques accès de Minecraft pour la compilation seulement ; en jeu, Fabric API fait la même chose.
- Aucun bloc de SpaceCraft n'est modifié (même empreinte que le mod seul).

## Licences
- Code, modèles et textures de cet addon : MIT, voir [LICENSE](../../LICENSE).
- SpaceCraft Suit : © 2026 Maxou, MIT, voir [LICENSE-SpaceCraft-Suit.txt](res/META-INF/LICENSE-SpaceCraft-Suit.txt), aussi dans le jar.
