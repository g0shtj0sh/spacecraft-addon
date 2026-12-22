# SpaceChat : code source

Mod Fabric côté joueur (Minecraft 26.2, Java 25) : un chat à onglets Général, Groupe et messages privés.

## Où changer quoi
- `src/client/java/fr/spacechat/ChatTabs.java` : tout le mod (tri des messages, format « pseudo + message », couleurs, onglets, compteurs, envoi au bon canal, dessin des onglets).
- `src/client/java/fr/spacechat/SpaceChatClient.java` : branche les événements de Fabric (réception des messages, écran de chat).
- `src/client/java/fr/spacechat/mixin/` : les petites retouches du chat de Minecraft (garder les messages cachés, étiqueter, envoyer en /teammsg ou /msg).
- `src/gametest/` : le test qui joue une vraie partie (variable `CHAT_TEST=film` pour filmer la vidéo).

## Compiler
Lancer `gradlew build` : le jar arrive dans `build/libs/`. Aucune dépendance en dehors de Fabric API.
