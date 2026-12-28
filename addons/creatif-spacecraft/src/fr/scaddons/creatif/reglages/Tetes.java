package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintPart;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.blueprint.BlueprintSettings;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.content.block.FacingRollBlock;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.mech.JointBase;
import com.spacecraft.content.block.mech.JointHeadBlock;
import com.spacecraft.ship.dock.LocalTransform;
import com.spacecraft.ship.joint.JointAxis;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.mixin.BlueprintFilesAccess;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * PARTIES MOBILES d'un plan (0.9.0) : ce qui est construit sur la tête d'une charnière, d'un rotor ou d'un piston. Pour SpaceCraft
 * c'est un autre vaisseau, son plan l'oublie. Ici : une liste à plat, chaque partie disant sur quelle base elle est montée (celle
 * de la coque ou d'une partie déjà citée), à quelle position, et portant son propre plan (blocs, peinture, violet, réglages).
 * Dans le fichier : « sc_creatif.t », plans d'avant SpaceCraft 0.4.0 seulement : depuis, il les enregistre lui-même ({@link Bras}).
 * Tout y est contrôlé : une partie fausse fait refuser la POSE du plan entier, jamais sa lecture. Les limites réglées sur le serveur ne
 * comptent qu'à la pose ({@link PoseTetes}) : elles peuvent changer, le plan rangé non.
 */
public final class Tetes {
    static final String CLE = "t";
    private static final int VERSION = 1;
    public static final int MAX = 32;

    /**
     * parent : 0 = la coque, n = la n-ième partie. base et tete : positions dans leur plan. valeur : angle (rad) ou sortie (m).
     * zero : repère du plan de la partie -> repère du plan qui la porte, à la valeur 0. inverse : axe lié à l'envers de l'axe d'usine.
     */
    public record Tete(int parent, BlockPos base, BlockPos tete, double valeur, LocalTransform zero, boolean inverse, String nom, BlueprintData plan) {
        CompoundTag lien() {
            CompoundTag t = new CompoundTag();
            t.putInt("g", parent);
            t.putLong("b", base.asLong());
            t.putLong("h", tete.asLong());
            t.putDouble("a", valeur);
            t.put("q", nombres(zero.rotation().x(), zero.rotation().y(), zero.rotation().z(), zero.rotation().w()));
            t.put("z", nombres(zero.translation().x(), zero.translation().y(), zero.translation().z()));
            if (inverse) t.putBoolean("i", true);
            if (!nom.isEmpty()) t.putString("n", nom);
            return t;
        }

        /** Axe de l'articulation dans le plan qui porte la base. */
        JointAxis axe(BlockState etatBase) {
            JointAxis a = JointAxis.spawn(((JointBase) etatBase.getBlock()).kind(), base, SEBlock.facing(etatBase), FacingRollBlock.roll(etatBase));
            return inverse ? new JointAxis(a.kind(), a.origin(), new Vector3d(a.axis()).negate()) : a;
        }
    }

    private final List<Tete> liste;
    private final @Nullable String refus;
    /** Parties saines mais trop nombreuses ou trop récentes pour nous : réécrites telles que reçues. */
    private final @Nullable CompoundTag brut;

    private Tetes(List<Tete> liste, @Nullable String refus, @Nullable CompoundTag brut) {
        this.liste = List.copyOf(liste);
        this.refus = refus;
        this.brut = brut;
    }

    /** Les parties mobiles que SpaceCraft a enregistrées dans le plan, à leur place au repos, avec nos compléments. Jamais écrites sous « t ». */
    static Tetes natives(BlueprintData plan) {
        List<BlueprintData> vues = Plans.vues(plan);
        List<Tete> l = new ArrayList<>();
        for (BlueprintPart p : plan.parts()) {
            BlueprintData porteur = vues.get(p.parent()), moi = vues.get(l.size() + 1);
            BlockPos t = p.base().relative(SEBlock.facing(porteur.getBlockState(p.base()))).subtract(p.head());
            LocalTransform zero = new LocalTransform(new Quaterniond(), new Vector3d(t.getX(), t.getY(), t.getZ()));
            Bras b = Bras.de(moi);
            Tete tete = borner(new Tete(p.parent(), p.base(), p.head(), b.valeur(p), zero, b.inverse(), b.nom(), moi), porteur);
            if (tete == null) return refuse("abime");
            l.add(tete);
        }
        return new Tetes(l, null, null);
    }

    public List<Tete> liste() {
        return liste;
    }

    /** Pourquoi ce plan ne peut pas être posé (« version », « taille », « abime »), ou null. */
    public @Nullable String refus() {
        return refus;
    }

    /** Il ne reste que le motif du refus : jusqu'à la 0.9.3, une limite trop basse à la réception effaçait les parties de la copie. */
    public boolean perdues() {
        return refus != null && brut == null;
    }

    public int blocs() {
        return liste.stream().mapToInt(t -> t.plan().blockCount()).sum();
    }

    public int sections() {
        return liste.stream().mapToInt(t -> t.plan().sectionCount()).sum();
    }

    public static @Nullable Tetes de(BlueprintData plan) {
        return ((StockageReglages) (Object) Plans.stockage(plan)).sca$tetes();
    }

    static void ranger(BlueprintData plan, @Nullable Tetes t) {
        ((StockageReglages) (Object) Plans.stockage(plan)).sca$setTetes(t);
    }

    static boolean pareilles(BlueprintData a, BlueprintData b) {
        Tetes x = de(a), y = de(b);
        if (x == null || y == null) return x == y;
        if (!java.util.Objects.equals(x.refus, y.refus) || !java.util.Objects.equals(x.brut, y.brut) || x.liste.size() != y.liste.size()) return false;
        for (int i = 0; i < x.liste.size(); i++) {
            Tete p = x.liste.get(i), q = y.liste.get(i);
            if (!p.lien().equals(q.lien()) || !p.plan().sameAs(q.plan())) return false;
        }
        return true;
    }

    // ---- fichier ----

    Tag versNbt() throws IOException {
        if (brut != null) return brut.copy();
        if (refus != null) return StringTag.valueOf(refus);
        ListTag l = new ListTag();
        for (Tete t : liste) {
            CompoundTag e = t.lien();
            e.put("p", BlueprintFiles.encode(t.plan()));
            l.add(e);
        }
        CompoundTag out = new CompoundTag();
        out.putInt("v", VERSION);
        out.put("l", l);
        return out;
    }

    private static Tetes refuse(String motif) {
        return new Tetes(List.of(), motif, null);
    }

    private static Tetes garde(String motif, CompoundTag brut) {
        return new Tetes(List.of(), motif, brut.copy());
    }

    /**
     * Relit la partie « t » d'un plan. « reglages » reçoit, dans l'ordre des parties, notre clé de chacune (réglages et violet) :
     * elle se relit quand toutes les parties sont connues, une action pouvant viser un bloc d'une autre.
     */
    static @Nullable Tetes lire(@Nullable Tag tag, BlueprintData coque, List<CompoundTag> reglages) {
        if (tag == null) return null;
        if (tag instanceof StringTag s) return refuse(Set.of("version", "taille").contains(s.value()) ? s.value() : "abime");
        if (!(tag instanceof CompoundTag t)) return refuse("abime");
        if (t.getIntOr("v", 0) != VERSION) return t.getIntOr("v", 0) > VERSION ? garde("version", t) : refuse("abime");
        ListTag l = t.getListOrEmpty("l");
        if (l.isEmpty()) return null;
        if (l.size() > MAX) return garde("taille", t);
        BlueprintSettings.Limits limites = BlueprintSettings.Limits.CEILING;
        try {
            List<Tete> lues = new ArrayList<>();
            Set<List<Object>> prises = new HashSet<>();
            int blocs = coque.blockCount(), sections = coque.sectionCount();
            for (Tag x : l) {
                if (!(x instanceof CompoundTag e) || !(e.get("p") instanceof CompoundTag p)) return refuse("abime");
                CompoundTag nu = new CompoundTag();
                for (String cle : p.keySet()) if (!cle.equals(Plans.CLE)) nu.put(cle, p.get(cle));
                BlueprintData plan = BlueprintFilesAccess.sca$decode(nu, limites).data();
                blocs += plan.blockCount();
                sections += plan.sectionCount();
                if (blocs > limites.maxBlocks() || sections > limites.maxSections()) return garde("taille", t);
                int parent = e.getIntOr("g", -1);
                double[] q = reels(e, "q", 4), z = reels(e, "z", 3);
                double valeur = e.getDoubleOr("a", Double.NaN);
                if (parent < 0 || parent > lues.size() || q == null || z == null || !Double.isFinite(valeur)) return refuse("abime");
                Quaterniond rot = new Quaterniond(q[0], q[1], q[2], q[3]);
                if (Math.abs(rot.lengthSquared() - 1.0) > 1.0e-3) return refuse("abime");
                BlockPos base = BlockPos.of(e.getLongOr("b", 0L)), tete = BlockPos.of(e.getLongOr("h", 0L));
                BlueprintData porteur = parent == 0 ? coque : lues.get(parent - 1).plan();
                String nom = com.spacecraft.gps.GpsNames.sanitize(e.getStringOr("n", ""));
                Tete lue = new Tete(parent, base, tete, valeur, new LocalTransform(rot, new Vector3d(z[0], z[1], z[2])), e.getBooleanOr("i", false), nom, plan);
                lue = borner(lue, porteur);
                if (lue == null || !prises.add(List.of(parent, base))) return refuse("abime");
                lues.add(lue);
                reglages.add(p.get(Plans.CLE) instanceof CompoundTag c ? c : new CompoundTag());
            }
            return new Tetes(lues, null, null);
        } catch (IOException | RuntimeException e) {
            Creatif.log("plan « " + coque.name() + " » : parties mobiles illisibles (" + e.getMessage() + ")");
            return refuse("abime");
        }
    }

    /**
     * La partie est-elle vraiment montée sur sa base ? Même genre d'articulation, dos de la tête contre la face de la base à la valeur
     * zéro (ce que SpaceCraft garantit à la création et au rattachement), boîte bornée. Renvoie la partie, valeur dans la course, ou null.
     */
    static @Nullable Tete borner(Tete t, BlueprintData porteur) {
        BlockState base = porteur.getBlockState(t.base()), tete = t.plan().getBlockState(t.tete());
        if (!(base.getBlock() instanceof JointBase b) || !(tete.getBlock() instanceof JointHeadBlock h) || b.kind() != h.kind()) return null;
        if (!t.zero().isFinite() || BlueprintTransform.volume(t.plan().bounds()) > BlueprintPrinter.MAX_BOX_VOLUME) return null;
        Vector3d face = centreFace(t.base(), SEBlock.facing(base), 0.5), dos = centreFace(t.tete(), SEBlock.facing(tete), -0.5);
        if (t.zero().apply(dos, new Vector3d()).distance(face) > 0.05) return null;
        if (t.zero().applyDirection(vers(SEBlock.facing(tete)), new Vector3d()).dot(vers(SEBlock.facing(base))) < Math.cos(Math.toRadians(1.0))) return null;
        var def = com.spacecraft.core.definition.BlockDefinitions.joint(b.kind());
        double v = Math.clamp(t.valeur(), def.minValue(), def.maxValue());
        return v == t.valeur() ? t : new Tete(t.parent(), t.base(), t.tete(), v, t.zero(), t.inverse(), t.nom(), t.plan());
    }

    private static Vector3d vers(Direction d) {
        return new Vector3d(d.getStepX(), d.getStepY(), d.getStepZ());
    }

    private static Vector3d centreFace(BlockPos p, Direction d, double pas) {
        return new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5).fma(pas, vers(d));
    }

    private static ListTag nombres(double... v) {
        ListTag l = new ListTag();
        for (double d : v) l.add(DoubleTag.valueOf(d));
        return l;
    }

    private static double @Nullable [] reels(CompoundTag t, String cle, int n) {
        ListTag l = t.getListOrEmpty(cle);
        if (l.size() != n) return null;
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            if (!(l.get(i) instanceof NumericTag x) || !Double.isFinite(x.doubleValue()) || Math.abs(x.doubleValue()) > 1.0e5) return null;
            out[i] = x.doubleValue();
        }
        return out;
    }
}
