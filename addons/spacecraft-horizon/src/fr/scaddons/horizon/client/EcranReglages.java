package fr.scaddons.horizon.client;

import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class EcranReglages extends Screen {
    private static final String K = "sc_horizon.reglages.";
    private static final int MAX = 8000, PAS = 250;

    EcranReglages() {
        super(Component.translatable(K + "titre"));
    }

    @Override
    protected void init() {
        ReglagesClient r = ReglagesClient.get();
        int x = width / 2 - 110, y = height / 2 - 66;
        addRenderableWidget(new Distance(x, y, "vaisseaux", r.distanceVaisseaux, v -> r.distanceVaisseaux = v));
        addRenderableWidget(new Distance(x, y + 24, "joueurs", r.distanceJoueurs, v -> r.distanceJoueurs = v));
        bouton(x, y + 48, () -> ouiNon("pseudos", r.pseudos), () -> r.pseudos = !r.pseudos);
        bouton(x, y + 72, () -> ouiNon("reperes", r.reperes), () -> r.reperes = !r.reperes);
        bouton(x, y + 96, () -> Component.translatable(K + "qualite", Component.translatable(K + "qualite." + r.qualite)), () -> r.qualite = (r.qualite + 1) % 3);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x, y + 126, 220, 20).build());
    }

    private static Component ouiNon(String cle, boolean v) {
        return Component.translatable(K + cle, Component.translatable(v ? "options.on" : "options.off"));
    }

    private void bouton(int x, int y, java.util.function.Supplier<Component> texte, Runnable action) {
        addRenderableWidget(Button.builder(texte.get(), b -> {
            action.run();
            b.setMessage(texte.get());
        }).bounds(x, y, 220, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float partiel) {
        super.extractRenderState(g, sx, sy, partiel);
        g.centeredText(font, title, width / 2, height / 2 - 90, 0xFFFFFFFF);
    }

    @Override
    public void removed() {
        ReglagesClient.enregistrer();
        HorizonClient.souhaiter();
    }

    private static final class Distance extends AbstractSliderButton {
        private final String cle;
        private final IntConsumer change;

        Distance(int x, int y, String cle, int blocs, IntConsumer change) {
            super(x, y, 220, 20, Component.empty(), (double) blocs / MAX);
            this.cle = cle;
            this.change = change;
            updateMessage();
        }

        private int blocs() {
            return (int) Math.round(value * MAX / PAS) * PAS;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable(K + cle, blocs() == 0 ? Component.translatable("options.off") : Component.translatable(K + "blocs", blocs())));
        }

        @Override
        protected void applyValue() {
            change.accept(blocs());
        }
    }
}
