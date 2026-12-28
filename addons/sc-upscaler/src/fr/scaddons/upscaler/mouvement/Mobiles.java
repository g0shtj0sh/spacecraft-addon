package fr.scaddons.upscaler.mouvement;

import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Relevé, une fois par image réelle, de tout ce qui bouge par lui-même. */
public final class Mobiles {
    private static final boolean SPACECRAFT = FabricLoader.getInstance().isModLoaded("spacecraft");
    static final double MARGE = 0.12;
    /** Le sol touche les pieds : il garde son propre mouvement. */
    private static final double SOL = 0.03;
    private static final Suivi SUIVI = new Suivi();
    private static final Consumer<Objet> DETAILS = SPACECRAFT ? AvecSpaceCraft::details : null;
    private static List<Objet> mouvements = List.of();
    private static boolean mainVisible;
    private static int vue;

    private Mobiles() {
    }

    public static List<Objet> mouvements() {
        return mouvements;
    }

    /** Le jeu dessine la main : première personne, affichage visible, pas spectateur ni vue déportée. */
    public static boolean mainVisible() {
        return mainVisible;
    }

    public static void oublier() {
        SUIVI.oublier();
        mouvements = List.of();
        if (SPACECRAFT) AvecSpaceCraft.oublier();
    }

    /** Rend vrai si l'historique d'images doit être jeté (autre monde, téléportation). */
    public static boolean relever(Vec3 camera, float partiel, float partielFige) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel monde = mc.level;
        if (monde == null) {
            oublier();
            return true;
        }
        boolean rupture = SUIVI.commencer(monde, camera.x, camera.y, camera.z, System.nanoTime());
        boolean premiere = mc.options.getCameraType().isFirstPerson();
        int deportee = SPACECRAFT ? AvecSpaceCraft.vueDeportee() : 0, nouvelle = deportee != 0 ? deportee : premiere ? 0 : 4;
        // Changer de vue ou de caméra montre une autre image, même si l'œil a peu bougé.
        rupture |= nouvelle != vue;
        vue = nouvelle;
        premiere &= deportee == 0;
        mainVisible = premiere && !mc.gameRenderer.gameRenderState().guiRenderState.isHudHidden && mc.gameMode != null && mc.gameMode.getPlayerMode() != GameType.SPECTATOR;
        if (SPACECRAFT) AvecSpaceCraft.vaisseaux(monde, partiel, SUIVI);
        for (Entity e : monde.entitiesForRendering()) {
            if (!e.isAlive() || premiere && e == mc.getCameraEntity() || SPACECRAFT && AvecSpaceCraft.estVaisseau(e)) continue;
            if (!SPACECRAFT || !AvecSpaceCraft.aBord(e, partiel, SUIVI)) libre(e, monde.tickRateManager().isEntityFrozen(e) ? partielFige : partiel);
        }
        mouvements = SUIVI.finir(DETAILS);
        return rupture;
    }

    private static void libre(Entity e, float partiel) {
        Objet o = SUIVI.objet(e.getId(), false);
        if (o == null) return;
        double x = e.getX(), y = e.getY(), z = e.getZ();
        var b = e.getBoundingBox();
        o.poser(Mth.lerp(partiel, e.xo, x), Mth.lerp(partiel, e.yo, y), Mth.lerp(partiel, e.zo, z), 0, 0, 0, 1, 0, 0, 0)
            .boite(b.minX - x - MARGE, b.minY - y + SOL, b.minZ - z - MARGE, b.maxX - x + MARGE, b.maxY - y + MARGE, b.maxZ - z + MARGE);
    }
}
