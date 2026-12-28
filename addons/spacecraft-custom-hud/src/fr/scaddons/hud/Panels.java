package fr.scaddons.hud;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

/** Les éléments du HUD SpaceCraft que l'addon enveloppe. */
public final class Panels {
    public enum Kind {
        /** Panneau HudPalette (lignes) : déplacer, échelle, masquer, lignes, infos. */
        PANEL,
        /** Autre élément : déplacer, échelle, masquer. */
        MOVABLE,
        /** Élément posé sur le monde ou au centre : masquer seulement. */
        HIDE_ONLY,
        /** Panneau « INFOS » créé par le joueur. */
        CUSTOM
    }

    public record Def(String id, Kind kind, Identifier element, String prefix, List<String> rows, int defaultRows) {
        public boolean hasRows() {
            return kind == Kind.PANEL;
        }

        public boolean takesInfos() {
            return kind == Kind.PANEL || kind == Kind.CUSTOM;
        }

        public boolean movable() {
            return kind != Kind.HIDE_ONLY;
        }
    }

    private static Identifier sc(String p) {
        return Identifier.fromNamespaceAndPath("spacecraft", p);
    }

    public static final Def SUIT = new Def("suit", Kind.PANEL, sc("suit"), "hud.spacecraft.suit.",
        List.of("energy", "oxygen", "hydrogen", "health", "helmet", "jetpack", "dampeners", "environment", "room", "gravity"), 9);
    public static final Def SHIP = new Def("ship", Kind.PANEL, sc("ship_pilot"), "hud.spacecraft.ship.",
        List.of("speed", "altitude", "dampeners", "thrust", "energy", "power", "hydrogen", "mass", "gravity", "orbit", "slice", "dock",
            "handbrake", "wheels", "wheel_power", "wheels_out", "tools.drill", "tools.grinder", "tools.welder", "cargo", "weapons", "status"), 10);
    public static final Def SEAT = new Def("seat", Kind.PANEL, sc("world_seat"), "hud.spacecraft.seat.",
        List.of("piloting", "toolbar", "terminal", "stand_up"), 4);

    /** Un seul élément SpaceCraft (`construction`) dessine deux panneaux selon l'outil tenu : on les règle à part. */
    public static final Def CONSTRUCTION = new Def("construction", Kind.MOVABLE, sc("construction"), null, List.of(), 0);
    /** Soudeuse / meuleuse : panneau du bloc visé (même élément SpaceCraft que l'outil de build). */
    public static final Def CHANTIER = new Def("chantier", Kind.MOVABLE, null, null, List.of(), 0);
    /** Barre d'outils du siège (remplace la barre d'objets quand elle est active). */
    public static final Def TOOLBAR = new Def("toolbar", Kind.MOVABLE, VanillaHudElements.HOTBAR, null, List.of(), 0);
    /** Messages d'action au-dessus de la barre (outil de build, soudeuse, plans, portes…). Pas de thème : couleurs du message. */
    public static final Def MESSAGES = new Def("messages", Kind.MOVABLE, VanillaHudElements.OVERLAY_MESSAGE, null, List.of(), 0);

    /** Vue d'une caméra (0.3.0) : le panneau se règle, le viseur dessiné par le même élément reste au centre. */
    public static final Def CAMERA = new Def("camera", Kind.MOVABLE, sc("camera_view"), null, List.of(), 0);

    public static final List<Def> BUILTIN = List.of(
        SUIT, SHIP, SEAT,
        new Def("alerts", Kind.MOVABLE, sc("suit_alerts"), null, List.of(), 0),
        new Def("navigation", Kind.MOVABLE, sc("space_navigation"), null, List.of(), 0),
        CONSTRUCTION, CHANTIER,
        new Def("projection", Kind.MOVABLE, sc("projection"), null, List.of(), 0),
        new Def("button_panel", Kind.MOVABLE, sc("button_panel"), null, List.of(), 0),
        TOOLBAR, MESSAGES,
        new Def("remote", Kind.MOVABLE, sc("remote_control"), null, List.of(), 0),
        CAMERA,
        new Def("gps", Kind.HIDE_ONLY, sc("gps"), null, List.of(), 0),
        new Def("reticle", Kind.HIDE_ONLY, sc("orbit_reticle"), null, List.of(), 0));

    /** Boîte fantôme (éditeur) d'un élément jamais vu : {part de la largeur, décalage x, part de la hauteur, décalage y, largeur, hauteur}.
     *  Placées sans se chevaucher, près de l'endroit où SpaceCraft dessine l'élément. */
    private static final Map<String, float[]> GHOSTS = Map.of(
        "construction", new float[] {0.5F, 14, 0.5F, -50, 170, 32},
        "chantier", new float[] {0.5F, 14, 0.5F, -14, 170, 32},
        "projection", new float[] {0.5F, 14, 0.5F, 22, 170, 32},
        "button_panel", new float[] {0.5F, -164, 0.5F, -14, 150, 32},
        "alerts", new float[] {0.5F, -164, 0.5F, 22, 150, 32},
        "navigation", new float[] {1F, -156, 1F, -38, 150, 32},
        "messages", new float[] {0.5F, -75, 1F, -72, 150, 32},
        "toolbar", new float[] {0.5F, -113, 1F, -23, 226, 23},
        "remote", new float[] {0.5F, -75, 0, 6, 150, 52},
        "camera", new float[] {1F, -156, 0, 6, 150, 82});

    /** Point de la boîte qui reste fixe quand le contenu change de taille {part de la largeur, part de la hauteur} : textes
     *  centrés au milieu, navigation en bas à droite, panneaux d'outils en haut à gauche (défaut). */
    private static final Map<String, float[]> ANCHORS = Map.of(
        "button_panel", new float[] {0.5F, 0},
        "alerts", new float[] {0.5F, 0},
        "messages", new float[] {0.5F, 0},
        "toolbar", new float[] {0.5F, 0},
        "navigation", new float[] {1F, 1F},
        "remote", new float[] {0.5F, 0},
        "camera", new float[] {1F, 0});

    public static float[] anchor(String id) {
        return ANCHORS.getOrDefault(id, new float[] {0, 0});
    }

    /** Point de l'écran auquel la position d'un élément MOVABLE est rattachée (centre, bas…) : suit la taille de la fenêtre. */
    public static float[] screenRef(String id, int width, int height) {
        float[] g = GHOSTS.get(id);
        return g == null ? new float[] {0, 0} : new float[] {g[0] * width, g[2] * height};
    }

    /** Boîte fantôme par défaut (coordonnées écran, sans réglage), ou null. */
    public static float[] ghost(String id, int width, int height) {
        float[] g = GHOSTS.get(id);
        if (g == null) return null;
        return new float[] {g[0] * width + g[1], g[2] * height + g[3], g[4], g[5]};
    }

    public static Def custom(String id) {
        return new Def(id, Kind.CUSTOM, null, null, List.of(), 0);
    }

    /** Tous les panneaux, nouveaux compris (ordre d'affichage dans l'éditeur). */
    public static List<Def> all() {
        java.util.ArrayList<Def> out = new java.util.ArrayList<>(BUILTIN);
        for (String id : HudConfig.get().nouveaux.keySet()) out.add(custom(id));
        return out;
    }

    public static Def byId(String id) {
        for (Def d : all()) if (d.id().equals(id)) return d;
        return null;
    }

    /** Nom affiché d'un panneau. */
    public static String name(Def d) {
        if (d.kind() == Kind.CUSTOM) {
            String t = HudConfig.get().nouveaux.get(d.id());
            return t == null || t.isBlank() ? "INFOS" : t;
        }
        return net.minecraft.network.chat.Component.translatable("sc_custom_hud.panel." + d.id()).getString();
    }

    /** Libellé d'une ligne (traduction de SpaceCraft). */
    public static String rowName(Def d, String row) {
        if (row.equals("room")) return net.minecraft.network.chat.Component.translatable("sc_custom_hud.row.room").getString();
        return net.minecraft.network.chat.Component.translatable(d.prefix() + row).getString();
    }

    private Panels() {
    }
}
