package fr.spacebounty.test;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.spacebounty.BountyConfig;
import fr.spacebounty.BountyPayloads.Act;
import fr.spacebounty.BountyPayloads.Do;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Une partie d'essai pour une seule personne : des faux joueurs avec des primes sur la tête. */
public final class Essai implements ModInitializer {
	/** speed : blocs par seconde, sur un cercle autour du point de départ. */
	private record Bot(String name, int away, double heading, double speed, long prize, String world) {
		UUID id() {
			return UUID.nameUUIDFromBytes(("essai:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
		}
	}

	private static final List<Bot> BOTS = List.of(new Bot("Lyra", 150, 0.4, 0, 1200, "minecraft:overworld"), new Bot("Nova", 600, 2.0, 0, 8000, "minecraft:overworld"), new Bot("Orion", 1100, 3.6, 4, 15_000, "minecraft:overworld"), new Bot("Vega", 1500, 5.1, 25, 45_000, "minecraft:overworld"), new Bot("Astra", 400, 0.8, 0, 25_000, "spacecraft:space"), new Bot("Ember", 200, 0.8, 0, 5000, "minecraft:the_nether"), new Bot("Rex", 250, 1.2, 0, 0, "minecraft:overworld"));
	private static final Map<String, Integer> DEAD = new HashMap<>();
	private static UUID me;
	private static double x0, z0;
	private static int age = -1, chase = -1;

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("essai")
			.executes(c -> {
				start(c.getSource().getPlayerOrException());
				return 1;
			})
			.then(Commands.literal("traque").executes(c -> {
				hunted(c.getSource().getServer());
				return 1;
			}))
			.then(Commands.literal("aller").then(Commands.argument("nom", StringArgumentType.word())
				.suggests((c, b) -> {
					BOTS.forEach(bot -> b.suggest(bot.name));
					return b.buildFuture();
				}).executes(c -> {
					ServerPlayer player = c.getSource().getPlayerOrException(), bot = c.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(c, "nom"));
					if (bot != null) {
						if (bot.level().dimension() == Level.OVERWORLD) {
							place(player, bot.getX() + 25, bot.getZ());
						} else {
							spot(bot.level(), BlockPos.containing(bot.getX() + 12, bot.getY() - 1, bot.getZ()));
							player.teleportTo(bot.level(), bot.getX() + 12, bot.getY(), bot.getZ(), Set.of(), 90, 0, true);
						}
					}
					return 1;
				})))));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			me = null;
			age = chase = -1;
			DEAD.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(Essai::tick);
	}

	private static void say(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.AQUA));
	}

	private static void start(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		me = player.getUUID();
		x0 = player.getX();
		z0 = player.getZ();
		age = 0;
		chase = -1;
		BountyConfig config = BountyConfig.get();
		// Mêmes relevés que sur un vrai serveur ; seule la protection après une mort est raccourcie.
		config.restDays = 1 / 1440.0;
		FakeBank.MONEY.put(player.getScoreboardName(), 50_000L);
		for (Bot bot : BOTS) {
			FakeBank.MONEY.put(bot.name, 1_000_000L);
			if (server.getPlayerList().getPlayer(bot.id()) == null) {
				GameProfile profile = new GameProfile(bot.id(), bot.name);
				ServerPlayer fake = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
				Connection connection = new Connection(PacketFlow.SERVERBOUND);
				new FakeChannel(connection);
				server.getPlayerList().placeNewPlayer(connection, fake, CommonListenerCookie.createInitial(profile, false));
			}
			ServerPlayer fake = server.getPlayerList().getPlayer(bot.id());
			ready(fake);
			home(fake, bot);
		}
		for (var item : List.of(Items.DIAMOND_SWORD, Items.BOW, Items.COOKED_BEEF)) {
			if (!player.getInventory().contains(new ItemStack(item))) {
				player.getInventory().add(new ItemStack(item, item == Items.COOKED_BEEF ? 32 : 1));
			}
		}
		if (!player.getInventory().contains(new ItemStack(Items.ARROW))) {
			player.getInventory().add(new ItemStack(Items.ARROW, 64));
		}
		say(player, "Essai prêt. /primes : le menu. /essai aller Lyra : te rapprocher d'une cible. /essai traque : devenir la cible.");
	}

	private static void ready(ServerPlayer fake) {
		fake.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		fake.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
	}

	private static void home(ServerPlayer fake, Bot bot) {
		double x = x0 + Math.cos(bot.heading) * bot.away, z = z0 + Math.sin(bot.heading) * bot.away;
		if (bot.world.equals("minecraft:overworld")) {
			place(fake, x, z);
			return;
		}
		// Pas de sol sûr dans l'espace ni dans le Nether : une petite plateforme.
		var level = fake.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(bot.world)));
		BlockPos floor = BlockPos.containing(x, bot.world.startsWith("spacecraft") ? 1200 : 70, z);
		spot(level, floor);
		fake.teleportTo(level, floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5, Set.of(), 0, 0, true);
		// Sans vrai client pour le dire, il resterait invincible après le changement de monde.
		fake.hasChangedDimension();
		ready(fake);
	}

	private static void spot(ServerLevel level, BlockPos floor) {
		for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-4, 0, -4), floor.offset(4, 4, 4))) {
			level.setBlockAndUpdate(pos, (pos.getY() == floor.getY() ? Blocks.SMOOTH_STONE : Blocks.AIR).defaultBlockState());
		}
	}

	private static void place(ServerPlayer player, double x, double z) {
		if (player.level().dimension() != Level.OVERWORLD) {
			player.teleportTo(player.level().getServer().overworld(), x, 300, z, Set.of(), 0, 0, true);
		}
		var level = player.level();
		level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
		player.teleportTo(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)), z);
	}

	private static void hunted(MinecraftServer server) {
		if (me == null) {
			return;
		}
		// La suite se fait au tour suivant : l'argent ne se lit pas pendant une autre commande.
		chase = 0;
	}

	private static void act(MinecraftServer server, String who, Act act, UUID subject, long amount) {
		ServerPlayer fake = server.getPlayerList().getPlayerByName(who);
		if (fake == null || subject == null) {
			return;
		}
		try {
			var handle = Class.forName("fr.spacebounty.BountyService").getDeclaredMethod("handle", ServerPlayer.class, Do.class);
			handle.setAccessible(true);
			handle.invoke(null, fake, new Do(act, subject, amount));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static UUID bountyOn(MinecraftServer server, UUID target) {
		try {
			Class<?> type = Class.forName("fr.spacebounty.BountyBook");
			var get = type.getDeclaredMethod("get", MinecraftServer.class);
			var list = type.getDeclaredField("bounties");
			get.setAccessible(true);
			list.setAccessible(true);
			for (Object o : (List<?>) list.get(get.invoke(null, server))) {
				fr.spacebounty.Bounty b = (fr.spacebounty.Bounty) o;
				if (b.target().id().equals(target)) {
					return b.id();
				}
			}
			return null;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void tick(MinecraftServer server) {
		if (me == null) {
			// La partie ouverte exprès pour l'essai démarre toute seule.
			if (Boolean.getBoolean("spacebounty.essai") && server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().stream().filter(p -> p.connection.hasClientLoaded() && p.tickCount > 40).findFirst().ifPresent(Essai::start);
			}
			return;
		}
		age++;
		ServerPlayer player = server.getPlayerList().getPlayer(me);
		for (int i = 0; i < BOTS.size(); i++) {
			Bot bot = BOTS.get(i);
			ServerPlayer fake = server.getPlayerList().getPlayer(bot.id());
			if (fake == null) {
				continue;
			}
			if (!fake.isAlive()) {
				if (DEAD.merge(bot.name, 1, Integer::sum) > 100) {
					DEAD.remove(bot.name);
					ServerPlayer back = server.getPlayerList().respawn(fake, false, Entity.RemovalReason.KILLED);
					ready(back);
					home(back, bot);
				}
				continue;
			}
			Vec3 before = fake.position();
			fake.doTick();
			if (!bot.world.equals("minecraft:overworld")) {
				// Il reste en place, et seul un joueur peut le blesser.
				fake.setPos(before);
				fake.clearFire();
				if (fake.getLastHurtByMob() == null) {
					fake.setHealth(fake.getMaxHealth());
				}
			}
			fake.getFoodData().setFoodLevel(20);
			if (bot.speed > 0) {
				double turn = bot.heading + age / 20.0 * bot.speed / bot.away;
				move(fake, x0 + Math.cos(turn) * bot.away, z0 + Math.sin(turn) * bot.away);
			}
			// Chacun a une prime, reposée toute seule après une mort.
			if (bot.prize > 0 && age % 100 == 20 + i * 10 && bountyOn(server, bot.id()) == null) {
				act(server, BOTS.get((i + 1) % BOTS.size()).name, Act.POST, bot.id(), bot.prize);
			}
		}
		ServerPlayer rex = server.getPlayerList().getPlayerByName("Rex");
		if (chase >= 0 && player != null && rex != null && rex.isAlive() && player.level() == rex.level()) {
			chase++;
			if (chase == 1) {
				// Nova paie, Rex vient.
				act(server, "Nova", Act.POST, me, 5000);
			}
			if (chase == 10) {
				place(rex, player.getX() + 300, player.getZ());
				act(server, "Rex", Act.ACCEPT, bountyOn(server, me), 0);
			}
			double dx = player.getX() - rex.getX(), dz = player.getZ() - rex.getZ(), d = Math.hypot(dx, dz);
			if (chase > 160 && d > 12) {
				move(rex, rex.getX() + dx / d * 0.6, rex.getZ() + dz / d * 0.6);
			}
		}
	}

	private static void move(ServerPlayer fake, double x, double z) {
		var level = fake.level();
		if (!level.hasChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)) {
			level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
		}
		float yaw = (float) Math.toDegrees(Math.atan2(-(x - fake.getX()), z - fake.getZ()));
		fake.snapTo(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)), z, yaw, 0);
		fake.setYHeadRot(yaw);
		level.getChunkSource().move(fake);
	}
}
