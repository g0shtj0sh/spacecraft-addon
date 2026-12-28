package fr.spaceradar.client;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.math.ShipTransform;
import fr.spaceradar.RadarBlock;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarBlocks;
import fr.spaceradar.RadarPayloads;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Le moteur de la parabole : une boucle par radar qui tourne, pour les deux plus proches. Le ton suit la vitesse. */
final class RadarHum {
	private static final double REACH = 18;
	private static final int MAX = 2;
	private static final Set<RadarBlockEntity> WORLD = new LinkedHashSet<>();
	private static final Map<Long, Loop> LOOPS = new HashMap<>();
	private static Map<Long, Vec3> places = Map.of();

	private RadarHum() {
	}

	static void initialize() {
		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((block, level) -> {
			if (block instanceof RadarBlockEntity radar) {
				WORLD.add(radar);
			}
		});
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((block, level) -> WORLD.remove(block));
	}

	static void tick(ClientLevel level) {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 ear = minecraft.gameRenderer.mainCamera().position();
		Map<Long, Vec3> near = new HashMap<>();
		WORLD.removeIf(radar -> radar.isRemoved() || radar.getLevel() != level);
		double time = level.getGameTime() / 20.0;
		for (RadarBlockEntity radar : WORLD) {
			hear(near, ear, RadarPayloads.key(null, radar.getBlockPos()), radar.getBlockState(), Vec3.atLowerCornerOf(radar.getBlockPos()).add(1, 2, 1), time);
		}
		for (ShipEntity ship : ShipManager.get(level).ships()) {
			Set<BlockPos> radars = ShipRadars.of(ship);
			if (radars.isEmpty()) {
				continue;
			}
			ShipTransform pose = ship.getClientExtension() instanceof ClientShipState state ? state.currentTransform() : ship.getTransform();
			for (BlockPos pos : radars) {
				hear(near, ear, RadarPayloads.key(ship.getUUID(), pos), ship.getStorage().getBlockState(pos), pose.toWorld(Vec3.atLowerCornerOf(pos).add(1, 2, 1)), time);
			}
		}
		List<Long> kept = new ArrayList<>(near.keySet());
		kept.sort(Comparator.comparingDouble(key -> near.get(key).distanceToSqr(ear)));
		near.keySet().retainAll(kept.subList(0, Math.min(MAX, kept.size())));
		places = near;
		LOOPS.entrySet().removeIf(entry -> entry.getValue().isStopped() || !minecraft.getSoundManager().isActive(entry.getValue()));
		for (long key : near.keySet()) {
			if (!LOOPS.containsKey(key)) {
				Loop loop = new Loop(key);
				LOOPS.put(key, loop);
				minecraft.getSoundManager().play(loop);
			}
		}
	}

	private static void hear(Map<Long, Vec3> near, Vec3 ear, long key, BlockState state, Vec3 place, double time) {
		if (!RadarHead.carries(state) || place.distanceToSqr(ear) > REACH * REACH) {
			return;
		}
		RadarHead.angle(key, state.getValue(RadarBlock.LIT), time); // il tourne aussi quand on ne le regarde pas
		if (RadarHead.pace(key) > 0.02F) {
			near.put(key, place);
		}
	}

	private static final class Loop extends AbstractTickableSoundInstance {
		private final long key;
		private float gain = 0.05F;

		private Loop(long key) {
			super(RadarBlocks.TURN, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
			this.key = key;
			looping = true;
			delay = 0;
			tick();
		}

		@Override
		public void tick() {
			Vec3 place = places.get(key);
			gain = place == null ? gain - 0.1F : Math.min(1, gain + 0.1F);
			if (gain <= 0) {
				stop();
				return;
			}
			float pace = RadarHead.pace(key);
			volume = Math.max(0.01F, 0.6F * gain * Math.min(1, pace));
			pitch = pace <= 1 ? 0.6F + 0.4F * pace : 1 + 0.2F * (pace - 1); // plus vite, le moteur siffle un peu plus haut
			if (place != null) {
				x = place.x;
				y = place.y;
				z = place.z;
			}
		}
	}
}
