package fr.scaddons.horizon.client;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.data.IDhApiTerrainDataCache;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.data.DhApiRaycastResult;
import fr.scaddons.horizon.Horizon;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Distant Horizons (facultatif) : ses montagnes lointaines ne sont pas dans la profondeur de Minecraft, donc elles ne
 * cacheraient pas un vaisseau passé derrière. On le lui demande, par quelques rayons, sur un fil à part.
 */
final class Relief {
    static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("distanthorizons");

    private Relief() {}

    static void verifier(ClientLevel level, Vec3 cam, double x, double y, double z, double distance, double rayon, Consumer<Boolean> reponse) {
        Pont.verifier(level, cam, x, y, z, distance, rayon, reponse);
    }

    private static final class Pont {
        // file courte : si DH est lent, on saute des vérifications au lieu de les empiler
        private static final ThreadPoolExecutor FIL = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64), r -> {
            Thread t = new Thread(r, "sc_horizon-relief");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        }, new ThreadPoolExecutor.DiscardPolicy());
        private static IDhApiTerrainDataCache memoire;
        private static long memoireDepuis;
        private static boolean panne;

        static void verifier(ClientLevel level, Vec3 cam, double x, double y, double z, double distance, double rayon, Consumer<Boolean> reponse) {
            if (panne || DhApi.Delayed.terrainRepo == null || DhApi.Delayed.worldProxy == null) return;
            FIL.execute(() -> {
                try {
                    reponse.accept(cache(level, cam, x, y, z, distance, rayon));
                } catch (Throwable t) {
                    panne = true;
                    reponse.accept(false);
                    Horizon.LOG.warn("Relief de Distant Horizons indisponible : {}", t.toString());
                }
            });
        }

        private static boolean cache(ClientLevel level, Vec3 cam, double x, double y, double z, double distance, double rayon) {
            if (!DhApi.Delayed.worldProxy.worldLoaded()) return false;
            IDhApiLevelWrapper monde = null;
            for (IDhApiLevelWrapper w : DhApi.Delayed.worldProxy.getAllLoadedLevelWrappers()) if (w.getWrappedMcObject() == level) monde = w;
            if (monde == null) return false;
            long t = System.currentTimeMillis();
            if (memoire == null || t - memoireDepuis > 30_000) {
                memoire = DhApi.Delayed.terrainRepo.createSoftCache();
                memoireDepuis = t;
            }
            double plat = Math.max(1e-3, Math.sqrt(x * x + z * z)), e = rayon * 0.6;
            double[][] points = {{x, y + e, z}, {x, y, z}, {x - z / plat * e, y, z + x / plat * e}, {x + z / plat * e, y, z - x / plat * e}};
            int portee = (int) Math.max(1, distance - rayon - 8);
            for (double[] p : points) {
                double l = Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]);
                DhApiResult<DhApiRaycastResult> r = DhApi.Delayed.terrainRepo.raycast(monde, cam.x, cam.y, cam.z, (float) (p[0] / l), (float) (p[1] / l), (float) (p[2] / l), portee, memoire);
                if (!r.success || r.payload == null) return false;
            }
            return true;
        }
    }
}
