package fr.scaddons.socle.client;

import fr.scaddons.socle.Marques;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Couleurs dans l'hologramme du projecteur de SpaceCraft. Le Core garde les marques des plans reçus
 * (MarquesPlanPayload) ; chaque addon dit quelle teinte donne une marque ou un état (peinture, violet du créatif).
 * L'hologramme garde sa couleur de statut (à poser, flottant...) mélangée à la teinte : on voit les deux.
 */
public final class Hologramme {
    private Hologramme() {}

    /** Teinte ARGB d'un bloc du plan (marques du Core à cette case), ou -1 si cet addon n'a rien à dire. */
    public interface Teinte {
        int teinte(BlockState state, int marques);
    }

    private static final List<Teinte> TEINTES = new CopyOnWriteArrayList<>();
    /** id du plan -> ses marques (positions du plan) ; les 32 derniers plans reçus. */
    private static final Map<UUID, Marques> PLANS = java.util.Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Marques> e) {
            return size() > 32;
        }
    });
    /** origine de la grille d'une projection -> marques en coordonnées de grille (lues par le maillage, autre fil). */
    private static final Map<Long, Long2IntOpenHashMap> GRILLES = new ConcurrentHashMap<>();
    static final ThreadLocal<Long2IntOpenHashMap> EN_COURS = new ThreadLocal<>();

    public static void ajouter(Teinte t) {
        TEINTES.add(t);
    }

    public static void recu(UUID plan, Marques m) {
        PLANS.put(plan, m);
    }

    public static void vider() {
        PLANS.clear();
        GRILLES.clear();
    }

    public static Marques duPlan(UUID plan) {
        return PLANS.get(plan);
    }

    public static void grille(BlockPos origine, Long2IntOpenHashMap g) {
        if (g == null || g.isEmpty()) GRILLES.remove(origine.asLong());
        else GRILLES.put(origine.asLong(), g);
    }

    /** Début / fin d'un maillage (fil du maillage) : marques de la grille de cette origine. */
    public static void debut(BlockPos origine) {
        EN_COURS.set(GRILLES.get(origine.asLong()));
    }

    public static void fin() {
        EN_COURS.remove();
    }

    /** Couleur d'un quad pendant le maillage : case = origine + décalage (ox, oy, oz). */
    public static int couleur(int statut, BlockPos origine, BlockState state, float ox, float oy, float oz) {
        if (statut == CONFLIT || TEINTES.isEmpty()) return statut;
        Long2IntOpenHashMap g = EN_COURS.get();
        int m = g == null ? 0 : g.get(BlockPos.asLong(origine.getX() + Math.round(ox), origine.getY() + Math.round(oy), origine.getZ() + Math.round(oz)));
        return couleur(statut, state, m);
    }

    /** Couleur des cases en conflit (rouge de SpaceCraft) : jamais teintée. */
    private static final int CONFLIT = -2130752179;

    /** Couleur d'un quad de l'hologramme : statut (ARGB de SpaceCraft) mélangé à la teinte du bloc. */
    public static int couleur(int statut, BlockState state, int marques) {
        if (TEINTES.isEmpty()) return statut;
        int t = -1;
        for (Teinte x : TEINTES) {
            t = x.teinte(state, marques);
            if (t != -1) break;
        }
        if (t == -1) return statut;
        int r = mix(statut >> 16, t >> 16), g = mix(statut >> 8, t >> 8), b = mix(statut, t);
        return (statut & 0xFF000000) | r << 16 | g << 8 | b;
    }

    private static int mix(int statut, int teinte) {
        return ((statut & 0xFF) * 30 + (teinte & 0xFF) * 70) / 100; // 70 % de la teinte : la couleur se lit bien
    }
}
