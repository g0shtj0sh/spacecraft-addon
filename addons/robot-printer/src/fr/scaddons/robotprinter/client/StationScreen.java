package fr.scaddons.robotprinter.client;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.client.screen.SEScreen;
import fr.scaddons.robotprinter.Action2Payload;
import fr.scaddons.robotprinter.ActionPayload;
import fr.scaddons.robotprinter.ActionPayload.Geste;
import fr.scaddons.robotprinter.Etat2Payload;
import fr.scaddons.robotprinter.EtatPayload;
import fr.scaddons.robotprinter.NomPayload;
import fr.scaddons.robotprinter.Phase;
import fr.scaddons.robotprinter.Regles;
import fr.scaddons.robotprinter.Robot;
import fr.scaddons.robotprinter.RobotPrinterMod;
import fr.scaddons.robotprinter.StationMenu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** L'interface de la station. Tout est redessiné à chaque image : un bouton n'existe que s'il vient d'être dessiné. */
public class StationScreen extends SEScreen<StationMenu> {
    private static final int L = 380, H = 230;
    private static final int VIDE = 0xFF050B1A, FOND = 0xFF071228, NUIT = 0xFF0B1A3A, COQUE = 0xFF0E1F42, COQUE2 = 0xFF13254D, TRAIT = 0xFF24407A, TRAIT2 = 0xFF3A5DA3,
        ENCRE = 0xFF04112A, TEXTE = 0xFFE8EEF8, TEXTE2 = 0xFFA3B4D4, PALE = 0xFF5A6F99, ORANGE = 0xFFF0A12A, ORANGE2 = 0xFFFFC35C, ORANGE3 = 0xFF8A4D0C,
        CYAN = 0xFF3FD6F5, CYAN2 = 0xFF8BE8FA, ROUGE = 0xFFE03A3A, ROUGE2 = 0xFFFF9A90, JAUNE = 0xFFF5D65C, MENTHE = 0xFF5EE3B0, CHOISI = 0xFF1C4170;
    private static final int PLANS_VUS = 5, MATERIAUX_VUS = 8, LIGNES_VUES = 5;
    private static final List<String> VISAGES = List.of("neutre", "content", "concentre", "vole", "triste", "colere", "surpris", "dort", "fier", "panne");

    private enum Page { PLANS, IMPRESSION, VAISSEAUX, AMELIORATIONS }
    private enum Style { NORMAL, FORT, ROUGE, ETEINT }
    /** Pages d'Améliorations. */
    private enum Vue { LISTE, ROBOTS, FABRIQUER }
    private record Zone(int x, int y, int l, int h, Runnable geste) {}

    private Page page = Page.PLANS;
    private Vue vue = Vue.LISTE;
    private boolean arrive, voirFile;
    private int defilePlans, defileMateriaux, amelioration, type, renomme = -1;
    private PlansDuJoueur.@Nullable Plan choisi;
    /** Page Vaisseaux : le vaisseau montré ; sur : premier des deux clics d'un recyclage ; lance : le chantier demandé, dès qu'il commence, s'affiche. */
    private @Nullable UUID vaisseau;
    private boolean sur, lance;
    private int defileVaisseaux;
    private List<PlansDuJoueur.Plan> plans = List.of();
    private final List<Zone> zones = new ArrayList<>();
    private EditBox cherche, nom;
    /** Nom à donner au robot commandé, dès qu'il arrive : il aura ce rang. */
    private @Nullable String nomVoulu;
    private int rangVoulu, attenteNom;
    /** Pour estimer le temps restant : avancement au premier relevé, et son heure. */
    private int faitsDepart = -1;
    private long heureDepart;
    // pendant le dessin
    private GuiGraphicsExtractor g;
    private int sx, sy;

    public StationScreen(StationMenu menu, Inventory inventaire, Component titre) {
        super(menu, inventaire, titre, L, H);
    }

    @Override
    protected void init() {
        super.init();
        plans = PlansDuJoueur.lire(minecraft);
        cherche = champ(cherche, 13, 29, 106, 64);
        cherche.setHint(t("chercher"));
        cherche.setResponder(s -> defilePlans = 0);
        nom = champ(nom, 20, 145, 118, Robot.NOM_MAX);
    }

    private EditBox champ(@Nullable EditBox avant, int x, int y, int l, int max) {
        EditBox c = new EditBox(font, leftPos + x, topPos + y, l, 10, t("nom"));
        c.setBordered(false);
        c.setMaxLength(max);
        if (avant != null) c.setValue(avant.getValue());
        c.visible = false;
        return addRenderableWidget(c);
    }

    // ================= gestes =================
    private static Component t(String cle, Object... args) {
        return Component.translatable("gui.sc_robot_printer." + cle, args);
    }

    private void agir(Geste geste, int a, int b, int c) {
        ClientPlayNetworking.send(new ActionPayload(menu.containerId, geste, a, b, c));
    }

    private void agir2(String geste, String cible, long a) {
        if (ClientPlayNetworking.canSend(Action2Payload.TYPE)) ClientPlayNetworking.send(new Action2Payload(menu.containerId, geste, cible, a));
    }

    private void allerA(Page p) {
        page = p;
        fermerExamen();
        lance = false;
        finirNom(false);
        vue = Vue.LISTE;
        if (p == Page.PLANS) plans = PlansDuJoueur.lire(minecraft);
    }

    private void envoyer(PlansDuJoueur.Plan p, boolean file) {
        if (p.case_() >= 0) agir(Geste.PLAN_OBJET, p.case_(), file ? 1 : 0, 0);
        else PlansDuJoueur.envoyer(minecraft, menu.containerId, p.id(), file);
        allerA(Page.IMPRESSION);
        voirFile = file;
    }

    private void renommer(int numero, String actuel) {
        vue = Vue.ROBOTS;
        renomme = numero;
        nom.setValue(actuel);
        nom.visible = true;
        setFocused(nom);
    }

    private void finirNom(boolean garder) {
        if (garder && renomme >= 0 && !nom.getValue().isBlank()) ClientPlayNetworking.send(new NomPayload(menu.containerId, renomme, nom.getValue()));
        renomme = -1;
        setFocused(null);
    }

    private void versFabriquer() {
        vue = Vue.FABRIQUER;
        nom.setValue("");
        nom.visible = true;
        setFocused(nom);        // sinon un E tapé dans le nom ferme l'écran
    }

    private void fabriquer(EtatPayload e) {
        agir(Geste.AMELIORER_ROBOT, type, 0, 0);
        nomVoulu = vue == Vue.FABRIQUER && !nom.getValue().isBlank() ? nom.getValue() : null;
        rangVoulu = e.robots().size();
        attenteNom = 0;
        if (vue == Vue.FABRIQUER) { vue = Vue.ROBOTS; nom.setValue(""); setFocused(null); }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (nomVoulu == null || menu.etat == null) return;
        attenteNom++;
        if (menu.etat.robots().size() > rangVoulu && attenteNom >= 10) ClientPlayNetworking.send(new NomPayload(menu.containerId, rangVoulu, nomVoulu));     // le serveur espace les gestes
        else if (attenteNom < 60) return;
        nomVoulu = null;
    }

    private boolean assez(List<EtatPayload.Ligne> l) {
        return minecraft.player != null && minecraft.player.hasInfiniteMaterials() || l.stream().allMatch(x -> x.dispo() >= x.besoin());
    }

    /** En créatif rien n'est pris tant que le chantier n'a pas commencé ; ensuite il a pu être payé par un joueur en survie. */
    private boolean gratuit(EtatPayload e) {
        return minecraft.player.hasInfiniteMaterials() && !enCours(e);
    }

    /** Ce qu'on a / ce qu'il faut ; seulement la quantité quand c'est gratuit. */
    private static Component quantite(EtatPayload.Ligne m, boolean gratuit) {
        return Component.literal(gratuit ? "" + m.besoin() : m.dispo() + " / " + m.besoin());
    }

    private static boolean enCours(EtatPayload e) {
        return switch (e.phase()) { case IMPRESSION, BLOQUE, MANQUE, ATTENTE, ASSEMBLAGE_REFUSE -> true; default -> false; };
    }

    // ================= pinceaux (coordonnées de la fenêtre) =================
    private void r(int x, int y, int l, int h, int c) {
        g.fill(leftPos + x, topPos + y, leftPos + x + l, topPos + y + h, c);
    }

    private void cadre(int x, int y, int l, int h, int fond, int bord) {
        r(x, y, l, h, ENCRE);
        r(x + 1, y + 1, l - 2, h - 2, bord);
        r(x + 2, y + 2, l - 4, h - 4, fond);
    }

    private String coupe(String s, int l) {
        return font.width(s) <= l ? s : font.plainSubstrByWidth(s, l - font.width("…")) + "…";
    }

    private void texte(int x, int y, Component c, int couleur, int max) {
        g.text(font, coupe(c.getString(), max), leftPos + x, topPos + y, couleur, true);
    }

    private void droite(int x, int y, Component c, int couleur) {
        g.text(font, c, leftPos + x - font.width(c), topPos + y, couleur, true);
    }

    private void centre(int x, int y, Component c, int couleur, int max) {
        String s = coupe(c.getString(), max);
        g.text(font, s, leftPos + x - font.width(s) / 2, topPos + y, couleur, true);
    }

    private void image(String nom, int x, int y, int l, int h, int tl, int th) {
        g.blit(RenderPipelines.GUI_TEXTURED, RobotPrinterMod.id("textures/gui/" + nom + ".png"), leftPos + x, topPos + y, 0, 0, l, h, tl, th, tl, th);
    }

    private boolean dessus(int x, int y, int l, int h) {
        return inArea(x, y, l, h, sx, sy);
    }

    private void zone(int x, int y, int l, int h, Runnable geste) {
        zones.add(new Zone(x, y, l, h, geste));
    }

    private void bouton(int x, int y, int l, int h, Component c, Style s, Runnable geste) {
        boolean vif = s != Style.ETEINT && dessus(x, y, l, h);
        int fond = switch (s) { case NORMAL -> vif ? TRAIT : COQUE2; case FORT -> vif ? ORANGE2 : ORANGE; case ROUGE -> 0xFF5A1A22; case ETEINT -> COQUE; };
        int clair = switch (s) { case NORMAL -> vif ? CYAN : TRAIT2; case FORT -> ORANGE2; case ROUGE -> ROUGE; case ETEINT -> TRAIT; };
        int sombre = switch (s) { case NORMAL -> TRAIT; case FORT -> ORANGE3; case ROUGE -> 0xFF3A1018; case ETEINT -> NUIT; };
        r(x, y, l, h, ENCRE);
        r(x + 1, y + 1, l - 2, h - 2, sombre);
        r(x + 1, y + 1, l - 3, h - 3, clair);
        r(x + 2, y + 2, l - 4, h - 4, fond);
        String mot = coupe(c.getString(), l - 6);
        int couleur = switch (s) { case NORMAL -> TEXTE; case FORT -> ENCRE; case ROUGE -> ROUGE2; case ETEINT -> PALE; };
        g.text(font, mot, leftPos + x + (l - font.width(mot)) / 2 + (l % 2 == 1 ? 1 : 0), topPos + y + h / 2 - 3, couleur, s != Style.FORT);
        if (s == Style.NORMAL || s == Style.FORT) zone(x, y, l, h, geste);
    }

    private void fleche(int x, int y, boolean haut, boolean actif, Runnable geste) {
        bouton(x, y, 14, 12, Component.empty(), actif ? Style.NORMAL : Style.ETEINT, geste);
        for (int i = 0; i < 3; i++) r(x + 7 - (haut ? i : 2 - i) - 1, y + 4 + i, 2 * (haut ? i : 2 - i) + 2, 1, actif ? TEXTE : PALE);
    }

    /** Le visage animé seul, 24 x 16, aussi pour la liste épinglée. */
    static void ecranDeRobot(GuiGraphicsExtractor g, int x, int y, String humeur, int decalage) {
        int k = Math.max(0, VISAGES.indexOf(humeur)), i = (int) (Util.getMillis() / 100 + decalage) % 16;
        g.blit(RenderPipelines.GUI_TEXTURED, RobotPrinterMod.id("textures/gui/visages.png"), x, y, 24 * k, 16 * i, 24, 16, 240, 256);
    }

    private void visage(int x, int y, String humeur, int decalage) {
        cadre(x, y, 30, 22, ENCRE, 0xFF7D90B2);
        ecranDeRobot(g, leftPos + x + 3, topPos + y + 3, humeur, decalage);
    }

    private void pied(String humeur, Component un, Component deux, int couleur, int largeur) {
        for (int i = 0; i < L - 8; i += 8) { r(4 + i, 198, 4, 3, ORANGE); r(8 + i, 198, 4, 3, ENCRE); }
        visage(8, 203, humeur, 0);
        r(42, 203, largeur, 22, ENCRE);
        r(43, 204, largeur - 2, 20, TRAIT2);
        r(44, 205, largeur - 4, 18, NUIT);
        List<net.minecraft.util.FormattedCharSequence> lignes = font.width(deux) > largeur - 12 ? font.split(deux, largeur - 12) : List.of();
        if (lignes.size() == 2) {        // une raison longue prend les deux lignes : le titre n'apprend rien de plus
            for (int i = 0; i < 2; i++) g.text(font, lignes.get(i), leftPos + 48, topPos + 205 + 9 * i, couleur, true);
            return;
        }
        texte(48, 205, un, couleur, largeur - 12);
        texte(48, 214, deux, TEXTE2, largeur - 12);
        if (dessus(42, 203, largeur, 22) && font.width(deux) > largeur - 12) g.setTooltipForNextFrame(font, font.split(deux, 220), sx, sy);
    }

    /** Le plateau de projection, avec le plan en 3D au-dessus. */
    private void scene(int x, int y, int l, int h, @Nullable BlueprintData plan, Component attente) {
        cadre(x, y, l, h, VIDE, TRAIT);
        g.fillGradient(leftPos + x + 2, topPos + y + h / 3, leftPos + x + l - 2, topPos + y + h - 2, VIDE, 0xFF123A6A);
        int cx = x + l / 2, cy = y + h - 15;
        for (int k = 0; k < 2; k++) {
            double rx = l * (k == 0 ? 0.44 : 0.36), ry = rx * 0.22;
            for (int j = 0, n = 120; j < n; j++) r((int) (cx + rx * Math.cos(j * Math.TAU / n)), (int) (cy + ry * Math.sin(j * Math.TAU / n)), 2, 1, k == 0 ? TRAIT2 : CYAN);
        }
        for (int i = 0; i < 12; i++) r((int) (cx + l * 0.4 * Math.cos(i * Math.PI / 6)), (int) (cy + l * 0.088 * Math.sin(i * Math.PI / 6)), 2, 1, ORANGE);
        if (plan == null || !Apercus.dessiner(g, plan, leftPos + x + 4, topPos + y + 14, leftPos + x + l - 4, topPos + y + h - 8)) centre(cx, y + h / 2, attente, PALE, l - 10);
    }

    private void objet(ItemStack pile, int x, int y, float taille) {
        g.pose().pushMatrix();
        g.pose().translate(leftPos + x, topPos + y);
        g.pose().scale(taille, taille);
        g.fakeItem(pile, 0, 0);
        g.pose().popMatrix();
        int c = Math.round(16 * taille);
        if (dessus(x, y, c, c)) g.setTooltipForNextFrame(pile.getHoverName(), sx, sy);
    }

    private static String court(int n) {
        return n < 1000 ? String.valueOf(n) : "999+";
    }

    /** Un prix sur une ligne (« par » objets) ou plusieurs. */
    private void prix(List<EtatPayload.Ligne> l, int x, int y, int colonne, int par) {
        for (int i = 0; i < l.size(); i++) {
            EtatPayload.Ligne p = l.get(i);
            if (dessus(x + i % par * colonne, y + i / par * 14, colonne, 14)) g.setTooltipForNextFrame(new ItemStack(p.item()).getHoverName(), sx, sy);
            int px = x + i % par * colonne, py = y + i / par * 14;
            objet(new ItemStack(p.item()), px, py, 0.75F);
            texte(px + 14, py + 3, Component.literal(court(p.dispo()) + "/" + p.besoin()), p.dispo() >= p.besoin() ? MENTHE : 0xFFFF7568, colonne - 14);
        }
    }

    private void entete(int x, int y, int l, Component c, int couleur) {
        r(x, y, l, 13, COQUE2);
        texte(x + 5, y + 3, c, couleur, l - 10);
    }

    private void barreDefilement(int x, int y, int h, int debut, int vus, int total) {
        if (total <= vus) return;
        r(x, y, 3, h, COQUE);
        int t = Math.max(8, h * vus / total);
        r(x, y + (h - t) * debut / (total - vus), 3, t, TRAIT2);
    }

    // ================= dessin =================
    @Override
    protected int inventoryLabelY() {
        return H;
    }

    @Override
    protected boolean hasPlayerInventory() {
        return false;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int sx, int sy) {}

    @Override
    protected void extractPanelContents(GuiGraphicsExtractor dessin, int sourisX, int sourisY) {
        g = dessin;
        sx = sourisX;
        sy = sourisY;
        zones.clear();
        EtatPayload e = menu.etat;
        if (e != null && !arrive) {         // à l'ouverture : la page utile
            arrive = true;
            page = e.plan().isPresent() ? Page.IMPRESSION : Page.PLANS;
        }
        r(0, 0, L, H, ENCRE);
        r(1, 1, L - 2, H - 2, TRAIT2);
        r(3, 3, L - 6, H - 6, COQUE);
        r(4, 4, L - 8, H - 8, NUIT);
        r(4, 4, L - 8, 17, ORANGE);
        r(4, 4, L - 8, 1, ORANGE2);
        r(4, 20, L - 8, 1, ORANGE3);
        g.text(font, "Robot Printer", leftPos + 9, topPos + 9, ENCRE, false);
        int x = 84;
        for (Page p : Page.values()) {
            Component c = t("onglet." + p.name().toLowerCase(Locale.ROOT));
            int l = font.width(c) + 14;
            boolean ici = p == page;
            r(x, 6, l, 15, ENCRE);
            r(x + 1, 7, l - 2, ici ? 15 : 13, ici ? NUIT : ORANGE3);
            g.text(font, c, leftPos + x + 7, topPos + 10, ici ? CYAN2 : dessus(x, 6, l, 15) ? TEXTE : 0xFFFFE2B0, ici);
            if (!ici) zone(x, 6, l, 15, () -> allerA(p));
            x += l + 2;
        }
        cherche.visible = page == Page.PLANS && e != null;
        nom.visible = page == Page.AMELIORATIONS && (vue == Vue.FABRIQUER || vue == Vue.ROBOTS && renomme >= 0);
        if (e == null) return;
        String robots = e.robots().size() + "/" + Regles.ROBOTS_MAX;
        g.text(font, robots, leftPos + L - 9 - font.width(robots), topPos + 9, ENCRE, false);
        switch (page) {
            case PLANS -> plans(e);
            case IMPRESSION -> impression(e);
            case VAISSEAUX -> vaisseaux(e);
            case AMELIORATIONS -> ameliorations(e);
        }
    }

    private List<PlansDuJoueur.Plan> trouves() {
        String q = cherche.getValue().strip().toLowerCase(Locale.ROOT);
        return q.isEmpty() ? plans : plans.stream().filter(p -> p.nom().toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    private void plans(EtatPayload e) {
        cadre(8, 26, 128, 14, FOND, cherche.isFocused() ? CYAN : TRAIT);
        List<PlansDuJoueur.Plan> l = trouves();
        defilePlans = Math.clamp(defilePlans, 0, Math.max(0, l.size() - PLANS_VUS));
        if (choisi == null || !plans.contains(choisi)) choisi = l.isEmpty() ? null : l.getFirst();
        for (int k = 0; k < PLANS_VUS && k + defilePlans < l.size(); k++) {
            PlansDuJoueur.Plan p = l.get(k + defilePlans);
            int y = 43 + k * 31;
            boolean ici = p == choisi;
            cadre(8, y, 128, 29, ici ? CHOISI : dessus(8, y, 128, 29) ? COQUE2 : FOND, ici ? CYAN : TRAIT);
            if (ici) r(8, y + 2, 3, 25, ORANGE);
            r(13, y + 3, 24, 23, VIDE);
            objet(new ItemStack(com.spacecraft.registry.ModItems.BLUEPRINT), 17, y + 6, 1);
            texte(42, y + 6, Component.literal(p.nom()), ici ? TEXTE : TEXTE2, p.case_() < 0 ? 90 : 90);
            texte(42, y + 16, t("blocs", p.blocs()), ici ? CYAN2 : 0xFF6D83AD, 76);
            if (p.case_() < 0) { r(123, y + 18, 8, 5, 0xFF7D90B2); r(124, y + 19, 6, 3, VIDE); r(125, y + 24, 4, 1, 0xFF7D90B2); }      // rangé sur l'ordinateur du joueur
            zone(8, y, 128, 29, () -> choisi = p);
        }
        barreDefilement(138, 43, 153, defilePlans, PLANS_VUS, l.size());
        PlansDuJoueur.Plan p = choisi;
        if (p == null) {
            cadre(144, 26, 228, 168, FOND, TRAIT);
            g.textWithWordWrap(font, t("aucun_plan"), leftPos + 156, topPos + 90, 204, TEXTE2, false);
            pied("neutre", t("dit.vide"), t("dit.vide.2"), TEXTE, 222);
            bouton(272, 204, 100, 20, t("choisir"), Style.ETEINT, () -> {});
            return;
        }
        Optional<BlueprintData> lu = p.case_() >= 0 ? Optional.ofNullable(Apercus.projete(p.id())) : Apercus.fichier(minecraft, p.id());
        BlueprintData plan = lu == null ? null : lu.orElse(null);
        scene(144, 26, 228, 134, plan, t(lu == null || plan != null ? "apercu" : "apercu.absent"));
        texte(150, 31, Component.literal(p.nom()), TEXTE, 216);
        if (plan != null && !plan.authorName().isEmpty()) texte(150, 41, t("par", plan.authorName()), TEXTE2, 216);
        String taille = plan == null ? "…" : plan.bounds().getXSpan() + " × " + plan.bounds().getYSpan() + " × " + plan.bounds().getZSpan();
        String[] haut = {taille, String.valueOf(p.blocs())}, bas = {"taille", "nb_blocs"};
        for (int k = 0; k < 2; k++) {
            cadre(144 + k * 77, 163, 74, 30, FOND, TRAIT);
            centre(181 + k * 77, 168, Component.literal(haut[k]), CYAN2, 70);
            centre(181 + k * 77, 180, t(bas[k]), TEXTE2, 70);
        }
        boolean place = e.plan().isPresent() && e.file().size() < Regles.FILE_MAX, travail = enCours(e);
        if (!travail) bouton(298, 163, 74, 30, t("a_la_file"), place ? Style.NORMAL : Style.ETEINT, () -> envoyer(p, true));
        pied("content", t("dit.choix"), t("dit.choix.2"), TEXTE, 222);
        if (travail) bouton(272, 204, 100, 20, t("ajouter_file"), place ? Style.FORT : Style.ETEINT, () -> envoyer(p, true));
        else bouton(272, 204, 100, 20, t("choisir"), Style.FORT, () -> envoyer(p, false));
    }

    private void impression(EtatPayload e) {
        boolean travail = enCours(e), suite = e.phase() == Phase.SUITE;
        Etat2Payload.EnCours m = mission();
        BlueprintData plan = m != null ? null : e.plan().map(p -> Apercus.pose(minecraft, p.id())).orElse(null);
        scene(8, 26, 158, 110, plan, m != null ? t(m.recycle() ? "mission.recyclage" : "mission.reparation") : e.plan().isPresent() ? t("apercu") : t("phase.vide"));
        if (m != null) texte(13, 31, nomVaisseau(m.nom()), TEXTE, 144);
        else e.plan().ifPresent(p -> {
            Component n = t("blocs", p.blocs());
            texte(13, 31, Component.literal(p.nom()), TEXTE, 144 - font.width(n));
            droite(161, 31, n, TEXTE2);
        });
        if (travail) avancement(e); else position(e);
        if (travail || suite) {
            cadre(170, 26, 202, 168, FOND, TRAIT);
            boolean file = voirFile || suite;
            Component[] noms = {t("equipe"), t("file.court", e.file().size())};
            for (int k = 0; k < 2; k++) {
                boolean f = k == 1;
                r(172 + k * 99, 28, 99, 13, f == file ? COQUE2 : ENCRE);
                if (f == file) r(172 + k * 99, 40, 99, 1, CYAN);
                centre(221 + k * 99, 31, noms[k], f == file ? CYAN2 : TEXTE2, 95);
                if (!suite) zone(172 + k * 99, 28, 99, 13, () -> voirFile = f);
            }
            if (file) file(e); else equipe(e);
        } else if (e.robots().isEmpty()) premierRobot(e);
        else materiaux(e);
        piedImpression(e, travail);
    }

    private void piedImpression(EtatPayload e, boolean travail) {
        Component raison = e.raison().orElse(null);
        Runnable annuler = () -> agir(Geste.ANNULER, 0, 0, 0);
        if (e.phase() == Phase.IMPRESSION) {
            boolean f = voirFile;
            pied("concentre", t(f ? e.file().isEmpty() || e.file().getFirst().manque() == 0 ? "dit.file" : "dit.file.attend" : mission() != null && mission().recycle() ? "dit.demonte" : "dit.travail"), raison != null ? raison : t(f ? "dit.file.2" : "dit.travail.2"), ORANGE2, 222);
            bouton(272, 204, 100, 20, t("annuler"), Style.NORMAL, annuler);
            return;
        }
        if (travail) {
            pied(e.phase() == Phase.MANQUE ? "triste" : e.phase() == Phase.ATTENTE ? "dort" : "colere", t("dit.pause"), raison != null ? raison : Component.translatable(e.phase().cle()), ROUGE2, 194);
            bouton(240, 204, 64, 20, t("reprendre"), Style.FORT, () -> agir(Geste.REPRENDRE, 0, 0, 0));
            bouton(308, 204, 64, 20, t("annuler"), Style.NORMAL, annuler);
            return;
        }
        boolean reserve = !e.reserve().isEmpty(), plan = e.plan().isPresent(), robot = !e.robots().isEmpty(), assez = assez(e.cout()), suite = e.phase() == Phase.SUITE;
        boolean pret = plan && robot && assez && (raison == null || suite);
        int l = reserve && suite ? 126 : reserve || suite ? 194 : 222, xr = suite ? 172 : 240, x = reserve || suite ? 308 : 272;
        if (!plan) pied("neutre", t("dit.vide"), t("dit.vide.2"), TEXTE, l);
        else if (!robot) pied("dort", t("dit.dort"), t("dit.dort.2"), TEXTE, l);
        else if (suite) pied("content", Component.translatable(e.phase().cle()), raison != null ? raison : t("dit.file.2"), ORANGE2, l);
        else if (e.phase() == Phase.FINI) pied("fier", t("dit.fini"), t(reserve ? "dit.fini.reserve" : "dit.fini.2"), JAUNE, l);
        else if (raison != null) pied("colere", t("dit.refus"), raison, ROUGE2, l);
        else if (!assez) pied("triste", t("dit.manque"), t("dit.manque.2"), ROUGE2, l);
        else pied("content", t("dit.pret"), t("dit.pret.2"), MENTHE, l);
        if (reserve) {
            bouton(xr, 204, 64, 20, t("recuperer"), Style.NORMAL, () -> agir(Geste.RECUPERER, 0, 0, 0));
            if (dessus(xr, 204, 64, 20)) {
                List<Component> bulle = new ArrayList<>();
                for (EtatPayload.Ligne r : e.reserve()) bulle.add(Component.literal(r.besoin() + " × ").append(new ItemStack(r.item()).getHoverName()));
                g.setTooltipForNextFrame(font, bulle, Optional.empty(), sx, sy);
            }
        }
        if (suite) bouton(240, 204, 64, 20, t("arreter_file"), Style.NORMAL, annuler);
        bouton(x, 204, 372 - x, 20, Component.literal("PRINT"), pret ? Style.FORT : plan && robot ? Style.ROUGE : Style.ETEINT, () -> agir(Geste.IMPRIMER, 0, 0, 0));
    }

    private void position(EtatPayload e) {
        cadre(8, 139, 158, 55, FOND, TRAIT);
        texte(13, 143, t("position"), TEXTE2, 140);
        EtatPayload.Plan p = e.plan().orElse(null);
        BlockPos d = p == null ? BlockPos.ZERO : p.decalage();
        Style s = p == null ? Style.ETEINT : Style.NORMAL;
        int[] v = {d.getX(), d.getY(), d.getZ()};
        for (int k = 0; k < 3; k++) {
            int x = 13 + k * 50, dx = k == 0 ? 1 : 0, dy = k == 1 ? 1 : 0, dz = k == 2 ? 1 : 0;
            bouton(x, 153, 13, 14, Component.literal("-"), s, () -> agir(Geste.DECALER, d.getX() - dx, d.getY() - dy, d.getZ() - dz));
            r(x + 13, 153, 21, 14, VIDE);
            centre(x + 24, 156, Component.literal("XYZ".charAt(k) + "" + v[k]), CYAN2, 22);
            bouton(x + 34, 153, 13, 14, Component.literal("+"), s, () -> agir(Geste.DECALER, d.getX() + dx, d.getY() + dy, d.getZ() + dz));
        }
        bouton(13, 171, 72, 17, t("tourner"), s, () -> agir(Geste.TOURNER, p.quarts() + 1, 0, 0));
        bouton(88, 171, 73, 17, t(p == null ? "choisir_court" : "autre_plan"), Style.NORMAL, () -> allerA(Page.PLANS));
    }

    private void avancement(EtatPayload e) {
        cadre(8, 139, 158, 55, FOND, TRAIT);
        int total = Math.max(1, e.total()), pour = 100 * e.faits() / total;
        texte(13, 144, t(mission() == null ? "poses" : mission().recycle() ? "recycles" : "repares", e.faits(), e.total()), TEXTE, 118);
        droite(161, 144, Component.literal(pour + " %"), ORANGE2);
        long maintenant = Util.getMillis();
        if (e.phase() != Phase.IMPRESSION || faitsDepart < 0 || e.faits() < faitsDepart) { faitsDepart = e.faits(); heureDepart = maintenant; }
        int fait = e.faits() - faitsDepart;
        if (e.phase() == Phase.IMPRESSION && fait >= 3) {
            long s = Math.max(1, (maintenant - heureDepart) * (e.total() - e.faits()) / fait / 1000);
            texte(13, 156, t("reste", s < 60 ? s + " s" : s / 60 + " min " + s % 60 + " s"), TEXTE2, 144);
        } else if (e.phase() != Phase.IMPRESSION) texte(13, 156, mission() != null ? t("vx.pause") : Component.translatable(e.phase().cle()), ROUGE2, 144);
        if (e.phase() == Phase.IMPRESSION && menu.etat2 != null && menu.etat2.vite()) droite(161, 156, t("vite"), JAUNE);
        r(13, 170, 148, 16, ENCRE);
        r(14, 171, 146, 14, VIDE);
        int n = 24 * e.faits() / total;
        for (int i = 0; i < n; i++) r(15 + i * 6, 172, 5, 12, i < n - 1 ? ORANGE : ORANGE2);
    }

    private void materiaux(EtatPayload e) {
        cadre(170, 26, 202, 168, FOND, TRAIT);
        r(172, 28, 198, 13, COQUE2);
        texte(177, 31, t("materiaux"), TEXTE, 60);
        boolean gratuit = gratuit(e);
        droite(312, 31, t(gratuit ? "gratuit" : "on_a"), gratuit ? MENTHE : TEXTE2);
        if (!e.cout().isEmpty()) {
            boolean ep = ListeCourses.epinglee(e);
            r(316, 29, 52, 11, ep ? ORANGE : dessus(316, 29, 52, 11) ? TRAIT2 : TRAIT);
            Component c = t(ep ? "epinglee" : "epingler_court");
            g.text(font, c, leftPos + 342 - font.width(c) / 2, topPos + 31, ep ? ENCRE : TEXTE, !ep);
            zone(316, 29, 52, 11, () -> ListeCourses.basculer(e));
        }
        List<EtatPayload.Ligne> l = new ArrayList<>(e.cout());
        l.sort(Comparator.comparing(x -> x.dispo() >= x.besoin()));       // ce qui manque d'abord
        int vus = MATERIAUX_VUS - depot(e);
        defileMateriaux = Math.clamp(defileMateriaux, 0, Math.max(0, l.size() - vus));
        for (int k = 0; k < vus && k + defileMateriaux < l.size(); k++) {
            EtatPayload.Ligne m = l.get(k + defileMateriaux);
            int y = 43 + k * 18;
            boolean non = m.dispo() < m.besoin() && !minecraft.player.hasInfiniteMaterials();
            r(173, y, 194, 17, non ? 0xFF3C1420 : k % 2 == 0 ? FOND : NUIT);
            if (non) r(173, y, 2, 17, ROUGE);
            ItemStack pile = new ItemStack(m.item());
            objet(pile, 178, y, 1);
            Component n = quantite(m, gratuit);
            texte(198, y + 5, pile.getHoverName(), non ? 0xFFFFB0A6 : TEXTE, 150 - font.width(n));
            droite(352, y + 5, n, non ? 0xFFFF7568 : MENTHE);
            for (int i = 0; i < 7; i++) {
                if (non) { r(357 + i, y + 5 + i, 1, 1, ROUGE); r(363 - i, y + 5 + i, 1, 1, ROUGE); }
                else r(357 + i, y + (i < 3 ? 8 + i : 12 - i), 1, 2, MENTHE);
            }
        }
        barreDefilement(368, 43, vus * 18, defileMateriaux, vus, l.size());
    }

    /** Plusieurs joueurs remplissent la même commande : qui a posé quoi, et mon bouton. Rend le nombre de lignes de matériaux cachées. */
    private int depot(EtatPayload e) {
        Etat2Payload d = menu.etat2;
        if (d == null || e.plan().isEmpty() || d.aDeposer() == 0 && d.depots().isEmpty()) return 0;
        boolean noms = !d.depots().isEmpty();
        bouton(174, 173, 194, 18, d.aDeposer() > 0 ? t("deposer", d.aDeposer()) : t("deposer.rien"), d.aDeposer() > 0 ? Style.NORMAL : Style.ETEINT, () -> agir2(Action2Payload.DEPOSER, "", 0));
        if (dessus(174, 173, 194, 18)) g.setTooltipForNextFrame(font, font.split(t("deposer.aide"), 200), sx, sy);
        if (!noms) return 1;
        Component l = Component.literal(String.join(", ", d.depots().stream().map(x -> x.nom() + " " + x.objets()).toList()));
        r(173, 154, 195, 16, NUIT);
        texte(177, 158, t("deposes", l), CYAN2, 188);
        if (dessus(173, 154, 195, 16)) {
            List<Component> bulle = new ArrayList<>();
            for (Etat2Payload.Depot x : d.depots()) bulle.add(t("depose_par", x.nom(), x.objets()));
            g.setTooltipForNextFrame(font, bulle, Optional.empty(), sx, sy);
        }
        return 2;
    }

    private void deuxRobots(int x, int y, int l, int h, int ecart) {
        for (int k = 0; k < 2; k++) {
            int n = k, px = x + k * (l + ecart);
            boolean ici = type == k;
            String r = k == 0 ? "boulon" : "costaud";
            cadre(px, y, l, h, ici ? CHOISI : VIDE, ici ? CYAN : dessus(px, y, l, h) ? TRAIT2 : TRAIT);
            image("robot_" + r + (ici ? "_choisi" : ""), px + (l - 88) / 2, y + 3, 88, 60, 264, 180);
            centre(px + l / 2, y + h - 12, Component.literal(k == 0 ? "Boulon" : "Costaud"), ici ? CYAN2 : TEXTE2, l);
            zone(px, y, l, h, () -> type = n);
        }
    }

    private Component nomType(int k) {
        return Component.literal(k == 0 ? "Boulon" : "Costaud");
    }

    private void premierRobot(EtatPayload e) {
        cadre(170, 26, 202, 168, FOND, TRAIT);
        entete(172, 28, 198, t("premier"), ORANGE2);
        deuxRobots(176, 45, 93, 80, 4);
        centre(271, 131, t("sans_robot"), TEXTE2, 190);
        prix(e.prixRobot(), 180, 147, 46, 4);
        bouton(177, 169, 188, 20, t("fabriquer", nomType(type)), assez(e.prixRobot()) ? Style.FORT : Style.ROUGE, () -> fabriquer(e));
    }

    private void libre(int x, int y, int l, int h) {
        r(x, y, l, h, VIDE);
        for (int i = 0; i < l; i += 3) { r(x + i, y, 1, 1, TRAIT2); r(x + i, y + h - 1, 1, 1, TRAIT2); }
        for (int i = 0; i < h; i += 3) { r(x, y + i, 1, 1, TRAIT2); r(x + l - 1, y + i, 1, 1, TRAIT2); }
        centre(x + l / 2, y + h / 2 - 4, t("libre"), PALE, l);
    }

    private void equipe(EtatPayload e) {
        List<RobotVivant> vivants = StationRenderer.equipe(e.robots());
        int n = e.robots().size(), pas = n <= 3 ? 27 : 24;
        for (int k = 0; k < Math.min(n, 6); k++) {
            RobotVivant v = k < vivants.size() ? vivants.get(k) : null;
            // jusqu'à trois : une ligne chacun ; au-delà, deux colonnes
            boolean colonnes = n > 3;
            int x = colonnes ? 173 + k % 2 * 99 : 173, y = colonnes ? 45 + k / 2 * 36 : 45 + k * pas, l = colonnes ? 97 : 196;
            r(x, y, l, colonnes ? 34 : 25, NUIT);
            visage(x + 2, y + 2, v == null ? "neutre" : v.visage(), 3 * k);
            boolean travaille = v != null && e.phase() == Phase.IMPRESSION;
            String fait = e.phase() != Phase.IMPRESSION ? "probleme" : travaille && v.soude ? mission() != null && mission().recycle() ? "demonte" : "soude" : travaille && v.visage().equals("vole") ? "vole" : "repos";
            texte(x + 36, y + (colonnes ? 7 : 4), Component.literal(e.robots().get(k).nom()), TEXTE, l - 40);
            texte(x + 36, y + (colonnes ? 18 : 14), t("fait." + fait), TEXTE2, l - 40);
        }
        if (n <= 3) for (int k = 0; k < 6 - n && k < 3; k++) libre(177 + k * 64, 130, 58, 30);
        if (n < Regles.ROBOTS_MAX) bouton(177, 170, 188, 18, t("robot_plus"), Style.NORMAL, () -> { allerA(Page.AMELIORATIONS); versFabriquer(); });
    }

    private void file(EtatPayload e) {
        List<EtatPayload.Attente> l = e.file();
        for (int k = 0; k < l.size(); k++) {
            EtatPayload.Attente a = l.get(k);
            int n = k, y = 43 + k * 24;
            r(173, y, 196, 23, k == 0 ? CHOISI : NUIT);
            if (k == 0) r(173, y, 3, 23, ORANGE);
            texte(180, y + 8, Component.literal(String.valueOf(k + 1)), TEXTE2, 10);
            texte(191, y + 3, Component.literal(a.nom()), TEXTE, 136);
            texte(191, y + 13, a.manque() < 0 ? t("file.impossible") : a.manque() == 0 ? t("file.pret") : t("file.manque", a.manque()), a.manque() == 0 ? MENTHE : 0xFFFF7568, 136);
            if (l.size() > 1) fleche(332, y + 5, true, k > 0, () -> agir(Geste.FILE_MONTER, n, 0, a.marque()));
            bouton(350, y + 4, 15, 14, Component.literal("x"), Style.NORMAL, () -> agir(Geste.FILE_RETIRER, n, 0, a.marque()));
            if (dessus(191, y, 136, 23)) g.setTooltipForNextFrame(Component.literal(a.par()), sx, sy);
        }
        if (l.isEmpty()) centre(271, 80, t("file.vide"), TEXTE2, 190);
        if (l.size() < 5) centre(271, 157, t("file.tour"), TEXTE2, 194);
        bouton(177, 170, 188, 18, t("file.ajouter"), l.size() < Regles.FILE_MAX ? Style.NORMAL : Style.ETEINT, () -> allerA(Page.PLANS));
    }

    // ================= vaisseaux : réparer, recycler =================
    private Etat2Payload.@Nullable EnCours mission() {
        return menu.etat2 == null ? null : menu.etat2.mission().orElse(null);
    }

    private static Component nomVaisseau(String nom) {
        return nom.isBlank() ? t("vx.sans_nom") : Component.literal(nom);
    }

    private static final Set<String> RAISONS = Set.of("module", "vaisseau_absent", "vaisseau_autre", "vaisseau_loin", "vaisseau_bouge", "amarre", "occupe", "a_change", "rien_a_reparer", "abime", "sans_appui",
        "dans_le_sol", "protege", "illisible", "eteinte", "sans_robot", "materiaux", "en_cours", "vaisseau", "deplacee", "agrandi", "vider_avant");

    /** La station garde aussi ce qui cloche avec le plan affiché : sans rapport avec les vaisseaux. */
    private static @Nullable Component raisonVaisseau(EtatPayload e) {
        return e.raison().filter(r -> r.getContents() instanceof TranslatableContents c && (c.getKey().endsWith(".memorise") || RAISONS.contains(c.getKey().substring(c.getKey().lastIndexOf('.') + 1)))).orElse(null);
    }

    private void fermerExamen() {
        if (menu.etat2 != null && menu.etat2.examen().isPresent()) agir2(Action2Payload.FERMER, "", 0);
        sur = false;
        defileMateriaux = 0;
    }

    private void examiner(int quoi) {
        sur = false;
        defileMateriaux = 0;
        if (vaisseau != null) agir2(Action2Payload.EXAMINER, vaisseau.toString(), quoi);
    }

    private void vaisseaux(EtatPayload e) {
        Etat2Payload d = menu.etat2;
        boolean repare = connu(Regles.REPARATION) && d.installe(Regles.REPARATION), recycle = connu(Regles.RECYCLAGE) && d.installe(Regles.RECYCLAGE);
        if (!repare && !recycle) {
            cadre(8, 26, 364, 168, FOND, TRAIT);
            entete(10, 28, 360, t("vx.titre"), TEXTE);
            boolean ancien = !connu(Regles.REPARATION);
            for (int k = 0; k < 2; k++) {
                String m = k == 0 ? Regles.REPARATION : Regles.RECYCLAGE;
                int n = 3 + k, x = 16 + k * 178;
                cadre(x, 48, 170, 138, NUIT, TRAIT);
                image("mini_" + m, x + 37, 54, 96, 60, 96, 60);
                centre(x + 85, 118, t("am." + m), CYAN2, 160);
                g.textWithWordWrap(font, t(ancien ? "am.serveur.aide" : "vx." + m), leftPos + x + 8, topPos + 130, 156, TEXTE2, false);
                if (!ancien) bouton(x + 8, 164, 154, 17, t("vx.debloquer"), Style.FORT, () -> { allerA(Page.AMELIORATIONS); amelioration = n; });
            }
            pied("neutre", t("dit.vaisseaux"), t(ancien ? "am.serveur" : "dit.vaisseaux.2"), TEXTE, 322);
            return;
        }
        if (lance && d.mission().isPresent()) { allerA(Page.IMPRESSION); return; }
        List<Etat2Payload.Vaisseau> l = d.vaisseaux();
        defileVaisseaux = Math.clamp(defileVaisseaux, 0, Math.max(0, l.size() - PLANS_VUS));
        Etat2Payload.Vaisseau v = l.stream().filter(a -> a.id().equals(vaisseau)).findFirst().orElse(l.isEmpty() ? null : l.getFirst());
        vaisseau = v == null ? null : v.id();
        for (int k = 0; k < PLANS_VUS && k + defileVaisseaux < l.size(); k++) {
            Etat2Payload.Vaisseau a = l.get(k + defileVaisseaux);
            int y = 26 + k * 34;
            boolean ici = a == v;
            cadre(8, y, 128, 32, ici ? CHOISI : dessus(8, y, 128, 32) ? COQUE2 : FOND, ici ? CYAN : TRAIT);
            if (ici) r(8, y + 2, 3, 28, ORANGE);
            texte(15, y + 4, nomVaisseau(a.nom()), TEXTE, 116);
            texte(15, y + 13, t("vx.blocs", a.blocs(), a.distance()), 0xFF6D83AD, 116);
            texte(15, y + 22, a.aRefaire() < 0 ? t("vx.inconnu") : a.aRefaire() == 0 ? t("vx.bon_etat") : t("vx.a_refaire", a.aRefaire()), a.aRefaire() < 0 ? TEXTE2 : a.aRefaire() == 0 ? MENTHE : ORANGE2, 116);
            if (!ici) zone(8, y, 128, 32, () -> { fermerExamen(); vaisseau = a.id(); });
        }
        barreDefilement(138, 26, 168, defileVaisseaux, PLANS_VUS, l.size());
        cadre(144, 26, 228, 168, FOND, TRAIT);
        if (v == null) {
            cadre(8, 26, 128, 168, NUIT, TRAIT);
            centre(72, 106, t("vx.aucun"), PALE, 120);
            g.textWithWordWrap(font, t("vx.aucun.aide"), leftPos + 156, topPos + 90, 204, TEXTE2, false);
            pied("neutre", t("dit.vaisseaux"), t("dit.vaisseaux.2"), TEXTE, 322);
            return;
        }
        Etat2Payload.Examine x = d.examen().filter(a -> a.id().equals(v.id())).orElse(null);
        if (x == null) choixVaisseau(e, v, repare, recycle);
        else if (x.recycle()) recyclage(e, x);
        else reparation(e, x);
    }

    private void choixVaisseau(EtatPayload e, Etat2Payload.Vaisseau v, boolean repare, boolean recycle) {
        entete(146, 28, 224, nomVaisseau(v.nom()), TEXTE);
        boolean libre = !enCours(e);
        for (int k = 0; k < 2; k++) {
            boolean la = k == 0 ? repare : recycle;
            String m = k == 0 ? Regles.REPARATION : Regles.RECYCLAGE;
            int n = 3 + k, quoi = k == 0 ? Action2Payload.REPARER : Action2Payload.RECYCLER, y = 45 + k * 74;
            cadre(149, y, 218, 71, NUIT, TRAIT);
            image("mini_" + m, 154, y + 6, 32, 20, 96, 60);
            texte(192, y + 6, t("am." + m), CYAN2, 170);
            texte(192, y + 17, k == 1 ? t("vx.recyclage.court") : v.aRefaire() < 0 ? t("vx.inconnu") : v.aRefaire() == 0 ? t("vx.bon_etat") : t("vx.a_refaire", v.aRefaire()), k == 0 && v.aRefaire() > 0 ? ORANGE2 : TEXTE2, 170);
            texte(155, y + 32, t("vx." + m + ".note"), TEXTE2, 208);
            if (!la) bouton(155, y + 47, 206, 18, t("vx.debloquer"), Style.NORMAL, () -> { allerA(Page.AMELIORATIONS); amelioration = n; });
            else bouton(155, y + 47, 206, 18, t(k == 0 ? "vx.examiner" : "vx.voir_recyclage"), libre ? k == 0 ? Style.FORT : Style.NORMAL : Style.ETEINT, () -> examiner(quoi));
        }
        if (!libre) pied("concentre", t("dit.travail"), t("refus.en_cours"), ORANGE2, 322);
        else Optional.ofNullable(raisonVaisseau(e)).ifPresentOrElse(r -> pied("neutre", t("dit.vaisseaux"), r, TEXTE, 322), () -> pied("neutre", t("dit.vaisseaux"), t("dit.vaisseaux.3"), TEXTE, 322));
    }

    /** Pièces demandées (réparation) ou rendues (recyclage). */
    private void lignes(List<EtatPayload.Ligne> toutes, int y0, int vues, boolean rendues) {
        boolean gratuit = gratuit(menu.etat);
        List<EtatPayload.Ligne> l = new ArrayList<>(toutes);
        if (!rendues) l.sort(Comparator.comparing(a -> a.dispo() >= a.besoin()));
        defileMateriaux = Math.clamp(defileMateriaux, 0, Math.max(0, l.size() - vues));
        for (int k = 0; k < vues && k + defileMateriaux < l.size(); k++) {
            EtatPayload.Ligne m = l.get(k + defileMateriaux);
            int y = y0 + k * 18;
            boolean non = !rendues && m.dispo() < m.besoin() && !minecraft.player.hasInfiniteMaterials();
            r(147, y, 219, 17, non ? 0xFF3C1420 : NUIT);
            ItemStack pile = new ItemStack(m.item());
            objet(pile, 151, y, 1);
            Component n = rendues ? Component.literal("+ " + m.besoin()) : quantite(m, gratuit);
            texte(171, y + 5, pile.getHoverName(), non ? 0xFFFFB0A6 : TEXTE, 186 - font.width(n));
            droite(362, y + 5, n, non ? 0xFFFF7568 : MENTHE);
        }
        barreDefilement(367, y0, vues * 18, defileMateriaux, vues, l.size());
    }

    private void refuse(Etat2Payload.Examine x) {
        g.textWithWordWrap(font, x.refus().orElseThrow(), leftPos + 154, topPos + 48, 208, ROUGE2, false);
    }

    private void reparation(EtatPayload e, Etat2Payload.Examine x) {
        entete(146, 28, 224, t("vx.reparer_nom", nomVaisseau(x.nom())), TEXTE);
        Runnable memoriser = () -> agir2(Action2Payload.MEMORISER, x.id().toString(), 0);
        if (x.refus().isPresent()) {
            refuse(x);
            g.textWithWordWrap(font, t("vx.memoriser.aide"), leftPos + 154, topPos + 88, 208, TEXTE2, false);
            bouton(149, 150, 218, 18, t("vx.memoriser"), Style.NORMAL, memoriser);
            bouton(149, 171, 218, 18, e.plan().map(p -> t("vx.comparer", p.nom())).orElse(t("vx.comparer.aucun")), e.plan().isPresent() ? Style.NORMAL : Style.ETEINT, () -> examiner(Action2Payload.REPARER_PLAN));
            pied("surpris", t("dit.inconnu"), Optional.ofNullable(raisonVaisseau(e)).orElse(t("dit.inconnu.2")), ORANGE2, 222);
            bouton(272, 204, 100, 20, t("retour"), Style.NORMAL, this::fermerExamen);
            return;
        }
        texte(150, 44, t("vx.source." + x.source(), x.reference()), TEXTE2, 216);
        int[] n = {x.manquants(), x.abimes(), x.modifies(), x.ajoutes()};
        String[] mots = {"manquants", "abimes", "modifies", "ajoutes"};
        for (int k = 0; k < 4; k++) {
            r(147 + k * 56, 55, 54, 26, NUIT);
            centre(174 + k * 56, 58, Component.literal(String.valueOf(n[k])), n[k] == 0 ? PALE : k < 2 ? ORANGE2 : CYAN2, 52);
            centre(174 + k * 56, 69, t("vx." + mots[k]), TEXTE2, 52);
            if (dessus(147 + k * 56, 55, 54, 26)) g.setTooltipForNextFrame(font, font.split(t("vx." + mots[k] + ".aide"), 200), sx, sy);
        }
        boolean rien = x.manquants() + x.abimes() == 0, assez = assez(x.lignes());
        if (rien) {
            centre(258, 104, t(x.isoles() > 0 ? "vx.isoles" : "vx.rien"), x.isoles() > 0 ? ORANGE2 : MENTHE, 216);
        } else {
            lignes(x.lignes(), 84, LIGNES_VUES - (x.isoles() > 0 ? 1 : 0), false);
            if (x.isoles() > 0) texte(150, 162, t("vx.isoles_n", x.isoles()), ORANGE2, 216);
        }
        bouton(149, 175, 218, 17, t("vx.memoriser"), x.abimes() == 0 ? Style.NORMAL : Style.ETEINT, memoriser);
        if (dessus(149, 175, 218, 17)) g.setTooltipForNextFrame(font, font.split(t("vx.memoriser.aide"), 200), sx, sy);
        Component raison = raisonVaisseau(e);
        if (rien) pied("content", t("dit.bon_etat"), raison != null ? raison : t("dit.bon_etat.2"), MENTHE, 222);
        else if (raison != null) pied("colere", t("dit.refus"), raison, ROUGE2, 154);
        else if (!assez) pied("triste", t("dit.manque"), t("dit.manque.2"), ROUGE2, 154);
        else pied("content", t("dit.reparer"), t(gratuit(e) ? "gratuit" : "dit.reparer.2"), MENTHE, 154);
        if (rien) { bouton(272, 204, 100, 20, t("retour"), Style.NORMAL, this::fermerExamen); return; }
        bouton(200, 204, 56, 20, t("retour"), Style.NORMAL, this::fermerExamen);
        bouton(260, 204, 112, 20, t("vx.reparer", x.manquants() + x.abimes()), assez ? Style.FORT : Style.ROUGE, () -> { lance = true; agir2(Action2Payload.LANCER, x.id().toString(), x.marque()); });
    }

    private void recyclage(EtatPayload e, Etat2Payload.Examine x) {
        entete(146, 28, 224, t("vx.recycler_nom", nomVaisseau(x.nom())), TEXTE);
        if (x.refus().isPresent()) {
            refuse(x);
            pied("triste", t("dit.pause.recyclage"), t("dit.rien_touche"), ROUGE2, 222);
            bouton(272, 204, 100, 20, t("retour"), Style.NORMAL, this::fermerExamen);
            return;
        }
        texte(150, 44, t("vx.rendu"), TEXTE2, 216);
        lignes(x.lignes(), 55, 6, true);
        List<net.minecraft.util.FormattedCharSequence> note = font.split(t("vx.recyclage.perdu"), 214);
        for (int i = 0; i < Math.min(2, note.size()); i++) g.text(font, note.get(i), leftPos + 150, topPos + 169 + 10 * i, ORANGE2, true);
        Component raison = raisonVaisseau(e);
        if (raison != null) pied("colere", t("dit.refus"), raison, ROUGE2, 154);
        else pied(sur ? "surpris" : "neutre", t(sur ? "dit.recycler.sur" : "dit.recycler"), t(sur ? "dit.recycler.sur.2" : "dit.recycler.2", x.blocs()), sur ? ROUGE2 : TEXTE, 154);
        bouton(200, 204, 56, 20, t("retour"), Style.NORMAL, this::fermerExamen);
        bouton(260, 204, 112, 20, t(sur ? "vx.recycler.oui" : "vx.recycler"), sur ? Style.FORT : Style.NORMAL, () -> {
            if (!sur) { sur = true; return; }
            sur = false;
            lance = true;
            agir2(Action2Payload.LANCER, x.id().toString(), x.marque());
        });
    }

    // ================= améliorations =================
    private static final String[] MODULES = {"robots", "coffre", "batterie", "reparation", "recyclage"};

    private void ameliorations(EtatPayload e) {
        if (renomme >= e.robots().size()) finirNom(false);
        if (vue == Vue.FABRIQUER && e.robots().size() >= Regles.ROBOTS_MAX) vue = Vue.ROBOTS;
        switch (vue) {
            case LISTE -> modules(e);
            case ROBOTS -> robots(e);
            case FABRIQUER -> atelier(e);
        }
    }

    private void taStation() {
        cadre(8, 26, 176, 92, NUIT, TRAIT);
        image("station", 10, 28, 172, 88, 344, 176);
        texte(13, 31, t("ta_station"), TEXTE, 160);
    }

    private void modules(EtatPayload e) {
        taStation();
        cadre(188, 26, 184, 168, FOND, TRAIT);
        for (int k = 0; k < 5; k++) {
            int n = k, y = 29 + k * 33;
            boolean ici = amelioration == k;
            r(191, y, 178, 30, ici ? CHOISI : dessus(191, y, 178, 30) ? COQUE2 : NUIT);
            if (ici) r(191, y, 3, 30, ORANGE);
            r(197, y + 4, 34, 22, VIDE);
            image("mini_" + (k == 0 ? "boulon" : MODULES[k]), 198, y + 5, 32, 20, 96, 60);
            texte(238, y + 6, t("am." + MODULES[k]), TEXTE, 116);
            Component etat = k == 0 ? Component.literal(e.robots().size() + " / " + Regles.ROBOTS_MAX) : k == 1 ? t("am.niveau", e.coffres(), Regles.COFFRES_MAX) : etatModule(MODULES[k]);
            texte(238, y + 17, etat, k < 2 ? CYAN2 : !connu(MODULES[k]) ? PALE : menu.etat2.installe(MODULES[k]) ? MENTHE : ORANGE2, 116);
            for (int i = 0; i < 5; i++) r(360 + i, y + 11 + i, 1, 9 - 2 * i, TEXTE2);
            zone(191, y, 178, 30, () -> amelioration = n);
        }
        cadre(8, 121, 176, 73, FOND, TRAIT);
        entete(10, 123, 172, t("am." + MODULES[amelioration]), TEXTE);
        if (amelioration == 0) {
            texte(15, 139, t("am.robots.aide"), TEXTE2, 164);
            bouton(14, 172, 80, 18, t("tes_robots"), e.robots().isEmpty() ? Style.ETEINT : Style.NORMAL, () -> vue = Vue.ROBOTS);
            bouton(98, 172, 80, 18, t("fabriquer", ""), e.prixRobot().isEmpty() ? Style.ETEINT : Style.FORT, () -> { versFabriquer(); });
        } else if (amelioration == 1) {
            if (menu.etat2 != null) droite(178, 126, menu.etat2.relies() > 0 ? t("tubes", menu.etat2.relies()) : t("tubes.aucun"), menu.etat2.relies() > 0 ? MENTHE : PALE);
            if (e.coffres() == 0) texte(15, 139, t("am.coffre.aide"), TEXTE2, 164);
            for (int i = 0; i < e.coffres(); i++) { int n = i; bouton(14 + i * 56, 137, 52, 14, t("ouvrir", i + 1), Style.NORMAL, () -> agir(Geste.COFFRE, n, 0, 0)); }
            prix(e.prixCoffre(), 15, 155, 55, 3);
            if (e.prixCoffre().isEmpty()) centre(96, 158, t("am.complet"), MENTHE, 164);
            else bouton(14, 172, 164, 18, t("ajouter_coffre"), assez(e.prixCoffre()) ? Style.FORT : Style.ROUGE, () -> agir(Geste.AMELIORER_COFFRE, 0, 0, 0));
        } else module(MODULES[amelioration]);
        boolean nouveau = amelioration > 1 && connu(MODULES[amelioration]);
        pied("fier", t(nouveau ? "dit." + MODULES[amelioration] : e.robots().size() >= Regles.ROBOTS_MAX ? "dit.complet" : "dit.amel"), e.raison().orElse(t(nouveau ? "dit.module" : "dit.amel.2")), JAUNE, 222);
        bouton(272, 204, 100, 20, t("mes_robots"), Style.NORMAL, () -> vue = Vue.ROBOTS);
    }

    /** Faux : le serveur a une version d'avant ce module. */
    private boolean connu(String module) {
        return menu.etat2 != null && menu.etat2.modules().stream().anyMatch(m -> m.nom().equals(module));
    }

    private Component etatModule(String module) {
        return t(!connu(module) ? "am.serveur" : menu.etat2.installe(module) ? "am.installe" : "am.a_debloquer");
    }

    private void module(String m) {
        if (!connu(m)) {
            g.textWithWordWrap(font, t("am.serveur.aide"), leftPos + 15, topPos + 141, 164, TEXTE2, false);
            return;
        }
        texte(15, 139, t("am." + m + ".aide"), TEXTE2, 164);
        if (!menu.etat2.installe(m)) {
            List<EtatPayload.Ligne> prix = menu.etat2.prix(m);
            prix(prix, 15, 154, 55, 3);
            bouton(14, 172, 164, 18, t("am.fabriquer"), assez(prix) ? Style.FORT : Style.ROUGE, () -> agir2(Action2Payload.MODULE, m, 0));
            return;
        }
        if (!m.equals(Regles.BATTERIE)) bouton(14, 172, 164, 18, t("vx.voir"), Style.NORMAL, () -> allerA(Page.VAISSEAUX));
        else {
            int c = Math.clamp(menu.etat2.charge(), 0, 1000);
            r(15, 154, 162, 14, ENCRE);
            r(16, 155, 160, 12, VIDE);
            for (int i = 0; i < (c * 20 + 999) / 1000; i++) r(17 + i * 8, 156, 7, 10, i % 2 == 0 ? ORANGE : ORANGE2);
            texte(15, 176, t(c == 0 ? "am.batterie.vide" : "am.batterie.charge", (c + 9) / 10), c == 0 ? TEXTE2 : MENTHE, 164);
        }
    }

    private void champNom(int x, int y, int l) {
        r(x, y, l, 16, ENCRE);
        r(x + 1, y + 1, l - 2, 14, nom.isFocused() ? CYAN : TRAIT2);
        r(x + 2, y + 2, l - 4, 12, VIDE);
        nom.setX(leftPos + x + 6);
        nom.setY(topPos + y + 4);
        droite(x + l - 5, y + 4, Component.literal(nom.getValue().length() + " / " + Robot.NOM_MAX), 0xFF6D83AD);
    }

    private void robots(EtatPayload e) {
        taStation();
        cadre(188, 26, 184, 168, FOND, TRAIT);
        entete(190, 28, 180, t("tes_robots"), TEXTE);
        droite(364, 31, Component.literal(e.robots().size() + " / " + Regles.ROBOTS_MAX), TEXTE2);
        for (int k = 0; k < Regles.ROBOTS_MAX; k++) {
            int n = k, y = 43 + k * 21;
            if (k >= e.robots().size()) { libre(191, y, 178, 19); continue; }
            Robot b = e.robots().get(k);
            boolean ici = renomme == k;
            r(191, y, 178, 20, ici ? CHOISI : NUIT);
            if (ici) r(191, y, 3, 20, ORANGE);
            image("mini_" + b.type().name().toLowerCase(Locale.ROOT), 197, y, 32, 20, 96, 60);
            texte(234, y + 2, Component.literal(b.nom()), TEXTE, 76);
            texte(234, y + 11, nomType(b.type().ordinal()), TEXTE2, 76);
            bouton(312, y + 3, 53, 14, t("renommer_court"), ici ? Style.FORT : Style.NORMAL, () -> renommer(n, b.nom()));
        }
        bouton(194, 172, 172, 18, t("fabriquer_un"), e.prixRobot().isEmpty() ? Style.ETEINT : Style.NORMAL, () -> { finirNom(false); versFabriquer(); });
        cadre(8, 121, 176, 73, FOND, TRAIT);
        if (renomme >= 0) {
            entete(10, 123, 172, t("nom_du", renomme + 1), TEXTE);
            champNom(14, 141, 164);
            bouton(14, 170, 80, 18, t("valider"), nom.getValue().isBlank() ? Style.ETEINT : Style.FORT, () -> finirNom(true));
            bouton(98, 170, 80, 18, t("annuler"), Style.NORMAL, () -> finirNom(false));
        } else centre(96, 153, t("choisis_robot"), TEXTE2, 168);
        String n = renomme >= 0 ? nom.getValue() : "";
        pied("fier", n.isBlank() ? t(e.robots().size() >= Regles.ROBOTS_MAX ? "dit.complet" : "dit.amel") : t("dit.nom", n), t("dit.nom.2"), JAUNE, 222);
        bouton(272, 204, 100, 20, t("retour"), Style.NORMAL, () -> { finirNom(false); vue = Vue.LISTE; });
    }

    private void atelier(EtatPayload e) {
        cadre(8, 26, 364, 168, FOND, TRAIT);
        entete(10, 28, 360, t("quel_robot"), TEXTE);
        droite(366, 31, t("meme_prix"), TEXTE2);
        deuxRobots(14, 44, 172, 80, 8);
        texte(15, 133, t("son_nom"), TEXTE2, 44);
        champNom(60, 129, 126);
        prix(e.prixRobot(), 196, 130, 43, 4);
        bouton(14, 170, 352, 18, t("fabriquer", nomType(type)), assez(e.prixRobot()) ? Style.FORT : Style.ROUGE, () -> fabriquer(e));
        pied("fier", t("dit.copain"), e.raison().orElse(t("dit.copain.2")), JAUNE, 222);
        bouton(272, 204, 100, 20, t("retour"), Style.NORMAL, () -> { nom.setValue(""); vue = Vue.ROBOTS; });
    }

    // ================= souris et clavier =================
    @Override
    public boolean mouseClicked(MouseButtonEvent clic, boolean doubleClic) {
        if (clic.button() == 0) for (int i = zones.size() - 1; i >= 0; i--) {
            Zone z = zones.get(i);
            if (!inArea(z.x, z.y, z.l, z.h, clic.x(), clic.y())) continue;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            z.geste.run();
            return true;
        }
        boolean pris = super.mouseClicked(clic, doubleClic);
        if (!pris) setFocused(null);
        return pris;
    }

    @Override
    public boolean keyPressed(KeyEvent touche) {
        EditBox c = cherche.visible && cherche.isFocused() ? cherche : nom.visible && nom.isFocused() ? nom : null;
        if (c == null) return super.keyPressed(touche);
        if (touche.isEscape()) { if (renomme >= 0) finirNom(false); else setFocused(null); return true; }
        if (touche.isConfirmation()) { if (renomme >= 0) finirNom(true); else setFocused(null); return true; }
        return c.keyPressed(touche) || c.canConsumeInput() || super.keyPressed(touche);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int pas = -(int) Math.signum(dy);
        if (page == Page.PLANS) defilePlans += pas;
        else if (page == Page.IMPRESSION) defileMateriaux += pas;
        else if (page == Page.VAISSEAUX) { if (x < leftPos + 140) defileVaisseaux += pas; else defileMateriaux += pas; }
        else return super.mouseScrolled(x, y, dx, dy);
        return true;
    }
}
