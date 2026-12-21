package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.logic.LogicButton;
import com.spacecraft.client.logic.LogicUi;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Petite fenêtre « donner un nom » (capture d'un vaisseau, renommage d'un plan), au style des écrans de SpaceCraft. */
public final class NomScreen extends Screen {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 74;
    private final @Nullable Screen retour;
    private final Component aide;
    private final String depart;
    private final Component valider;
    private final Consumer<String> action;
    private @Nullable EditBox champ;
    private @Nullable Button ok;
    private int left;
    private int top;

    public NomScreen(@Nullable Screen retour, Component titre, Component aide, String depart, Component valider, Consumer<String> action) {
        super(titre);
        this.retour = retour;
        this.aide = aide;
        this.depart = depart;
        this.valider = valider;
        this.action = action;
    }

    @Override
    protected void init() {
        this.left = (this.width - WIDTH) / 2;
        this.top = (this.height - HEIGHT) / 2;
        int inner = WIDTH - 16;
        String texte = this.champ != null ? this.champ.getValue() : this.depart;
        this.champ = new EditBox(this.font, this.left + 8, this.top + 34, inner, 12, this.title);
        this.champ.setMaxLength(BlueprintData.NAME_MAX);
        this.champ.setValue(texte);
        this.addRenderableWidget(this.champ);
        this.setInitialFocus(this.champ);
        int half = (inner - 6) / 2;
        this.ok = this.addRenderableWidget(LogicButton.button(this.left + 8, this.top + 54, half, 12, this.valider, b -> this.valider()));
        this.addRenderableWidget(LogicButton.button(this.left + 8 + half + 6, this.top + 54, inner - half - 6, 12,
            Component.translatable("gui.cancel"), b -> this.onClose()));
    }

    private void valider() {
        if (this.champ == null || this.champ.getValue().isBlank()) return;
        String nom = this.champ.getValue().strip();
        this.minecraft.gui.setScreen(this.retour);
        this.action.accept(nom);
    }

    @Override
    public void tick() {
        if (this.ok != null && this.champ != null) this.ok.active = !this.champ.getValue().isBlank();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation()) {
            this.valider();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.retour);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        LogicUi.panel(g, this.left, this.top, WIDTH, HEIGHT);
        LogicUi.header(g, this.left, this.top, WIDTH);
        g.text(this.font, LogicUi.trim(this.font, this.title.getString(), WIDTH - 16), this.left + 8, this.top + 6, LogicUi.AMBER, false);
        g.text(this.font, LogicUi.trim(this.font, this.aide.getString(), WIDTH - 16), this.left + 8, this.top + 22, LogicUi.TEXT_DIM, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
