package fr.scaddons.peinture.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Textures retirées du mod parce qu'une autre dit la même chose : toute texture prend de la place dans la planche du jeu, même sans rien peindre.
 * Table écrite par tools/materiaux.py (copies.txt). Un pack de ressources qui fournit la texture retirée reste prioritaire.
 */
final class Copies {
    private static final String DOSSIER = "materiau/";
    private static final Map<String, String> TABLE = lire();

    private Copies() {}

    /** Texture à prendre à la place de celle-ci (chemin sous block/), ou null. */
    static String gardee(String nom) {
        return TABLE.get(nom);
    }

    private static Map<String, String> lire() {
        Map<String, String> m = new HashMap<>();
        try (InputStream f = Copies.class.getResourceAsStream("/assets/sc_painter/copies.txt")) {
            if (f == null) throw new IOException("copies.txt absent du jar");
            new String(f.readAllBytes(), StandardCharsets.UTF_8).lines().map(l -> l.split(" ")).filter(l -> l.length == 2)
                .forEach(l -> m.put(DOSSIER + l[0], DOSSIER + l[1]));
        } catch (IOException e) {
            System.err.println("[sc_painter] " + e); // jamais de plantage du rendu : il manquera des éclats
        }
        return Map.copyOf(m);
    }
}
