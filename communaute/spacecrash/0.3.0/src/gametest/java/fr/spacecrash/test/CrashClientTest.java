package fr.spacecrash.test;

import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import fr.spacecrash.SpaceCrash;
import fr.spacecrash.WreckSites;
import fr.spacecrash.wreck.WreckPlacer;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

public final class CrashClientTest implements FabricClientGameTest {
	private static final ResourceKey<Level> SPACE = ResourceKey.create(Registries.DIMENSION, Identifier.parse("spacecraft:space"));
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext given) {
		context = given;
		context.getInput().resizeWindow(1280, 720);
		if ("multi".equals(System.getenv("CRASH_TEST"))) {
			multiplayer();
			return;
		}
		if ("photo".equals(System.getenv("CRASH_TEST"))) {
			photos();
			return;
		}
		try (TestSingleplayerContext single = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> { s.setSeed("spacecrash"); s.setAllowCommands(true); }).create()) {
			world = single;
			command("gamemode creative @a");
			command("time set noon");
			command("gamerule doDaylightCycle false");
			command("gamerule doWeatherCycle false");
			context.waitTicks(100);

			earth("freighter", 0, 60, 7);
			earth("shuttle", 90, 60, 11);
			earth("fighter", -90, 60, 3);
			earth("pod", 180, 60, 21);
			earth("miner", -180, 60, 22);
			earth("outpost", 270, 60, 23);
			naturalEarth();
			space("station", 0, 5);
			space("freighter", 120, 9);
			space("debris", -120, 2);
			space("probe", 240, 24);
			space("corvette", -240, 25);
			naturalSpace();
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("SpaceCrash : " + String.join(" | ", failures));
		}
	}

	/** Un vrai serveur dédié et un joueur connecté : tout doit marcher comme en solo. */
	private void multiplayer() {
		// Le propriétaire a accepté l'EULA de Mojang pour ce serveur de test local (et seulement pour lui).
		try {
			java.nio.file.Files.writeString(java.nio.file.Path.of("eula.txt"), "eula=true\n");
		} catch (java.io.IOException failure) {
			throw new RuntimeException(failure);
		}
		try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				server.runCommand("op @a");
				server.runCommand("gamemode creative @a");
				server.runCommand("time set noon");
				server.runCommand("tp @a 0 140 0");
				connection.waitForChunksRender();
				context.waitTicks(40);
				WreckPlacer.Result result = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 40);
					return WreckSites.spawn(level, "corvette", new BlockPos(0, top, 40), false, RandomSource.create(77));
				});
				System.out.println("CRASH multi pose : " + result);
				check(result.placed(), "multi : épave pas posée sur le serveur (" + result.reason() + ")");
				context.waitTicks(40);
				connection.waitForClientboundPackets();
				// Le joueur voit-il les blocs abîmés du serveur ?
				int[] seen = context.computeOnClient(mc -> {
					int stages = 0, total = 0;
					BlockPos at = result.at();
					for (BlockPos pos : BlockPos.betweenClosed(at.offset(-24, -14, -24), at.offset(24, 14, 24))) {
						BlockState state = mc.level.getBlockState(pos);
						if (BuildStage.isConstructible(state)) {
							total++;
							if (BuildStage.of(state) != BuildStage.COMPLETE) {
								stages++;
							}
						}
					}
					return new int[] {total, stages};
				});
				System.out.println("CRASH multi vu par le joueur : blocs=" + seen[0] + " abîmés=" + seen[1]);
				check(seen[0] > 50 && seen[1] > 0, "multi : le joueur ne voit pas l'épave (" + seen[0] + " blocs)");
				BlockPos at = result.at();
				server.runCommand("tp @a " + (at.getX() + 14) + " " + (at.getY() + 12) + " " + (at.getZ() - 16) + " 41 30");
				context.waitTicks(60);
				context.takeScreenshot("multi-corvette");

				// La commande et le clic, envoyés par le joueur comme un vrai joueur.
				context.runOnClient(mc -> mc.player.connection.sendCommand("spacecrash locate"));
				context.waitTicks(20);
				WreckSites.Site site = server.computeOnServer(s -> {
					for (int cx = 3; cx < 40; cx++) {
						WreckSites.Site found = WreckSites.site(s.overworld(), false, cx, 4);
						if (found != null) {
							return found;
						}
					}
					return null;
				});
				String click = server.computeOnServer(s -> SpaceCrash.teleportCommand(s.overworld(), false, s.getPlayerList().getPlayers().getFirst(), site));
				context.runOnClient(mc -> mc.player.connection.sendCommand(click.substring(1)));
				boolean done = false;
				for (int i = 0; i < 20 && !done; i++) {
					context.waitTicks(20);
					done = server.computeOnServer(s -> WreckSites.visited(s.overworld(), site));
				}
				System.out.println("CRASH multi naturelle " + site + " visitée=" + done);
				check(done, "multi : l'épave naturelle n'apparaît pas");
				context.waitTicks(60);
				context.takeScreenshot("multi-naturelle-" + site.kind());
			}
		}
		if (!failures.isEmpty()) {
			throw new AssertionError("SpaceCrash multi : " + String.join(" | ", failures));
		}
	}

	/** Les 8 images de présentation. */
	private void photos() {
		context.getInput().resizeWindow(1920, 1080);
		try (TestSingleplayerContext single = context.worldBuilder().setUseConsistentSettings(false)
				.adjustSettings(s -> { s.setSeed("spacecrash"); s.setAllowCommands(true); }).create()) {
			world = single;
			command("gamerule sendCommandFeedback false");
			command("gamerule logAdminCommands false");
			command("gamerule doDaylightCycle false");
			command("gamerule doWeatherCycle false");
			command("time set 1000");
			command("gamemode creative @a");
			context.waitTicks(80);
			BlockPos cargo = photoEarth("freighter", 0, 41, "01-terre-cargo-casse");
			photoEarth("shuttle", 160, 11, "02-terre-navette-cratere");
			photoEarth("outpost", 320, 23, "03-terre-avant-poste");
			photoEarth("miner", 480, 22, "04-terre-foreuse");
			photoSpace("station", 0, 5, "05-espace-station");
			photoSpace("corvette", 160, 25, "06-espace-corvette");
			photoSpace("freighter", 320, 9, "07-espace-cargo-derive");
			loot(cargo);
		}
	}

	private BlockPos photoEarth(String kind, int x, long seed, String name) {
		command("gamemode creative @a");
		command("tp @a " + x + " 160 0");
		context.waitTicks(60);
		WreckPlacer.Result result = world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, 30);
			return WreckSites.spawn(level, kind, new BlockPos(x, top, 30), false, RandomSource.create(seed));
		});
		System.out.println("CRASH photo " + kind + " : " + result);
		BlockPos at = result.at();
		command("gamemode spectator @a");
		command("tp @a " + (at.getX() + 12) + " " + (at.getY() + 13) + " " + (at.getZ() - 14) + " 41 38");
		context.waitTicks(90);
		shot(name);
		return at;
	}

	private void photoSpace(String kind, int x, long seed, String name) {
		command("gamemode spectator @a");
		command("execute in spacecraft:space run tp @a " + x + " 200 -40");
		context.waitTicks(60);
		WreckPlacer.Result result = world.getServer().computeOnServer(server ->
			WreckSites.spawn(server.getLevel(SPACE), kind, new BlockPos(x, 200, 0), true, RandomSource.create(seed)));
		System.out.println("CRASH photo " + kind + " : " + result);
		BlockPos at = result.at();
		command("execute in spacecraft:space run tp @a " + (at.getX() + 13) + " " + (at.getY() + 8) + " " + (at.getZ() - 20) + " 33 17");
		context.waitTicks(80);
		shot(name);
	}

	private void shot(String name) {
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.waitTicks(3);
		context.takeScreenshot(name);
	}

	/** Un conteneur ouvert, plein de butin. */
	private void loot(BlockPos near) {
		command("gamemode creative @a");
		command("execute in minecraft:overworld run tp @a " + near.getX() + " " + (near.getY() + 30) + " " + near.getZ());
		context.waitTicks(60);
		BlockPos found = world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			for (BlockPos pos : BlockPos.betweenClosed(near.offset(-30, -16, -30), near.offset(30, 16, 30))) {
				if (level.getBlockEntity(pos) instanceof Container container && container.getContainerSize() > 9 && !container.isEmpty()) {
					return pos.immutable();
				}
			}
			return null;
		});
		if (found == null) {
			return;
		}
		world.getServer().runOnServer(server -> {
			var player = server.getPlayerList().getPlayers().getFirst();
			player.teleportTo(found.getX() + 0.5, found.getY() + 1, found.getZ() + 0.5);
			if (server.overworld().getBlockEntity(found) instanceof net.minecraft.world.MenuProvider menu) {
				player.openMenu(menu);
			}
		});
		context.waitTicks(30);
		shot("08-butin-conteneur");
	}

	private void earth(String kind, int x, int z, long seed) {
		ServerLevelRef ref = new ServerLevelRef(Level.OVERWORLD);
		command("tp @a " + x + " 120 " + (z - 34));
		context.waitTicks(60);
		WreckPlacer.Result result = world.getServer().computeOnServer(server -> {
			ServerLevel level = ref.level(server);
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			return WreckSites.spawn(level, kind, new BlockPos(x, top, z), false, RandomSource.create(seed));
		});
		System.out.println("CRASH terre " + kind + " : " + result);
		check(result.placed(), kind + " sur Terre pas posé : " + result.reason());
		if (!result.placed()) {
			return;
		}
		inspect(ref, result.at(), kind + " (Terre)");
		BlockPos at = result.at();
		command("gamemode spectator @a");
		command("tp @a " + (at.getX() + 0.5) + " " + (at.getY() + 22) + " " + (at.getZ() - 30) + " 0 32");
		context.waitTicks(80);
		context.takeScreenshot("terre-" + kind);
		command("tp @a " + (at.getX() + 24) + " " + (at.getY() + 16) + " " + (at.getZ() + 0.5) + " 90 30");
		context.waitTicks(40);
		context.takeScreenshot("terre-" + kind + "-cote");
		command("gamemode creative @a");
	}

	private void space(String kind, int x, long seed) {
		ServerLevelRef ref = new ServerLevelRef(SPACE);
		command("execute in spacecraft:space run tp @a " + x + " 200 -40");
		context.waitTicks(80);
		WreckPlacer.Result result = world.getServer().computeOnServer(server ->
			WreckSites.spawn(ref.level(server), kind, new BlockPos(x, 200, 0), true, RandomSource.create(seed)));
		System.out.println("CRASH espace " + kind + " : " + result);
		check(result.placed(), kind + " dans l'espace pas posé : " + result.reason());
		if (!result.placed()) {
			return;
		}
		inspect(ref, result.at(), kind + " (espace)");
		BlockPos at = result.at();
		command("execute in spacecraft:space run tp @a " + (at.getX() + 0.5) + " " + (at.getY() + 8) + " " + (at.getZ() - 34) + " 0 12");
		context.waitTicks(60);
		context.takeScreenshot("espace-" + kind);
	}

	/** Compte les blocs abîmés, vérifie leur usure et le butin des conteneurs. */
	private void inspect(ServerLevelRef ref, BlockPos center, String name) {
		int[] counts = world.getServer().computeOnServer(server -> {
			ServerLevel level = ref.level(server);
			int damaged = 0, frames = 0, worn = 0, full = 0, empty = 0, total = 0;
			for (BlockPos pos : BlockPos.betweenClosed(center.offset(-30, -18, -30), center.offset(30, 18, 30))) {
				BlockState state = level.getBlockState(pos);
				if (!BuildStage.isConstructible(state)) {
					continue;
				}
				total++;
				BuildStage stage = BuildStage.of(state);
				if (stage == BuildStage.DAMAGED) {
					damaged++;
				} else if (stage == BuildStage.FRAME) {
					frames++;
				}
				if (stage != BuildStage.COMPLETE) {
					ConstructionDefinition def = ConstructionDefinitions.get(state);
					ConstructionState read = ConstructionService.read(StaticGridManager.get(level).contextAt(pos), pos);
					if (def != null && read != null && read.integrity() < def.maxIntegrity() - 0.01F) {
						worn++;
					}
				}
				BlockEntity blockEntity = level.getBlockEntity(pos);
				if (blockEntity instanceof Container container) {
					if (container.isEmpty()) {
						empty++;
					} else {
						full++;
					}
				}
			}
			return new int[] {total, damaged, frames, worn, full, empty};
		});
		System.out.println("CRASH " + name + " : blocs=" + counts[0] + " endommagés=" + counts[1] + " carcasses=" + counts[2]
			+ " usés=" + counts[3] + " conteneurs pleins=" + counts[4] + " vides=" + counts[5]);
		check(counts[0] > 20, name + " : trop peu de blocs (" + counts[0] + ")");
		check(counts[1] + counts[2] > 0, name + " : aucun bloc abîmé");
		check(counts[3] > 0, name + " : l'usure n'est pas enregistrée");
		if (!name.startsWith("debris")) {
			check(counts[4] > 0, name + " : aucun conteneur avec du butin");
		}
	}

	/** Une épave naturelle : on s'approche d'une case qui en a une et on attend. */
	private void naturalEarth() {
		natural(new ServerLevelRef(Level.OVERWORLD), false, "tp @a ");
	}

	private void naturalSpace() {
		natural(new ServerLevelRef(SPACE), true, "execute in spacecraft:space run tp @a ");
	}

	private void natural(ServerLevelRef ref, boolean space, String teleport) {
		WreckSites.Site site = world.getServer().computeOnServer(server -> {
			ServerLevel level = ref.level(server);
			for (int cx = 3; cx < 40; cx++) {
				WreckSites.Site found = WreckSites.site(level, space, cx, 2);
				if (found != null) {
					return found;
				}
			}
			return null;
		});
		check(site != null, "aucune case avec épave trouvée (" + (space ? "espace" : "Terre") + ")");
		if (site == null) {
			return;
		}
		int y = space ? 300 : 135;
		command(teleport + site.x() + " " + y + " " + (site.z() - 300) + " 0 0");
		context.waitTicks(40);
		// Comme un clic sur les coordonnées de /spacecrash locate.
		context.runOnClient(mc -> mc.player.connection.sendCommand("spacecrash locate"));
		context.waitTicks(10);
		context.takeScreenshot((space ? "espace" : "terre") + "-locate");
		String click = world.getServer().computeOnServer(server -> SpaceCrash.teleportCommand(ref.level(server), space,
			server.getPlayerList().getPlayers().getFirst(), site));
		System.out.println("CRASH clic : " + click);
		context.runOnClient(mc -> mc.player.connection.sendCommand(click.substring(1)));
		context.waitTicks(20);
		double away = world.getServer().computeOnServer(server -> {
			var player = server.getPlayerList().getPlayers().getFirst();
			return Math.hypot(player.getX() - site.x(), player.getZ() - site.z());
		});
		check(Math.abs(away - 40) < 3, "le clic ne téléporte pas près de l'épave (" + (int) away + " blocs)");
		boolean done = false;
		for (int i = 0; i < 20 && !done; i++) {
			context.waitTicks(20);
			done = world.getServer().computeOnServer(server -> WreckSites.visited(ref.level(server), site));
		}
		System.out.println("CRASH naturelle " + (space ? "espace " : "Terre ") + site + " visitée=" + done);
		if (done) {
			int filled = world.getServer().computeOnServer(server -> {
				ServerLevel level = ref.level(server);
				int count = 0;
				for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(site.x() - 40, level.getMinY() + 1, site.z() - 40), new BlockPos(site.x() + 40, level.getMinY() + 1, site.z() + 40))) {
					for (int h = space ? 200 : 40; h < (space ? 400 : 160); h++) {
						if (level.getBlockEntity(new BlockPos(pos.getX(), h, pos.getZ())) instanceof Container container && !container.isEmpty()) {
							count++;
						}
					}
				}
				return count;
			});
			System.out.println("CRASH naturelle conteneurs pleins=" + filled);
			check(filled > 0 || site.kind().equals("debris"), "l'épave naturelle " + site.kind() + " n'a pas de butin");
		}
		check(done, "l'épave naturelle " + site.kind() + " n'est pas apparue (" + (space ? "espace" : "Terre") + ")");
		command("gamemode spectator @a");
		context.waitTicks(60);
		context.takeScreenshot((space ? "espace" : "terre") + "-naturelle-" + site.kind());
		command("gamemode creative @a");
	}

	private record ServerLevelRef(ResourceKey<Level> key) {
		ServerLevel level(MinecraftServer server) {
			return server.getLevel(key);
		}
	}

	private void command(String command) {
		world.getServer().runCommand(command);
	}

	private void check(boolean ok, String failure) {
		if (!ok) {
			failures.add(failure);
			System.out.println("CRASH ECHEC " + failure);
		}
	}
}
