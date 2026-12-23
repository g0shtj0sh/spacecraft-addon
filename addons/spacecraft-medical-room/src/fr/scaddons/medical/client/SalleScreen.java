package fr.scaddons.medical.client;

import com.spacecraft.client.screen.SEScreen;
import com.spacecraft.client.suit.ClientSuit;
import com.spacecraft.core.GasFormat;
import com.spacecraft.survival.SuitState;
import fr.scaddons.medical.SalleMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Console de la salle : état, quatre jauges du joueur, réserves de gaz et point de réapparition. */
public class SalleScreen extends SEScreen<SalleMenu> {
    private static final int L = 200, H = 146, X = 10, LARGE = L - 2 * X, BOUTON_Y = 122, BOUTON_H = 16, JAUGE_X = 76, JAUGE_L = 80;
    private static final int ROUGE = 0xFFE0544E, JAUNE = 0xFFFFB000, BLEU = 0xFF5CC8F2, ORANGE = 0xFFE88A2C;

    public SalleScreen(SalleMenu menu, Inventory inventaire, Component titre) {
        super(menu, inventaire, titre, L, H);
    }

    @Override
    protected int inventoryLabelY() {
        return H;
    }

    @Override
    protected boolean hasPlayerInventory() {
        return false;
    }

    private float[] parts() {
        LocalPlayer j = minecraft.player;
        if (j == null) return new float[4];
        SuitState s = ClientSuit.snapshot(j);
        return new float[] {j.getHealth() / j.getMaxHealth(), (float) s.energy(), (float) s.oxygenFraction(), (float) s.hydrogenFraction()};
    }

    @Override
    protected void extractPanelContents(GuiGraphicsExtractor g, int sx, int sy) {
        float[] p = parts();
        int[] couleurs = {ROUGE, JAUNE, BLEU, ORANGE};
        for (int i = 0; i < 4; i++) bar(g, leftPos + JAUGE_X, topPos + 36 + i * 13, JAUGE_L, 7, p[i], couleurs[i]);
        button(g, X, BOUTON_Y, LARGE, BOUTON_H, sx, sy, menu.a(SalleMenu.LIE));
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int sx, int sy) {
        super.extractLabels(g, sx, sy);
        boolean courant = menu.a(SalleMenu.ALIMENTEE);
        String etat = !courant ? "unpowered" : menu.a(SalleMenu.LOIN) ? "too_far" : menu.a(SalleMenu.SOIN) ? "treating" : "ready";
        g.text(font, Component.translatable("gui.spacecraft.medical." + etat), X, 21, !courant ? BAD : menu.a(SalleMenu.LOIN) ? AMBER : menu.a(SalleMenu.SOIN) ? GOOD : TEXT_DIM, false);
        float[] p = parts();
        String[] noms = {"sante", "energie", "oxygene", "hydrogene"};
        for (int i = 0; i < 4; i++) {
            g.text(font, Component.translatable("gui.sc_medical." + noms[i]), X, 36 + i * 13, TEXT, false);
            String v = Math.round(p[i] * 100) + " %";
            g.text(font, v, L - X - font.width(v), 36 + i * 13, TEXT, false);
        }
        g.text(font, Component.translatable("gui.sc_medical.reserves", GasFormat.litres(menu.oxygene()), GasFormat.litres(menu.hydrogene())), X, 92, TEXT_DIM, false);
        if (menu.a(SalleMenu.SANS_PLACE)) g.text(font, Component.translatable("gui.spacecraft.medical.no_room"), X, 107, BAD, false);
        else if (menu.a(SalleMenu.LIE)) g.text(font, Component.translatable("gui.spacecraft.medical.linked"), X, 107, GOOD, false);
        buttonLabel(g, Component.translatable("gui.spacecraft.respawn.set"), X, BOUTON_Y, LARGE, BOUTON_H, TEXT);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent clic, boolean doubleClic) {
        return pressMenuButton(clic, X, BOUTON_Y, LARGE, BOUTON_H, SalleMenu.BOUTON_REAPPARITION) || super.mouseClicked(clic, doubleClic);
    }
}
