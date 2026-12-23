package fr.scaddons.camera;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class EcranReglages extends Screen {
    private static final String K = "sc_camera.reglages.";
    private static final int LARGEUR = 220;

    EcranReglages() {
        super(Component.translatable(K + "titre"));
    }

    @Override
    protected void init() {
        int x = (width - LARGEUR) / 2, y = height / 2 - 56;
        addRenderableWidget(Button.builder(etatVue(), b -> {
            Reglages.active = !Reglages.active;
            Reglages.marquer();
            b.setMessage(etatVue());
        }).bounds(x, y, LARGEUR, 20).build());
        addRenderableWidget(new Curseur(x, y + 24, Reglages.sensibilite, Reglages.SENSIBILITE_MIN, Reglages.SENSIBILITE_MAX, 0.05,
            v -> Component.translatable(K + "sensibilite", Math.round(v * 100)), v -> Reglages.sensibilite = v));
        addRenderableWidget(new Curseur(x, y + 48, Reglages.distance, Reglages.DISTANCE_MIN, Reglages.DISTANCE_MAX, 0.5,
            v -> Component.translatable(K + "distance", String.format("%.1f", v)), v -> Reglages.distance = v));
        addRenderableWidget(new Curseur(x, y + 72, Reglages.longueVue, Reglages.LONGUE_VUE_MIN, Reglages.LONGUE_VUE_MAX, 0.5,
            v -> Component.translatable(K + "longue_vue", String.format("%.1f", v)), v -> Reglages.longueVue = v));
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x, y + 104, LARGEUR, 20).build());
    }

    private static Component etatVue() {
        return Component.translatable(K + "active", Component.translatable(Reglages.active ? "options.on" : "options.off"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float partiel) {
        super.extractRenderState(g, sx, sy, partiel);
        g.centeredText(font, title, width / 2, height / 2 - 80, 0xFFFFFFFF);
    }

    @Override
    public void removed() {
        Reglages.enregistrer();
    }

    private static final class Curseur extends AbstractSliderButton {
        private final double min, max, pas;
        private final DoubleFunction<Component> texte;
        private final DoubleConsumer change;

        Curseur(int x, int y, double valeur, double min, double max, double pas, DoubleFunction<Component> texte, DoubleConsumer change) {
            super(x, y, LARGEUR, 20, Component.empty(), (valeur - min) / (max - min));
            this.min = min;
            this.max = max;
            this.pas = pas;
            this.texte = texte;
            this.change = change;
            updateMessage();
        }

        private double valeur() {
            return Math.clamp(Math.round((min + value * (max - min)) / pas) * pas, min, max);
        }

        @Override
        protected void updateMessage() {
            setMessage(texte.apply(valeur()));
        }

        @Override
        protected void applyValue() {
            change.accept(valeur());
            Reglages.marquer();
        }
    }
}
