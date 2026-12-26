package com.spacecraftmobs;

import com.spacecraftmobs.compat.Hulls;
import com.spacecraftmobs.compat.Nests;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Apparition naturelle des jeunes Mangeurs de coque, dans l'espace seulement, par groupes de 2 à 4 : dans le vide, et bien plus rarement
 * sur un astéroïde ou autour. La chance est toujours la même : ni le temps passé, ni le vaisseau, ni les tirages précédents ne la changent.
 */
public final class Swarm {
	/** Un tirage toutes les 10 secondes. */
	public static final int DRAW_EVERY = 200;
	/** Une chance sur 120 dans le vide (20 min en moyenne), une sur 300 près d'un astéroïde (50 min en moyenne, s'il y en a un). */
	public static final int VOID_ODDS = 120, ROCK_ODDS = 300;
	public static final int MIN_GROUP = 2, MAX_GROUP = 4;
	/** Distance au joueur, en blocs. */
	public static final double NEAR = 40, FAR = 100;
	/** Jamais plus près d'un vaisseau que cette distance ; c'est aussi le vide exigé autour du groupe, astéroïdes et bases compris. */
	public static final double CLEAR = 24;
	/** Des joueurs plus proches que cela partagent les mêmes tirages. */
	private static final double TOGETHER = 128;
	/** Déjà autant de mangeurs autour du joueur : pas de renfort. */
	private static final int CROWD = 12;

	private Swarm() {}

	static void initialize() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % DRAW_EVERY == 0 && !level.players().isEmpty() && Hulls.inSpace(level))
				draw(level);
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("mangeurs")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("vide").executes(command -> force(command.getSource(), false)))
				.then(Commands.literal("meteorite").executes(command -> force(command.getSource(), true)))));
	}

	private static int force(CommandSourceStack source, boolean rock) {
		List<HullEater> group = Hulls.inSpace(source.getLevel()) ? appear(source.getLevel(), source.getPosition(), rock) : List.of();

		if (group.isEmpty()) {
			source.sendFailure(Component.translatable("message.spacecraft_mobs.mangeurs_aucun"));
			return 0;
		}

		BlockPos pos = group.getFirst().blockPosition();
		source.sendSuccess(() -> Component.translatable("message.spacecraft_mobs.mangeurs_ici", group.size(), pos.getX(), pos.getY(), pos.getZ(),
				Math.round(Math.sqrt(pos.distToCenterSqr(source.getPosition())))), false);
		return group.size();
	}

	private static void draw(ServerLevel level) {
		if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MOBS) || !level.getGameRules().get(GameRules.SPAWN_MONSTERS))
			return;

		RandomSource random = level.getRandom();
		List<ServerPlayer> served = new ArrayList<>();

		for (ServerPlayer player : List.copyOf(level.players())) {
			if (player.isSpectator() || !player.isAlive() || served.stream().anyMatch(other -> other.distanceToSqr(player) < TOGETHER * TOGETHER))
				continue;

			served.add(player);
			boolean open = random.nextInt(VOID_ODDS) == 0, rock = random.nextInt(ROCK_ODDS) == 0;

			if (!open && !rock || level.getEntitiesOfClass(HullEater.class, player.getBoundingBox().inflate(TOGETHER), HullEater::isAlive).size() >= CROWD)
				continue;

			if (open)
				appear(level, player.position(), false);

			if (rock)
				appear(level, player.position(), true);
		}
	}

	/** Fait apparaître un groupe autour de ce point ; liste vide si aucune place ne convient. */
	public static List<HullEater> appear(ServerLevel level, Vec3 around, boolean rock) {
		Vec3 heart = rock ? rockPlace(level, around) : voidPlace(level, around);

		if (heart == null)
			return List.of();

		RandomSource random = level.getRandom();
		int wanted = Mth.nextInt(random, MIN_GROUP, MAX_GROUP);
		List<Vec3> places = new ArrayList<>();
		places.add(heart);

		for (int attempt = 0; attempt < 200 && places.size() < wanted; attempt++) {
			Vec3 at = heart.add((random.nextDouble() - 0.5) * 7, (random.nextDouble() - 0.5) * 7, (random.nextDouble() - 0.5) * 7);

			// Pas de paroi entre lui et le groupe.
			if (places.stream().allMatch(other -> other.distanceToSqr(at) > 1.5 * 1.5) && fits(level, at) && clip(level, heart, at).getType() == HitResult.Type.MISS)
				places.add(at);
		}

		// Un groupe, jamais un seul.
		if (places.size() < MIN_GROUP)
			return List.of();

		List<HullEater> group = new ArrayList<>();

		for (Vec3 at : places)
			if (SpaceCraftMobs.TYPES.get(MobKind.MANGEUR_JEUNE).create(level, EntitySpawnReason.NATURAL) instanceof HullEater eater) {
				eater.snapTo(at.x, at.y - eater.getBbHeight() / 2, at.z, random.nextFloat() * 360, 0);

				if (level.addFreshEntity(eater))
					group.add(eater);
			}

		return group;
	}

	/** En plein vide : rien à {@link #CLEAR} blocs, ni astéroïde, ni base, ni vaisseau. */
	private static @Nullable Vec3 voidPlace(ServerLevel level, Vec3 around) {
		for (int attempt = 0; attempt < 120; attempt++) {
			Vec3 at = somewhere(level.getRandom(), around);

			if (allowed(level, at) && wild(level, at, false))
				return at;
		}

		return null;
	}

	/** Une fois sur deux dans un creux de l'astéroïde s'il en a un, sinon à sa surface ou tout autour. */
	private static @Nullable Vec3 rockPlace(ServerLevel level, Vec3 around) {
		RandomSource random = level.getRandom();
		Nests.Rocks rocks = Nests.rocks(level, around, FAR + 16);

		if (rocks == null)
			return null;

		for (int pass = random.nextBoolean() ? 0 : 1; pass < 2; pass++) {
			int tests = 0;

			for (int attempt = 0; attempt < 6000 && tests < 60; attempt++) {
				Vec3 at = somewhere(random, around);
				BlockPos pos = BlockPos.containing(at);

				if (pass == 0 ? !rocks.hollow(pos) : !rocks.beside(pos, 14))
					continue;

				tests++;

				if (allowed(level, at) && wild(level, at, true))
					return at;
			}
		}

		return null;
	}

	private static Vec3 somewhere(RandomSource random, Vec3 around) {
		return around.add(new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(Mth.lerp(random.nextDouble(), NEAR, FAR)));
	}

	/** Zone active, loin de tous les joueurs et de tous les vaisseaux, avec de la place dans le chunk. */
	private static boolean allowed(ServerLevel level, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		int reach = (int)CLEAR + 1;

		return !level.isOutsideBuildHeight(pos) && level.isPositionEntityTicking(pos) && level.hasChunksAt(pos.offset(-reach, 0, -reach), pos.offset(reach, 0, reach))
				&& level.getNearestPlayer(at.x, at.y, at.z, NEAR - 1, player -> !player.isSpectator()) == null
				&& !Hulls.anyShip(level, AABB.ofSize(at, 2 * CLEAR, 2 * CLEAR, 2 * CLEAR))
				&& level.getEntitiesOfClass(HullEater.class, AABB.ofSize(at, 32, 32, 32)).size() + MAX_GROUP <= SpaceMob.MAX_PER_CHUNK && fits(level, at);
	}

	private static boolean fits(ServerLevel level, Vec3 at) {
		return level.noCollision(AABB.ofSize(at, 1, 1, 1));
	}

	/**
	 * Regarde dans 26 directions : dans le vide, rien ne doit arrêter le regard ; près d'un astéroïde, seulement sa roche d'origine.
	 * Un mur, une vitre ou une galerie creusée par un joueur (base, vaisseau pas encore assemblé) écarte la place.
	 */
	private static boolean wild(ServerLevel level, Vec3 at, boolean rock) {
		Nests.Rocks rocks = rock ? Nests.rocks(level, at, CLEAR + 2) : null;

		for (int x = -1; x <= 1; x++)
			for (int y = -1; y <= 1; y++)
				for (int z = -1; z <= 1; z++) {
					if (x == 0 && y == 0 && z == 0)
						continue;

					BlockHitResult hit = clip(level, at, at.add(new Vec3(x, y, z).normalize().scale(CLEAR)));

					if (hit.getType() == HitResult.Type.MISS)
						continue;

					if (rocks == null || !rocks.solid(hit.getBlockPos()) && !level.getBlockState(hit.getBlockPos()).is(Olivine.CRYSTAL))
						return false;
				}

		return true;
	}

	private static BlockHitResult clip(ServerLevel level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
	}
}
