package fr.scaddons.upscaler;

import com.mojang.blaze3d.systems.DeviceInfo;
import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.moteur.PurescaleConfig.Quality;
import fr.scaddons.upscaler.moteur.PurescaleConfig.TargetFps;
import fr.scaddons.upscaler.moteur.PurescaleConfig.UpscaleMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Montre le réglage conseillé et ses raisons. Rien ne change avant « Appliquer », et « Annuler » remet les réglages d'avant. */
final class EcranConseil extends Screen {
    private static final String K = "sc_upscaler.conseil.";
    private static final int LARGEUR = 308, DEMI = 152;

    private record Avant(boolean actif, UpscaleMode mode, Quality qualite, TargetFps vise, int generation) {
    }

    /** Gardé jusqu'à la fermeture du jeu. */
    private static Avant avantConseil;

    private final Screen retour;
    private final List<Component> lignes = new ArrayList<>();
    private final Conseil conseil;
    private final boolean generationCoupee;
    private Button appliquer, annuler;
    private boolean fait;

    EcranConseil(Screen retour) {
        super(Component.translatable("sc_upscaler.reglages.conseil"));
        this.retour = retour;
        PurescaleConfig c = PurescaleConfig.get();
        DeviceInfo d = Materiel.carte();
        var fenetre = net.minecraft.client.Minecraft.getInstance().getWindow();
        int memoire = Materiel.memoire();
        boolean processeur = !Mesure.generation() && Mesure.limite() == Rythme.Limite.PROCESSEUR, fixe = !Mesure.generation() && Mesure.limite() == Rythme.Limite.CARTE_FIXE;
        int blocs = Situation.blocs();
        conseil = Conseil.pour(new Conseil.Machine(Cartes.lire(d.name(), d.vendorName(), memoire), memoire, Materiel.batterie(), fenetre.getWidth(), fenetre.getHeight(),
            processeur, fixe, Accord.vendeurPret(UpscaleMode.DLSS), Accord.WINDOWS && !Accord.vulkan(), Situation.shader(), Situation.lieu(), blocs));
        generationCoupee = conseil.mode() != null && c.fgFactor > 1 && Mesure.reelles() < Conseil.GENERATION_MIN;

        lignes.add(Component.translatable(K + "carte", d.name().replaceFirst("/PCIe.*", ""),
            memoire == 0 ? Component.translatable(K + "memoire_inconnue") : Component.translatable(K + "memoire_lue", Math.round(memoire / 102.4) / 10.0),
            fenetre.getWidth(), fenetre.getHeight()));
        if (conseil.mode() == null) lignes.add(Component.translatable(K + (fixe ? "rien_fixe" : "rien")));
        else {
            MutableComponent quoi = Component.translatable(K + "choix", Component.translatable("sc_upscaler.mode." + EcranReglages.nom(conseil.mode())),
                Component.translatable("sc_upscaler.qualite." + EcranReglages.nom(conseil.qualite())));
            if (conseil.qualite() == Quality.DYNAMIC) quoi.append(Component.translatable(K + "vise", conseil.vise().value));
            lignes.add(quoi);
        }
        for (String r : conseil.raisons()) lignes.add(Component.literal("- ").append(Component.translatable(K + "raison." + r, blocs)));
        if (processeur) distances();
        if (generationCoupee) lignes.add(Component.literal("- ").append(Component.translatable(K + "raison.generation")));
    }

    /** Seulement dit : ces réglages sont ceux du jeu, le mod n'y touche pas. */
    private void distances() {
        var o = net.minecraft.client.Minecraft.getInstance().options;
        int vue = o.renderDistance().get(), simulation = o.simulationDistance().get();
        int v = Conseil.distance(vue, 8), s = Conseil.distance(simulation, 5);
        if (v < vue) lignes.add(Component.literal("- ").append(Component.translatable(K + "vue", v, vue)));
        if (s < simulation) lignes.add(Component.literal("- ").append(Component.translatable(K + "simulation", s, simulation)));
        if (v == vue && s == simulation) lignes.add(Component.literal("- ").append(Component.translatable(K + "distances_basses")));
    }

    /** Avec et sans shader, les réglages ne sont pas les mêmes : on n'annule pas l'un dans l'autre. */
    static void oublier() {
        avantConseil = null;
    }

    private int gauche() {
        return (width - LARGEUR) / 2;
    }

    private int haut() {
        return Math.max(8, height / 2 - 112);
    }

    @Override
    protected void init() {
        int g = gauche(), y = Math.min(height - 28, haut() + 204);
        annuler = addRenderableWidget(Button.builder(Component.translatable(K + "annuler"), b -> annuler()).bounds(g, y - 24, DEMI, 20).build());
        appliquer = addRenderableWidget(Button.builder(Component.translatable(K + "appliquer"), b -> appliquer()).bounds(g + LARGEUR - DEMI, y - 24, DEMI, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose()).bounds(g, y, LARGEUR, 20).build());
        boutons();
    }

    private void boutons() {
        annuler.active = avantConseil != null;
        appliquer.active = conseil.mode() != null && !fait;
    }

    private void appliquer() {
        PurescaleConfig c = PurescaleConfig.get();
        avantConseil = new Avant(c.enabled, c.mode, c.quality, c.targetFps, c.fgFactor);
        poser(new Avant(true, conseil.mode(), conseil.qualite(), conseil.vise(), generationCoupee ? 1 : c.fgFactor));
        fait = true;
        boutons();
    }

    private void annuler() {
        poser(avantConseil);
        avantConseil = null;
        fait = false;
        boutons();
    }

    private static void poser(Avant a) {
        PurescaleConfig c = PurescaleConfig.get();
        c.enabled = a.actif;
        c.mode = a.mode;
        c.quality = a.qualite;
        c.targetFps = a.vise;
        c.fgFactor = a.generation;
        ScUpscaler.appliquer();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float partiel) {
        super.extractRenderState(g, sx, sy, partiel);
        g.centeredText(font, title, width / 2, haut(), 0xFFFFFFFF);
        int y = haut() + 14;
        for (int i = 0; i < lignes.size(); i++) {
            g.textWithWordWrap(font, lignes.get(i), gauche(), y, LARGEUR, i == 1 ? 0xFFFFD060 : i == 0 ? 0xFFC0C0C0 : 0xFFFFFFFF);
            y += font.wordWrapHeight(lignes.get(i), LARGEUR) + 3;
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(retour);
    }
}
