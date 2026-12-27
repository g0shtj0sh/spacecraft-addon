package fr.scaddons.utilities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import com.spacecraft.access.*;
import com.spacecraft.access.AccessRules;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Terminal de stockage : ne garde AUCUN objet. Il lit les conteneurs du réseau au moment du geste, et chaque geste déplace de vrais objets d'une case
 * à une autre dans le même tick : rien à synchroniser, donc rien à dupliquer. Un conteneur auquel le joueur n'a pas droit est ignoré.
 */
public class StockageEntite extends ModuleEntite {
    public record Ligne(ItemStack modele, long nombre) { }
    public StockageEntite(BlockPos p, BlockState s) { super(Utilities.T_STOCKAGE, p, s); }
    @Override protected boolean permis() { return Reglages.r.stockage; }
    @Override protected void travailler(GridContext c) { demande = Reglages.r.stockageMw; }
    private boolean garni; private long relire;
    /** Vide : sans courant, ou rien dans les conteneurs reliés (relu toutes les deux secondes). */
    @Override protected int aspect(GridContext c) {
        if (!marche(c)) return 1; long t = c.level().getGameTime(); if (t < relire && relire - t <= 40) return garni ? 0 : 1; relire = t + 40; garni = false;
        ConveyorNetwork n = c.grid().conveyorNetwork(gridPos()); if (n != null) for (ConveyorEndpoint e : n.endpoints()) if (!e.conveyorInventory().isEmpty()) { garni = true; break; }
        return garni ? 0 : 1;
    }
    @Override protected ModuleMenu.Sorte sorte() { return ModuleMenu.Sorte.STOCKAGE; }
    @Override protected void infos(CompoundTag t, ServerPlayer j) { t.putInt("panne", panne()); GridContext c = gridContext(); BlockOwner o = c == null ? null : AccessRules.ownerOf(c, this); t.putInt("acces", o == null ? 0 : 1); }
    /** 0 : prendre a objets comme celui montré ; 1 : ranger ce qui est à la souris. */
    @Override protected void geste(ServerPlayer j, int quoi, int a, ItemStack o, ModuleMenu m) { if (quoi == 0) prendre(j, o, a); else if (quoi == 1 && !m.getCarried().isEmpty() && peutServir(j)) m.setCarried(ranger(j, m.getCarried())); }
    ModuleMenu.Contenu releve(int menu, Player j) {
        List<Ligne> l = contenu(j); int n = 0, pris = 0, tout = 0; if (peutServir(j)) for (ConveyorEndpoint e : ouverts(j)) { Container k = e.conveyorInventory(); int t = k.getContainerSize(); if (t == 0) continue; n++; tout += t; for (int i = 0; i < t; i++) if (!k.getItem(i).isEmpty()) pris++; }
        return new ModuleMenu.Contenu(menu, n, pris, tout, l.size() > ModuleMenu.Contenu.MAX ? List.copyOf(l.subList(0, ModuleMenu.Contenu.MAX)) : l);
    }
    public boolean peutServir(Player j) { GridContext c = gridContext(); return !isRemoved() && c != null && permis() && isWorking() && servi() >= .5 && c.canInteract(j, gridPos()) && AccessRules.mayAccess(j, c, this); }

    private List<ConveyorEndpoint> ouverts(Player j) {
        GridContext c = gridContext(); ConveyorNetwork n = c == null ? null : c.grid().conveyorNetwork(gridPos()); if (n == null) return List.of(); List<ConveyorEndpoint> l = new ArrayList<>();
        for (ConveyorEndpoint e : n.endpoints()) if (e instanceof SEBlockEntity b && !b.isRemoved() && b.isFunctional() && b.isContentSaved() && b.gridContext() != null && AccessRules.mayAccess(j, b.gridContext(), b)) l.add(e);
        return l;
    }
    /** Tout ce que ce joueur peut prendre, le plus nombreux d'abord. */
    public List<Ligne> contenu(Player j) {
        if (!peutServir(j)) return List.of(); Map<Cle, long[]> m = new LinkedHashMap<>();
        for (ConveyorEndpoint e : ouverts(j)) { Container k = e.conveyorInventory(); for (int i = 0; i < k.getContainerSize(); i++) { ItemStack s = k.getItem(i); if (!s.isEmpty() && e.canConveyorExtract(i)) m.computeIfAbsent(new Cle(s), x -> new long[1])[0] += s.getCount(); } }
        List<Ligne> l = new ArrayList<>(); m.forEach((c, n) -> l.add(new Ligne(c.s, n[0]))); l.sort(Comparator.comparingLong(Ligne::nombre).reversed()); return l;
    }
    /** Même objet et mêmes données (usure, nom, contenu d'une bouteille…). */
    private record Cle(ItemStack s) {
        Cle { s = s.copyWithCount(1); }
        @Override public boolean equals(Object o) { return o instanceof Cle c && ItemStack.isSameItemSameComponents(s, c.s); }
        @Override public int hashCode() { return ItemStack.hashItemAndComponents(s); }
    }
    /** Prend au plus une pile, seulement ce qui tient dans l'inventaire ; rend le nombre pris. */
    public int prendre(Player j, ItemStack modele, int nombre) {
        if (modele.isEmpty() || nombre <= 0 || !peutServir(j)) return 0; nombre = Math.min(nombre, modele.getMaxStackSize()); int pris = 0; Inventory inv = j.getInventory();
        for (ConveyorEndpoint e : ouverts(j)) {
            Container k = e.conveyorInventory();
            for (int i = 0; i < k.getContainerSize() && pris < nombre; i++) {
                ItemStack s = k.getItem(i); if (s.isEmpty() || !e.canConveyorExtract(i) || !ItemStack.isSameItemSameComponents(s, modele)) continue;
                int n = Math.min(Math.min(s.getCount(), nombre - pris), ItemTransfer.spaceFor(inv, 0, Inventory.INVENTORY_SIZE, s)); if (n <= 0) return pris;
                ItemStack sorti = k.removeItem(i, n); int m = sorti.getCount(); ItemStack reste = ItemTransfer.insert(inv, 0, Inventory.INVENTORY_SIZE, sorti);
                if (!reste.isEmpty()) { m -= reste.getCount(); rendre(j, k, i, reste); }
                pris += m;
            }
        }
        return pris;
    }
    private static void rendre(Player j, Container k, int i, ItemStack reste) {
        ItemStack la = k.getItem(i); if (la.isEmpty()) k.setItem(i, reste); else if (ItemStack.isSameItemSameComponents(la, reste) && la.getCount() + reste.getCount() <= la.getMaxStackSize()) { la.grow(reste.getCount()); k.setChanged(); } else j.drop(reste, false);
    }
    /** Range la case d'inventaire du joueur ; rend le nombre rangé. */
    public int deposer(Player j, int numero) {
        Inventory inv = j.getInventory(); if (numero < 0 || numero >= Inventory.INVENTORY_SIZE || !peutServir(j)) return 0; ItemStack s = inv.getItem(numero); if (s.isEmpty()) return 0;
        ItemStack reste = ranger(j, s); int range = s.getCount() - reste.getCount(); if (range > 0) inv.setItem(numero, reste); return range;
    }
    /** Pousse cette pile dans le réseau ; rend ce qui n'est pas entré. */
    private ItemStack ranger(Player j, ItemStack s) {
        Set<ConveyorEndpoint> permis = Collections.newSetFromMap(new IdentityHashMap<>()); permis.addAll(ouverts(j)); ConveyorNetwork n = gridContext().grid().conveyorNetwork(gridPos()); if (n == null) return s;
        // seulement les conteneurs ouverts à CE joueur : pas de puits d'éjection, pas le coffre d'un autre
        return new ConveyorNetwork(n.endpoints().stream().filter(permis::contains).toList()).push(s, null, this);
    }
}
