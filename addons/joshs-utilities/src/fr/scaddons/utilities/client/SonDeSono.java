package fr.scaddons.utilities.client;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.*;
import net.minecraft.world.phys.Vec3;

/** Sirène, klaxon ou alarme : sort d'un haut-parleur et le suit quand le vaisseau vole. */
final class SonDeSono extends AbstractTickableSoundInstance {
    static final String[] NOMS = {"sono.sirene", "sono.klaxon", "sono.alarme"};
    private final int vaisseau; private final BlockPos bloc;
    private SonDeSono(Envois.Sonne s, Minecraft m) {
        super(SoundEvent.createVariableRangeEvent(Utilities.id(NOMS[s.quel()])), SoundSource.BLOCKS, m.level.getRandom()); vaisseau = s.vaisseau(); bloc = s.bloc();
        volume = Math.max(1, s.portee() / 16F); x = s.ou().x; y = s.ou().y; z = s.ou().z;      // le jeu porte à 16 blocs par unité de volume, et baisse jusque-là
    }
    static void jouer(Envois.Sonne s) { Minecraft m = Minecraft.getInstance(); if (m.level != null && s.quel() >= 0 && s.quel() < NOMS.length) m.getSoundManager().play(new SonDeSono(s, m)); }
    @Override public void tick() { if (vaisseau < 0) return; ShipEntity v = Effets.vaisseau(vaisseau); if (v == null) return; Vec3 p = v.getTransform().toWorld(Vec3.atCenterOf(bloc)); x = p.x; y = p.y; z = p.z; }
}
