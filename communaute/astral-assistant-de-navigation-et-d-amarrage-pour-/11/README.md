# Astral – client 0.1.11

Sources Java pour Minecraft 26.2, SpaceCraft 0.4.1, Fabric Loader 0.20.1 et Fabric API. Cet addon est indépendant du serveur et n’inclut pas le module serveur de gestion de l’énergie.

## Compiler sous Windows, Linux ou macOS

1. Installe Java 25 et Python 3.10 ou plus récent. Vérifie la commande `java -version`.
2. Copie ton fichier SpaceCraft 0.4.1 dans ce dossier, à côté de build.py, et renomme la copie `sc.jar`.
3. Ouvre un terminal dans ce dossier. Lance `py build.py --fetch` sous Windows ou `python3 build.py --fetch` sous Linux et macOS. Le script télécharge les dépendances manquantes depuis Mojang, Fabric et Maven Central et vérifie leurs empreintes. SpaceCraft reste à fournir localement.
4. Le script compile le code avec ECJ 3.44.0 et exécute les tests. Le fichier produit est `build/Astral-client-0.1.11.jar`. Pour recompiler hors ligne, retire `--fetch` une fois les dépendances en place.

Pour tester dans le jeu, place le JAR produit dans le dossier mods de ton instance Fabric avec SpaceCraft et Fabric API. Retire les autres versions d’Astral. U ouvre le panneau, J lance ou arrête l’approche.

## Organisation

- `src/fr/astral/Helm.java` gère les commandes et le guidage du cockpit.
- `Flight.java` et `Route.java` calculent les mouvements et les détours.
- `Console.java` et `Holo.java` dessinent le panneau et le vaisseau.
- `Arms.java` et `Release.java` utilisent les actions configurées dans la barre du cockpit.
- `clientmix/SteerMixin.java` intègre le guidage aux commandes de SpaceCraft.
- `client/` contient les métadonnées Fabric, la configuration Mixin et les traductions.
- `tests/` contient les contrôles de calcul et la classe Order requise par les tests historiques. Ces deux classes sont exclues du JAR.

Les vérifications automatisées ne lancent ni Minecraft ni le serveur. Les paramètres du serveur et les actions disponibles dans le cockpit restent déterminants pour l’amarrage.
