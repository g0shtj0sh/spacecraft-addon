package fr.scaddons.socle;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.registry.FabricRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/**
 * Bloc qui change de nom : l'ancien nom continue de marcher partout où il est LU (chunks, vaisseaux, plans, inventaires, projecteurs,
 * commandes), grâce aux alias de registre de Fabric. À la sauvegarde suivante, le nouveau nom est écrit.
 */
public final class Alias {
    private static final Map<Identifier, Identifier> BLOCS = new ConcurrentHashMap<>();

    private Alias() {}

    /** Bloc et objet de même nom. « nouveau » doit être enregistré, « ancien » ne doit pas l'être. */
    public static void bloc(Identifier ancien, Identifier nouveau) {
        for (Registry<?> r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM)) ((FabricRegistry) (Object) r).addAlias(ancien, nouveau);
        BLOCS.put(ancien, nouveau);
    }

    /**
     * Numéros reçus d'un serveur qui a le bloc sous l'autre nom : Fabric connaît l'alias quand il vérifie la liste, mais plus quand
     * il l'applique, et le joueur serait refusé. On lui rend la liste avec nos noms à nous.
     */
    public static Object2IntMap<Identifier> traduire(Object2IntMap<Identifier> recus) {
        Object2IntMap<Identifier> r = null;
        for (Map.Entry<Identifier, Identifier> e : BLOCS.entrySet()) {
            if (!recus.containsKey(e.getKey()) || recus.containsKey(e.getValue())) continue;
            if (r == null) r = new Object2IntOpenHashMap<>(recus);
            r.put(e.getValue(), r.removeInt(e.getKey()));
        }
        return r == null ? recus : r;
    }
}
