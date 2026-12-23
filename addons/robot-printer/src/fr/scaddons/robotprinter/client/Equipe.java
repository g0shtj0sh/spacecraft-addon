package fr.scaddons.robotprinter.client;

import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.robotprinter.Phase;
import fr.scaddons.robotprinter.Robot;
import fr.scaddons.robotprinter.StationBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Les robots d'une station, animés par ce client seul à partir de ce que le serveur envoie déjà : robots, phase, blocs visés. */
final class Equipe {
    private static final int RATTRAPAGE = 40;
    private static final double PORTEE_SONS = 24;

    private final StationBlockEntity station;
    private final RandomGenerator alea;
    final List<RobotVivant> robots = new ArrayList<>();
    private long heure = Long.MIN_VALUE;
    private Phase phase = Phase.VIDE;
    private long[] cibles = new long[0];
    private Vec3[] postes = new Vec3[0];
    private int silence, attenteSoudure, attentePose;

    Equipe(StationBlockEntity station) {
        this.station = station;
        alea = RandomGeneratorFactory.of("L64X128MixRandom").create(station.getBlockPos().asLong() * 31 + System.nanoTime());
    }

    private static Vec3 socle(BlockState etat, int i) {
        Vector3f p = Animations.SOCLES[i % Animations.SOCLES.length];
        return tourner(etat, p.x / 16 - 1, p.y / 16, p.z / 16);       // la case principale est en (1, 0, 0)
    }

    /** Du repère du modèle (case principale) à celui du monde, compté depuis le coin du bloc. */
    static Vec3 tourner(BlockState etat, double x, double y, double z) {
        AxisRotation r = FootprintBlock.orientation(etat).rotation();
        double a = x - 0.5, b = y - 0.5, c = z - 0.5;
        return new Vec3(r.get(0, 0) * a + r.get(0, 1) * b + r.get(0, 2) * c + 0.5, r.get(1, 0) * a + r.get(1, 1) * b + r.get(1, 2) * c + 0.5, r.get(2, 0) * a + r.get(2, 1) * b + r.get(2, 2) * c + 0.5);
    }

    void avancer(Level monde) {
        long t = monde.getGameTime();
        if (heure == t) return;
        boolean neuve = heure == Long.MIN_VALUE, saut = neuve || t < heure || t - heure > RATTRAPAGE;
        long n = saut ? 1 : t - heure;
        heure = t;
        BlockState etat = station.getBlockState();
        Direction devant = FootprintBlock.orientation(etat).rotation().apply(Direction.NORTH);
        float face = devant.getAxis().isVertical() ? 0 : (float) Math.toDegrees(Math.atan2(-devant.getStepX(), -devant.getStepZ()));
        recruter(monde, etat, face, neuve);
        if (station.vuePhase() != phase) {
            phase = station.vuePhase();
            if (!saut) for (RobotVivant r : robots) r.evenement(phase);
        }
        BlockPos moi = station.getBlockPos();
        viser(monde, moi, saut);
        Player proche = monde.getNearestPlayer(moi.getX() + 0.5, moi.getY() + 1, moi.getZ() + 0.5, RobotVivant.regard(), false);
        Vec3 yeux = proche == null ? null : proche.getEyePosition().subtract(moi.getX(), moi.getY(), moi.getZ());
        for (int i = 0; i < robots.size(); i++) {
            RobotVivant r = robots.get(i);
            boolean vise = i < cibles.length && cibles[i] != Long.MIN_VALUE;
            Vec3 cible = vise ? centre(cibles[i], moi) : null, poste = vise ? postes[i] : null, socle = socle(etat, i);
            if (saut) r.teleporter(poste != null ? poste : socle);
            for (long k = 0; k < n; k++) r.tick(this, phase, cible, poste, socle, face, yeux);
        }
        bruits(monde, moi, (int) n);
    }

    private void recruter(Level monde, BlockState etat, float face, boolean neuve) {
        List<Robot> voulus = station.vueRobots();
        while (robots.size() > voulus.size()) robots.removeLast();
        for (int i = 0; i < voulus.size(); i++) {
            if (i < robots.size()) { robots.get(i).robot = voulus.get(i); continue; }
            RobotVivant r = new RobotVivant(voulus.get(i), socle(etat, i), face, alea);
            robots.add(r);
            if (neuve) continue;
            r.naitre();
            if (pres(monde)) Sons.jouer(monde, absolu(r), "fabrique", voix(r));
        }
    }

    private static Vec3 centre(long bloc, BlockPos moi) {
        return new Vec3(BlockPos.getX(bloc) - moi.getX() + 0.5, BlockPos.getY(bloc) - moi.getY() + 0.5, BlockPos.getZ(bloc) - moi.getZ() + 0.5);
    }

    private void viser(Level monde, BlockPos moi, boolean saut) {
        long[] nouvelles = station.vueCibles();
        if (nouvelles == cibles) return;
        Vec3[] places = new Vec3[nouvelles.length];
        for (int i = 0; i < nouvelles.length; i++) {
            boolean avant = i < cibles.length && cibles[i] != Long.MIN_VALUE, meme = i < cibles.length && cibles[i] == nouvelles[i];
            places[i] = meme && postes[i] != null ? postes[i] : nouvelles[i] == Long.MIN_VALUE ? null : poste(monde, moi, nouvelles[i], i);
            if (!avant || meme || saut || i >= robots.size()) continue;
            robots.get(i).blocFini();
            if (attentePose <= 0 && pres(monde)) {
                Sons.jouer(monde, centre(cibles[i], moi).add(moi.getX(), moi.getY(), moi.getZ()), "pose", 0.9F + alea.nextFloat() * 0.25F);
                attentePose = 5;
            }
        }
        cibles = nouvelles;
        postes = places;
    }

    /** Où se tenir pour souder ce bloc : une case d'air à côté, la plus proche du robot, sinon au-dessus. Robots pairs plutôt en haut, pour ne pas se gêner. */
    private Vec3 poste(Level monde, BlockPos moi, long bloc, int numero) {
        Vec3 c = centre(bloc, moi);
        Vec3 robot = numero < robots.size() ? robots.get(numero).pos : c;
        Vec3 mieux = null;
        double note = Double.MAX_VALUE;
        for (int dx = -2; dx <= 2; dx += 2) for (int dz = -2; dz <= 2; dz += 2) for (int dy = 0; dy <= 2; dy++) {
            if (dx == 0 && dz == 0 && dy < 2) continue;
            BlockPos p = BlockPos.containing(c.x + dx * 0.8 + moi.getX(), c.y + dy * 0.8 + moi.getY(), c.z + dz * 0.8 + moi.getZ());
            Vec3 q = new Vec3(c.x + dx * 0.8, c.y + dy * 0.8 - 0.4, c.z + dz * 0.8);
            double n = q.distanceToSqr(robot) + (monde.getBlockState(p).isAir() ? 0 : 400) + (dy == (numero & 1) + 1 ? 0 : 1.5);
            if (n < note) { note = n; mieux = q; }
        }
        return mieux;
    }

    private Vec3 absolu(RobotVivant r) {
        BlockPos p = station.getBlockPos();
        return r.pos.add(p.getX(), p.getY() + 0.4, p.getZ());
    }

    private static float voix(RobotVivant r) {       // chacun garde la sienne
        return (r.robot.type() == Robot.Type.COSTAUD ? 0.84F : 1.02F) + Math.floorMod(r.robot.nom().hashCode(), 9) * 0.015F;
    }

    private boolean pres(Level monde) {
        BlockPos p = station.getBlockPos();
        return monde.getNearestPlayer(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, PORTEE_SONS + 32, false) != null;
    }

    /** Une voix à la fois, ou presque : six robots qui bipent ensemble, c'est du bruit. */
    void parler(RobotVivant r, String son, boolean important) {
        if (silence > (important ? 3 : 0) || !r.peutParler() && !important) return;
        Level monde = station.getLevel();
        if (monde == null || !pres(monde)) return;
        silence = important ? 7 : 14;
        r.aParle();
        Sons.jouer(monde, absolu(r), son, voix(r));
    }

    private void bruits(Level monde, BlockPos moi, int n) {
        silence = Math.max(0, silence - n);
        attentePose = Math.max(0, attentePose - n);
        if ((attenteSoudure -= n) > 0) return;
        attenteSoudure = alea.nextInt(16, 34);
        List<RobotVivant> actifs = robots.stream().filter(r -> r.soude).toList();
        if (actifs.isEmpty() || !pres(monde)) return;
        RobotVivant r = actifs.get(alea.nextInt(actifs.size()));
        Sons.jouer(monde, absolu(r), alea.nextInt(5) == 0 ? "vol" : "soudure", voix(r));
    }

    @Nullable Vec3 cible(int i) {
        return i < cibles.length && cibles[i] != Long.MIN_VALUE ? centre(cibles[i], station.getBlockPos()) : null;
    }
}
