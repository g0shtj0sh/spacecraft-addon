package fr.spaceradar.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraft.client.render.ship.ShipPartRenderers;
import com.spacecraft.client.render.ship.ShipRenderState;
import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.math.ShipTransform;
import fr.spaceradar.RadarBlock;
import fr.spaceradar.RadarPayloads;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Les paraboles des radars posés à bord. */
final class ShipRadars implements ShipPartRenderers.ShipPartRenderer<List<ShipRadars.Head>> {
	record Head(BlockPos pos, BlockState state, float angle, int light) {
	}

	/** Les cases principales des radars d'un vaisseau : relues seulement là où il a changé. */
	private static final class Known {
		private long seen = Long.MIN_VALUE;
		private final Set<BlockPos> radars = new LinkedHashSet<>();
	}

	private static final Map<ShipEntity, Known> SHIPS = new WeakHashMap<>();

	static Set<BlockPos> of(ShipEntity ship) {
		Known known = SHIPS.computeIfAbsent(ship, each -> new Known());
		var storage = ship.getStorage();
		long now = storage.modificationCount();
		if (known.seen != now) {
			if (known.seen == Long.MIN_VALUE || !storage.replayChangesSince(known.seen, cell -> {
				BlockPos pos = BlockPos.of(cell);
				if (storage.getBlockState(pos).getBlock() instanceof RadarBlock) {
					known.radars.add(pos);
				}
			})) {
				known.radars.clear();
				storage.forEachBlock((x, y, z, state) -> {
					if (RadarHead.carries(state)) {
						known.radars.add(new BlockPos(x, y, z));
					}
				});
			}
			known.seen = now;
			known.radars.removeIf(pos -> !RadarHead.carries(storage.getBlockState(pos)));
		}
		return known.radars;
	}

	/** Où est ce radar maintenant, s'il est à bord d'un vaisseau. */
	static @Nullable Vec3 place(Level level, long key) {
		for (ShipEntity ship : ShipManager.get(level).ships()) {
			for (BlockPos pos : of(ship)) {
				if (RadarPayloads.key(ship.getUUID(), pos) == key) {
					ShipTransform pose = ship.getClientExtension() instanceof ClientShipState state ? state.currentTransform() : ship.getTransform();
					return pose.toWorld(Vec3.atLowerCornerOf(pos).add(1, 2, 1));
				}
			}
		}
		return null;
	}

	/** Où regarde la parabole de ce radar dans le monde : c'est la direction du rayon. {@code origin} : la place du radar, pour une base. */
	static @Nullable Vec3 beam(Level level, long key, Vec3 origin, double now) {
		for (ShipEntity ship : ShipManager.get(level).ships()) {
			for (BlockPos pos : of(ship)) {
				if (RadarPayloads.key(ship.getUUID(), pos) == key) {
					BlockState block = ship.getStorage().getBlockState(pos);
					ShipTransform pose = ship.getClientExtension() instanceof ClientShipState state ? state.currentTransform() : ship.getTransform();
					return pose.toWorldDir(RadarHead.facing(block, RadarHead.angle(key, block.getValue(RadarBlock.LIT), now / 20.0)));
				}
			}
		}
		BlockPos pos = BlockPos.containing(origin.subtract(0.5, 1.5, 0.5));
		BlockState block = level.getBlockState(pos);
		return RadarHead.carries(block) ? RadarHead.facing(block, RadarHead.angle(key, block.getValue(RadarBlock.LIT), now / 20.0)) : null;
	}

	@Override
	public @Nullable List<Head> extract(ShipEntity ship, ShipRenderState state, float partial) {
		Set<BlockPos> radars = of(ship);
		if (radars.isEmpty()) {
			return null;
		}
		List<Head> heads = new ArrayList<>(radars.size());
		double time = (ship.level().getGameTime() + partial) / 20.0;
		for (BlockPos pos : radars) {
			BlockState block = ship.getStorage().getBlockState(pos);
			BlockPos above = pos.relative(FootprintBlock.up(block), 2);
			int light = ship.getClientExtension() instanceof ClientShipState client ? client.sectionLight(SectionPos.asLong(above.getX() >> 4, above.getY() >> 4,
				above.getZ() >> 4)) : state.lightCoords;
			heads.add(new Head(pos, block, RadarHead.angle(RadarPayloads.key(ship.getUUID(), pos), block.getValue(RadarBlock.LIT), time), light));
		}
		return heads;
	}

	@Override
	public void submit(List<Head> heads, ShipRenderState state, PoseStack pose, SubmitNodeCollector collector) {
		for (Head head : heads) {
			pose.pushPose();
			pose.translate(head.pos.getX(), head.pos.getY(), head.pos.getZ());
			RadarHead.submit(pose, collector, head.state, head.angle, head.light);
			pose.popPose();
		}
	}
}
