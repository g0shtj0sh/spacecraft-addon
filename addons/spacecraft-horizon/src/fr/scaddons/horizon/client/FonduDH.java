package fr.scaddons.horizon.client;

import com.seibel.distanthorizons.core.api.internal.ClientApi;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.util.RenderUtil;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import fr.scaddons.horizon.Horizon;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Distant Horizons (facultatif), sans shader : passé une certaine distance, il remplace l'image de Minecraft par ses
 * paysages. En vol rapide il rapproche cette distance (« reduceOverdrawWithFastMovement ») jusqu'à effacer le vaisseau
 * qu'on pilote. On ne repousse que cet effacement, et seulement s'il toucherait un vaisseau ; ses paysages ne changent pas.
 */
public final class FonduDH {
    /** Le fondu de DH commence à (plan proche + 16) x 1,5 et finit à x 1,9. */
    private static final float MARGE = 16, DEBUT = 1.5F;
    /** Coupure pour les essais avant/après (mod d'essai). */
    public static volatile boolean actif = true;
    /** Dernière image, pour les mesures : début du fondu voulu par DH, puis celui appliqué (blocs). */
    public static float voulu, applique;
    private static boolean panne;

    private FonduDH() { }

    public static float planProche(float dh, boolean openGl) {
        voulu = applique = (dh + MARGE) * DEBUT;
        if (!actif || panne) return dh;
        try {
            float r = Math.max(dh, besoin(auRepos(dh), openGl && MasqueDH.pret()) / DEBUT - MARGE);
            applique = (r + MARGE) * DEBUT;
            return r;
        } catch (Throwable t) {
            panne = true;   // autre version de DH : on ne touche plus à rien
            Horizon.LOG.warn("Fondu de Distant Horizons laissé tel quel : {}", t.toString());
            return dh;
        }
    }

    /** Début du fondu qu'aurait DH à l'arrêt (RenderUtil.getNearClipPlaneInBlocks, sans le facteur de vitesse). */
    private static float auRepos(float dh) {
        double v = ClientApi.INSTANCE.getAvgCameraSpeed();
        if (v >= 10 && Config.Client.Advanced.Graphics.Culling.reduceOverdrawWithFastMovement.get() && RenderUtil.getHeightBasedNearClipOverrideBlockDistance() == -1)
            dh /= Math.max((float) ((100 - v) / 100), 0.2F);
        return (dh + MARGE) * DEBUT;
    }

    /** Distance jusqu'où rien ne doit s'effacer : tout le vaisseau piloté ; les autres, comme à l'arrêt au plus. */
    private static float besoin(float repos, boolean masque) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0;
        if (masque) return Lointains.joueursDessines() ? repos : 0;   // les vaisseaux sont épargnés au pixel près
        if (Lointains.enDessine()) return Math.max(repos, vers(mc, repos));
        return vers(mc, repos);
    }

    private static float vers(Minecraft mc, float repos) {
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        double loin = 0;
        for (ShipEntity s : ShipManager.get(mc.level).ships()) {
            if (s.isRemoved()) continue;
            double d = Math.sqrt(s.distanceToSqr(cam)) + s.getBoundingRadius();
            loin = Math.max(loin, mc.player != null && mc.player.getVehicle() == s ? d : Math.min(d, repos));
        }
        return (float) loin;
    }
}
