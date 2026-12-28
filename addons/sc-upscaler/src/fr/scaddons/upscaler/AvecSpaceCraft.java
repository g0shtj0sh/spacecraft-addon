package fr.scaddons.upscaler;

import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.remote.ClientCameraView;
import com.spacecraft.client.remote.ClientRemoteView;
import com.spacecraft.client.ship.PilotView;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.space.slice.SpaceSlices;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Chargée seulement si SpaceCraft est installé. */
final class AvecSpaceCraft {
    /** Un vaisseau posé qui se tasse ne vole pas. */
    private static final double VITESSE = 1;
    private static double x, y, z;

    private AvecSpaceCraft() {
    }

    static KeyMapping.Category categorie() {
        return ModKeyMappings.CATEGORY;
    }

    /** Appelé deux fois par seconde : un vol est un vaisseau occupé qui avance. */
    static Situation.Lieu lieu() {
        Minecraft mc = Minecraft.getInstance();
        ShipEntity v = PilotView.pilotedShip();
        double dx = v == null ? 0 : v.getX() - x, dy = v == null ? 0 : v.getY() - y, dz = v == null ? 0 : v.getZ() - z;
        if (v != null) {
            x = v.getX();
            y = v.getY();
            z = v.getZ();
        }
        if (ClientCameraView.isActive() || ClientRemoteView.isViewing()) return Situation.Lieu.CAMERA;
        var monde = mc.level.dimension().identifier();
        if (SpaceSlices.indexOf(monde.getNamespace(), monde.getPath()).isPresent()) return Situation.Lieu.ESPACE;
        return dx * dx + dy * dy + dz * dz > VITESSE * VITESSE ? Situation.Lieu.VOL : Situation.Lieu.SOL;
    }

    static boolean pilote() {
        return PilotView.pilotedShip() != null || ClientRemoteView.isViewing();
    }

    static int blocs() {
        long n = 0;
        for (ShipEntity v : ShipManager.get(Minecraft.getInstance().level).ships()) n += v.getStorage().blockCount();
        return (int) Math.min(n, Integer.MAX_VALUE);
    }
}
