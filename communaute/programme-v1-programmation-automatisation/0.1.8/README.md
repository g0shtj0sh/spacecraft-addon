# Programme_v1 0.1.8 — sources publiques

Addon communautaire expérimental pour Minecraft 26.2, Fabric et SpaceCraft 0.4.1. Tests en solo uniquement. Le code publié est celui de Programme_v1. Le jeu et les dépendances tierces ne sont pas redistribués.

## Fonctionnalités

- 17 propriétés supplémentaires de lecture GS.
- Market de scripts en solo : bibliothèque, achat, vente et mises à jour simulés. Le code acheté est exécuté côté monde intégré ; seuls les paramètres et extraits publics sont présentés dans le formulaire du bloc programmable.
- Scanner de dégâts des zones fixes, rayon de 1 à 8 blocs. Commandes /programmarket, /programmarket kit et touche M.

## Compilation avec les dépendances réelles

1. Installer un JDK 25 et Gradle 9.5.1 ou une version compatible avec Fabric Loom 1.17.
2. Télécharger le véritable SpaceCraft 0.4.1 auprès du créateur, puis placer son JAR dans `libs/spacecraft-0.4.1.jar`. Il ne doit pas être ajouté au dépôt. Il est également possible de spécifier `-PspacecraftJar=<chemin>`.
3. Exécuter `gradle build` depuis la racine du projet. Les dépendances Minecraft et Fabric seront résolues par Loom. Le JAR de l'addon sera placé dans `build/libs/`.
4. Pour développer et tester avec le JAR natif présent, lancer `gradle runClient`.

Le projet de publication ne contient aucun stub, fichier de simulation, JAR, classe compilée ou source de SpaceCraft. Les 188 assertions historiques ont été réalisées dans l'environnement de développement de la version 0.1.8 à partir de fixtures distinctes, non distribuées dans cette archive. Les 80 vérifications de signatures ont été réalisées sur le véritable JAR 0.4.1. La nouvelle configuration Gradle destinée à une compilation contre les véritables dépendances n'a pas été exécutée dans notre environnement hors réseau ; voir les prérequis ci-dessus.

## Documentation

- docs/GS.md : propriétés supplémentaires
- docs/MARKET_SOLO.md et docs/PROGRAMMES_PROTEGES.md : fonctionnement du Market
- docs/COMPATIBILITE_0.4.1.md et docs/TEST_PLAN.md : compatibilité et validation en jeu

La compatibilité est limitée à SpaceCraft 0.4.1. Crédits et licences fictifs et temporaires ; aucune garantie de protection contre un administrateur local. Le fonctionnement complet dans Minecraft reste à tester.
