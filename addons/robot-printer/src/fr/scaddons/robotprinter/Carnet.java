package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.spacecraft.ship.ShipEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;

/**
 * Ce que les robots ont monté sur un vaisseau (réparation) ou en ont démonté (recyclage), noté sur le vaisseau lui-même : le compte est donc toujours
 * enregistré au même instant que ses blocs. Après un arrêt brutal, la station s'y fie, quoi que les joueurs aient pris ou posé à bord entre-temps.
 */
final class Carnet {
    private static final int MAX = 8;
    /** Par travail ({@link Mission#cle}). Jamais modifiée sur place : toujours remplacée. */
    private static final AttachmentType<Map<UUID, Lot>> CARNET = AttachmentRegistry.create(RobotPrinterMod.id("carnet"), b -> b.persistent(Codec.unboundedMap(UUIDUtil.STRING_CODEC, Lot.CODEC)));

    private Carnet() {}

    static void initialiser() {}

    private static AttachmentTarget cible(ShipEntity ship) {
        return (AttachmentTarget) ship;      // ajouté à toute entité par Fabric
    }

    /** Vide si ce travail n'a encore rien changé à bord. */
    static Lot lire(ShipEntity ship, UUID travail) {
        Lot l = cible(ship).getAttachedOrElse(CARNET, Map.of()).get(travail);
        return l == null ? new Lot() : l.copie();
    }

    static void noter(ShipEntity ship, UUID travail, Lot compte) {
        Map<UUID, Lot> tout = cible(ship).getAttachedOrElse(CARNET, Map.of());
        Lot avant = tout.get(travail);
        if (avant == null ? compte.vide() : avant.compte().equals(compte.compte())) return;
        Map<UUID, Lot> m = new HashMap<>(tout);
        if (avant == null && m.size() >= MAX) m.remove(m.keySet().iterator().next());
        m.put(travail, compte.copie());
        cible(ship).setAttached(CARNET, m);
    }

    static void fermer(ShipEntity ship, UUID travail) {
        Map<UUID, Lot> m = new HashMap<>(cible(ship).getAttachedOrElse(CARNET, Map.of()));
        if (m.remove(travail) == null) return;
        if (m.isEmpty()) cible(ship).removeAttached(CARNET);
        else cible(ship).setAttached(CARNET, m);
    }
}
