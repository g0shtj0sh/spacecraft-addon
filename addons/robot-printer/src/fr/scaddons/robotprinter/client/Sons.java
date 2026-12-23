package fr.scaddons.robotprinter.client;

import fr.scaddons.robotprinter.RobotPrinterMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Sons joués par le client seul, d'après ce qu'il voit : rien ne passe par le réseau. */
final class Sons {
    private static final Map<String, SoundEvent> SONS = new HashMap<>();

    private Sons() {}

    static void jouer(Level monde, Vec3 ou, String nom, float hauteur) {
        SoundEvent s = SONS.computeIfAbsent(nom, n -> SoundEvent.createVariableRangeEvent(RobotPrinterMod.id("robot." + n)));
        monde.playLocalSound(ou.x, ou.y, ou.z, s, SoundSource.BLOCKS, 1, hauteur, false);
    }
}
