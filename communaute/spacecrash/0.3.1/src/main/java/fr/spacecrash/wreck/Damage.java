package fr.spacecrash.wreck;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;

/**
 * Abîme une épave : trous d'impact, coque cassée en deux, blindage arraché,
 * et blocs restants « endommagés » ou réduits à leur carcasse près des trous.
 */
public final class Damage {
	private Damage() {
	}

	private record Hole(double x, double y, double z, double radius) {
		double distance(BlockPos pos) {
			double dx = pos.getX() - x;
			double dy = pos.getY() - y;
			double dz = pos.getZ() - z;
			return Math.sqrt(dx * dx + dy * dy + dz * dz) - radius;
		}
	}

	public static void apply(Wreck wreck, RandomSource random, boolean space) {
		List<BlockPos> solids = new ArrayList<>();
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			if (!entry.getValue().isAir()) {
				solids.add(BlockPos.of(entry.getLongKey()));
			}
		}
		if (solids.isEmpty()) {
			return;
		}
		boolean ship = wreck.length > 0;
		List<Hole> holes = new ArrayList<>();
		if (ship && !space) {
			// Le nez a touché le sol en premier.
			BlockPos nose = noseOf(wreck);
			holes.add(new Hole(nose.getX(), nose.getY(), nose.getZ(), 1.8 + random.nextFloat() * 1.4));
			wreck.impacts.add(nose);
		}
		int breaches = (wreck.kind.equals("debris") ? 0 : 1) + random.nextInt(3) + (wreck.kind.equals("freighter") || wreck.kind.equals("station") ? 2 : 0);
		for (int i = 0; i < breaches; i++) {
			BlockPos at = solids.get(random.nextInt(solids.size()));
			holes.add(new Hole(at.getX(), at.getY(), at.getZ(), 1.2 + random.nextFloat() * (wreck.kind.equals("fighter") ? 1.2 : 2.4)));
		}

		// Les trous : la plupart des blocs arrachés partent en débris.
		Long2ObjectLinkedOpenHashMap<Wreck.Part> kept = new Long2ObjectLinkedOpenHashMap<>();
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			BlockPos pos = BlockPos.of(entry.getLongKey());
			Wreck.Part part = entry.getValue();
			Hole hit = null;
			for (Hole hole : holes) {
				if (hole.distance(pos) <= 0.0) {
					hit = hole;
					break;
				}
			}
			boolean stripped = hit == null && !part.isAir() && part.loot() == null && random.nextFloat() < 0.03F;
			if (hit == null && !stripped || part.loot() != null) {
				// Les conteneurs tiennent bon : il reste toujours quelque chose à fouiller.
				kept.put(entry.getLongKey(), part);
				continue;
			}
			if (part.isAir() || !Parts.isSpaceCraft(part.state()) || random.nextFloat() < (stripped ? 0.85F : 0.72F)) {
				continue;
			}
			double cx = hit == null ? pos.getX() : hit.x;
			double cy = hit == null ? pos.getY() - 1 : hit.y;
			double cz = hit == null ? pos.getZ() : hit.z;
			double dx = pos.getX() - cx + random.nextGaussian() * 0.6;
			double dy = pos.getY() - cy + random.nextGaussian() * 0.6;
			double dz = pos.getZ() - cz + random.nextGaussian() * 0.6;
			double norm = Math.max(0.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
			double throwAway = 3 + random.nextFloat() * (space ? 9 : 7);
			BlockPos flung = BlockPos.containing(pos.getX() + dx / norm * throwAway, pos.getY() + (space ? dy / norm * throwAway : 0), pos.getZ() + dz / norm * throwAway);
			Wreck.Stage stage = random.nextBoolean() ? Wreck.Stage.FRAME : Wreck.Stage.DAMAGED;
			wreck.debris.put(flung.asLong(), new Wreck.Part(part.loot() == null ? part.state() : Parts.lightArmor(), stage, null));
		}
		wreck.parts.clear();
		wreck.parts.putAll(kept);

		if (ship && wreck.length >= 18 && random.nextFloat() < 0.6F) {
			breakInTwo(wreck, random, space);
		}

		// L'état de chaque bloc selon sa distance aux trous.
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			Wreck.Part part = entry.getValue();
			if (part.isAir() || !Parts.isSpaceCraft(part.state())) {
				continue;
			}
			BlockPos pos = BlockPos.of(entry.getLongKey());
			double nearest = Double.MAX_VALUE;
			for (Hole hole : holes) {
				nearest = Math.min(nearest, hole.distance(pos));
			}
			float roll = random.nextFloat();
			Wreck.Stage stage;
			if (nearest < 1.6) {
				stage = roll < 0.55F ? Wreck.Stage.FRAME : Wreck.Stage.PARTIAL;
			} else if (nearest < 4.0) {
				stage = roll < 0.7F ? Wreck.Stage.DAMAGED : Wreck.Stage.PARTIAL;
			} else {
				stage = roll < 0.35F ? Wreck.Stage.DAMAGED : roll < 0.43F ? Wreck.Stage.PARTIAL : Wreck.Stage.COMPLETE;
			}
			if (part.loot() != null) {
				entry.setValue(part.with(stage == Wreck.Stage.COMPLETE ? Wreck.Stage.COMPLETE : Wreck.Stage.DAMAGED));
			} else {
				entry.setValue(part.with(stage));
			}
		}
	}

	static BlockPos noseOf(Wreck wreck) {
		int noseX = Integer.MIN_VALUE;
		BlockPos nose = BlockPos.ZERO;
		for (long key : wreck.parts.keySet()) {
			BlockPos pos = BlockPos.of(key);
			if (pos.getX() > noseX || pos.getX() == noseX && pos.getY() < nose.getY()) {
				noseX = pos.getX();
				nose = pos;
			}
		}
		return nose;
	}

	/** La coque se brise : l'arrière s'écarte de quelques blocs. */
	private static void breakInTwo(Wreck wreck, RandomSource random, boolean space) {
		int cut = (int) (wreck.length * (0.35F + random.nextFloat() * 0.2F));
		int gapX = 3 + random.nextInt(4);
		int shiftZ = random.nextInt(7) - 3;
		int shiftY = space ? random.nextInt(5) - 2 : 0;
		Long2ObjectLinkedOpenHashMap<Wreck.Part> next = new Long2ObjectLinkedOpenHashMap<>();
		for (Long2ObjectMap.Entry<Wreck.Part> entry : wreck.parts.long2ObjectEntrySet()) {
			BlockPos pos = BlockPos.of(entry.getLongKey());
			int jag = Math.floorMod(pos.getY() * 7 + pos.getZ() * 13, 3) - 1;
			if (Math.abs(pos.getX() - cut) <= Math.max(0, jag)) {
				continue;
			}
			if (pos.getX() < cut + jag) {
				next.put(pos.offset(-gapX, shiftY, shiftZ).asLong(), entry.getValue());
			} else {
				next.put(entry.getLongKey(), entry.getValue());
			}
		}
		wreck.parts.clear();
		wreck.parts.putAll(next);
	}
}
