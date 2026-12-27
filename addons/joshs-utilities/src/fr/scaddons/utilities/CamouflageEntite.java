package fr.scaddons.utilities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

/** Camouflage d'un vaisseau : l'état (réserve de temps, énergie, coupures) ; le rendu est dans client/Camouflage. */
public class CamouflageEntite extends ModuleEntite {
    private static final Map<ShipEntity, CamouflageEntite> ACTIFS = Collections.synchronizedMap(new WeakHashMap<>());
    private boolean voulu, siTir = true, siTouche = true; private double reserve = -1; private int sansCourant; private final Envois.Diffusion diffusion = new Envois.Diffusion(512);
    public CamouflageEntite(BlockPos p, BlockState s) { super(Utilities.T_CAMOUFLAGE, p, s); }
    @Override protected boolean permis() { return Reglages.r.camouflage; }
    @Override protected int aspect(GridContext c) { return marche(c) || voulu ? 0 : 1; }
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.CAMOUFLAGE; }
    @Override protected void infos(CompoundTag t, ServerPlayer j) {
        ShipEntity v = gridContext() != null && gridContext().ship().orElse(null) instanceof ShipEntity s ? s : null;
        t.putInt("panne", panne()); t.putBoolean("cache", voulu); t.putInt("reserve", (int) Math.max(0, Math.floor(reserve))); t.putInt("max", (int) Reglages.r.camouflageSecondes); t.putInt("kw", (int) Math.round(recu() * 1000)); t.putInt("blocs", v == null ? -1 : v.getStorage().blockCount());
        t.putBoolean("tir", siTir || Reglages.r.camouflageCoupeSiTirImpose); t.putBoolean("tirImpose", Reglages.r.camouflageCoupeSiTirImpose); t.putBoolean("touche", siTouche || Reglages.r.camouflageCoupeSiToucheImpose); t.putBoolean("toucheImpose", Reglages.r.camouflageCoupeSiToucheImpose); t.putInt("vaisseau", v == null ? -1 : v.getId());
    }
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) { switch (quoi) { case 0 -> demander(a != 0); case 1 -> { siTir = a != 0; setChanged(); } case 2 -> { siTouche = a != 0; setChanged(); } default -> { } } }
    public boolean cache() { return voulu; }
    public double secondes() { return reserve; }
    public boolean demander(boolean oui) { if (oui && (reserve < 5 || !isWorking() || !permis())) return false; voulu = oui; sansCourant = 0; setChanged(); return true; }
    @Override protected void travailler(GridContext c) {
        if (reserve < 0) reserve = Reglages.r.camouflageSecondes;
        if (!(c.ship().orElse(null) instanceof ShipEntity v)) { voulu = false; demande = 0; return; }
        double s = servi(), plein = Math.max(Reglages.r.camouflageMwMin, Reglages.r.camouflageMwParBloc * v.getStorage().blockCount()); CamouflageEntite autre = ACTIFS.get(v);
        if (voulu && autre != null && autre != this && autre.voulu && !autre.isRemoved()) voulu = false;
        if (voulu) {
            ACTIFS.put(v, this); reserve -= .05; sansCourant = demande >= plein * .9 && s >= .5 ? 0 : sansCourant + 1; demande = plein;
            if (reserve <= 0 || sansCourant > 20) { reserve = Math.max(0, reserve); voulu = false; } setChanged();
        } else { ACTIFS.remove(v, this); boolean charge = reserve < Reglages.r.camouflageSecondes; if (charge) { reserve = Math.min(Reglages.r.camouflageSecondes, reserve + .05 * Reglages.r.camouflageRechargeFois * s); setChanged(); } demande = charge ? plein / 2 : 0; }
        montrer(v);
    }
    /** Deux modules sur un vaisseau : quand l'un cache, l'autre se tait. */
    private void montrer(ShipEntity v) { CamouflageEntite a = ACTIFS.get(v); if ((a == null || a == this) && v.level() instanceof ServerLevel l) diffusion.maj(l, v.getWorldBounds().getCenter(), new Envois.Etat(v.getId(), Envois.CAMOUFLAGE, voulu ? 1 : 0)); }
    @Override public void onBlockRemoved() { GridContext c = gridContext(); voulu = false; if (c != null && c.ship().orElse(null) instanceof ShipEntity v) { ACTIFS.remove(v, this); montrer(v); } super.onBlockRemoved(); }
    @Override protected void arreter(GridContext c) { voulu = false; if (c.ship().orElse(null) instanceof ShipEntity v) { ACTIFS.remove(v, this); montrer(v); } }
    public static boolean cache(ShipEntity v) { CamouflageEntite e = ACTIFS.get(v); return e != null && !e.isRemoved() && e.voulu; }
    static void touche(ShipEntity v) { CamouflageEntite e = ACTIFS.get(v); if (e != null && (e.siTouche || Reglages.r.camouflageCoupeSiToucheImpose)) couper(v); }
    public static void tir(ShipEntity v) { CamouflageEntite e = ACTIFS.get(v); if (e != null && (e.siTir || Reglages.r.camouflageCoupeSiTirImpose)) couper(v); }
    private static void couper(ShipEntity v) { CamouflageEntite e = ACTIFS.get(v); if (e != null) { e.voulu = false; e.setChanged(); } }
    @Override protected void saveAdditional(ValueOutput o) { super.saveAdditional(o); o.putBoolean("cache", voulu); o.putBoolean("tir", siTir); o.putBoolean("touche", siTouche); o.putDouble("reserve", reserve); }
    @Override protected void loadAdditional(ValueInput i) { super.loadAdditional(i); voulu = i.getBooleanOr("cache", false); siTir = i.getBooleanOr("tir", true); siTouche = i.getBooleanOr("touche", true); reserve = i.getDoubleOr("reserve", -1); }
}
