# SpaceDeco 1.1.0 : compiler

1. Mets `spacecraft-0.3.0.jar` dans `libs/` (il n'est pas fourni ici).
2. Fabrique les dessins des trappes : `python art/make_traps.py` (Python avec numpy et Pillow, quelques secondes). Il écrit 48 fichiers `.bin` dans `src/main/resources/assets/spacedeco/trap/`. Ils ne sont pas dans ce zip, et sans eux les trappes ne s'affichent pas.
3. `gradlew build` avec Java 25 : le jar arrive dans `build/libs/`.
