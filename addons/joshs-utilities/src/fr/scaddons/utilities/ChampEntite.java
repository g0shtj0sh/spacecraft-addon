package fr.scaddons.utilities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import com.spacecraft.access.*;
import com.spacecraft.ship.*;
import org.joml.Vector3d;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.ship.ShipEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

/** Commande du champ de force : trouve le cadre de rails le plus proche, ferme son plan à l'air. Joueurs, objets et vaisseaux passent. */
public class ChampEntite extends ModuleEntite {
    /** Rectangle fermé, rails compris ; face = côté du plan. */
    public record Cadre(BlockPos a, BlockPos b, Direction face) { public int cases() { return (b.getX() - a.getX() + 1) * (b.getY() - a.getY() + 1) * (b.getZ() - a.getZ() + 1); } }
    private Cadre cadre; private boolean allume; private int sansCourant, prochain;
    private final Envois.Diffusion diffusion = new Envois.Diffusion(192); private Cadre montre;
    public ChampEntite(BlockPos p, BlockState s) { super(Utilities.T_CHAMP, p, s); }
    @Override protected int aspect(GridContext c) { return allume ? 0 : 1; }
    /** Qui passe : équipage, vaisseaux, objets et créatures, inconnus (joueurs et vaisseaux d'une autre équipe). */
    public static final int EQUIPAGE = 1, VAISSEAUX = 2, OBJETS = 4, INCONNUS = 8, TOUS = 15;
    private int passe = TOUS, rails, voulus; private final Map<Entity, Double> cotes = new WeakHashMap<>();
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.CHAMP; }
    @Override protected void infos(CompoundTag t, ServerPlayer j) {
        t.putInt("panne", panne()); t.putBoolean("allume", allume); t.putInt("kw", (int) Math.round(recu() * 1000)); t.putInt("passe", passe); GridContext c = gridContext(); if (c == null) return; t.putInt("rails", rails); t.putInt("voulus", voulus); if (cadre == null) return;
        Direction.Axis n = cadre.face.getAxis(), x = n == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, y = n == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y; t.putInt("l", cadre.b.get(x) - cadre.a.get(x) - 1); t.putInt("h", cadre.b.get(y) - cadre.a.get(y) - 1);
        BlockPos m = new BlockPos((cadre.a.getX() + cadre.b.getX()) / 2, (cadre.a.getY() + cadre.b.getY()) / 2, (cadre.a.getZ() + cadre.b.getZ()) / 2); float air = -1; for (BlockPos p : List.of(m.relative(cadre.face), m, m.relative(cadre.face.getOpposite()))) { var r = c.rooms().roomAt(p); if (r != null && r.isSealed()) air = Math.max(air, r.level()); } t.putInt("air", Math.round(air * 100));
    }
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) { if (quoi == 0) setEnabled(a != 0); else if (quoi == 1) { passe = a & TOUS; cotes.clear(); setChanged(); } }

    /** Repousse ce qui n'a pas le droit de passer. Une entité est tenue du côté où elle a été vue la première fois ; un vaisseau est freiné puis renvoyé doucement. */
    private void garder(GridContext c) {
        if (passe == TOUS || !allume || !(c.level() instanceof ServerLevel l)) { if (!cotes.isEmpty()) cotes.clear(); return; }
        Vec3 a = Vec3.atLowerCornerOf(cadre.a), b = Vec3.atLowerCornerOf(cadre.b).add(1, 1, 1), m = a.lerp(b, .5), n = c.toWorldDir(Vec3.atLowerCornerOf(cadre.face.getUnitVec3i())), o = c.toWorld(m); Direction.Axis plan = cadre.face.getAxis(); AABB zone = null; ShipEntity hote = c.ship().orElse(null) instanceof ShipEntity v ? v : null;
        for (int i = 0; i < 8; i++) { Vec3 q = c.toWorld(new Vec3((i & 1) == 0 ? a.x : b.x, (i & 2) == 0 ? a.y : b.y, (i & 4) == 0 ? a.z : b.z)); zone = zone == null ? new AABB(q, q) : zone.minmax(new AABB(q, q)); } zone = zone.inflate(1.5); Set<Entity> vus = new HashSet<>();
        for (Entity e : l.getEntities((Entity) null, zone, e -> !(e instanceof ShipEntity) && !e.isPassenger() && !e.isSpectator() && e.isAlive())) {
            boolean ok = e instanceof ServerPlayer p ? (passe & (AccessRules.mayAccess(p, c, this) ? EQUIPAGE : INCONNUS)) != 0 : (passe & OBJETS) != 0; if (ok) continue;
            Vec3 centre = e.getBoundingBox().getCenter(), la = hote == null ? centre : hote.getTransform().toLocal(centre); boolean dedans = true; for (Direction.Axis x : Direction.Axis.values()) if (x != plan && (la.get(x) < a.get(x) || la.get(x) > b.get(x))) dedans = false; if (!dedans) continue; vus.add(e);
            double d = centre.subtract(o).dot(n), demi = Math.max(e.getBbWidth(), Math.abs(n.y) > .7 ? e.getBbHeight() : 0) / 2 + .1; double cote = cotes.computeIfAbsent(e, k -> d < 0 ? -1.0 : 1.0); if (d * cote >= demi) continue;
            Vec3 hors = n.scale(cote * demi - d), v = e.getDeltaMovement(); double vn = v.dot(n) * cote; if (d * cote < demi - .25) e.teleportTo(e.getX() + hors.x, e.getY() + hors.y, e.getZ() + hors.z); if (vn < .08) { e.setDeltaMovement(v.add(n.scale(cote * (.08 - vn)))); e.hurtMarked = true; }
        }
        for (ShipEntity v : ShipManager.get(l).intersecting(zone)) {
            if (v == hote || v.isRemoved() || (passe & VAISSEAUX) != 0 && ((passe & INCONNUS) != 0 || ami(l, v))) continue; Vec3 centre = v.getWorldBounds().getCenter(); vus.add(v); double cote = cotes.computeIfAbsent(v, k -> centre.subtract(o).dot(n) < 0 ? -1.0 : 1.0); Vector3d w = new Vector3d(v.getVelocity()); if (hote != null) w.sub(hote.getVelocity());
            double vn = (w.x * n.x + w.y * n.y + w.z * n.z) * cote; if (vn < -.05) { Vector3d u = new Vector3d(v.getVelocity()); double k = (Math.min(3, -vn * .3) - vn) * cote; u.add(n.x * k, n.y * k, n.z * k); v.setVelocity(u); }
        }
        cotes.keySet().retainAll(vus);                                                     // partie ailleurs : oubliée, elle peut revenir par l'autre côté
    }
    /** Le vaisseau d'un allié : celui de son pilote, sinon de son propriétaire. */
    private boolean ami(ServerLevel l, ShipEntity v) { GridContext c = gridContext(); if (c == null) return true; if (v.controllingPilot() instanceof ServerPlayer p) return AccessRules.mayAccess(p, c, this); BlockOwner moi = AccessRules.ownerOf(c, this); return AccessRules.ownersAllied(l, v.owner(), null, moi == null ? null : moi.id(), moi == null ? null : moi.knownName()); }
    public Cadre cadre() { return cadre; }
    public boolean allume() { return allume; }
    @Override public PowerPriority priority() { return PowerPriority.LIFE_SUPPORT; }
    @Override protected boolean permis() { return Reglages.r.champ; }

    @Override protected void travailler(GridContext c) {
        if (--prochain <= 0) {
            prochain = 20; boolean tient = cadre != null && entier(c, cadre); if (tient && voulus == 0) compter(c, cadre); Cadre vu = tient ? cadre : chercher(c);
            if (!Objects.equals(vu, cadre)) { fermer(c, false); cadre = vu; setChanged(); }
            if (cadre == null) prochain = 60; else if (allume) reposer(c);
        }
        if (cadre == null) { demande = 0; montrer(c, Envois.CHAMP_CEDE); return; }
        double avant = servi(); boolean demandait = demande > 0; demande = Reglages.r.champMwParCase * cadre.cases();
        // une micro-coupure ne vide pas le hangar : une seconde de grâce
        sansCourant = demandait && avant >= .5 ? 0 : sansCourant + 1;
        if (sansCourant > 20) fermer(c, false); else if (sansCourant == 0) fermer(c, true);
        garder(c); montrer(c, allume && sansCourant < 3 ? Envois.CHAMP_TENDU : Envois.CHAMP_CEDE);
    }
    @Override protected void arreter(GridContext c) { fermer(c, false); montrer(c, Envois.CHAMP_ETEINT); }
    /** Rien n'est envoyé tant que le champ n'a jamais été tendu. */
    private void montrer(GridContext c, byte etat) {
        if (etat == Envois.CHAMP_TENDU || montre == null) montre = cadre; if (montre == null || !(c.level() instanceof ServerLevel l)) return;
        Vec3 m = Vec3.atCenterOf(montre.a).lerp(Vec3.atCenterOf(montre.b), .5); ShipEntity v = c.ship().orElse(null) instanceof ShipEntity s ? s : null;
        diffusion.maj(l, v == null ? m : v.getTransform().toWorld(m), new Envois.Champ(v == null ? -1 : v.getId(), gridPos(), etat, montre.a, montre.b, montre.face));
    }
    @Override public void onBlockRemoved() { GridContext c = gridContext(); if (c != null) { fermer(c, false); montrer(c, Envois.CHAMP_CEDE); } super.onBlockRemoved(); }

    private void fermer(GridContext c, boolean oui) {
        if (cadre == null || oui == allume || !(c.level() instanceof ServerLevel l)) return;
        allume = oui; setChanged(); tendre(c, l);
    }
    /** Bloc du monde relu : ses faces sont là avant le premier calcul d'air, même si le fichier des champs est perdu. */
    static void initialiser() { ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((e, l) -> { if (e instanceof ChampEntite m && m.allume && m.cadre != null) { Champs c = Champs.pour(l); if (!c.tendu(m.cadre.a, m.cadre.b, m.cadre.face)) c.poser(m.cadre.a, m.cadre.b, m.cadre.face, true); } }); }
    /** Champ allumé dont les faces manquent (ôtées par une autre commande, par exemple) : elles sont remises, l'air ne fuit plus. */
    private void reposer(GridContext c) { if (c.level() instanceof ServerLevel l && !champs(c, l).tendu(cadre.a, cadre.b, cadre.face)) tendre(c, l); }
    private void tendre(GridContext c, ServerLevel l) { champs(c, l).regler(cadre.a, cadre.b, cadre.face, allume, c.rooms(), l.getGameTime()); if (c.ship().isEmpty()) Lumieres.rails(l, cadre.a, cadre.b, cadre.face.getAxis(), allume); }
    private static Champs champs(GridContext c, ServerLevel l) { return c.ship().orElse(null) instanceof ShipEntity v ? Champs.pour(v.getStorage()) : Champs.pour(l); }
    /** Vaisseau rechargé : son champ (gardé dans ce bloc) est remis avant le premier calcul d'air. Dans le monde, SpaceCraft n'appelle jamais ceci : le champ y est sauvegardé avec le monde, et initialiser() le remet s'il manque. */
    @Override public void attachToHost(GridContext h) {
        super.attachToHost(h); if (allume && cadre != null && h.level() instanceof ServerLevel l) tendre(h, l);
    }

    private static boolean rail(GridContext c, BlockPos p) { return c.isLoaded(p) && c.getBlockState(p).getBlock() instanceof RailBlock && c.isFunctional(p); }
    /** Le tour du rectangle n'est que des rails en état de marche. */
    static boolean entier(GridContext c, Cadre k) {
        Direction.Axis n = k.face.getAxis();
        for (BlockPos p : BlockPos.betweenClosed(k.a, k.b)) { boolean bord = false; for (Direction.Axis x : Direction.Axis.values()) bord |= x != n && (p.get(x) == k.a.get(x) || p.get(x) == k.b.get(x)); if (bord && !rail(c, p)) return false; }
        return true;
    }
    /** Pour l'écran : rails en état sur rails qu'il faut. */
    private void compter(GridContext c, Cadre k) { int n = 0, m = 0; Direction.Axis plan = k.face.getAxis(); for (BlockPos p : BlockPos.betweenClosed(k.a, k.b)) { boolean bord = false; for (Direction.Axis x : Direction.Axis.values()) bord |= x != plan && (p.get(x) == k.a.get(x) || p.get(x) == k.b.get(x)); if (bord) { m++; if (rail(c, p)) n++; } } rails = n; voulus = m; }
    private Cadre chercher(GridContext c) {
        rails = voulus = 0;
        int d = Reglages.r.champDistance; BlockPos o = gridPos(); List<BlockPos> rails = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-d, -d, -d), o.offset(d, d, d))) if (c.isLoaded(p) && c.getBlockState(p).getBlock() instanceof RailBlock) rails.add(p.immutable());
        rails.sort(Comparator.comparingDouble(p -> p.distSqr(o))); Set<BlockPos> vus = new HashSet<>();
        for (BlockPos p : rails) if (!vus.contains(p)) { Cadre k = groupe(c, p, vus); if (k != null) return k; }
        return null;
    }
    /** Rails qui se touchent -> leur rectangle, s'il est plat, assez petit et complet. */
    private Cadre groupe(GridContext c, BlockPos depart, Set<BlockPos> vus) {
        int m = Reglages.r.champCoteMax; ArrayDeque<BlockPos> f = new ArrayDeque<>(List.of(depart)); vus.add(depart); BlockPos.MutableBlockPos a = depart.mutable(), b = depart.mutable();
        while (!f.isEmpty() && vus.size() < 4096) {
            BlockPos p = f.poll(); a.set(Math.min(a.getX(), p.getX()), Math.min(a.getY(), p.getY()), Math.min(a.getZ(), p.getZ())); b.set(Math.max(b.getX(), p.getX()), Math.max(b.getY(), p.getY()), Math.max(b.getZ(), p.getZ()));
            for (Direction d : Direction.values()) { BlockPos q = p.relative(d); if (!vus.contains(q) && c.isLoaded(q) && c.getBlockState(q).getBlock() instanceof RailBlock) { vus.add(q); f.add(q); } }
        }
        int x = b.getX() - a.getX() + 1, y = b.getY() - a.getY() + 1, z = b.getZ() - a.getZ() + 1; if (x > m || y > m || z > m) return null;
        Direction face = z == 1 && x >= 3 && y >= 3 ? Direction.NORTH : x == 1 && y >= 3 && z >= 3 ? Direction.WEST : y == 1 && x >= 3 && z >= 3 ? Direction.UP : null; if (face == null) return null;
        Cadre k = new Cadre(a.immutable(), b.immutable(), face); compter(c, k); return entier(c, k) ? k : null;
    }
    @Override protected void saveAdditional(ValueOutput o) { super.saveAdditional(o); o.putInt("passe", passe); if (cadre != null) { o.putLong("a", cadre.a.asLong()); o.putLong("b", cadre.b.asLong()); o.putInt("face", cadre.face.get3DDataValue()); o.putBoolean("allume", allume); } }
    @Override protected void loadAdditional(ValueInput i) { super.loadAdditional(i); passe = i.getIntOr("passe", TOUS) & TOUS; int f = i.getIntOr("face", -1); cadre = f < 0 ? null : new Cadre(BlockPos.of(i.getLongOr("a", 0)), BlockPos.of(i.getLongOr("b", 0)), Direction.from3DDataValue(f)); allume = cadre != null && i.getBooleanOr("allume", false); }
}
