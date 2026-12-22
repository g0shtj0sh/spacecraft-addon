package fr.scaddons.horizon.client;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.ShipAttachable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.entity.Entity;

/**
 * Vol plus rapide que l'arrivée des chunks : Minecraft ne dessine pas une entité dont la section n'est pas
 * encore compilée. Pour un vaisseau et ceux qui sont à bord, cette seule condition est levée (100 % client).
 */
public final class HorsChunks {
    /** Images où une entité a été gardée (mesure, /horizonclient etat). */
    public static long gardees;
    /** Coupure pour les essais avant/après (mod d'essai). */
    public static volatile boolean actif = true;

    private HorsChunks() { }

    public static boolean concerne(Entity e) {
        return e instanceof ShipEntity || e.getVehicle() instanceof ShipEntity || ShipAttachable.isAttached(e);
    }

    /** Vrai si l'entité (ou la caméra) est dans une zone pas encore compilée. */
    public static boolean sansSection(Entity e) {
        if (!actif || !concerne(e)) return false;
        Minecraft mc = Minecraft.getInstance();
        LevelRenderer r = mc.levelRenderer;
        if (r == null || mc.level == null || e.level() != mc.level) return false;
        if (!mc.level.isOutsideBuildHeight(e.blockPosition().getY()) && !r.isSectionCompiledAndVisible(e.blockPosition())) return true;
        var cam = mc.gameRenderer.mainCamera().blockPosition();
        return !mc.level.isOutsideBuildHeight(cam.getY()) && !r.isSectionCompiledAndVisible(cam);
    }

    /**
     * Hors des chunks chargés, Minecraft ne fait plus avancer le vaisseau ni son pilote. La caméra de SpaceCraft prend
     * l'âge du joueur comme horloge : figée, elle décroche du vaisseau. On ne fait avancer que cette horloge.
     */
    static void tick(Minecraft mc) {
        if (!actif || mc.level == null || mc.player == null || mc.isPaused()) return;
        if (mc.player.getVehicle() instanceof ShipEntity v && !v.isRemoved() && !mc.level.isTickingEntity(v)) mc.player.tickCount++;
    }
}
