package fr.scaddons.creatif.baton;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.dock.ShipCluster;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Un vaisseau en cours de transport (serveur). */
final class Transport {
    enum Mode { PORTE, DESCENTE, LANCE }

    final ServerPlayer joueur;
    final ShipEntity vaisseau;
    Mode mode = Mode.PORTE;
    /** Distance du point tenu à l'œil, et écart fixe de ce point au centre du vaisseau. */
    double distance;
    final Vector3d ecart = new Vector3d();
    /** Point saisi, dans la grille du vaisseau : le rayon et la lueur s'y accrochent. */
    final org.joml.Vector3f prise = new org.joml.Vector3f();
    final Quaterniond voulue = new Quaterniond();
    /** Clic gauche maintenu : le lancer se prépare (effets seulement, le client dit quand il part). */
    boolean charge;
    /** Lancer : direction, course permise depuis le départ, place libre devant. */
    final Vector3d sens = new Vector3d();
    double course;
    Sonde sonde;
    /** Descente et lancer : point de départ, puis ticks passés et ticks bloqués. */
    final Vector3d depart = new Vector3d();
    int ticks, bloque, attente, gele;

    /** Vaisseau qui reçoit la force : lui-même, ou le dernier membre de son groupe amarré (un seul, sinon elle compterait plusieurs fois). */
    ShipEntity corps;
    ShipCluster groupe;
    double rayon, masse, alphaMax;
    final Vector3d vitesse = new Vector3d(), rotation = new Vector3d(), tmp = new Vector3d();
    final Matrix3d inertie = new Matrix3d();

    Transport(ServerPlayer joueur, ShipEntity vaisseau) {
        this.joueur = joueur;
        this.vaisseau = vaisseau;
    }

    static List<ShipEntity> membres(ShipEntity s) {
        ShipCluster c = s.dock().cluster();
        return c == null ? List.of(s) : c.members();
    }
}
