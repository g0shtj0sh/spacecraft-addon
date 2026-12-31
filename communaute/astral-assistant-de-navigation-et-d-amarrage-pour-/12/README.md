# Astral 0.1.13

Mod Fabric pour Minecraft 26.2 et SpaceCraft 0.4.1. Le jeu nécessite Java 25, Fabric Loader 0.20.1 ou ultérieur et Fabric API.

## Compilation

1. Installe Python 3.9 ou ultérieur et Java 25. Vérifie que la commande `java` fonctionne.
2. Place ton fichier `spacecraft-0.4.1.jar` à côté de `build.py`.
3. Ouvre un terminal dans ce dossier et lance `python build.py --fetch` (ou `python3 build.py --fetch`). Le script récupère les dépendances manquantes et vérifie leurs empreintes SHA-256. Pour les compilations suivantes, utilise `python build.py`.
4. Le résultat est `build/Astral-0.1.13.jar`. Remplace l’ancienne version d’Astral sur le client et le serveur. Conserve SpaceCraft.

## Organisation

- `src/fr/astral/Helm.java` gère le pilotage et signale la cible de l’approche.
- `Intent.java` transmet la cible au serveur et vérifie le pilote.
- `Order.java` détermine la hiérarchie. En l’absence de cible signalée, le second port est le récepteur en mode manuel. En mode automatique, le port le plus haut est prioritaire, puis le vaisseau le plus lent à hauteur comparable.
- `src/fr/astral/AstralBridge.java` relie cette logique aux groupes de SpaceCraft.
- `src/fr/astral/servermix/` contient les modifications du contrôle et de la sauvegarde. Le dossier `client/` regroupe les ressources et les configurations Fabric communes et clientes.
- `tests/Test.java` vérifie la logique de sélection et les groupes avec 20 assertions. Ces tests ne lancent ni Minecraft ni Fabric.

## Vérification en jeu

Sur une copie du monde, connecte deux vaisseaux avec deux pilotes. Vérifie les translations et rotations depuis chaque cockpit, puis sauvegarde et recharge. Déconnecte les vaisseaux et vérifie que chacun peut à nouveau manœuvrer. Répète avec un troisième vaisseau en chaîne.
