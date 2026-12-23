package fr.scaddons.robotprinter.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.spacecraft.client.render.ship.FlameRenderType;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.robotprinter.Robot;
import fr.scaddons.robotprinter.StationBlockEntity;
import fr.scaddons.robotprinter.client.Animations.Points;
import fr.scaddons.robotprinter.client.Animations.Pose;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Les robots (sur leur socle, en vol, au travail), leur faisceau, leur nom, et les modules de la station. La station elle-même est un modèle de bloc. */
final class StationRenderer implements BlockEntityRenderer<StationBlockEntity, StationRenderer.Vue> {
    private static final double PORTEE_NOM = 10, RAYON_REGARD = 0.42;
    private static final float CORPS_BOULON = 5.4F, CORPS_COSTAUD = 5.31F;
    private static final int COEUR = 0xF0E8FFFF, HALO = 0x6028C8FF;

    record Dessin(Robot.Type type, String visage, Vec3 ou, float lacet, float tangage, Pose pose, float helice, int lumiere, @Nullable Vec3 soude, float scintille, @Nullable Component nom) {}

    static final class Vue extends BlockEntityRenderState {
        final List<Dessin> robots = new ArrayList<>();
        final List<String> modules = new ArrayList<>();
        BlockState bloc;
    }

    private static final Map<StationBlockEntity, Equipe> EQUIPES = new IdentityHashMap<>();

    static void oublier() {
        EQUIPES.clear();
    }

    /** Pour l'interface : l'équipe dessinée qui porte ces noms, la plus proche du joueur ; vide si elle n'est pas à l'écran. */
    static List<RobotVivant> equipe(List<Robot> robots) {
        var j = net.minecraft.client.Minecraft.getInstance().player;
        if (j == null) return List.of();
        return EQUIPES.entrySet().stream().filter(e -> e.getKey().vueRobots().equals(robots))
            .min(java.util.Comparator.comparingDouble(e -> e.getKey().getBlockPos().distToCenterSqr(j.position()))).map(e -> e.getValue().robots).orElse(List.of());
    }

    /** Stations parties (zone déchargée, autre dimension) : leur équipe les retiendrait en mémoire. */
    static void menage() {
        if (!EQUIPES.isEmpty()) EQUIPES.keySet().removeIf(StationBlockEntity::isRemoved);
    }

    @Override
    public Vue createRenderState() {
        return new Vue();
    }

    /** Les robots travaillent loin de la station : ils se voient même quand elle est hors de l'écran. */
    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public void extractRenderState(StationBlockEntity station, Vue vue, float partiel, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay fissures) {
        BlockEntityRenderer.super.extractRenderState(station, vue, partiel, camera, fissures);
        vue.robots.clear();
        vue.modules.clear();
        vue.bloc = station.getBlockState();
        Level monde = station.getLevel();
        if (monde == null || !BuildStage.isOperational(vue.bloc)) return;
        for (String m : Modeles.MODULES) if (station.vueNiveau(m) > 0) vue.modules.add(m);
        if (station.vueRobots().isEmpty() && !EQUIPES.containsKey(station)) return;
        Equipe equipe = EQUIPES.computeIfAbsent(station, Equipe::new);
        equipe.avancer(monde);
        BlockPos moi = station.getBlockPos();
        int regarde = regarde(equipe, moi, partiel);
        for (int i = 0; i < equipe.robots.size(); i++) {
            RobotVivant r = equipe.robots.get(i);
            Vec3 ou = r.ou(partiel);
            BlockPos p = BlockPos.containing(ou.x + moi.getX(), ou.y + 0.4 + moi.getY(), ou.z + moi.getZ());
            BlockState la = monde.getBlockState(p);
            int lumiere = la.isAir() || !la.isSolidRender() ? LightCoordsUtil.getLightCoords(monde, p) : LightCoordsUtil.getLightCoords(monde, p.above());
            Vec3 cible = r.soude ? equipe.cible(i) : null;
            float t = (monde.getGameTime() % 1000) + partiel + i * 7;
            vue.robots.add(new Dessin(r.robot.type(), r.visage(), ou, Mth.rotLerp(partiel, r.lacetAvant, r.lacet), Mth.lerp(partiel, r.tangageAvant, r.tangage), r.pose(partiel),
                Mth.lerp(partiel, r.heliceAvant, r.helice), lumiere, cible, 0.75F + 0.25F * Mth.sin(t * 1.9F) * Mth.sin(t * 0.7F), i == regarde ? Component.literal(r.robot.nom()) : null));
        }
    }

    /** Le robot que le joueur a au bout de son regard, ou -1. */
    private static int regarde(Equipe equipe, BlockPos moi, float partiel) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) return -1;
        Camera cam = mc.gameRenderer.mainCamera();
        Vec3 oeil = cam.position(), sens = new Vec3(cam.forwardVector());
        int mieux = -1;
        double pres = PORTEE_NOM;
        for (int i = 0; i < equipe.robots.size(); i++) {
            Vec3 v = equipe.robots.get(i).ou(partiel).add(moi.getX(), moi.getY() + 0.45, moi.getZ()).subtract(oeil);
            double devant = v.dot(sens);
            if (devant < 0.3 || devant > pres || v.subtract(sens.scale(devant)).lengthSqr() > RAYON_REGARD * RAYON_REGARD) continue;
            pres = devant;
            mieux = i;
        }
        return mieux;
    }

    @Override
    public void submit(Vue vue, PoseStack pile, SubmitNodeCollector sortie, CameraRenderState camera) {
        if (!vue.modules.isEmpty()) {
            pile.pushPose();
            pile.translate(0.5F, 0.5F, 0.5F);
            pile.mulPose(matrice(FootprintBlock.orientation(vue.bloc).rotation()));
            pile.translate(-0.5F, -0.5F, -0.5F);
            for (String m : vue.modules) Modeles.dessiner("module_" + m, vue.lightCoords, pile, sortie);
            pile.popPose();
        }
        for (Dessin d : vue.robots) robot(d, pile, sortie, camera);
    }

    private static void robot(Dessin d, PoseStack pile, SubmitNodeCollector sortie, CameraRenderState camera) {
        Points points = Animations.points(d.type);
        Pose p = d.pose;
        float milieu = (d.type == Robot.Type.COSTAUD ? CORPS_COSTAUD : CORPS_BOULON) / 16;
        String base = "robot/" + d.type.cle() + "_";
        pile.pushPose();
        pile.translate(d.ou.x, d.ou.y, d.ou.z);
        pile.mulPose(Axis.YP.rotationDegrees(d.lacet));
        pile.translate(p.x() / 16, p.y() / 16 + milieu, 0);
        pile.mulPose(Axis.YP.rotationDegrees(p.ry()));
        pile.mulPose(Axis.XP.rotationDegrees(p.rx() + d.tangage));
        pile.mulPose(Axis.ZP.rotationDegrees(p.rz()));
        pile.translate(-0.5F, -milieu, -0.5F);
        Modeles.dessiner(base + "corps", d.lumiere, pile, sortie);
        Modeles.dessiner(base + "visage_" + d.visage, LightCoordsUtil.FULL_BRIGHT, pile, sortie);
        autour(pile, points.bras(), Axis.XP.rotationDegrees(-p.bras()));
        Modeles.dessiner(base + "bras", d.lumiere, pile, sortie);
        Vector3f depart = d.soude == null ? null : pile.last().pose().transformPosition(new Vector3f(points.laser()).div(16));
        pile.popPose();
        autour(pile, points.helice(), Axis.YP.rotationDegrees(d.helice % 360));
        Modeles.dessiner(base + "helice", LightCoordsUtil.FULL_BRIGHT, pile, sortie);
        pile.popPose();
        pile.popPose();
        if (depart != null) faisceau(d, depart, pile, sortie);
        if (d.nom != null) sortie.submitNameTag(pile, d.ou.add(0, 0.75, 0), 0, d.nom, true, d.lumiere, camera);
    }

    private static void autour(PoseStack pile, Vector3f pivot, org.joml.Quaternionf q) {
        pile.pushPose();
        pile.translate(pivot.x / 16, pivot.y / 16, pivot.z / 16);
        pile.mulPose(q);
        pile.translate(-pivot.x / 16, -pivot.y / 16, -pivot.z / 16);
    }

    /** Du laser au bord du bloc : deux rubans croisés, clairs au milieu, et une étincelle au bout. */
    private static void faisceau(Dessin d, Vector3f departVu, PoseStack pile, SubmitNodeCollector sortie) {
        // le point de départ est déjà dans le repère de la caméra : on y dessine tout, avec une pile neuve
        Vector3f fin = pile.last().pose().transformPosition(new Vector3f((float) d.soude.x, (float) d.soude.y, (float) d.soude.z));
        Vector3f axe = new Vector3f(fin).sub(departVu);
        float longueur = axe.length();
        if (longueur < 0.55F) return;
        axe.div(longueur);
        fin.fma(-0.5F, axe);
        Vector3f a = new Vector3f(axe).cross(Math.abs(axe.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize(), b = new Vector3f(axe).cross(a);
        sortie.order(1).submitCustomGeometry(new PoseStack(), FlameRenderType.TYPE, (rien, t) -> {
            for (Vector3f cote : new Vector3f[] {a, b}) {
                ruban(t, departVu, fin, cote, 0.045F * d.scintille, HALO);
                ruban(t, departVu, fin, cote, 0.014F, COEUR);
            }
            float e = 0.16F * d.scintille;
            for (Vector3f cote : new Vector3f[] {a, b, new Vector3f(a).add(b).normalize(), new Vector3f(a).sub(b).normalize()})
                ruban(t, new Vector3f(fin).fma(-e, cote), new Vector3f(fin).fma(e, cote), new Vector3f(axe).cross(cote), 0.02F, COEUR);
        });
    }

    private static void ruban(VertexConsumer t, Vector3f de, Vector3f a, Vector3f cote, float demi, int couleur) {
        Vector3f[] c = {new Vector3f(de).fma(-demi, cote), new Vector3f(de).fma(demi, cote), new Vector3f(a).fma(demi, cote), new Vector3f(a).fma(-demi, cote)};
        for (int i : new int[] {0, 1, 2, 0, 2, 3, 2, 1, 0, 3, 2, 0}) t.addVertex(c[i].x, c[i].y, c[i].z).setColor(couleur);
    }

    private static Matrix4f matrice(AxisRotation r) {
        Matrix4f m = new Matrix4f();
        for (int ligne = 0; ligne < 3; ligne++) for (int col = 0; col < 3; col++) m.set(col, ligne, r.get(ligne, col));
        return m;
    }
}
