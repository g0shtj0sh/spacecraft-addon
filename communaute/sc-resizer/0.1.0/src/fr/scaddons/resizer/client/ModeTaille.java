package fr.scaddons.resizer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import com.spacecraft.ship.physics.BlockMass;
import fr.scaddons.resizer.Forme;
import fr.scaddons.resizer.Piece;
import fr.scaddons.resizer.Pose;
import fr.scaddons.resizer.PosePayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import com.spacecraft.client.remote.ClientRemoteView;
import com.spacecraft.client.ship.ClientShipState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Réglage de la taille : ce qui est choisi, et ce que font la touche O, la molette, les flèches du clavier et la souris. */
public final class ModeTaille {
    static final KeyMapping TOUCHE = new KeyMapping("key.sc_resizer.size", InputConstants.Type.KEYSYM, InputConstants.KEY_O, ModKeyMappings.CATEGORY);
    private static final long AIDE = 2600, RALLONGE = 170;
    private static final Map<Forme, int[]> TAILLES = new EnumMap<>(Forme.class);
    private static final String[] NOMS = {"length", "height", "width"};

    /** Taille demandée mais refusée, et pourquoi. */
    record Refus(int axe, int[] voulu, Component texte, List<BlockPos> gene) {}

    /** Flèche tirée à la souris : la valeur suit le point de l'axe le plus proche du regard. */
    private record Tire(int axe, double valeur, double depart, int[] avant) {}

    /** Coût d'une pièce, et ses cases par rapport à son origine. */
    record Bilan(Map<BlockPos, BlockState> cases, int acier, double masse) {}

    /** Endroit gardé pendant le réglage ; null hors du mode. */
    static Cible fige;
    static int survol = -1, clavier = -1;
    private static int sousCroix = -1, tenu = -1;
    private static Vec3 regardTenu, oeilTenu;
    static Refus refus;
    static int[] avant;
    private static int[] animeDepuis;
    private static long animeDebut, finAide;
    private static Tire tire;
    private static boolean clicTenu;
    private static final Map<Object, List<BlockPos>> GENE = new HashMap<>();
    private static final Map<Piece, Map<BlockPos, BlockState>> CASES = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Piece, Map<BlockPos, BlockState>> e) {
            return size() > 64;
        }
    };
    private static Object geneDe, bilanDe;
    private static Bilan bilan;

    private ModeTaille() {}

    static int[] taille(Forme f) {
        return TAILLES.computeIfAbsent(f, x -> x == Forme.ESCALIER ? new int[] {2, 1, 1} : new int[] {1, 1, 1});
    }

    /** Une pièce d'une seule case hors réglage reste entièrement l'affaire de SpaceCraft, sauf l'escalier. */
    static boolean grande(Forme f) {
        return f == Forme.ESCALIER || !Arrays.equals(taille(f), new int[] {1, 1, 1});
    }

    static int axe() {
        return fige == null ? -1 : tire != null ? tire.axe : survol >= 0 ? survol : clavier;
    }

    /** Flèche sous la croix. Une touche du clavier garde la main tant que la croix ne change pas de flèche. */
    static void croix(int axe) {
        // La pièce grandit et sa flèche part de sous la croix : la molette garde la même tant que le joueur ne vise pas ailleurs.
        LocalPlayer j = Minecraft.getInstance().player;
        // Sur une pièce longue, la flèche voisine est à moins de 2° : la viser d'un vrai geste (0,4°) suffit à lâcher la première.
        double garde = axe >= 0 && axe != tenu ? .999975 : .9995;
        if (tenu >= 0 && regardTenu.dot(j.getViewVector(1)) > garde && oeilTenu.distanceToSqr(j.getEyePosition()) < .1) axe = tenu;
        else tenu = -1;
        if (axe != sousCroix && axe >= 0) {
            clavier = -1;
            refus = null;
        }
        sousCroix = axe;
        survol = clavier >= 0 ? -1 : axe;
    }

    /** Réglage en cours : notre panneau remplace celui de l'outil. */
    public static boolean ouvert() {
        return fige != null;
    }

    static boolean enTirant() {
        return tire != null;
    }

    /** L'endroit à dessiner maintenant : figé pendant le réglage, sinon là où on vise. */
    static Cible courante(Minecraft mc, float instant) {
        if (mc.player == null || mc.level == null) return null;
        if (fige != null) return fige;
        net.minecraft.world.level.block.Block b = Cible.choisi(mc.player);
        return b == null || !grande(Piece.forme(b)) || mc.player.isSecondaryUseActive() ? null : Cible.viser(mc, instant);
    }

    static Bilan bilan(Cible c) {
        int[] t = taille(c.forme());
        Object cle = List.of(c.forme(), c.materiau(), c.sens(), t[0], t[1], t[2]);
        if (cle.equals(bilanDe)) return bilan;
        Map<BlockPos, BlockState> cases = c.piece(t).cases(BlockPos.ZERO);
        int acier = 0;
        double masse = 0;
        for (BlockState s : cases.values()) {
            ConstructionDefinition d = ConstructionDefinitions.get(s);
            if (d != null) acier += d.totalOf(ModItems.STEEL_PLATE);
            masse += BlockMass.of(s);
        }
        bilanDe = cle;
        return bilan = new Bilan(cases, acier, masse);
    }

    /** Cases de la grille où cette taille ne rentre pas. */
    static List<BlockPos> gene(Minecraft mc, Cible c, int[] t) {
        // Le monde ne change qu'à chaque tic : inutile de refaire le compte à chaque image.
        Object cle = List.of(mc.level.getGameTime(), mc.player.tickCount);
        if (!cle.equals(geneDe)) GENE.clear();
        geneDe = cle;
        BlockPos o = c.origine(t);
        return GENE.computeIfAbsent(List.of(c.piece(t), o, c.vaisseau() == null ? -1 : c.vaisseau().getId()), x -> {
            List<BlockPos> r = new ArrayList<>();
            CASES.computeIfAbsent(c.piece(t), q -> q.cases(BlockPos.ZERO)).forEach((p, s) -> {
                if (!Pose.libre(mc.level, c.vaisseau(), mc.player, p.offset(o), s)) r.add(p.offset(o));
            });
            return r;
        });
    }

    /** Ce qui manque dans l'inventaire pour commencer la pièce, ou null. */
    static Component manque(LocalPlayer j, Bilan b) {
        if (j.hasInfiniteMaterials()) return null;
        for (Map.Entry<Item, Integer> e : Pose.premieres(b.cases).entrySet()) {
            int a = j.getInventory().countItem(e.getKey());
            if (a < e.getValue()) return Component.translatable("message.sc_resizer.missing", e.getValue(), Component.translatable(e.getKey().getDescriptionId()), a);
        }
        return null;
    }

    private static Refus raison(Minecraft mc, int axe, int[] t) {
        Forme f = fige.forme();
        Component nom = Component.translatable("gui.sc_resizer." + NOMS[axe]);
        if (t[axe] < 1) return new Refus(axe, null, Component.translatable("gui.sc_resizer.min", nom), List.of());
        if (t[axe] > f.max[axe]) return new Refus(axe, t, Component.translatable("gui.sc_resizer.max", nom, f.max[axe]), List.of());
        if (!f.proportions(t[0], t[1], t[2])) return new Refus(axe, t, Component.translatable("gui.sc_resizer.refus." + f.cle()), List.of());
        List<BlockPos> g = gene(mc, fige, t);
        if (g.isEmpty()) return null;
        return new Refus(axe, t, quiGene(mc, fige, g), g);
    }

    /** Un bloc, ou seulement quelqu'un ? */
    private static Component quiGene(Minecraft mc, Cible c, List<BlockPos> g) {
        boolean bloc = g.stream().anyMatch(p -> !(c.vaisseau() == null ? mc.level.getBlockState(p) : c.vaisseau().getBlockState(p)).canBeReplaced());
        return Component.translatable(bloc ? "gui.sc_resizer.blocked" : "gui.sc_resizer.blocked_player");
    }

    /** Taille permise et libre suivante sur un axe ; 0 s'il n'y en a pas. */
    private static int suivante(Minecraft mc, int[] t, int axe, int sens) {
        int n = fige.forme().suivante(t, axe, sens);
        return n != 0 && gene(mc, fige, avec(t, axe, n)).isEmpty() ? n : 0;
    }

    private static int[] avec(int[] t, int axe, int n) {
        int[] r = t.clone();
        r[axe] = n;
        return r;
    }

    /** Tailles possibles sur un axe, de la plus petite à la plus grande, pour la règle. */
    static List<Integer> possibles(Minecraft mc, int axe) {
        int[] t = taille(fige.forme());
        List<Integer> r = new ArrayList<>(List.of(t[axe]));
        for (int n; (n = suivante(mc, avec(t, axe, r.getFirst()), axe, -1)) != 0;) r.addFirst(n);
        for (int n; (n = suivante(mc, avec(t, axe, r.getLast()), axe, 1)) != 0;) r.add(n);
        return r;
    }

    /** Change un axe. pas : un cran, vers la taille permise suivante ; sinon (flèche tirée) vers la plus proche. */
    private static void regler(int axe, int valeur, boolean pas) {
        Minecraft mc = Minecraft.getInstance();
        int[] t = taille(fige.forme()), ancien = t.clone();
        if (valeur == t[axe]) {
            if (tire != null) refus = null;
            return;
        }
        int sens = Integer.signum(valeur - t[axe]);
        refus = null;
        while (t[axe] != valeur) {
            int n = suivante(mc, t, axe, sens);
            if (n == 0) {
                refus = raison(mc, axe, avec(t, axe, t[axe] + sens));
                break;
            }
            if (!pas && (valeur - n) * sens < 0) break;
            t[axe] = n;
            if (pas) break;
        }
        if (tire == null || avant == null) avant = tire != null ? tire.avant : ancien;
        finAide = Util.getMillis() + AIDE;
        if (t[axe] != ancien[axe]) animer(ancien);
    }

    private static void animer(int[] ancien) {
        animeDepuis = ancien;
        animeDebut = Util.getMillis();
    }

    /** Échelle de la pièce pendant qu'elle s'allonge, par axe ; {1, 1, 1} au repos. */
    static double[] echelle(Forme f) {
        double k = animeDepuis == null ? 1 : (Util.getMillis() - animeDebut) / (double) RALLONGE;
        if (k >= 1) {
            animeDepuis = null;
            return new double[] {1, 1, 1};
        }
        int[] t = taille(f);
        double[] r = new double[3];
        for (int i = 0; i < 3; i++) {
            double d = animeDepuis[i] / (double) t[i];
            r[i] = d + (1 - d) * (1 - Math.pow(1 - k, 3));
        }
        return r;
    }

    // --- Commandes ---

    static void tic(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) clicTenu = false;
        while (TOUCHE.consumeClick()) if (mc.player != null && mc.gui.screen() == null) basculer(mc);
        if (fige == null) return;
        net.minecraft.world.level.block.Block b = mc.player == null || mc.level == null ? null : Cible.choisi(mc.player);
        // On quitte le réglage dès que l'endroit ou l'outil n'est plus le même.
        if (b != fige.bloc() || fige.vaisseau() != null && fige.vaisseau().isRemoved() || mc.player.isSpectator() || ClientRemoteView.isViewing() || loin(mc)) quitter();
    }

    private static boolean loin(Minecraft mc) {
        Repere r = fige.repere(taille(fige.forme()), 1);
        Vec3 c = Vec3.atCenterOf(fige.coin());
        return (r.pose() == null ? c : r.pose().toWorld(c)).distanceToSqr(mc.player.getEyePosition()) > 20 * 20;
    }

    private static void basculer(Minecraft mc) {
        if (fige != null) {
            quitter();
            return;
        }
        if (Cible.choisi(mc.player) == null) return;
        Cible c = Cible.viser(mc, 1);
        if (c == null) {
            mc.player.sendOverlayMessage(Component.translatable("message.sc_resizer.aim"));
            return;
        }
        oublier();
        fige = c;
        // Le message « Sélection : … » s'afficherait par-dessus notre panneau.
        mc.player.sendOverlayMessage(Component.empty());
    }

    static void quitter() {
        oublier();
        fige = null;
    }

    private static void oublier() {
        survol = clavier = tenu = -1;
        refus = null;
        avant = null;
        tire = null;
    }

    public static boolean prendLaMolette() {
        return axe() >= 0 && Minecraft.getInstance().gui.screen() == null;
    }

    public static void cran(int sens) {
        int a = axe();
        if (sens == 0 || a < 0 || tire != null) return;
        if (survol >= 0) {
            LocalPlayer j = Minecraft.getInstance().player;
            tenu = survol;
            regardTenu = j.getViewVector(1);
            oeilTenu = j.getEyePosition();
        }
        regler(a, taille(fige.forme())[a] + Integer.signum(sens), true);
    }

    /** Touche du clavier pendant le réglage ; vrai si elle est prise. */
    public static boolean touche(KeyEvent e, boolean appui) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) return false;
        // Minecraft ouvre aussi sa liste d'amis avec O : avec une pièce réglable en main, la touche est à nous seuls.
        if (TOUCHE.matches(e) && (fige != null || Cible.choisi(mc.player) != null)) {
            if (appui) basculer(mc);
            return true;
        }
        if (fige == null) return false;
        int sens = switch (e.key()) {
            case InputConstants.KEY_RIGHT, InputConstants.KEY_UP -> 1;
            case InputConstants.KEY_LEFT, InputConstants.KEY_DOWN -> -1;
            default -> 0;
        };
        if (sens != 0) {
            survol = -1;
            clavier = e.key() == InputConstants.KEY_UP || e.key() == InputConstants.KEY_DOWN ? 1 : e.hasShiftDown() ? 2 : 0;
            tire = null;
            regler(clavier, taille(fige.forme())[clavier] + sens, true);
            return true;
        }
        if (e.key() == InputConstants.KEY_BACKSPACE) {
            int[] t = taille(fige.forme()), ancien = t.clone(), petite = fige.forme() == Forme.ESCALIER ? new int[] {2, 1, 1} : new int[] {1, 1, 1};
            if (appui) {
                oublier();
                System.arraycopy(petite, 0, t, 0, 3);
                animer(ancien);
            }
            return true;
        }
        if (e.key() == InputConstants.KEY_ESCAPE) {
            quitter();
            return true;
        }
        // Tourner le bloc pendant le réglage ferait sauter la pièce d'un endroit à l'autre : on valide d'abord.
        for (KeyMapping k : new KeyMapping[] {ModKeyMappings.ROTATE_YAW_PLUS, ModKeyMappings.ROTATE_YAW_MINUS, ModKeyMappings.ROTATE_PITCH_PLUS,
            ModKeyMappings.ROTATE_PITCH_MINUS, ModKeyMappings.ROTATE_ROLL_PLUS, ModKeyMappings.ROTATE_ROLL_MINUS, ModKeyMappings.ROTATE_AUTO}) if (k.matches(e)) return true;
        return false;
    }

    /** Clic gauche pendant le réglage : tient la flèche visée, et ne casse jamais rien. */
    static boolean attaque(int appuis) {
        if (fige == null) return false;
        if (appuis > 0 && survol >= 0 && tire == null) {
            double d = Affichage.surAxe(survol);
            clavier = -1;
            refus = null;
            avant = null;
            tenu = -1;
            if (Double.isFinite(d)) tire = new Tire(survol, taille(fige.forme())[survol], d, taille(fige.forme()).clone());
        }
        return true;
    }

    /** À chaque image, avant le dessin : flèche tirée, aides qui s'effacent. */
    static void image(Minecraft mc) {
        if (fige == null) return;
        if (tire != null && !mc.options.keyAttack.isDown()) {
            tire = null;
            finAide = Util.getMillis() + AIDE;
        }
        if (tire != null) {
            double d = Affichage.surAxe(tire.axe);
            int[] t = taille(fige.forme());
            // La flèche avance avec la pièce : on mesure depuis la case visée, qui ne bouge pas.
            double voulu = Math.clamp(tire.valeur + d - tire.depart, 0, fige.forme().max[tire.axe] + 1);
            if (Math.abs(voulu - t[tire.axe]) > .6) regler(tire.axe, (int) Math.round(voulu), false);
            else if (refus != null && refus.axe == tire.axe) refus = null;
            finAide = Util.getMillis() + AIDE;
        }
        if (Util.getMillis() > finAide) {
            refus = null;
            clavier = -1;
            avant = null;
        }
    }

    /** Même portée que le serveur : trop loin, on garde le réglage au lieu de le fermer pour rien. */
    private static boolean aPortee(LocalPlayer j, Cible c, Bilan b) {
        BlockPos o = c.origine(taille(c.forme()));
        Vec3 oeil = c.vaisseau() == null ? j.getEyePosition() : Cible.oeil(j, c.vaisseau());
        double portee = j.blockInteractionRange() + 1;
        for (BlockPos p : b.cases().keySet()) if (new net.minecraft.world.phys.AABB(p.offset(o)).distanceToSqr(oeil) < portee * portee) return true;
        return false;
    }

    /** Clic droit : pose la pièce. Vrai si le clic est pris. */
    public static boolean poser(Minecraft mc) {
        LocalPlayer j = mc.player;
        if (j == null || mc.level == null || j.isHandsBusy() || ClientRemoteView.isViewing() || Cible.choisi(j) == null) return false;
        if (fige == null && j.isSecondaryUseActive()) return false;
        Cible c = courante(mc, 1);
        if (c == null) return false;
        if (clicTenu) return true;
        clicTenu = true;
        int[] t = taille(c.forme());
        List<BlockPos> g = gene(mc, c, t);
        Component non = !aPortee(j, c, bilan(c)) ? Component.translatable("gui.sc_resizer.far") : g.isEmpty() ? manque(j, bilan(c)) : quiGene(mc, c, g);
        if (non == null && !ClientPlayNetworking.canSend(PosePayload.TYPE)) non = Component.translatable("gui.sc_resizer.server");
        if (non != null) {
            j.sendOverlayMessage(non);
            return true;
        }
        ClientPlayNetworking.send(new PosePayload(c.vaisseau() == null ? -1 : c.vaisseau().getId(), c.origine(t), c.sens().ordinal(), t[0], t[1], t[2],
            c.vaisseau() != null && c.vaisseau().getClientExtension() instanceof ClientShipState v && Double.isFinite(v.interactionPoseTick()) ? v.interactionPoseTick() : 0));
        j.swing(InteractionHand.MAIN_HAND);
        quitter();
        return true;
    }
}
