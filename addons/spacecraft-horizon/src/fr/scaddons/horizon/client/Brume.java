package fr.scaddons.horizon.client;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.scaddons.horizon.Horizon;
import java.util.List;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;

/**
 * Sans Distant Horizons, Minecraft fond dans la brume tout ce qui approche de la distance de vue : le bout d'un grand vaisseau
 * disparaît. La brume de fin de vue est repoussée pour les entités seulement ; le terrain garde la sienne, donc son bord reste caché.
 */
public final class Brume {
    private static FogRenderer copie;
    private static GpuBufferSlice tampon;
    private static boolean panne;
    /** Coupure pour les essais avant/après (mod d'essai). */
    public static volatile boolean actif = true;

    private Brume() { }

    /** À chaque image, quand Minecraft prépare sa brume. */
    public static void preparer(FogRenderer source, FogData f) {
        if (source == copie) return;
        tampon = null;
        // DH coupe déjà cette brume (début rejeté à l'infini)
        if (!actif || panne || f.renderDistanceStart > f.renderDistanceEnd || f.renderDistanceEnd > 1e6F) return;
        float loin = 0;
        List<Boites.Boite> l = Boites.auDela(f.renderDistanceStart);
        for (Boites.Boite b : l) loin = Math.max(loin, b.loin());
        if (loin == 0) return;
        try {
            if (copie == null) {
                GpuBufferSlice avant = RenderSystem.getShaderFog();
                copie = new FogRenderer();
                RenderSystem.setShaderFog(avant);
            }
            FogData g = new FogData();
            g.color = f.color;
            g.environmentalStart = f.environmentalStart;
            g.environmentalEnd = f.environmentalEnd;
            g.renderDistanceStart = loin;
            g.renderDistanceEnd = loin + 16;
            g.skyEnd = f.skyEnd;
            g.cloudEnd = f.cloudEnd;
            copie.endFrame();
            copie.updateBuffer(g);
            tampon = copie.getBuffer(FogRenderer.FogMode.WORLD);
        } catch (Throwable t) {
            panne = true;
            Horizon.LOG.warn("Brume laissée telle quelle : {}", t.toString());
        }
    }

    /** Dessine les entités avec leur brume, puis remet celle du terrain. */
    public static void avec(Runnable dessin) {
        if (tampon == null) {
            dessin.run();
            return;
        }
        GpuBufferSlice avant = RenderSystem.getShaderFog();
        RenderSystem.setShaderFog(tampon);
        try {
            dessin.run();
        } finally {
            RenderSystem.setShaderFog(avant);
        }
    }
}
