package com.spacecraftmobs;

import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Nests;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Retour des Pallastres : quand un gardien a été tué, un autre peut apparaître à tout moment, au hasard, tant qu'il reste de l'olivine
 * sur son astéroïde. Aucune minuterie : un tirage toutes les deux secondes, sans mémoire des précédents.
 */
public final class Vigil {
	private static final int DRAW_EVERY = 40;
	/** Une chance sur 240 par tirage : 8 minutes en moyenne, mais aussi bien 10 secondes qu'une demi-heure. */
	private static final int ODDS = 240;
	/** Jamais plus près d'un joueur que cette distance. */
	private static final double DISCREET = 16;

	/** Affleurements qui ont perdu leur gardien. */
	private static final AttachmentType<List<Vec3>> FALLEN = AttachmentRegistry.createPersistent(SpaceCraftMobs.id("gardiens_tues"), Vec3.CODEC.listOf());

	private Vigil() {}

	static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % DRAW_EVERY == 0 && level.hasAttached(FALLEN))
				relieve(level);
		});
	}

	static void fell(ServerLevel level, Vec3 home) {
		List<Vec3> list = new ArrayList<>(level.getAttachedOrElse(FALLEN, List.of()));
		list.add(home);
		level.setAttached(FALLEN, List.copyOf(list));
	}

	/** Gardiens encore attendus dans cette dimension. */
	public static int waiting(ServerLevel level) {
		return level.getAttachedOrElse(FALLEN, List.of()).size();
	}

	private static void relieve(ServerLevel level) {
		List<Vec3> list = level.getAttachedOrElse(FALLEN, List.of()), left = new ArrayList<>();

		for (Vec3 home : list)
			if (!loaded(level, home) || level.getRandom().nextInt(ODDS) != 0 || !settled(level, home))
				left.add(home);

		if (left.isEmpty())
			level.removeAttached(FALLEN);
		else if (left.size() != list.size())
			level.setAttached(FALLEN, List.copyOf(left));
	}

	/** Vrai quand il n'y a plus rien à attendre : un gardien est revenu, ou l'astéroïde n'a plus d'olivine. */
	private static boolean settled(ServerLevel level, Vec3 home) {
		boolean unknown = false;
		List<Nests.Nest> nests = new ArrayList<>(Nests.around(level, home));
		// Le sien d'abord, puis le plus proche qui a encore de l'olivine.
		nests.sort(Comparator.comparingDouble(nest -> nest.guard().distanceToSqr(home)));

		for (Nests.Nest nest : nests) {
			Nests.State state = Nests.state(level, nest);

			if (state == Nests.State.UNLOADED)
				unknown = true;
			else if (state == Nests.State.LEFT)
				return spawn(level, nest);
		}

		return !unknown;
	}

	private static boolean loaded(ServerLevel level, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		return level.isPositionEntityTicking(pos) && level.areEntitiesLoaded(ChunkPos.pack(pos));
	}

	private static boolean spawn(ServerLevel level, Nests.Nest nest) {
		for (int attempt = 0; attempt < 30; attempt++) {
			Vec3 at = Nests.perch(level, nest);

			if (at == null || !loaded(level, at) || level.getNearestPlayer(at.x, at.y, at.z, DISCREET, player -> !player.isSpectator()) != null
					|| Hulls.between(level, at.add(0, 0.1, 0), at.add(0, 1.8, 0)) != null)
				continue;

			if (SpaceCraftMobs.TYPES.get(MobKind.PALLASTRE).create(level, EntitySpawnReason.NATURAL) instanceof Pallastre guard) {
				guard.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360, 0);
				guard.settle(nest.guard());
				return level.addFreshEntity(guard);
			}
		}

		return false;
	}
}
