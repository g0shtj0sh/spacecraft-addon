package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.grid.construction.ComponentSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Un compte de composants (jamais d'objet avec données). Sert de séquestre : SpaceCraft y prend les composants un par un en soudant. */
public final class Lot implements ComponentSource {
    public static final Codec<Lot> CODEC = Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.intRange(1, Integer.MAX_VALUE)).xmap(Lot::new, l -> l.compte);

    private final Map<Item, Integer> compte = new LinkedHashMap<>();

    public Lot() {}

    private Lot(Map<Item, Integer> compte) {
        this.compte.putAll(compte);
    }

    public static Lot de(List<ComponentGroup> groupes) {
        Lot l = new Lot();
        for (ComponentGroup g : groupes) l.ajouter(g.item(), g.count());
        return l;
    }

    public Lot copie() {
        return new Lot(compte);
    }

    public Map<Item, Integer> compte() {
        return compte;
    }

    public int de(Item item) {
        return compte.getOrDefault(item, 0);
    }

    public int total() {
        return compte.values().stream().mapToInt(Integer::intValue).sum();
    }

    public boolean vide() {
        return compte.isEmpty();
    }

    public void ajouter(Item item, int n) {
        if (n > 0) compte.merge(item, n, Integer::sum);
    }

    public void ajouter(Lot autre) {
        autre.compte.forEach(this::ajouter);
    }

    /** Retire au plus n ; rend ce qui a été retiré. */
    public int retirer(Item item, int n) {
        int pris = Math.min(de(item), n);
        if (pris <= 0) return 0;
        if (pris == de(item)) compte.remove(item);
        else compte.merge(item, -pris, Integer::sum);
        return pris;
    }

    /** Ce qu'il y a ici et pas dans « autre ». */
    public Lot moins(Lot autre) {
        Lot r = new Lot();
        compte.forEach((item, n) -> r.ajouter(item, n - autre.de(item)));
        return r;
    }

    public void vider() {
        compte.clear();
    }

    public List<ItemStack> piles() {
        List<ItemStack> piles = new ArrayList<>();
        compte.forEach((item, n) -> {
            int max = new ItemStack(item).getMaxStackSize();
            for (int reste = n; reste > 0; reste -= max) piles.add(new ItemStack(item, Math.min(max, reste)));
        });
        return piles;
    }

    // ---- source de composants pour la soudure ----
    @Override
    public boolean tryTake(Item item) {
        return retirer(item, 1) == 1;
    }

    @Override
    public boolean canAccept(Item item) {
        return true;
    }

    @Override
    public void reserve(Item item) {
        ajouter(item, 1);
    }

    @Override
    public void commit() {}

    @Override
    public boolean infinite() {
        return false;
    }

    @Override
    public boolean receivesItems() {
        return true;
    }

    @Override
    public String toString() {
        StringBuilder s = new StringBuilder();
        compte.forEach((item, n) -> s.append(s.isEmpty() ? "" : " ").append(BuiltInRegistries.ITEM.getKey(item).getPath()).append('=').append(n));
        return s.isEmpty() ? "rien" : s.toString();
    }
}
