package fr.scaddons.utilities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.ship.ShipEntity;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

/** Bouclier d'un vaisseau : encaisse les dégâts de coque (balles, missiles, explosions, chocs) tant qu'il a de la réserve. Un seul par vaisseau travaille. */
public class BouclierEntite extends ModuleEntite {
    private static final Map<ShipEntity, BouclierEntite> ACTIFS = Collections.synchronizedMap(new WeakHashMap<>());
    private double reserve; private long rompuJusqua, vu, dernierChoc = -1000; private Object rompuPar; private long rompuA, contactA;
    private final Envois.Diffusion diffusion = new Envois.Diffusion(512); private final List<Envois.Choc> chocs = new ArrayList<>();
    public BouclierEntite(BlockPos p, BlockState s) { super(Utilities.T_BOUCLIER, p, s); }
    @Override public PowerPriority priority() { return PowerPriority.DEFENSE; }
    @Override protected boolean permis() { return Reglages.r.bouclier; }
    /** En marche, encaisse (une seconde après un choc), rompu, éteint. */
    @Override protected int aspect(GridContext c) { long t = c.level().getGameTime(); return !isWorking() || !permis() || mode == Mode.COUPE ? 3 : t < rompuJusqua ? 2 : reserve <= 0 ? 3 : dernierChoc > 0 && t - dernierChoc < 20 ? 1 : 0; }
    /** Quand il se lève. MENACE : au premier choc, pour un moment ; le choc qui le réveille est déjà encaissé. */
    public enum Mode { TOUJOURS, MENACE, COUPE }
    /** Témoin de bord : plein, choc, faible, rompu, recharge, hors ligne, en veille, coupé. */
    public static final int PLEIN = 0, CHOC = 1, FAIBLE = 2, ROMPU = 3, RECHARGE = 4, HORS_LIGNE = 5, VEILLE = 6, COUPE = 7;
    private Mode mode = Mode.TOUJOURS; private int cote; private double perte; private Proue proue; private long proueLue = -1;
    private boolean leve(long t) { return mode == Mode.TOUJOURS || mode == Mode.MENACE && dernierChoc > 0 && t - dernierChoc < 20L * Reglages.r.bouclierMenaceS; }
    private int temoin(long t, double max) {
        if (!isWorking() || !permis()) return HORS_LIGNE; if (mode == Mode.COUPE) return COUPE; if (rompu()) return ROMPU; if (demande > 0 && servi() * demande < Reglages.r.bouclierMwRepos * (leve(t) ? .5 : Reglages.r.bouclierVeille / 2)) return HORS_LIGNE;
        if (dernierChoc > 0 && t - dernierChoc < 60) return CHOC; if (reserve < max * .25) return FAIBLE; return reserve < max - 1 ? RECHARGE : leve(t) ? PLEIN : VEILLE;
    }
    private int secondes(long t, double max) { return rompu() ? (int) Math.ceil((rompuJusqua - t) / 20.0) : reserve >= max - 1 ? 0 : (int) Math.ceil(Math.max(0, 60 - (t - dernierChoc)) / 20.0 + (max - reserve) / Reglages.r.bouclierRecharge); }
    private Envois.Temoin temoin(ShipEntity v, long t, double max) { return new Envois.Temoin(v.getId(), (byte) temoin(t, max), (byte) Math.clamp(Math.round(100 * reserve / max), 0, 100), (short) Math.min(secondes(t, max), 9999), (byte) cote, (byte) Math.clamp(Math.round(100 * perte / max), 0, 100)); }
    /** Aux seuls passagers, deux fois par seconde. */
    private void prevenir(ShipEntity v, long t, double max) {
        if (t % 10 != 0 || !(v.level() instanceof ServerLevel l)) return; Envois.Temoin w = null; for (ServerPlayer p : l.players()) if (p.getRootVehicle() == v && ServerPlayNetworking.canSend(p, Envois.Temoin.TYPE)) { if (w == null) w = temoin(v, t, max); ServerPlayNetworking.send(p, w); }
    }
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.BOUCLIER; }
    @Override protected void infos(CompoundTag t, ServerPlayer j) {
        t.putInt("panne", panne()); t.putInt("mode", mode.ordinal()); t.putInt("kw", (int) Math.round(recu() * 1000)); ShipEntity v = gridContext() != null && gridContext().ship().orElse(null) instanceof ShipEntity s ? s : null; t.putInt("vaisseau", v == null ? -1 : v.getId()); if (v == null || level == null) return;
        long g = level.getGameTime(); double max = max(v); Envois.Temoin w = temoin(v, g, max); t.putBoolean("autre", ACTIFS.get(v) != this && ACTIFS.get(v) != null); t.putInt("etat", w.etat()); t.putInt("part", w.part()); t.putInt("s", w.secondes()); if (dernierChoc > 0 && perte > 0) { t.putInt("cote", w.cote()); t.putInt("perte", Math.max(1, w.perte())); }
    }
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) { if (quoi == 0 && a >= 0 && a < 3) { mode = Mode.values()[a]; setChanged(); } }
    public double reserve() { return reserve; }
    public static double max(ShipEntity v) { return Reglages.r.bouclierBase + Reglages.r.bouclierParBloc * v.getStorage().blockCount(); }
    public boolean rompu() { return level != null && level.getGameTime() < rompuJusqua; }

    @Override protected void travailler(GridContext c) {
        if (!(c.ship().orElse(null) instanceof ShipEntity v)) { demande = 0; return; }
        long t = c.level().getGameTime(); BouclierEntite autre = ACTIFS.get(v);
        if (autre != null && autre != this && !autre.isRemoved() && t - autre.vu <= 2) { demande = 0; return; }
        if (rompuPar != null && t - rompuA > Math.max(COLLISION_MAX, 20L * Reglages.r.bouclierPanneS)) rompuPar = null;
        double s = servi(); ACTIFS.put(v, this); vu = t; double max = max(v);
        boolean charge = mode != Mode.COUPE && !rompu() && reserve < max && t - dernierChoc > 60;                       // la recharge attend 3 s après un choc
        if (charge && demande > Reglages.r.bouclierMwRepos) { reserve = Math.min(max, reserve + Reglages.r.bouclierRecharge / 20 * s); setChanged(); }
        if (demande > 0 && s * demande < Reglages.r.bouclierMwRepos / 2 * (leve(t) ? 1 : Reglages.r.bouclierVeille)) reserve = Math.max(0, reserve - max / 200);                     // sans courant, il s'éteint en dix secondes
        reserve = Math.min(reserve, max); demande = charge ? Reglages.r.bouclierMwRecharge : Reglages.r.bouclierMwRepos * (leve(t) ? 1 : Reglages.r.bouclierVeille);
        if (!chocs.isEmpty() && c.level() instanceof ServerLevel l) { diffusion.dire(l, new Envois.Chocs(v.getId(), List.copyOf(chocs))); chocs.clear(); }
        prevenir(v, t, max); montrer(v, rompu() ? Envois.ROMPU : reserve <= 0 || !leve(t) ? Envois.AUCUN : Math.max(1, Math.round(reserve / max * 50)) / 50F);
    }
    private void montrer(ShipEntity v, float valeur) { if (v.level() instanceof ServerLevel l) diffusion.maj(l, v.getWorldBounds().getCenter(), new Envois.Etat(v.getId(), Envois.BOUCLIER, valeur)); }
    @Override public void onBlockRemoved() { GridContext c = gridContext(); if (c != null && c.ship().orElse(null) instanceof ShipEntity v && ACTIFS.remove(v, this)) montrer(v, Envois.AUCUN); super.onBlockRemoved(); }
    /** Retient un choc pour l'effet : ceux d'un même endroit et d'un même tick n'en font qu'un. */
    private void choc(BlockPos p, float points) {
        float f = .5F + points / 300;
        for (int i = 0; i < chocs.size(); i++) { Envois.Choc c = chocs.get(i); if (p.distToCenterSqr(c.x(), c.y(), c.z()) < 25) { chocs.set(i, new Envois.Choc(c.x(), c.y(), c.z(), Math.min(1.3F, c.force() + points / 300))); return; } }
        if (chocs.size() < 4) chocs.add(new Envois.Choc(p.getX() + .5F, p.getY() + .5F, p.getZ() + .5F, Math.min(1.3F, f)));
    }
    @Override protected void arreter(GridContext c) { if (c.ship().orElse(null) instanceof ShipEntity v && ACTIFS.remove(v, this)) montrer(v, Envois.AUCUN); reserve = Math.max(0, reserve - 100); }

    /** Le bouclier qui protège ce vaisseau maintenant, ou null. */
    private static BouclierEntite actif(ShipEntity v) {
        BouclierEntite b = ACTIFS.get(v); return b == null || b.isRemoved() || !b.permis() || v.level().getGameTime() - b.vu > 2 || b.rompu() || b.mode == Mode.COUPE || b.reserve <= 0 ? null : b;
    }
    /** Une même onde de collision est absorbée jusqu'au bout. De nouveaux contacts ne la prolongent que s'ils se suivent (2 ticks d'écart au plus) et pendant 2 secondes, sinon frotter la coque serait gratuit. */
    private static final int COLLISION_ECART = 2, COLLISION_MAX = 40;
    /** Ce coup fait-il partie du choc qui vient de rompre ce bouclier ? Lui est absorbé en entier ; tout autre choc passe. */
    private static boolean suiteDuChoc(ShipEntity v) {
        BouclierEntite b = ACTIFS.get(v); Object choc = ChocEnCours.lequel(); if (b == null || b.isRemoved() || b.rompuPar == null || choc == null) return false;
        if (!(choc instanceof ChocEnCours.Collision c)) return choc == b.rompuPar;
        long t = v.level().getGameTime(); if (!(b.rompuPar instanceof ChocEnCours.Collision a) || a.source() != c.source() && (t - b.rompuA > COLLISION_MAX || t - b.contactA > COLLISION_ECART)) return false;
        b.rompuPar = choc; b.contactA = t; return true;
    }
    /** Ce dégât sera-t-il encaissé ? Ne consomme rien : évite d'armer l'explosion d'un réservoir que le bouclier sauve. Un bouclier levé encaisse toujours le choc en cours, même celui qui le rompt. */
    public static boolean couvre(GridContext c) { return c.ship().orElse(null) instanceof ShipEntity v && (actif(v) != null || suiteDuChoc(v)); }
    /** Un coup ne coûte jamais plus que ce que le bloc avait à perdre. */
    private static float cout(GridContext c, BlockPos p, float points) { var e = ConstructionService.read(c, MultiCellBlock.owner(c, p)); return e == null ? points : Math.min(points, e.integrity()); }
    /** Appelé avant tout dégât d'un bloc de SpaceCraft : ce qu'il reste à infliger (tout ou rien). */
    public static float encaisser(GridContext c, BlockPos p, float points) { return points > 0 && c.ship().orElse(null) instanceof ShipEntity v ? encaisser(v, p, points, actif(v) == null ? 0 : cout(c, p, points)) : points; }
    public static float encaisser(ShipEntity v, BlockPos p, float points, float cout) {
        CamouflageEntite.touche(v); BouclierEntite b = actif(v); if (b == null) return suiteDuChoc(v) ? 0 : points;
        long t = v.level().getGameTime(); b.noter(v, p, t, Math.min(cout, b.reserve)); b.dernierChoc = t; b.setChanged(); b.choc(p, cout); if (cout < b.reserve) { b.reserve -= cout; return 0; }
        b.reserve = 0; b.rompuJusqua = t + 20L * Reglages.r.bouclierPanneS; b.rompuPar = ChocEnCours.lequel(); b.rompuA = b.contactA = t; return 0;                     // il cède, mais rien de ce choc n'atteint la coque
    }
    /** De quel côté, et combien en tout sur cette salve (moins de trois secondes entre deux coups). */
    private void noter(ShipEntity v, BlockPos p, long t, double points) {
        if (proue == null || proueLue != v.getStorage().contentVersion()) { proue = Proue.de(v.getStorage()); proueLue = v.getStorage().contentVersion(); } if (t - dernierChoc > 60) perte = 0; perte += points; cote = proue.cote(v.getStorage(), p);
    }
    @Override protected void saveAdditional(ValueOutput o) { super.saveAdditional(o); o.putDouble("reserve", reserve); o.putLong("rompu", rompuJusqua); o.putInt("mode", mode.ordinal()); }
    @Override protected void loadAdditional(ValueInput i) { super.loadAdditional(i); reserve = Math.max(0, i.getDoubleOr("reserve", 0)); rompuJusqua = i.getLongOr("rompu", 0); mode = Mode.values()[Math.clamp(i.getIntOr("mode", 0), 0, 2)]; }
}
