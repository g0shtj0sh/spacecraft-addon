# Programme_v1 0.1.8 — migration SpaceCraft 0.4.1

La version 0.1.7 était volontairement déclarée pour 0.3.0 et Fabric refusait de la démarrer avec 0.4.1. Cette migration cible précisément SpaceCraft 0.4.1, Minecraft 26.2, Java 25 et Fabric Loader >=0.19.5 (dont 0.20.1). Ne pas déclarer la compatibilité avec toutes les versions : une future mise à jour peut modifier les interfaces natives.

## Analyse directe du JAR 0.4.1 fourni
- Les classes et les méthodes utilisées par les 17 propriétés supplémentaires sont présentes.
- Les déclarations de propriétés existantes ont été comparées à 0.3.0 ; aucun nouveau doublon identifié dans les propriétés ajoutées par l'addon. La propriété native integrity reste utilisée plutôt que l'ancien p1_integrity_pct.
- Les API du scanner (définition de construction, intégrité, états du chunk, autorisations, dommages vanilla) restent présentes.
- Le point d'injection dans runPending appelle encore Interpreter.run avec le même descripteur.
- L'éditeur natif mesure maintenant 400 × 239, avec la zone de code à y=48 (au lieu de y=45). Les zones de clic sont définies relativement au widget de code et restent alignées.
- 0.4.1 a ajouté une barre native de copie/collage de réglages et de source. Un garde de l'éditeur bloque cette opération pour un lanceur acheté actif, qui doit être installé via Scripts ; les scripts personnels utilisent la barre native normalement.

## Vérifications réalisées dans le projet de développement
Contrôle statique de 29 classes, 80 signatures/constantes et de l'unicité de l'invocation de l'interpréteur. 188 assertions de tests locaux (modèles, simulations d'interfaces et adaptateurs) passent. Les fixtures et outils privés de développement ne sont pas fournis dans cette archive publique ; la configuration Gradle utilise les dépendances réelles. Elle reste à exécuter avec JDK 25, Gradle et les dépendances installées. Le JAR SpaceCraft n'est pas redistribué.

## Ce qui reste à tester dans le jeu
Lancement effectif de Fabric/Minecraft et application des mixins, puis Market, achat, installation, modification de paramètres, scanner. Aucun vrai Minecraft 26.2/Java 25 n'a été exécuté ici. Les crédits et licences du Market sont toujours fictifs et temporaires par session, en solo. Les réglages du scanner sont temporaires ; scanner limité aux zones fixes. Aucune garantie multijoueur ni compatibilité universelle.
