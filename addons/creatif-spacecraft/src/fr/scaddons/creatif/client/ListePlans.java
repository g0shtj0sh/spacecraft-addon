package fr.scaddons.creatif.client;

import com.spacecraft.blueprint.BlueprintIndex;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.tabs.RowList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import org.jspecify.annotations.Nullable;

/** Les plans trouvés, une ligne chacun : nom à gauche, nombre de blocs à droite. */
final class ListePlans extends Zone {
    private final Font police;
    private final DossierPlans dossier;
    private final Runnable doubleClic;
    private final RowList<BlueprintIndex.Entry> lignes = new RowList<>(BlueprintIndex.Entry::id, this::ligne);

    ListePlans(Font police, DossierPlans dossier, int largeur, int hauteur, Runnable doubleClic) {
        super(largeur, hauteur);
        this.police = police;
        this.dossier = dossier;
        this.doubleClic = doubleClic;
    }

    BlueprintIndex.@Nullable Entry choix() {
        return lignes.selected();
    }

    /** Garde le plan choisi s'il est encore là, sinon prend le premier. */
    void remplir(List<BlueprintIndex.Entry> plans) {
        var ancien = choix() == null ? null : choix().id();
        lignes.setItems(plans);
        BlueprintIndex.Entry suivant = plans.isEmpty() ? null : plans.getFirst();
        for (var plan : plans) if (Objects.equals(plan.id(), ancien)) suivant = plan;
        if (suivant != null) lignes.select(suivant);
    }

    @Override
    public void setPosition(int x, int y) {
        super.setPosition(x, y);
        lignes.place(x, y, width, height);
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor g, int sourisX, int sourisY, float partiel) {
        lignes.extract(g, sourisX, sourisY);
        if (lignes.items().isEmpty()) lignes.extractEmptyWrapped(g, police, dossier.vide());
    }

    private void ligne(GuiGraphicsExtractor g, BlueprintIndex.Entry plan, int x, int y, int largeur, boolean choisi, boolean survol, int sourisX, int sourisY) {
        String taille = DossierPlans.mot("blocks", plan.info().blocks()).getString();
        int place = largeur - police.width(taille);
        g.text(police, taille, x + place, y, RowList.ink(LogicUi.TEXT_DIM, choisi), false);
        LogicUi.text(g, police, plan.info().name(), x + 1, y, place - 8, RowList.ink(LogicUi.TEXT, choisi), false, sourisX, sourisY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent clic, boolean deuxieme) {
        boolean touche = clic.button() == 0 && lignes.mouseClicked(clic.x(), clic.y());
        if (touche && deuxieme) doubleClic.run();
        return touche;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double cote, double cran) {
        return lignes.mouseScrolled(x, y, cran);
    }
}
