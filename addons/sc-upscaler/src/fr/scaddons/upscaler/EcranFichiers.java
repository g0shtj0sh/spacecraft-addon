package fr.scaddons.upscaler;

import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.Natifs;
import fr.scaddons.upscaler.moteur.Paquet;
import fr.scaddons.upscaler.moteur.Purescale;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Seul endroit du mod qui va sur internet, et seulement après un clic sur « Télécharger ». */
final class EcranFichiers extends Screen {
    private static final String K = "sc_upscaler.fichiers.";
    private static final int LARGEUR = 320, HAUTEUR = 40;
    private static volatile Paquet enCours;
    private static volatile long recu;
    private static volatile boolean annule;
    /** Dernier résultat de la session, pour les trois lignes. */
    private static final Map<Paquet, String> ECHECS = java.util.Collections.synchronizedMap(new EnumMap<>(Paquet.class));

    private final Screen avant;
    private final Map<Paquet, Button> boutons = new EnumMap<>(Paquet.class);

    EcranFichiers(Screen avant) {
        super(Component.translatable(K + "titre"));
        this.avant = avant;
    }

    private int gauche() {
        return (width - LARGEUR) / 2;
    }

    private int ligne(Paquet p) {
        return haut() + 62 + p.ordinal() * HAUTEUR;
    }

    private int haut() {
        return Math.max(8, height / 2 - 118);
    }

    @Override
    protected void init() {
        for (Paquet p : Paquet.values()) {
            boutons.put(p, addRenderableWidget(Button.builder(Component.empty(), b -> cliquer(p)).bounds(gauche() + LARGEUR - 100, ligne(p) + 4, 100, 20).build()));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose()).bounds(gauche(), haut() + 62 + 3 * HAUTEUR + 34, LARGEUR, 20).build());
        tick();
    }

    @Override
    public void tick() {
        boutons.forEach((p, b) -> {
            boolean telecharge = enCours == p;
            b.active = Accord.WINDOWS && (telecharge || enCours == null && Accord.etat(p) == Accord.Etat.ABSENT);
            b.setMessage(telecharge ? Component.translatable("gui.cancel") : Component.translatable(K + "telecharger"));
        });
    }

    private static void cliquer(Paquet p) {
        if (enCours == p) {
            annule = true;
            return;
        }
        if (enCours != null) return;
        enCours = p;
        recu = 0;
        annule = false;
        ECHECS.remove(p);
        Thread.ofPlatform().daemon().name("SC Upscaler - téléchargement").start(() -> {
            try {
                Natifs.installer(p.fichiers, Accord.dossier(), n -> recu = n, () -> annule);
                Accord.poser(p, Accord.Etat.PRET);
            } catch (Natifs.Refus e) {
                Purescale.LOGGER.error("[SC Upscaler] {} refusé : {}", p, e.getMessage());
                ECHECS.put(p, "refus");
            } catch (InterruptedException e) {
                ECHECS.put(p, "annule");
            } catch (Exception e) {
                Purescale.LOGGER.error("[SC Upscaler] {} : téléchargement impossible", p, e);
                ECHECS.put(p, "echec");
            } finally {
                enCours = null;
            }
        });
    }

    private static Component etat(Paquet p) {
        if (enCours == p) return Component.translatable(K + "cours", recu * 100 / p.taille);
        String echec = ECHECS.get(p);
        if (echec != null) return Component.translatable(K + echec);
        return Component.translatable(K + "etat." + EcranReglages.nom(Accord.etat(p)));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float partiel) {
        super.extractRenderState(g, sx, sy, partiel);
        g.centeredText(font, title, width / 2, haut(), 0xFFFFFFFF);
        g.textWithWordWrap(font, Component.translatable(Accord.WINDOWS ? K + "explication" : EcranReglages.K + "avis.windows"), gauche(), haut() + 14, LARGEUR, 0xFFC0C0C0);
        for (Paquet p : Paquet.values()) {
            int y = ligne(p);
            g.text(font, Component.translatable(K + EcranReglages.nom(p), Math.round(p.taille / 1.0e5) / 10.0), gauche(), y, 0xFFFFFFFF);
            g.text(font, etat(p), gauche(), y + 11, 0xFFFFD060);
            g.text(font, Component.translatable(K + "licence." + EcranReglages.nom(p)), gauche(), y + 22, 0xFFA0A0A0);
        }
        g.textWithWordWrap(font, Component.translatable(K + "source"), gauche(), haut() + 62 + 3 * HAUTEUR, LARGEUR, 0xFFA0A0A0);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(avant);
    }
}
