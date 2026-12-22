package fr.scaddons.peinture.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import fr.scaddons.peinture.PaintColor;
import fr.scaddons.peinture.Peinture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;

/** Couleurs du joueur, gardées dans config/sc_painter.json : enregistrées (rangées par lui) et récentes (automatiques). */
final class Palette {
    static final int MAX = 33, MAX_RECENTES = 8;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern HEX = Pattern.compile("#?\\b([0-9a-fA-F]{6})\\b");

    static final List<Integer> ENREGISTREES = new ArrayList<>();
    static final List<Integer> RECENTES = new ArrayList<>();

    /** Textures connectées : les blocs voisins peints pareil forment une seule surface. */
    static volatile boolean connectees = true;

    private Palette() {}

    private static final class Fichier {
        List<String> enregistrees;
        List<String> recentes;
        /** Absent (fichier d'avant la 0.8) : activé. */
        Boolean texturesConnectees;
    }

    private static Path chemin() {
        return FabricLoader.getInstance().getConfigDir().resolve("sc_painter.json");
    }

    static void charger() {
        ENREGISTREES.clear();
        RECENTES.clear();
        Fichier f = null;
        if (Files.exists(chemin())) {
            try {
                f = GSON.fromJson(Files.readString(chemin()), Fichier.class);
            } catch (IOException | JsonParseException e) {
                System.out.println("[SpaceCraft Painter] palette illisible, gardée en sc_painter.json.illisible : " + e.getMessage());
                try {
                    Files.move(chemin(), chemin().resolveSibling("sc_painter.json.illisible"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    // tant pis : on repart de la palette de départ
                }
            }
        }
        if (f != null && f.enregistrees != null) {
            lire(String.join(" ", f.enregistrees), ENREGISTREES, MAX);
        } else {
            for (PaintColor c : PaintColor.values()) if (c != PaintColor.NONE) ENREGISTREES.add(c.argb() & 0xFFFFFF);
        }
        connectees = f == null || f.texturesConnectees == null || f.texturesConnectees;
        if (f != null && f.recentes != null) lire(String.join(" ", f.recentes), RECENTES, MAX_RECENTES);
    }

    static void sauver() {
        Fichier f = new Fichier();
        f.enregistrees = ENREGISTREES.stream().map(Peinture::hex).toList();
        f.recentes = RECENTES.stream().map(Peinture::hex).toList();
        f.texturesConnectees = connectees;
        try {
            Path tmp = chemin().resolveSibling("sc_painter.json.tmp");
            Files.createDirectories(tmp.getParent());
            Files.writeString(tmp, GSON.toJson(f));
            Files.move(tmp, chemin(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.out.println("[SpaceCraft Painter] palette non sauvée : " + e);
        }
    }

    /** Ajoute en tête ; une couleur déjà là remonte. Faux si la palette est pleine. */
    static boolean ajouter(int rvb) {
        if (!ENREGISTREES.contains(rvb) && ENREGISTREES.size() >= MAX) return false;
        ENREGISTREES.remove((Integer) rvb);
        ENREGISTREES.add(0, rvb);
        sauver();
        return true;
    }

    static void recente(int rvb) {
        if (!RECENTES.isEmpty() && RECENTES.get(0) == rvb) return;
        RECENTES.remove((Integer) rvb);
        RECENTES.add(0, rvb);
        while (RECENTES.size() > MAX_RECENTES) RECENTES.remove(RECENTES.size() - 1);
        sauver();
    }

    static String texte() {
        return ENREGISTREES.stream().map(Peinture::hex).collect(Collectors.joining(" "));
    }

    /** Ajoute à la suite les couleurs d'un texte (« #D9480F #2A6FC9 »), sans doublon ; renvoie combien. */
    static int coller(String texte) {
        int avant = ENREGISTREES.size();
        lire(texte, ENREGISTREES, MAX);
        sauver();
        return ENREGISTREES.size() - avant;
    }

    private static void lire(String texte, List<Integer> liste, int max) {
        Matcher m = HEX.matcher(texte);
        while (m.find() && liste.size() < max) {
            int c = Integer.parseInt(m.group(1), 16);
            if (!liste.contains(c)) liste.add(c);
        }
    }
}
