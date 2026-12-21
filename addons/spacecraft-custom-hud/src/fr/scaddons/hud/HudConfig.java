package fr.scaddons.hud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/** Réglages d'un joueur (un profil par compte dans config/sc-custom-hud.json). */
public final class HudConfig {
    /** Format du fichier : absent = 0.3.0 ou avant. */
    public int format = 2;
    public String accent = Theme.hex(Theme.DEF_ACCENT);
    public String fond = Theme.hex(Theme.DEF_BG);
    public int opacite = Theme.DEF_ALPHA;
    public Map<String, PanelCfg> panneaux = new LinkedHashMap<>();
    /** Panneaux ajoutés (« INFOS ») : id -> titre. */
    public Map<String, String> nouveaux = new LinkedHashMap<>();

    public static final class PanelCfg {
        /** false = position d'origine de SpaceCraft. */
        public boolean deplace;
        /** Éléments « outil en main » posés à la souris (0.3.1) : x/y = place fixe à l'écran (voir HudWrap.place).
         *  false = ancien réglage : décalage par rapport à la place de SpaceCraft, gardé tel quel jusqu'au prochain glisser. */
        public boolean absolu;
        /** Panneaux SUIT/VAISSEAU/SIÈGE/INFOS : coin haut-gauche ; autres éléments : décalage. */
        public float x;
        public float y;
        public float echelle = 1F;
        public boolean masque;
        public Set<String> lignesMasquees = new LinkedHashSet<>();
        public List<String> infos = new ArrayList<>();

        PanelCfg copy() {
            PanelCfg c = new PanelCfg();
            c.deplace = deplace;
            c.absolu = absolu;
            c.x = x;
            c.y = y;
            c.echelle = echelle;
            c.masque = masque;
            c.lignesMasquees = new LinkedHashSet<>(lignesMasquees);
            c.infos = new ArrayList<>(infos);
            return c;
        }
    }

    // ---------- état courant ----------

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static HudConfig current = new HudConfig();

    public static HudConfig get() {
        return current;
    }

    public static void set(HudConfig cfg) {
        current = cfg;
        cfg.applyTheme();
    }

    public PanelCfg panel(String id) {
        return panneaux.computeIfAbsent(id, k -> new PanelCfg());
    }

    public PanelCfg peek(String id) {
        PanelCfg c = panneaux.get(id);
        return c != null ? c : DEFAULT_PANEL;
    }

    private static final PanelCfg DEFAULT_PANEL = new PanelCfg();

    public void applyTheme() {
        int a = Theme.parse(accent), b = Theme.parse(fond);
        Theme.set(a < 0 ? Theme.DEF_ACCENT : a, b < 0 ? Theme.DEF_BG : b, opacite);
    }

    public HudConfig copy() {
        HudConfig c = new HudConfig();
        c.accent = accent;
        c.fond = fond;
        c.opacite = opacite;
        panneaux.forEach((k, v) -> c.panneaux.put(k, v.copy()));
        c.nouveaux = new LinkedHashMap<>(nouveaux);
        return c;
    }

    // ---------- fichier ----------

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("sc-custom-hud.json");
    }

    private static String profile() {
        try {
            return Minecraft.getInstance().getUser().getName();
        } catch (Throwable t) {
            return "defaut";
        }
    }

    /** Jusqu'à la 0.3.0, déplacer SUIT faisait remonter VAISSEAU et SIÈGE en haut de l'écran : on garde cette place chez ceux qui l'ont. */
    private void reprise030() {
        if (panneaux == null || panneaux.get("suit") == null || !panneaux.get("suit").deplace) return;
        for (String id : List.of("ship", "seat")) {
            PanelCfg c = panel(id);
            if (c.deplace) continue;
            c.deplace = true;
            c.x = c.y = 6;
        }
    }

    public static void load() {
        HudConfig cfg = new HudConfig();
        try {
            if (Files.exists(file())) {
                JsonObject root = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
                JsonObject profiles = root.has("profils") ? root.getAsJsonObject("profils") : new JsonObject();
                if (profiles.has(profile())) {
                    HudConfig read = GSON.fromJson(profiles.get(profile()), HudConfig.class);
                    if (read != null) cfg = read;
                    if (read != null && !profiles.getAsJsonObject(profile()).has("format")) cfg.reprise030();
                }
            }
        } catch (Exception e) {
            CustomHud.LOG.warn("[SpaceCraft Custom HUD] lecture de {} impossible : {}", file(), e.toString());
        }
        if (cfg.panneaux == null) cfg.panneaux = new LinkedHashMap<>();
        if (cfg.nouveaux == null) cfg.nouveaux = new LinkedHashMap<>();
        set(cfg);
    }

    public static void save() {
        try {
            JsonObject root = new JsonObject();
            if (Files.exists(file())) {
                try {
                    root = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (Exception ignored) {
                    root = new JsonObject();
                }
            }
            JsonObject profiles = root.has("profils") ? root.getAsJsonObject("profils") : new JsonObject();
            profiles.add(profile(), GSON.toJsonTree(current));
            root.add("profils", profiles);
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            CustomHud.LOG.warn("[SpaceCraft Custom HUD] écriture de {} impossible : {}", file(), e.toString());
        }
    }
}
