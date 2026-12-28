package fr.spacedeco.client.neon;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.spacedeco.neon.SignBlock;
import fr.spacedeco.neon.SignTexts;
import fr.spacedeco.neon.SignWords;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Ce que disent les enseignes des vaisseaux qu'on voit. Chaque changement refait la liste : ceux qui dessinent gardent l'ancienne. */
public final class ClientSigns {
	private static final Int2ObjectMap<Long2ObjectMap<SignWords>> ABOARD = new Int2ObjectOpenHashMap<>();

	private ClientSigns() {
	}

	static void initialize() {
		ClientPlayNetworking.registerGlobalReceiver(SignTexts.TYPE, (message, context) -> receive(message));
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof ShipEntity) {
				ABOARD.remove(entity.getId());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ABOARD::clear));
	}

	private static void receive(SignTexts message) {
		Long2ObjectMap<SignWords> before = ABOARD.get(message.ship());
		Long2ObjectMap<SignWords> after = before == null ? new Long2ObjectOpenHashMap<>() : new Long2ObjectOpenHashMap<>(before);
		ABOARD.put(message.ship(), after);
		ClientLevel level = Minecraft.getInstance().level;
		ShipEntity ship = level != null && level.getEntity(message.ship()) instanceof ShipEntity there ? there : null;
		for (SignTexts.Sign sign : message.signs()) {
			if (!sign.words().equals(after.put(sign.pos().asLong(), sign.words())) && ship != null && ship.getClientExtension() instanceof ClientShipState seen) {
				BlockState state = ship.getBlockState(sign.pos());
				if (state.getBlock() instanceof SignBlock) {
					for (BlockPos cell : FootprintBlock.cells(state, sign.pos())) {
						seen.onBlockChanged(ship, cell.getX(), cell.getY(), cell.getZ());
					}
				}
			}
		}
	}

	/** Les textes du vaisseau qui range ses blocs ici ; null s'il n'en a pas. Fil principal seulement. */
	public static @Nullable Long2ObjectMap<SignWords> of(ShipBlockStorage storage) {
		ClientLevel level = Minecraft.getInstance().level;
		if (ABOARD.isEmpty() || level == null) {
			return null;
		}
		for (Int2ObjectMap.Entry<Long2ObjectMap<SignWords>> entry : ABOARD.int2ObjectEntrySet()) {
			if (level.getEntity(entry.getIntKey()) instanceof ShipEntity ship && ship.getStorage() == storage) {
				return entry.getValue();
			}
		}
		return null;
	}
}
