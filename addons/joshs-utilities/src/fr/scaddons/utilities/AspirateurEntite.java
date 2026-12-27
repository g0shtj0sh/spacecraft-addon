package fr.scaddons.utilities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import com.spacecraft.grid.conveyor.*;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorEndpoint;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.*;

/** Centrale de l'aspirateur : fournit le courant et les réglages aux bouches de son réseau de convoyeurs. Extrémité vide : elle ne garde rien. */
public class AspirateurEntite extends ModuleEntite implements ConveyorEndpoint {
    public enum Tri { TOUT, SEULEMENT, SAUF }
    private static final Container VIDE = new SimpleContainer(0);
    private Tri tri = Tri.TOUT; private int portee = 6; private final Set<Item> liste = new LinkedHashSet<>();
    public AspirateurEntite(BlockPos p, BlockState s) { super(Utilities.T_ASPIRATEUR, p, s); }
    @Override protected boolean permis() { return Reglages.r.aspirateur; }
    @Override protected void travailler(GridContext c) { demande = Reglages.r.aspirateurMw; }
    @Override protected int aspect(GridContext c) { return marche() ? 0 : 1; }
    /** Bouches de son réseau, dites par elles-mêmes ; ce qui est passé par tranches de cinq minutes. */
    private final Map<BoucheEntite, Long> bouches = new LinkedHashMap<>(); private final int[] passes = new int[12]; private long tranche;
    void voir(BoucheEntite b, long t) { bouches.put(b, t); }
    private void avancer(long t) { long k = t / 6000; if (k - tranche >= 12 || k < tranche) Arrays.fill(passes, 0); else for (long i = tranche + 1; i <= k; i++) passes[(int) (i % 12)] = 0; tranche = k; }
    void compter(int n, long t) { avancer(t); passes[(int) (tranche % 12)] += n; }
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.ASPIRATEUR; }
    @Override protected void infos(CompoundTag t, ServerPlayer j) {
        long g = j.level().getGameTime(); avancer(g); bouches.entrySet().removeIf(e -> e.getKey().isRemoved() || g - e.getValue() > 20); t.putInt("panne", panne()); t.putInt("tri", tri.ordinal()); t.putInt("portee", portee()); t.putInt("max", Reglages.r.porteeMax); t.putInt("heure", Arrays.stream(passes).sum());
        t.putIntArray("liste", liste.stream().mapToInt(BuiltInRegistries.ITEM::getId).toArray()); int k = 0; for (BoucheEntite b : bouches.keySet()) { if (k >= 32) break; t.putString("n" + k, b.customName()); t.putInt("e" + k++, b.etat(g)); } t.putInt("bouches", k);
        GridContext c = gridContext(); ConveyorNetwork n = c == null ? null : c.grid().conveyorNetwork(gridPos()); int s = 0; if (n != null) for (ConveyorEndpoint e : n.endpoints()) if (e.conveyorInventory().getContainerSize() > 0) s++; t.putInt("conteneurs", s);
    }
    /** 0 : tri ; 1 : portée ; 2 : ajouter cet objet à la liste ; 3 : retirer la case a. */
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) {
        List<Item> l = new ArrayList<>(liste); switch (quoi) { case 0 -> regler(Tri.values()[Math.clamp(a, 0, 2)], portee, l); case 1 -> regler(tri, a, l); case 2 -> { if (!o.isEmpty() && l.size() < 18 && !l.contains(o.getItem())) { l.add(o.getItem()); regler(tri, portee, l); } } case 3 -> { if (a >= 0 && a < l.size()) { l.remove(a); regler(tri, portee, l); } } default -> { } }
    }
    public boolean marche() { return !isRemoved() && permis() && isWorking() && servi() >= .5; }
    public int portee() { return Math.min(portee, Reglages.r.porteeMax); }
    public boolean veut(ItemStack s) { return tri == Tri.TOUT || liste.contains(s.getItem()) == (tri == Tri.SEULEMENT); }
    public void regler(Tri t, int p, Collection<Item> objets) { tri = t; portee = Math.clamp(p, 1, Reglages.r.porteeMax); liste.clear(); objets.stream().limit(18).forEach(liste::add); setChanged(); }
    @Override public Container conveyorInventory() { return VIDE; }
    @Override public boolean canConveyorExtract(int i) { return false; }
    @Override public boolean canConveyorInsert(int i, ItemStack s) { return false; }
    /** Aucune place ici : abîmé ou inachevé, il ne doit pas bloquer l'éjection du réseau (règle de la 0.4.0, comme les machines du jeu). */
    @Override public boolean takesDeposits() { return false; }
    @Override protected void saveAdditional(ValueOutput o) { super.saveAdditional(o); o.putInt("tri", tri.ordinal()); o.putInt("portee", portee); o.putString("liste", String.join(" ", liste.stream().map(i -> BuiltInRegistries.ITEM.getKey(i).toString()).toList())); }
    @Override protected void loadAdditional(ValueInput i) {
        super.loadAdditional(i); tri = Tri.values()[Math.clamp(i.getIntOr("tri", 0), 0, 2)]; portee = Math.clamp(i.getIntOr("portee", 6), 1, 32); liste.clear();
        for (String s : i.getStringOr("liste", "").split(" ")) { Identifier d = Identifier.tryParse(s); if (d != null && !s.isEmpty()) BuiltInRegistries.ITEM.getOptional(d).ifPresent(liste::add); }
    }
}
