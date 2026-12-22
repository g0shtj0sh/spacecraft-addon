package fr.scaddons.socle.client;

import com.spacecraft.blueprint.BlueprintData;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.plan.Plans;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Aperçu 3D d'un plan (moteur PreviewMesh de SpaceCraft, donc tout écran qui s'en sert) : couleurs, matériaux et textures
 * connectées d'après les marques du plan, comme en hologramme. Un bloc créatif garde son aspect normal.
 */
public final class Apercu {
    private Apercu() {}

    /** Du plus fidèle au plus léger : un plan qui dépasse la limite de faces de SpaceCraft perd d'abord ses raccords. */
    private enum Detail { RACCORDS, MATERIAUX, COULEURS }

    private static final ThreadLocal<Vue> EN_COURS = new ThreadLocal<>();

    /** Le plan en cours de maillage (un seul fil). */
    private static final class Vue extends VuePlan {
        final BlueprintData plan;
        final Marques marques;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Detail detail;

        Vue(BlueprintData plan, Marques marques) {
            this.plan = plan;
            this.marques = marques;
        }

        @Override
        int marque(BlockPos p) {
            return marques.get(p.asLong());
        }

        @Override
        public BlockState getBlockState(BlockPos p) {
            return plan.getBlockState(p.getX(), p.getY(), p.getZ());
        }
    }

    /** Fait le maillage ; trop de faces : le refait plus simple, pour ne jamais perdre un aperçu que SpaceCraft seul montrait. */
    public static <T> T mailler(BlueprintData plan, Supplier<T> maillage, java.util.function.Predicate<T> tropDeFaces) {
        Vue v = new Vue(plan, Plans.de(plan));
        EN_COURS.set(v);
        try {
            T r = null;
            for (Detail d : Detail.values()) {
                v.detail = d;
                r = maillage.get();
                if (!tropDeFaces.test(r)) break;
            }
            return r;
        } finally {
            EN_COURS.remove();
        }
    }

    public static BlockStateModel modele(BlockStateModel origine, int x, int y, int z, BlockState state) {
        Vue v = EN_COURS.get();
        if (v == null) return origine;
        v.pos.set(x, y, z); // sert aussi à teinte(), appelée juste après pour les faces de ce bloc
        if (v.detail == Detail.COULEURS || !(origine instanceof ChoixModele)) return origine;
        BlockPos p = v.pos.immutable();
        int marques = Canal.CREATIF.ecrire(v.marque(p), 0);
        return v.detail == Detail.RACCORDS ? ChoixModele.resoudre(origine, marques, v, p, p, state) : ChoixModele.resoudre(origine, marques, p);
    }

    /** Couleur d'une face teintée : celle de la marque, sinon celle que SpaceCraft prend (l'état seul). */
    public static int teinte(BlockTintSource source, BlockState state, Supplier<Integer> origine) {
        Vue v = EN_COURS.get();
        return v == null || v.marque(v.pos) == 0 ? origine.get() : source.colorInWorld(state, v, v.pos);
    }

    // ---------- cache de SpaceCraft (PreviewMeshes) : rangé par id de plan ----------

    private record Fait(WeakReference<BlueprintData> plan, long contenu) {}

    /** id -> dernier plan demandé (fil du client seulement). */
    private static final Map<UUID, Fait> FAITS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Fait> e) {
            return size() > 32;
        }
    };

    /** Même id mais contenu différent (plan repeint, fichier remplacé) : l'aperçu rangé ne vaut plus rien. */
    public static boolean perime(BlueprintData plan) {
        Fait avant = FAITS.get(plan.id());
        if (avant != null && avant.plan.refersTo(plan)) return false;
        long c = contenu(plan);
        FAITS.put(plan.id(), new Fait(new WeakReference<>(plan), c));
        return avant != null && avant.contenu != c;
    }

    private static long contenu(BlueprintData plan) {
        long[] h = {0}; // somme : l'ordre de lecture ne compte pas
        plan.forEachBlock((x, y, z, state) -> h[0] += melanger(BlockPos.asLong(x, y, z), Block.getId(state)));
        Plans.de(plan).forEach((p, m) -> h[0] += melanger(~p, m));
        return h[0];
    }

    private static long melanger(long a, int b) {
        return it.unimi.dsi.fastutil.HashCommon.murmurHash3(a * 0x9E3779B97F4A7C15L + b);
    }
}
