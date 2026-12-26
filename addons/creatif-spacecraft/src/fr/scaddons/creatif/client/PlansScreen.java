package fr.scaddons.creatif.client;

import static fr.scaddons.creatif.client.DossierPlans.mot;

import com.spacecraft.blueprint.BlueprintIndex;
import com.spacecraft.blueprint.BlueprintInfo;
import com.spacecraft.client.logic.LogicButton;
import com.spacecraft.client.logic.LogicConfirmScreen;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.projection.ClientBlueprintLibrary;
import fr.scaddons.creatif.client.apercu.ApercuAllege;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Bibliothèque des plans du PC (dossier blueprints), ouverte par clic droit dans le vide avec le Blueprint créatif.
 * L'écran assemble trois parties : {@link DossierPlans} (état et actions), {@link ListePlans}, {@link VuePlan} ;
 * il ne garde que la place de chacune et la table des boutons ({@link Geste}).
 */
public final class PlansScreen extends Screen {
    private static final int LARGEUR = 380;
    private static final int HAUTEUR = 232;
    private static final int BORD = 8;
    private static final int COLONNE = 214;
    private static final int ECART = 6;
    private static final int BOUTON = 12;
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

    /** Les boutons, de gauche à droite sur deux rangées : hauteur dans le panneau, largeur. */
    private enum Geste {
        LOAD(194, 148), UNLOAD(194, 66), RENAME(194, 66), DELETE(194, 66),
        FOLDER(212, 117), REFRESH(212, 117), CLOSE(212, 118);

        final int y;
        final int largeur;

        Geste(int y, int largeur) {
            this.y = y;
            this.largeur = largeur;
        }
    }

    private final DossierPlans dossier = new DossierPlans(this.minecraft, this::remplir);
    private final ListePlans liste = new ListePlans(this.font, this.dossier, COLONNE, 121, () -> this.tenter(Geste.LOAD));
    private final VuePlan vue = new VuePlan(this.font, 142);
    private final EditBox recherche = new EditBox(this.font, COLONNE, BOUTON, mot("search"));
    private final Map<Geste, Button> boutons = new EnumMap<>(Geste.class);
    private int gauche;
    private int haut;

    public PlansScreen() {
        super(mot("title"));
    }

    // Une fois à l'ouverture ; ensuite (fenêtre agrandie, retour de « Renommer ») on ne fait que replacer.

    @Override
    protected void init() {
        this.recherche.setHint(mot("search"));
        this.recherche.setMaxLength(64);
        this.recherche.setResponder(this.dossier::chercher);
        this.addRenderableWidget(this.recherche);
        for (Geste geste : Geste.values()) {
            Button bouton = LogicButton.button(0, 0, geste.largeur, BOUTON, mot(geste.name().toLowerCase(Locale.ROOT)), b -> this.tenter(geste));
            this.boutons.put(geste, this.addRenderableWidget(bouton));
        }
        this.addRenderableWidget(this.liste);
        this.addRenderableWidget(this.vue);
        this.placer();
        this.remplir();
        this.dossier.relire();
    }

    @Override
    protected void repositionElements() {
        this.clearFocus();
        this.placer();
    }

    private void placer() {
        this.gauche = (this.width - LARGEUR) / 2;
        this.haut = (this.height - HAUTEUR) / 2;
        this.recherche.setPosition(this.gauche + BORD, this.haut + 22);
        this.liste.setPosition(this.gauche + BORD, this.haut + 38);
        this.vue.setPosition(this.gauche + 230, this.haut + 28);
        int x = 0;
        int rangee = 0;
        for (var b : this.boutons.entrySet()) {
            if (b.getKey().y != rangee) x = this.gauche + BORD;
            rangee = b.getKey().y;
            b.getValue().setPosition(x, this.haut + rangee);
            x += b.getKey().largeur + ECART;
        }
    }

    private void remplir() {
        this.liste.remplir(this.dossier.trouves());
    }

    // Ce que chaque bouton permet, puis ce qu'il fait

    private boolean permis(Geste geste) {
        boolean choisi = this.liste.choix() != null;
        return switch (geste) {
            case LOAD -> choisi && !this.dossier.occupe() && this.dossier.main() != DossierPlans.Main.ABSENT;
            case UNLOAD -> !this.dossier.occupe() && this.dossier.main() == DossierPlans.Main.ECRIT && DossierPlans.serveurDecharge();
            case RENAME, DELETE -> choisi && !this.dossier.occupe();
            case FOLDER, REFRESH, CLOSE -> true;
        };
    }

    private void tenter(Geste geste) {
        if (!this.permis(geste)) return;
        BlueprintIndex.Entry plan = this.liste.choix();
        switch (geste) {
            case LOAD -> this.dossier.charger(plan, () -> {
                if (this.minecraft.gui.screen() == this) this.onClose();
            });
            case UNLOAD -> this.dossier.decharger();
            case RENAME -> this.minecraft.gui.setScreen(new NomScreen(this, mot("rename_title"), mot("rename_hint"), plan.info().name(), mot("rename"),
                nom -> this.dossier.renommer(plan, nom)));
            case DELETE -> this.minecraft.gui.setScreen(new LogicConfirmScreen(oui -> {
                this.minecraft.gui.setScreen(this);
                if (oui) this.dossier.supprimer(plan);
            }, mot("delete_title"), mot("delete_message", plan.info().name(), plan.fileName())));
            case FOLDER -> ClientBlueprintLibrary.openFolder();
            case REFRESH -> {
                this.dossier.relire();
                this.vue.relire(this.fichier(plan));
            }
            case CLOSE -> this.onClose();
        }
    }

    private @Nullable Path fichier(BlueprintIndex.@Nullable Entry plan) {
        return plan == null ? null : this.dossier.fichiers().file(plan.id()).orElse(null);
    }

    @Override
    public void tick() {
        this.boutons.forEach((geste, bouton) -> bouton.active = this.permis(geste));
        this.boutons.get(Geste.UNLOAD).setTooltip(DossierPlans.serveurDecharge() ? null : Tooltip.create(mot("unload_old_server")));
        BlueprintIndex.Entry plan = this.liste.choix();
        this.vue.montrer(plan == null ? null : plan.id(), this.fichier(plan));
    }

    // Textes du panneau

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int sourisX, int sourisY, float partiel) {
        super.extractBackground(g, sourisX, sourisY, partiel);
        LogicUi.panel(g, this.gauche, this.haut, LARGEUR, HAUTEUR);
        LogicUi.header(g, this.gauche, this.haut, LARGEUR);
        String total = mot("count", this.dossier.fichiers().index().size()).getString();
        int debut = LARGEUR - BORD - this.font.width(total);
        g.text(this.font, total, this.gauche + debut, this.haut + 6, LogicUi.TEXT_DIM, false);
        g.text(this.font, LogicUi.trim(this.font, this.title.getString(), debut - 2 * BORD), this.gauche + BORD, this.haut + 6, LogicUi.AMBER, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int sourisX, int sourisY, float partiel) {
        super.extractRenderState(g, sourisX, sourisY, partiel);
        record Ligne(int y, int largeur, int couleur, Component texte) {}
        var lignes = new ArrayList<Ligne>();
        BlueprintIndex.Entry plan = this.liste.choix();
        DossierPlans.Main main = this.dossier.main();
        if (this.dossier.occupe()) lignes.add(new Ligne(163, COLONNE, LogicUi.AMBER, mot("sending")));
        else if (this.dossier.erreur() != null) lignes.add(new Ligne(163, COLONNE, LogicUi.BAD, this.dossier.erreur()));
        else if (main == DossierPlans.Main.ABSENT) lignes.add(new Ligne(163, COLONNE, LogicUi.BAD, mot("no_plan")));
        else if (plan != null) {
            lignes.add(new Ligne(163, COLONNE, LogicUi.TEXT, Component.literal(plan.fileName())));
            lignes.add(new Ligne(173, COLONNE, LogicUi.TEXT_DIM, resume(plan.info())));
        }
        if (main == DossierPlans.Main.VIERGE) lignes.add(new Ligne(183, LARGEUR - 2 * BORD, LogicUi.TEXT_DIM, mot("loaded_none")));
        if (main == DossierPlans.Main.ECRIT) lignes.add(new Ligne(183, LARGEUR - 2 * BORD, LogicUi.AMBER, mot("loaded", this.dossier.enMain().name())));
        for (Ligne l : lignes) LogicUi.text(g, this.font, l.texte.getString(), this.gauche + BORD, this.haut + l.y, l.largeur, l.couleur, false, sourisX, sourisY);
    }

    private static Component resume(BlueprintInfo info) {
        String auteur = info.authorName().isBlank() ? "?" : info.authorName();
        return mot("summary", info.blocks(), auteur, info.created() > 0 ? JOUR.format(Instant.ofEpochMilli(info.created())) : "?");
    }

    // Souris et clavier : le reste est l'affaire de chaque partie

    @Override
    public boolean mouseDragged(MouseButtonEvent souris, double dx, double dy) {
        return this.vue.tourner(dx, dy) || super.mouseDragged(souris, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent souris) {
        return this.vue.lacher() | super.mouseReleased(souris);
    }

    @Override
    public boolean keyPressed(KeyEvent touche) {
        if (!touche.isConfirmation() || !this.permis(Geste.LOAD)) return super.keyPressed(touche);
        this.tenter(Geste.LOAD);
        return true;
    }

    @Override
    public void removed() {
        ApercuAllege.abandonner();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
