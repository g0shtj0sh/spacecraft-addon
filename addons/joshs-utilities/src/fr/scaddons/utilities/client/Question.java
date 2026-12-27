package fr.scaddons.utilities.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.client.input.ModKeyMappings;
import fr.scaddons.utilities.*;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** La touche du jukebox (couper pour soi, ou répondre) et la question posée une seule fois avant de télécharger les outils pour YouTube. Le jeu continue derrière. */
public final class Question {
    private Question() { }
    static final int L = 210; private static final int MARGE = 8; private static KeyMapping touche;
    /** Où sont la carte et ses deux boutons, dans le repère de l'écran. */
    record Carte(int x, int y, int h) { int bas() { return y + h - 22; } int oui() { return x + MARGE; } int non() { return x + L / 2 + 2; } static int bouton() { return L / 2 - MARGE - 2; } }

    static void initialiser() {
        touche = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + Utilities.ID + ".jukebox", InputConstants.Type.KEYSYM, InputConstants.KEY_COMMA, ModKeyMappings.CATEGORY));
        HudElementRegistry.addLast(Utilities.id("jukebox_question"), (g, d) -> { if (Minecraft.getInstance().gui.screen() == null) dansLeJeu(g); });
        ClientTickEvents.END_CLIENT_TICK.register(c -> { while (touche.consumeClick()) if (c.player != null) appui(c); });
    }
    private static Component mot(String cle, Object... a) { return Ecran.mot(cle, a); }
    static Component touche() { return touche.getTranslatedKeyMessage(); }
    private static void appui(Minecraft c) {
        if (SonYoutube.question() != null) { c.gui.setScreen(new Reponse()); return; }
        int r = MaMusique.basculer(); c.player.sendOverlayMessage(r < 0 ? mot("jukebox.touche.aucun") : mot(r == 1 ? "jukebox.touche.coupe" : "jukebox.touche.remis", touche()));
    }
    private static List<FormattedCharSequence> texte(Minecraft c) { var q = SonYoutube.question(); return q == null ? List.of() : c.font.split(mot("jukebox.question", q.par(), SonYoutube.MACHINE.mo()), L - 2 * MARGE); }
    private static List<FormattedCharSequence> suite(Minecraft c) { return c.font.split(mot("jukebox.question.suite"), L - 2 * MARGE); }
    private static int haut(Minecraft c) { return 34 + 10 * (texte(c).size() + suite(c).size()); }
    /** En haut à droite, dans le coin du jeu. */
    static Carte coin(Minecraft c) { return new Carte(c.getWindow().getGuiScaledWidth() - L - 4, 4, haut(c)); }
    /** Au milieu d'un écran déjà ouvert. */
    static Carte milieu(Minecraft c, int x, int y, int l, int h) { int k = haut(c); return new Carte(x + (l - L) / 2, y + (h - k) / 2, k); }
    static void dansLeJeu(GuiGraphicsExtractor g) { Minecraft c = Minecraft.getInstance(); if (SonYoutube.question() != null && !c.gui.hud.isHidden()) dessiner(g, c, coin(c), -1, -1, false); }
    static void dessiner(GuiGraphicsExtractor g, Minecraft c, Carte k, int mx, int my, boolean boutons) {
        int x = k.x, y = k.y; g.fill(x, y, x + L, y + k.h, 0xFF8A6A24); g.fill(x + 1, y + 1, x + L - 1, y + k.h - 1, 0xF0181B1F); y += 7;
        for (var l : texte(c)) { g.text(c.font, l, x + MARGE, y, 0xFFE8ECEF, false); y += 10; } y += 2; for (var l : suite(c)) { g.text(c.font, l, x + MARGE, y, 0xFF9AA4AE, false); y += 10; }
        if (!boutons) { g.centeredText(c.font, mot("jukebox.question.touche", touche()), x + L / 2, k.bas() + 4, 0xFFF2B53A); return; }
        bouton(g, c, k.oui(), k.bas(), mot("jukebox.question.oui"), true, mx, my); bouton(g, c, k.non(), k.bas(), mot("jukebox.question.non"), false, mx, my);
    }
    private static void bouton(GuiGraphicsExtractor g, Minecraft c, int x, int y, Component m, boolean oui, int mx, int my) {
        int l = Carte.bouton(); boolean s = dedans(x, y, mx, my); g.fill(x, y, x + l, y + 16, oui ? 0xFFF2B53A : s ? 0xFF8A6A24 : 0xFF434A53); g.fill(x + 1, y + 1, x + l - 1, y + 15, s ? 0xFF3E464E : oui ? 0xFF3A3322 : 0xFF343B42); g.text(c.font, m, x + (l - c.font.width(m)) / 2, y + 4, oui ? 0xFFF2B53A : 0xFFE8ECEF, false);
    }
    private static boolean dedans(int x, int y, double mx, double my) { return mx >= x && mx < x + Carte.bouton() && my >= y && my < y + 16; }
    /** Vrai si le clic était une réponse. */
    static boolean clic(Minecraft c, Carte k, double mx, double my) {
        boolean oui = dedans(k.oui(), k.bas(), mx, my); if (!oui && !dedans(k.non(), k.bas(), mx, my)) return false; MaMusique.repondre(oui);
        c.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1)); if (!oui && c.player != null) c.player.sendOverlayMessage(mot("jukebox.question.refuse")); return true;
    }

    /** La même carte, au même endroit, avec la souris pour répondre. Échap : plus tard. */
    static final class Reponse extends Screen {
        Reponse() { super(mot("jukebox.question.titre")); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) { }
        @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) { super.extractRenderState(g, mx, my, d); if (SonYoutube.question() != null) dessiner(g, minecraft, coin(minecraft), mx, my, true); }
        @Override public void tick() { if (SonYoutube.question() == null) onClose(); }
        @Override public boolean mouseClicked(MouseButtonEvent e, boolean deux) { if (e.button() == 0 && SonYoutube.question() != null && clic(minecraft, coin(minecraft), e.x(), e.y())) { onClose(); return true; } return super.mouseClicked(e, deux); }
        @Override public boolean keyPressed(KeyEvent e) { if (touche.matches(e)) { onClose(); return true; } return super.keyPressed(e); }
    }
}
