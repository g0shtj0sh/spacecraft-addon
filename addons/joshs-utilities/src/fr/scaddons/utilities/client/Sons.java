package fr.scaddons.utilities.client;
import fr.scaddons.utilities.Utilities;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Sons des effets, joués ici quand l'état change (sons du jeu, sauf les trois de la Sono, à nous : outils/sons.py). Jamais deux fois le même en moins de 150 ms. */
final class Sons {
    private Sons() { }
    private static final Map<String, Long> DERNIERS = new HashMap<>();
    static void jouer(String nom, Vec3 ou, float force, float hauteur) {
        Minecraft m = Minecraft.getInstance(); if (m.level == null || ou == null) return; long t = System.nanoTime(); Long d = DERNIERS.get(nom); if (d != null && t - d < 150_000_000L) return; DERNIERS.put(nom, t);
        m.getSoundManager().play(new SimpleSoundInstance(Utilities.id(nom), SoundSource.BLOCKS, force, hauteur, m.level.getRandom(), false, 0, SoundInstance.Attenuation.LINEAR, ou.x, ou.y, ou.z, false));
    }
}
