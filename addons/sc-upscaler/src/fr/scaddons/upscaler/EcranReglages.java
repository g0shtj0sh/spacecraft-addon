package fr.scaddons.upscaler;

import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.Paquet;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.PurescaleConfig.FgEngine;
import fr.scaddons.upscaler.moteur.PurescaleConfig.Quality;
import fr.scaddons.upscaler.moteur.PurescaleConfig.TargetFps;
import fr.scaddons.upscaler.moteur.PurescaleConfig.UpscaleMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class EcranReglages extends Screen {
    static final String K = "sc_upscaler.reglages.";
    private static final int LARGEUR = 308, DEMI = 152, PAS = 23;
    private static final List<UpscaleMode> MODES = List.of(UpscaleMode.XAIS2_ULTRA, UpscaleMode.FSR1, UpscaleMode.DLSS, UpscaleMode.FSR41);
    private static final List<Quality> QUALITES = List.of(Quality.DYNAMIC, Quality.NATIVE_AA, Quality.QUALITY, Quality.BALANCED, Quality.PERFORMANCE, Quality.ULTRA_PERFORMANCE);
    /** Génération : multiplicateur et moteur ensemble, pour n'avoir qu'un bouton. */
    private record Generation(FgEngine moteur, int facteur) {
    }

    private static final List<Generation> GENERATIONS = List.of(new Generation(FgEngine.INTERPOLATION, 1), new Generation(FgEngine.INTERPOLATION, 2),
        new Generation(FgEngine.DLSS_FG, 2), new Generation(FgEngine.DLSS_FG, 3), new Generation(FgEngine.DLSS_FG, 4));

    private static final List<Optional<Profil>> PROFILS = Stream.of(Profil.values()).map(Optional::of).toList();
    private static final List<TargetFps> VISEES = List.of(TargetFps.values());

    private final Screen avant;
    private final List<Runnable> textes = new ArrayList<>();
    /** Automatique n'existe pas pour DLSS et FSR 4.1 : on y revient en quittant ces méthodes. */
    private boolean auto;

    EcranReglages(Screen avant) {
        super(Component.translatable(K + "titre"));
        this.avant = avant;
    }

    @Override
    protected void init() {
        PurescaleConfig c = PurescaleConfig.get();
        int y = haut(), g = gauche(), d = g + LARGEUR - DEMI;
        textes.clear();
        auto = c.quality == Quality.DYNAMIC;
        Accord.etat(Paquet.DLSS);   // le contrôle des fichiers déjà là se fait à part : prêt quand le joueur clique
        Accord.etat(Paquet.DLSS_FG);
        choix(g, y, DEMI, "profil", PROFILS, () -> Optional.ofNullable(Profil.lire(c)), v -> {
            v.orElseThrow().poser(c);
            auto = c.quality == Quality.DYNAMIC;
        }, v -> Component.translatable("sc_upscaler.profil." + v.map(EcranReglages::nom).orElse("perso")), () -> true);
        Button mesurer = addRenderableWidget(Button.builder(Component.translatable(K + "mesurer"), b -> {
            minecraft.gui.setScreen(null);
            Comparer.lancer();
        }).tooltip(Tooltip.create(Component.translatable(K + "mesurer.aide"))).bounds(d, y, DEMI, 20).build());
        Runnable utile = () -> mesurer.active = minecraft.level != null && Comparer.possible();
        utile.run();
        textes.add(utile);
        addRenderableWidget(Button.builder(Component.translatable(K + "conseil"), b -> minecraft.gui.setScreen(new EcranConseil(this)))
            .tooltip(Tooltip.create(Component.translatable(K + "conseil.aide"))).bounds(g, y + PAS, DEMI, 20).build());
        choix(d, y + PAS, DEMI, "comparer", List.of(false, true), () -> c.compareView, v -> c.compareView = v, EcranReglages::ouiNon, c::isActive);
        choix(g, y + 2 * PAS, DEMI, "active", List.of(false, true), () -> c.enabled, v -> c.enabled = v, EcranReglages::ouiNon, () -> true);
        choix(d, y + 2 * PAS, DEMI, "mode", MODES, () -> c.mode, v -> {
            c.mode = v;
            if (auto && !c.isVendorUpscaler()) c.quality = Quality.DYNAMIC;
        }, v -> Component.translatable("sc_upscaler.mode." + nom(v)), () -> true);
        choix(g, y + 3 * PAS, LARGEUR, "qualite", QUALITES, () -> c.quality, v -> {
            c.quality = v == Quality.DYNAMIC && c.isVendorUpscaler() ? Quality.NATIVE_AA : v;
            auto = c.quality == Quality.DYNAMIC;
        }, v -> Component.translatable("sc_upscaler.qualite." + nom(v)), () -> true);
        choix(g, y + 4 * PAS, DEMI, "visees", VISEES, () -> c.targetFps, v -> c.targetFps = v, v -> Component.literal("" + v.value), () -> c.quality == Quality.DYNAMIC);
        choix(d, y + 4 * PAS, DEMI, "textures", List.of(false, true), () -> c.softTextures, v -> c.softTextures = v,
            v -> Component.translatable("sc_upscaler.textures." + (v ? "douces" : "nettes")), () -> c.mode != UpscaleMode.FSR1);
        addRenderableWidget(new Nettete(g, y + 5 * PAS));
        choix(d, y + 5 * PAS, DEMI, "affichage", List.of(false, true), () -> c.showOverlay, v -> c.showOverlay = v, EcranReglages::ouiNon, () -> true);
        choix(g, y + 6 * PAS, LARGEUR, "generation", GENERATIONS, () -> new Generation(c.fgFactor < 2 ? FgEngine.INTERPOLATION : c.fgEngine, c.fgFactor), v -> {
            c.fgEngine = v.moteur;
            c.fgFactor = v.facteur;
        }, v -> v.facteur < 2 ? Component.translatable("options.off")
            : Component.translatable("sc_upscaler.generation." + nom(v.moteur), v.facteur), () -> true);
        addRenderableWidget(Button.builder(Component.translatable(K + "fichiers"), b -> minecraft.gui.setScreen(new EcranFichiers(this)))
            .bounds(g, y + 7 * PAS, DEMI, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(d, y + 7 * PAS, DEMI, 20).build());
    }

    private static Component ouiNon(boolean v) {
        return Component.translatable(v ? "options.on" : "options.off");
    }

    private int gauche() {
        return (width - LARGEUR) / 2;
    }

    private int haut() {
        return Math.max(22, height / 2 - 108);
    }

    static String nom(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private <T> void choix(int x, int y, int largeur, String cle, List<T> valeurs, Supplier<T> lire, Consumer<T> ecrire,
        java.util.function.Function<T, Component> texte, BooleanSupplier utile) {
        Button bouton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            ecrire.accept(valeurs.get((valeurs.indexOf(lire.get()) + 1) % valeurs.size()));
            ScUpscaler.appliquer();
            textes.forEach(Runnable::run);
        }).tooltip(Tooltip.create(Component.translatable(K + cle + ".aide"))).bounds(x, y, largeur, 20).build());
        Runnable maj = () -> {
            bouton.setMessage(Component.translatable(K + cle, texte.apply(lire.get())));
            bouton.active = utile.getAsBoolean();
        };
        maj.run();
        textes.add(maj);
    }

    /** Dit toujours pourquoi le choix fait n'agit pas. */
    private static Component avis() {
        PurescaleConfig c = PurescaleConfig.get();
        boolean dlss = c.mode == UpscaleMode.DLSS, vendeur = dlss || c.mode == UpscaleMode.FSR41, fg = c.fgFactor > 1 && c.fgEngine == FgEngine.DLSS_FG;
        if (c.enabled && Mesure.generation() && Mesure.reelles() < Conseil.GENERATION_MIN) return Component.translatable(K + "avis.generation", Conseil.GENERATION_MIN);
        if (c.compareView && c.isActive()) return Component.translatable(K + "avis.comparer");
        if (c.isActive() && c.shader && c.isVendorUpscaler()) return Component.translatable(K + "avis.shader");
        if (!c.enabled || !vendeur && !fg) return Component.empty();
        if (!Accord.WINDOWS) return Component.translatable(K + "avis.windows");
        if (Accord.vulkan()) return Component.translatable(K + "avis.vulkan");
        if (Accord.enPanne()) return Component.translatable("sc_upscaler.message.panne");
        Paquet p = fg ? Paquet.DLSS_FG : dlss ? Paquet.DLSS : Paquet.FSR41;
        boolean la = Accord.fichiersSurs(p) || p == Paquet.DLSS && Accord.fichiersSurs(Paquet.DLSS_FG);
        if (!la) return Component.translatable(K + "avis.fichiers");
        return vendeur && !c.isActive() || fg && !c.isFrameGenActive() ? Component.translatable(K + "avis.carte") : Component.empty();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float partiel) {
        super.extractRenderState(g, sx, sy, partiel);
        g.centeredText(font, title, width / 2, haut() - 14, 0xFFFFFFFF);
        g.textWithWordWrap(font, avis().copy().withStyle(ChatFormatting.YELLOW), gauche(), haut() + 8 * PAS + 2, LARGEUR, 0xFFFFFFFF);
    }

    /** Le jeu floute le monde derrière ses menus : pas pendant la comparaison. */
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int sx, int sy, float partiel) {
        PurescaleConfig c = PurescaleConfig.get();
        if (minecraft.level == null || !c.compareView || !c.isActive()) super.extractBackground(g, sx, sy, partiel);
    }

    @Override
    public void removed() {
        PurescaleConfig.get().compareView = false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(avant);
    }

    private static final class Nettete extends AbstractSliderButton {
        Nettete(int x, int y) {
            super(x, y, DEMI, 20, Component.empty(), PurescaleConfig.get().sharpness);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable(K + "nettete", Math.round(value * 100)));
        }

        @Override
        protected void applyValue() {
            PurescaleConfig.get().sharpness = (float) value;
        }

        @Override
        public void onRelease(net.minecraft.client.input.MouseButtonEvent e) {
            super.onRelease(e);
            PurescaleConfig.get().save();
        }
    }
}
