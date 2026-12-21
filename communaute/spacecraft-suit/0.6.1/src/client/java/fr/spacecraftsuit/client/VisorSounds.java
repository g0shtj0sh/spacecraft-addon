package fr.spacecraftsuit.client;

import fr.spacecraftsuit.SpaceCraftSuit;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** Souffle d'air d'une visière, ou cliquetis d'un casque qui se replie, pour soi et pour les joueurs proches. */
final class VisorSounds {
	private static final SoundEvent OPEN = SoundEvent.createVariableRangeEvent(SpaceCraftSuit.id("visor.open"));
	private static final SoundEvent CLOSE = SoundEvent.createVariableRangeEvent(SpaceCraftSuit.id("visor.close"));
	private static final SoundEvent NANO_OPEN = SoundEvent.createVariableRangeEvent(SpaceCraftSuit.id("nano.open"));
	private static final SoundEvent NANO_CLOSE = SoundEvent.createVariableRangeEvent(SpaceCraftSuit.id("nano.close"));
	private static Map<UUID, Boolean> known = new HashMap<>();

	private VisorSounds() {
	}

	static void tick(ClientLevel level) {
		// Reconstruite à chaque fois : un joueur parti est oublié, un joueur qui arrive ne fait pas de bruit.
		Map<UUID, Boolean> now = new HashMap<>();
		for (Player player : level.players()) {
			if (!ClientLooks.wearsSuit(player) || player.isInvisible() || player.isSpectator()) {
				continue;
			}
			boolean closed = ClientLooks.status(player).helmetClosed();
			Boolean before = known.get(player.getUUID());
			if (before != null && before != closed) {
				SoundEvent sound = ClientLooks.foldsAway(player) ? closed ? NANO_CLOSE : NANO_OPEN : closed ? CLOSE : OPEN;
				level.playLocalSound(player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F, false);
			}
			now.put(player.getUUID(), closed);
		}
		known = now;
	}
}
