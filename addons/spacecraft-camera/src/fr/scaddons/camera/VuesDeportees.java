package fr.scaddons.camera;

import com.spacecraft.client.remote.ClientRemoteView;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;

/** Caméras posées et drones commandés à distance, arrivés avec SpaceCraft 0.3.0 : ils ont leur propre caméra. */
final class VuesDeportees {
    private static final boolean EXISTENT = depuis("0.3.0");

    private VuesDeportees() {
    }

    static boolean enCours() {
        return EXISTENT && Lecture.enCours();
    }

    private static boolean depuis(String version) {
        return FabricLoader.getInstance().getModContainer("spacecraft").map(mod -> {
            try {
                return mod.getMetadata().getVersion().compareTo(Version.parse(version)) >= 0;
            } catch (VersionParsingException e) {
                return false;
            }
        }).orElse(false);
    }

    /** Chargée seulement si la classe de SpaceCraft existe. */
    private static final class Lecture {
        static boolean enCours() {
            return ClientRemoteView.isViewing();
        }
    }
}
