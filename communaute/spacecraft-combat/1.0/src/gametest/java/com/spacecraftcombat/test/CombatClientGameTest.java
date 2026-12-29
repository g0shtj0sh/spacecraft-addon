package com.spacecraftcombat.test;

import com.spacecraft.content.block.multicell.AutoOrientation;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.client.CombatClientState;
import com.spacecraftcombat.client.CombatKeys;
import com.spacecraftcombat.client.CombatScreen;
import com.spacecraftcombat.client.hud.CombatHud;
import com.spacecraftcombat.client.render.ShotRenderer;
import com.spacecraftcombat.client.sound.CombatSounds;
import com.spacecraftcombat.content.CombatBlock;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.net.CommandPayload.Op;
import com.spacecraftcombat.net.HudPayload;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.lwjgl.glfw.GLFW;

/** Vrai client connecté à un serveur dédié : rendu des blocs, scène de visée du § 11, tirs et terminal, avec captures. */
public class CombatClientGameTest implements FabricClientGameTest {
	private static final int Y = 40;
	private static final int HUD_LAG = 10;
	private static final double HEADING = Math.toRadians(5.74);
	private static final double EYE = Y + 2.4675;
	private static Rig fighter;
	private static Rig target;

	private static void check(boolean condition, String what) {
		if (!condition) {
			throw new AssertionError(what);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(level -> IMAGES.incrementAndGet());
		context.runOnClient(minecraft -> {
			minecraft.options.renderDistance().set(14);
			minecraft.getLanguageManager().setSelected("fr_fr");
			minecraft.options.languageCode = "fr_fr";
			minecraft.reloadResourcePacks();
		});
		context.getInput().resizeWindow(1600, 900);
		context.waitTicks(20);
		context.waitFor(minecraft -> minecraft.gui.overlay() == null, 2400);
		Properties properties = new Properties();
		// COMBAT_PART : 1 (visée, tir, écrans) ou 2 (projectiles, explosions, sons), pour lancer les deux moitiés en même temps ; tout sinon.
		String part = System.getenv("COMBAT_PART");
		properties.setProperty("server-port", "2".equals(part) ? "25582" : "25581");
		properties.setProperty("view-distance", "14");
		properties.setProperty("simulation-distance", "14");
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				server.runOnServer(s -> Rig.settings());
				for (String command : new String[] {"time set noon", "weather clear", "gamerule advance_time false", "gamerule spawn_mobs false", "gamemode creative @a"}) {
					server.runCommand(command);
				}
				if (!"2".equals(part)) {
					gallery(context, server, connection);
					arena(server);
					aiming(context, server, connection);
					bench(context, server);
					firing(context, server);
					screens(context, server);
					blockScreens(context, server);
				}
				if ("2".equals(part)) {
					arena(server);
					server.runOnServer(s -> target.part("shield", ShieldGeneratorBlockEntity.class).setEnabled(false));
					server.runCommand("gamemode creative @a");
					context.waitTicks(40);
				}
				if (!"1".equals(part)) {
					realBlasts(context, server);
					projectiles(context, server);
					sounds(context, server);
					walls(context, server);
				}
			}
		}
	}

	private static void view(TestDedicatedServerContext server, double x, double y, double z, double yaw, double pitch) {
		server.runCommand(String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
	}

	/** Les 25 blocs de l'addon, posés face au joueur. */
	private static void gallery(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode spectator @a");
		view(server, 14, -56, 14, 180, 12);
		context.waitTicks(60);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			int i = 0;
			for (Map.Entry<String, CombatBlock> entry : CombatContent.blocks().entrySet()) {
				boolean device = entry.getValue().role() == CombatBlock.Role.DEVICE;
				BlockState state = entry.getValue().mainState(AutoOrientation.of(device ? Direction.SOUTH : Direction.EAST, Direction.UP));
				BlockPos main = new BlockPos(i % 6 * 6, -60 + i / 6 * 4, -i / 6 * 2);
				level.setBlock(main, state, 2);
				for (MultiCellBlock.Cell cell : entry.getValue().secondaryCells(state, main)) {
					level.setBlock(cell.pos(), cell.state(), 2);
				}
				i++;
			}
		});
		context.waitTicks(20);
		context.takeScreenshot("01_galerie");
		view(server, 7, -59, 7, 180, 0);
		context.waitTicks(10);
		context.takeScreenshot("02_galerie_gauche");
		view(server, 25, -59, 7, 180, 0);
		context.waitTicks(10);
		context.takeScreenshot("03_galerie_droite");
		rightClick(context, server);
		placeGenerator(context, server);
	}

	/** Le générateur créatif posé à la main, au sol, marche tout de suite. */
	private static void placeGenerator(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("item replace entity @a weapon.mainhand with spacecraft_combat:creative_generator");
		view(server, 40.5, -60, 20.5, 180, 40);
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(20);
		BlockPos at = server.computeOnServer(s -> BlockPos.betweenClosedStream(new BlockPos(34, -61, 12), new BlockPos(46, -57, 22))
			.filter(pos -> s.overworld().getBlockEntity(pos) instanceof com.spacecraftcombat.power.CreativeGeneratorBlockEntity block && block.isWorking())
			.map(BlockPos::immutable).findFirst().orElse(null));
		check(at != null, "générateur créatif posé et en marche");
		context.takeScreenshot("12_generateur_creatif");
		server.runCommand("item replace entity @a weapon.mainhand with air");
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(com.spacecraft.client.logic.BlockConfigScreen.class);
		context.waitTicks(12);
		context.takeScreenshot("12_generateur_creatif_ecran");
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	/** Cible à 200 m, à ce décalage latéral de l'axe de la croix, à la hauteur de l'œil ou de la bouche. */
	private static void place(String gun, boolean eye, double heading, double lateral, double speed) {
		Vec3 muzzle = fighter.muzzle(gun);
		double y = eye ? EYE : muzzle.y;
		// Plan de la cible perpendiculaire à sa direction initiale, comme dans la maquette.
		Vector3d ahead = new Vector3d(-Math.sin(heading), 0, -Math.cos(heading)).mul(200);
		Vector3d right = new Vector3d(Math.cos(heading), 0, -Math.sin(heading));
		target.ship.teleportPose(new Vector3d(muzzle.x, y, muzzle.z).add(ahead).add(new Vector3d(right).mul(lateral)), new Quaterniond());
		target.ship.setVelocity(new Vector3d(right).mul(speed));
	}

	/** Chasseur et cible du § 11, dans des chunks forcés. */
	private static void arena(TestDedicatedServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (int z = 0; z >= -14; z--) {
				for (int x = -2; x <= 3; x++) {
					level.setChunkForced(x, z, true);
				}
			}
			fighter = new Rig.Plan().window(new BlockPos(0, 1, -2), new BlockPos(6, 5, -2)).reserve(3).at("seat", ModBlocks.COCKPIT, Direction.NORTH, new BlockPos(3, 1, 2))
				.at("ion", CombatContent.block("ion_cannon"), Direction.NORTH, new BlockPos(3, -2, 1))
				.at("plasma", CombatContent.block("medium_plasma"), Direction.NORTH, new BlockPos(3, -4, 1))
				.batteries(2).device(CombatContent.CREATIVE_GENERATOR).add("shield", ModBlocks.SHIELD_GENERATOR, Direction.NORTH).device("targeting_computer_basic")
				.device("targeting_computer_advanced").device("targeting_computer_military").device(CombatContent.DISTRIBUTOR)
				.device(CombatContent.RELAY).add("turret", CombatContent.block(CombatContent.ANTI_EMP), Direction.UP).spawn(level, new BlockPos(0, Y, 0));
			ShipBlockStorage hull = new ShipBlockStorage();
			for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 11, 3, 5)) {
				hull.setBlockState(pos, ModBlocks.HEAVY_ARMOR_BLOCK.defaultBlockState());
			}
			hull.setBlockState(new BlockPos(5, 4, 3), ModBlocks.SHIELD_GENERATOR.defaultBlockState());
			hull.setBlockState(new BlockPos(6, 4, 3), ModBlocks.BATTERY.defaultBlockState());
			target = new Rig(null, level, hull, Map.of("shield", new BlockPos(5, 4, 3), "battery", new BlockPos(6, 4, 3)), new BlockPos(-20, Y, -200));
			target.part("shield", ShieldGeneratorBlockEntity.class).setEnabled(true);
			fighter.part("shield", ShieldGeneratorBlockEntity.class).setEnabled(true);
		});
	}

	private static void aiming(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a minecraft:resistance infinite 4 true");
		view(server, 3.5, Y + 4, 4, 180, 0);
		context.waitTicks(40);
		context.waitTicks(60);
		server.runOnServer(s -> {
			var player = s.getPlayerList().getPlayers().getFirst();
			fighter.ship.setOwner(player.getUUID(), player.getScoreboardName());
			for (String name : fighter.parts.keySet()) {
				fighter.part(name).setPlacer(player.getUUID());
			}
			fighter.arm("ion").combat$core().setGroups(1);
			fighter.arm("plasma").combat$core().setGroups(2);
			fighter.domain().prefs().track(0);
			InteractionResult seated = fighter.ship.trySeat(player, fighter.parts.get("seat"));
			check(seated == InteractionResult.SUCCESS, "pilote assis : " + seated);
			place("ion", true, 0, 0, 0);
		});
		context.waitFor(minecraft -> CombatClientState.seated(), 100);
		context.waitTicks(20);
		context.takeScreenshot("04_poste");
		String[] computers = {"targeting_computer_basic", "targeting_computer_advanced", "targeting_computer_military"};
		for (int i = 0; i < 3; i++) {
			int model = i;
			server.runOnServer(s -> {
				place("ion", true, 0, 0, 0);
				fighter.domain().prefs().computer(fighter.part(computers[model]).blockId());
				fighter.domain().changed();
			});
			context.waitTicks(20);
			context.getInput().pressKey(keyMapping("designate"));
			context.waitTicks(6);
			if (context.computeOnClient(minecraft -> CombatClientState.hud().target()) == null) {
				context.takeScreenshot("echec_designation");
				String client = context.computeOnClient(minecraft -> "ordinateur " + CombatClientState.hud().computer() + ", caméra " + minecraft.gameRenderer.mainCamera().position() + " vers " + minecraft.gameRenderer.mainCamera().forwardVector());
				SpaceCraftCombat.LOGGER.info("[viseur] raté : {}, cible {}", client, server.<String, RuntimeException>computeOnServer(s -> {
					var session = com.spacecraft.seat.SeatSession.of(s.getPlayerList().getPlayers().getFirst());
					return target.ship.getWorldBounds() + ", retirée " + target.ship.isRemoved() + ", ordinateur " + fighter.domain().computer() + ", session " + session;
				}));
			}
			check(context.computeOnClient(minecraft -> CombatClientState.hud().target()) != null, computers[model] + " : cible non désignée");
			server.runOnServer(s -> {
				target.part("shield", ShieldGeneratorBlockEntity.class).setCharge(0.6);
				place("ion", false, HEADING, -(HUD_LAG - 2.5) * 2, 40);
			});
			context.waitTicks(HUD_LAG);
			context.takeScreenshot("05_viseur_" + (i + 1) + "_" + computers[i].substring(19));
			HudPayload hud = context.computeOnClient(minecraft -> CombatClientState.hud());
			int markers = context.computeOnClient(minecraft -> CombatHud.markersDrawn);
			SpaceCraftCombat.LOGGER.info("[viseur] {} : distance {}, vitesse {}, bouclier {}, repères {} (dessinés {})", computers[i],
				hud.target() == null ? null : hud.target().distance(), hud.target() == null ? null : hud.target().velocity(),
				hud.target() == null ? null : hud.target().shield(), hud.markers(), markers);
			check(hud.markers().size() == model, computers[i] + " : " + hud.markers().size() + " avances");
		}
		context.getInput().pressKey(keyMapping("axes"));
		context.waitTicks(6);
		context.takeScreenshot("06_axes");
		server.runOnServer(s -> place("ion", false, 0, 0, 0));
		context.waitTicks(16);
		context.takeScreenshot("06_axes_touche");
		check(context.computeOnClient(minecraft -> CombatClientState.hud().arms().stream().anyMatch(HudPayload.Arm::hit)), "axe sur un vaisseau : touche");
		context.getInput().pressKey(keyMapping("release"));
		context.waitTicks(6);
		context.getInput().pressKey(keyMapping("markers"));
		context.waitTicks(4);
		context.takeScreenshot("06_message_avance");
		check(context.computeOnClient(minecraft -> (CombatClientState.hud().groups().flags() & com.spacecraftcombat.control.ShipPrefs.MARKERS) != 0), "avances gardées");
		context.getInput().pressKey(keyMapping("axes"));
	}

	private static net.minecraft.client.KeyMapping keyMapping(String name) {
		return net.minecraft.client.KeyMapping.get("key.spacecraft_combat." + name);
	}

	private static void firing(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runOnServer(s -> {
			target.part("shield", ShieldGeneratorBlockEntity.class).setEnabled(false);
			// Cible dans l'axe, à 60 blocs.
			Vec3 seat = fighter.ship.gridContext().toWorld(Vec3.atCenterOf(fighter.parts.get("ion")));
			target.ship.teleportPose(new Vector3d(seat.x + 2, seat.y, seat.z - 60), new Quaterniond());
			target.ship.setVelocity(new Vector3d());
			fighter.domain().prefs().toggle(fighter.domain().prefs().active() == 3 ? 5 : 1);
		});
		context.waitTicks(10);
		long before = server.computeOnServer(s -> fighter.shots().departures());
		context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(14);
		context.takeScreenshot("07_tir");
		context.waitTicks(3);
		context.takeScreenshot("07_tir_2");
		context.waitTicks(40);
		context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(20);
		long fired = server.computeOnServer(s -> fighter.shots().departures()) - before;
		long failures = server.computeOnServer(s -> fighter.shots().failures());
		int seen = context.computeOnClient(minecraft -> ShotRenderer.shotsSeen), impacts = context.computeOnClient(minecraft -> ShotRenderer.impactsSeen);
		SpaceCraftCombat.LOGGER.info("[tir] départs {}, vus {}, impacts vus {}, échecs {}", fired, seen, impacts, failures);
		context.takeScreenshot("08_apres_tir");
		check(fired >= 8 && seen >= fired && impacts > 0 && failures == 0, "tirs " + fired + ", vus " + seen + ", impacts " + impacts + ", échecs " + failures);
		long quiet = server.computeOnServer(s -> fighter.shots().departures());
		context.waitTicks(20);
		check(server.computeOnServer(s -> fighter.shots().departures()) == quiet, "le tir s'arrête quand on relâche");
	}

	/** T57 : même scène, tirs réels. L'ionique à 5,7° touche, le plasma à 5,7° rate, le plasma à 15,5° touche. */
	private static void bench(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runOnServer(s -> {
			target.part("shield", ShieldGeneratorBlockEntity.class).setCharge(0);
			target.part("shield", ShieldGeneratorBlockEntity.class).setEnabled(false);
		});
		shoot(context, server, "ion", 5.7, true);
		shoot(context, server, "plasma", 5.7, false);
		shoot(context, server, "plasma", 15.5, true);
	}

	private static double hull() {
		double sum = 0;
		for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 11, 3, 5)) {
			sum += target.lost(pos, ModBlocks.HEAVY_ARMOR_BLOCK);
		}
		return sum;
	}

	private static void shoot(ClientGameTestContext context, TestDedicatedServerContext server, String gun, double heading, boolean hit) {
		double[] before = new double[1];
		server.runOnServer(s -> {
			// Le tireur garde son cap : c'est la scène entière qui tourne autour de lui.
			place(gun, false, Math.toRadians(heading), 0, 40);
			before[0] = hull();
			fighter.launch(gun);
		});
		context.waitTicks(40);
		double lost = server.computeOnServer(s -> {
			target.ship.setVelocity(new Vector3d());
			return hull() - before[0];
		});
		SpaceCraftCombat.LOGGER.info("[banc] {} à {}° : {} PV", gun, heading, lost);
		check(lost > 0 == hit, gun + " à " + heading + "° : " + lost + " PV");
	}

	private static void screens(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runOnServer(s -> {
			fighter.hurt("plasma", fighter.maxIntegrity("plasma") * 0.5);
			fighter.hurt("shield", fighter.maxIntegrity("shield") * 0.3);
			com.spacecraftcombat.module.ModuleState.of(fighter.part("turret")).hitByEmp(200, 1);
		});
		server.runOnServer(s -> {
			fighter.domain().prefs().select(1);
			fighter.domain().prefs().track(0);
		});
		for (int group : new int[] {1, 0}) {
			context.getInput().pressKey(keyMapping("weapon_next"));
			context.waitTicks(15);
			server.runOnServer(s -> {
				var prefs = fighter.domain().prefs();
				check(prefs.active() == 1 << group && prefs.tracked() == group, "touche arme suivante : groupe " + group + ", actifs " + prefs.active());
			});
			if (group == 1) {
				context.takeScreenshot("09_arme_suivante");
			}
		}
		context.getInput().pressKey(keyMapping("terminal"));
		context.waitForScreen(CombatScreen.class);
		for (int page = 0; page < 3; page++) {
			int shown = page;
			context.runOnClient(minecraft -> CombatScreen.open(shown));
			context.waitTicks(25);
			context.takeScreenshot("09_terminal_" + (page + 1));
		}
		context.setScreen(() -> null);
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.waitTicks(10);
		context.takeScreenshot("10_exterieur");
		context.getInput().pressKey(options -> options.keyTogglePerspective);
		context.getInput().pressKey(options -> options.keyTogglePerspective);
	}

	/** Un vrai clic droit, main vide, ouvre l'écran d'un bloc de l'addon. */
	private static void rightClick(ClientGameTestContext context, TestDedicatedServerContext server) {
		int i = java.util.List.copyOf(CombatContent.blocks().keySet()).indexOf(CombatContent.RELAY);
		server.runCommand("gamemode creative @a");
		server.runOnServer(s -> fly(s.getPlayerList().getPlayers().getFirst()));
		view(server, i % 6 * 6 + 0.5, -60 + i / 6 * 4 + 0.5 - 1.62, -i / 6 * 2 + 3, 180, 0);
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(com.spacecraft.client.logic.BlockConfigScreen.class);
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	private static void fly(net.minecraft.server.level.ServerPlayer player) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
	}

	private static final String[] BLASTS = {"light_missile", "artillery", "standard_missile", "heavy_missile", "torpedo"};

	/** Vrais tirs explosifs sur un vaisseau qui dérive : une explosion par tir, accrochée au vaisseau. */
	private static void realBlasts(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("gamemode spectator @a");
		view(server, 22, Y + 12, -78, 140, 15);
		int seen = context.computeOnClient(minecraft -> ShotRenderer.blastsSeen), aboard = context.computeOnClient(minecraft -> ShotRenderer.blastsAboard);
		Rig[] battery = new Rig[1];
		server.runOnServer(s -> {
			Rig.Plan plan = new Rig.Plan();
			for (String id : BLASTS) {
				plan.add(id, Rig.weaponBlock(id), Direction.NORTH);
			}
			battery[0] = plan.spawn(s.overworld(), new BlockPos(0, Y + 20, -40));
		});
		context.waitTicks(40);
		for (String id : BLASTS) {
			server.runOnServer(s -> {
				Vec3 muzzle = battery[0].muzzle(id);
				target.ship.teleportPose(new Vector3d(muzzle.x, muzzle.y, muzzle.z - 60), new Quaterniond());
				target.ship.setVelocity(new Vector3d(4, 0, 0));
				battery[0].launch(id);
			});
			int before = context.computeOnClient(minecraft -> ShotRenderer.blastsSeen);
			for (int i = 0; i < 40 && context.computeOnClient(minecraft -> ShotRenderer.blastsSeen) == before; i++) {
				context.waitTicks(1);
			}
			context.waitTicks(4);
			context.takeScreenshot("13_vrai_tir_" + id);
			context.waitTicks(20);
		}
		int blasts = context.computeOnClient(minecraft -> ShotRenderer.blastsSeen) - seen, riding = context.computeOnClient(minecraft -> ShotRenderer.blastsAboard) - aboard;
		SpaceCraftCombat.LOGGER.info("[explosion] vues {}, accrochées {}", blasts, riding);
		java.util.Map<String, Integer> heard = played(context);
		for (String id : BLASTS) {
			check(heard.getOrDefault(id, 0) >= 1 && heard.getOrDefault("blast_" + id, 0) >= 1, "son manquant pour " + id + " : " + heard);
		}
		check(blasts == BLASTS.length && riding == BLASTS.length, "explosions " + blasts + ", accrochées " + riding);
	}

	private static java.util.Map<String, Integer> played(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new java.util.TreeMap<>(CombatSounds.PLAYED));
	}

	/** Chaque son se lance, puis un vrai railgun monte en charge sur un vaisseau en mouvement, tire, et se tait quand on lâche. */
	private static void sounds(ClientGameTestContext context, TestDedicatedServerContext server) {
		view(server, 40, Y + 22, 40, 180, 0);
		context.waitTicks(20);
		context.runOnClient(minecraft -> {
			ShotRenderer.clear();
			CombatSounds.clear();
			CombatSounds.PLAYED.clear();
		});
		java.util.List<String> names = new java.util.ArrayList<>(com.spacecraftcombat.data.Catalog.WEAPON_IDS);
		names.addAll(java.util.List.of("interceptor", "intercepted", "railgun_charge_1", "railgun_charge_2", "railgun_charge_3", "railgun_charge_4"));
		for (String id : BLASTS) {
			names.add("blast_" + id);
		}
		Vec3 at = new Vec3(40, Y + 24, 30);
		for (int i = 0; i < names.size(); i++) {
			String name = names.get(i);
			int weapon = com.spacecraftcombat.data.Catalog.WEAPON_IDS.indexOf(name.replace("blast_", "").replaceAll("_charge_.", ""));
			var kind = name.startsWith("blast_") ? com.spacecraftcombat.net.EffectsPayload.Kind.IMPACT : name.contains("_charge_") ? com.spacecraftcombat.net.EffectsPayload.Kind.HOLD
				: name.equals("interceptor") ? com.spacecraftcombat.net.EffectsPayload.Kind.INTERCEPTOR : name.equals("intercepted") ? com.spacecraftcombat.net.EffectsPayload.Kind.INTERCEPTED
				: name.endsWith("laser") ? com.spacecraftcombat.net.EffectsPayload.Kind.BEAM : com.spacecraftcombat.net.EffectsPayload.Kind.SHOT;
			int step = name.contains("_charge_") ? name.charAt(name.length() - 1) - '1' : 0;
			announce(context, java.util.List.of(new com.spacecraftcombat.net.EffectsPayload.Effect(kind, weapon, -1, 32L * (30000 + i), 0, step, at, new Vec3(0, 0, -20),
				kind == com.spacecraftcombat.net.EffectsPayload.Kind.IMPACT ? 2 : 100)));
			context.waitTicks(4);
		}
		java.util.Map<String, Integer> heard = played(context);
		java.util.List<String> silent = names.stream().filter(name -> heard.getOrDefault(name, 0) != 1).toList();
		SpaceCraftCombat.LOGGER.info("[son] lancés {} sur {}, muets {}", heard.size(), names.size(), silent);
		check(silent.isEmpty() && names.size() == 31, "sons muets " + silent);

		// Salve de 40 armes identiques au même tick, puis hors de portée.
		java.util.List<com.spacecraftcombat.net.EffectsPayload.Effect> salvo = new java.util.ArrayList<>();
		for (int i = 0; i < 40; i++) {
			salvo.add(new com.spacecraftcombat.net.EffectsPayload.Effect(com.spacecraftcombat.net.EffectsPayload.Kind.SHOT, 0, -1, 32L * (31000 + i), 0, 0, at, new Vec3(0, 0, -20), 100));
		}
		salvo.add(new com.spacecraftcombat.net.EffectsPayload.Effect(com.spacecraftcombat.net.EffectsPayload.Kind.SHOT, 1, -1, 32L * 32000, 0, 0, at.add(0, 0, -200), new Vec3(0, 0, -20), 100));
		announce(context, salvo);
		java.util.Map<String, Integer> after = played(context);
		check(after.get("gatling") == 4 && after.get("ion_cannon") == 1, "salve " + after);

		Rig[] rail = new Rig[1];
		server.runOnServer(s -> rail[0] = new Rig.Plan().weapon("gun", "railgun").batteries(1).spawn(s.overworld(), new BlockPos(30, Y + 20, 20)));
		context.waitTicks(30);
		context.runOnClient(minecraft -> CombatSounds.PLAYED.clear());
		server.runOnServer(s -> {
			rail[0].load("gun", 8);
			rail[0].arm("gun").combat$core().cycle().restore(rail[0].arm("gun").combat$core().def().spec().energyPerShotKj(), 0, Long.MIN_VALUE);
			rail[0].ship.setVelocity(new Vector3d(8, 0, 0));
			rail[0].continuous("gun", true);
		});
		for (int i = 0; i < 80 && played(context).getOrDefault("railgun", 0) == 0; i++) {
			context.waitTicks(1);
		}
		java.util.Map<String, Integer> shot = played(context);
		Vec3 start = context.computeOnClient(minecraft -> CombatSounds.lastPosition());
		context.waitTicks(20);
		Vec3 end = context.computeOnClient(minecraft -> CombatSounds.lastPosition());
		SpaceCraftCombat.LOGGER.info("[son] railgun {}, la voix avance de {} m en 1 s", shot, end.x - start.x);
		check(shot.equals(java.util.Map.of("railgun_charge_1", 1, "railgun_charge_2", 1, "railgun_charge_3", 1, "railgun_charge_4", 1, "railgun", 1)), "charge du railgun " + shot);
		check(end.x - start.x > 4, "le son ne suit pas le vaisseau : " + start + " " + end);

		context.runOnClient(minecraft -> CombatSounds.PLAYED.clear());
		server.runOnServer(s -> rail[0].arm("gun").combat$core().cycle().restore(rail[0].arm("gun").combat$core().def().spec().energyPerShotKj(), 0, Long.MIN_VALUE));
		for (int i = 0; i < 80 && played(context).getOrDefault("railgun_charge_2", 0) == 0; i++) {
			context.waitTicks(1);
		}
		server.runOnServer(s -> rail[0].continuous("gun", false));
		context.waitTicks(50);
		java.util.Map<String, Integer> released = played(context);
		SpaceCraftCombat.LOGGER.info("[son] railgun relâché {}", released);
		check(released.equals(java.util.Map.of("railgun_charge_1", 1, "railgun_charge_2", 1)), "charge relâchée " + released);
		server.runOnServer(s -> rail[0].remove());
	}

	/** Un tir d'essai, puis {volume, étouffé} de sa voix. */
	private static float[] through(ClientGameTestContext context, Vec3 at) {
		context.waitTicks(6);
		context.runOnClient(minecraft -> CombatSounds.clear());
		announce(context, java.util.List.of(effect(com.spacecraftcombat.net.EffectsPayload.Kind.SHOT, "railgun", 32L * WALL_SHOT.incrementAndGet(), at, new Vec3(0, 0.1, 0), 100)));
		return context.computeOnClient(minecraft -> new float[] {CombatSounds.lastVolume(), CombatSounds.lastMuffled() ? 1 : 0});
	}

	private static final java.util.concurrent.atomic.AtomicLong WALL_SHOT = new java.util.concurrent.atomic.AtomicLong(50000);

	/** Murs du monde et d'un vaisseau, vitre, ouverture, pièce fermée, mur posé pendant le son, et coût du calcul. */
	private static void walls(ClientGameTestContext context, TestDedicatedServerContext server) {
		int y = 200;
		Vec3 at = new Vec3(40.5, y + 1.6, 20.5);
		server.runCommand("fill 28 " + (y - 1) + " 38 52 " + (y - 1) + " 42 minecraft:stone");
		view(server, 40.5, y, 40.5, 180, 0);
		context.waitTicks(30);
		java.util.Map<String, float[]> got = new java.util.LinkedHashMap<>();
		String wall = "fill 28 " + (y - 10) + " %d 52 " + (y + 12) + " %d minecraft:%s";
		got.put("rien", through(context, at));
		server.runCommand(wall.formatted(30, 30, "glass"));
		got.put("vitre", through(context, at));
		server.runCommand(wall.formatted(30, 30, "stone"));
		got.put("1 mur", through(context, at));
		server.runCommand(wall.formatted(28, 30, "stone"));
		got.put("3 murs", through(context, at));
		server.runCommand("fill 39 " + y + " 28 41 " + (y + 2) + " 30 minecraft:air");
		got.put("3 murs ouverts", through(context, at));
		server.runCommand(wall.formatted(26, 32, "stone"));
		server.runCommand(wall.formatted(21, 25, "stone"));
		got.put("12 murs", through(context, at));
		server.runCommand(wall.formatted(21, 32, "air"));
		server.runCommand("setblock 40 " + (y + 1) + " 30 minecraft:stone");
		got.put("un seul bloc", through(context, at));
		server.runCommand("setblock 40 " + (y + 1) + " 30 minecraft:air");
		server.runCommand("fill 37 " + (y - 1) + " 37 43 " + (y + 4) + " 43 minecraft:stone hollow");
		got.put("dans une pièce", through(context, at));
		server.runCommand("fill 37 " + y + " 37 43 " + (y + 4) + " 43 minecraft:air");
		Rig[] ship = new Rig[1];
		server.runOnServer(s -> {
			ShipBlockStorage hull = new ShipBlockStorage();
			for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 14, 14, 1)) {
				hull.setBlockState(pos, ModBlocks.HEAVY_ARMOR_BLOCK.defaultBlockState());
			}
			ship[0] = new Rig(null, s.overworld(), hull, Map.of(), new BlockPos(33, y - 6, 29));
		});
		context.waitTicks(30);
		got.put("coque de 2 blocs", through(context, at));
		server.runOnServer(s -> ship[0].remove());
		context.waitTicks(20);
		// Mur posé pendant l'explosion d'une torpille.
		context.runOnClient(minecraft -> CombatSounds.clear());
		announce(context, java.util.List.of(effect(com.spacecraftcombat.net.EffectsPayload.Kind.IMPACT, "torpedo", 1, at, new Vec3(0, 0, 1), 4)));
		float before = context.computeOnClient(minecraft -> CombatSounds.lastVolume());
		server.runCommand(wall.formatted(28, 30, "stone"));
		context.waitTicks(25);
		float later = context.computeOnClient(minecraft -> CombatSounds.lastVolume());
		double cost = context.computeOnClient(minecraft -> {
			Vec3 ear = minecraft.getSoundManager().getListenerTransform().position();
			long start = System.nanoTime();
			for (int i = 0; i < 2000; i++) {
				com.spacecraftcombat.client.sound.Walls.between(minecraft.level, ear, ear.add(i % 40 - 20, 5, -140));
			}
			return (System.nanoTime() - start) / 2.0E6;
		});
		server.runCommand(wall.formatted(28, 30, "air"));
		StringBuilder line = new StringBuilder();
		got.forEach((name, v) -> line.append(name).append(' ').append(Math.round(v[0] * 100)).append(v[1] > 0 ? " % étouffé, " : " %, "));
		SpaceCraftCombat.LOGGER.info("[son] murs : {} mur posé pendant le son {} -> {}, calcul à 140 m {} µs", line, before, later, cost);
		wall(got, "rien", 1, 1, false);
		wall(got, "vitre", 0.75, 0.85, false);
		wall(got, "1 mur", 0.9, 1, true);
		wall(got, "3 murs", 0.42, 0.52, true);
		check(got.get("3 murs ouverts")[0] > got.get("3 murs")[0] * 1.2 || got.get("3 murs ouverts")[1] == 0, "une ouverture ne laisse rien passer");
		wall(got, "12 murs", 0, 0.04, true);
		wall(got, "un seul bloc", 0.85, 1, false);
		wall(got, "dans une pièce", 0.9, 1, true);
		wall(got, "coque de 2 blocs", 0.62, 0.75, true);
		check(before > 0.95 && later < 0.45, "mur posé pendant le son : " + before + " -> " + later);
		check(cost < 200, "calcul des murs trop lent : " + cost + " µs");
	}

	private static void wall(java.util.Map<String, float[]> got, String name, double least, double most, boolean muffled) {
		float[] v = got.get(name);
		check(v[0] >= least - 0.001 && v[0] <= most + 0.001 && v[1] > 0 == muffled, "mur « " + name + " » : " + v[0] + (v[1] > 0 ? " étouffé" : ""));
	}

	private static void announce(ClientGameTestContext context, java.util.List<com.spacecraftcombat.net.EffectsPayload.Effect> effects) {
		context.runOnClient(minecraft -> ShotRenderer.accept(new com.spacecraftcombat.net.EffectsPayload(effects)));
	}

	private static com.spacecraftcombat.net.EffectsPayload.Effect effect(com.spacecraftcombat.net.EffectsPayload.Kind kind, String weapon, long id, Vec3 at, Vec3 way, float range) {
		return new com.spacecraftcombat.net.EffectsPayload.Effect(kind, com.spacecraftcombat.data.Catalog.WEAPON_IDS.indexOf(weapon), -1, id, 0, 0, at, way, range);
	}

	/** Chaque projectile de près puis à 150 m, les cinq explosions pas à pas, et la fluidité en charge. */
	private static void projectiles(ClientGameTestContext context, TestDedicatedServerContext server) {
		var shot = com.spacecraftcombat.net.EffectsPayload.Kind.SHOT;
		var hit = com.spacecraftcombat.net.EffectsPayload.Kind.IMPACT;
		view(server, 300, 30, 300, 180, 0);
		context.waitTicks(80);
		context.runOnClient(minecraft -> {
			ShotRenderer.clear();
		});
		java.util.List<com.spacecraftcombat.net.EffectsPayload.Effect> shots = new java.util.ArrayList<>();
		int i = 0;
		for (String id : com.spacecraftcombat.data.Catalog.WEAPON_IDS) {
			if (!id.endsWith("laser")) {
				shots.add(effect(shot, id, 1000 + i, new Vec3(300 - 8 + i % 5 * 4, 31.62 + 4.5 - i / 5 * 3, 290), new Vec3(-0.012, 0.002, 0.008), 1000));
				i++;
			}
		}
		shots.add(new com.spacecraftcombat.net.EffectsPayload.Effect(com.spacecraftcombat.net.EffectsPayload.Kind.INTERCEPTOR, -1, -1, 1900, 0, 0,
			new Vec3(300 - 8 + i % 5 * 4, 31.62 + 4.5 - i / 5 * 3, 290), new Vec3(-0.012, 0.002, 0.008), 1000));
		announce(context, shots);
		context.waitTicks(10);
		context.takeScreenshot("14_projectiles_pres");
		view(server, 300, 30, 440, 180, 0);
		context.waitTicks(20);
		context.runOnClient(minecraft -> ShotRenderer.clear());
		java.util.List<com.spacecraftcombat.net.EffectsPayload.Effect> far = new java.util.ArrayList<>();
		for (int j = 0; j < shots.size(); j++) {
			var near = shots.get(j);
			far.add(new com.spacecraftcombat.net.EffectsPayload.Effect(near.kind(), near.weapon(), -1, near.id(), 0, 0, new Vec3(300 - 48 + j % 5 * 24, 31.62 + 34 - j / 5 * 16, 290),
				new Vec3(0.001, 0, 0.01), 1000));
		}
		announce(context, far);
		context.waitTicks(5);
		context.takeScreenshot("14_projectiles_150m");
		context.runOnClient(minecraft -> ShotRenderer.clear());
		// Mur touché de face : les missiles viennent du côté du joueur.
		view(server, 300, 30, 300, 160, 5);
		context.waitTicks(20);
		server.runCommand("fill 268 14 270 332 45 270 minecraft:gray_concrete");
		context.waitTicks(20);
		shots.clear();
		for (int j = 0; j < BLASTS.length; j++) {
			Vec3 at = new Vec3(289 + j % 3 * 11, 36 - j / 3 * 11, 271);
			shots.add(effect(shot, BLASTS[j], 2000 + j, at, new Vec3(0, 0, -0.01), 1000));
			shots.add(effect(hit, BLASTS[j], 2000 + j, at, Vec3.ZERO, new float[] {1.5F, 2, 2.5F, 3.5F, 4}[j]));
		}
		announce(context, shots);
		int shown = 0;
		for (int tick : new int[] {1, 3, 7, 12, 18, 27, 44}) {
			context.waitTicks(tick - shown);
			shown = tick;
			context.takeScreenshot(String.format("15_explosion_%02d", tick));
		}
		double[] empty = pace(context);
		for (int round = 0; round < 2; round++) {
			shots.clear();
			java.util.List<String> guns = com.spacecraftcombat.data.Catalog.WEAPON_IDS.stream().filter(id -> !id.endsWith("laser")).toList();
			for (int j = 0; j < 200; j++) {
				shots.add(effect(shot, guns.get(j % guns.size()), 3000 + round * 1000 + j, new Vec3(280 + j % 20 * 2, 18 + j / 20 * 2.5, 280 - round * 3), new Vec3(0, 0, 0.01), 1000));
			}
			for (int j = 0; j < 10; j++) {
				shots.add(effect(hit, "torpedo", 9000 + round * 100 + j, new Vec3(280 + j * 4, 22 + round * 12, 271), Vec3.ZERO, 4));
			}
			announce(context, shots);
		}
		context.waitTicks(6);
		context.takeScreenshot("16_charge");
		double[] loaded = pace(context);
		SpaceCraftCombat.LOGGER.info("[fluidité] vide {} ms par image ; 400 tirs et 20 torpilles {} ms par image, dont {} ms de calcul de l'addon", empty[0], loaded[0], loaded[1]);
		check(loaded[1] < 8, "calcul des effets : " + loaded[1] + " ms par image");
		context.runOnClient(minecraft -> {
			ShotRenderer.clear();
		});
	}

	/** Durée moyenne d'une image et part de l'addon, en millisecondes, sur 20 ticks. */
	private static double[] pace(ClientGameTestContext context) {
		long[] start = context.computeOnClient(minecraft -> new long[] {IMAGES.get(), System.nanoTime(), ShotRenderer.nanos, ShotRenderer.frames});
		context.waitTicks(20);
		long[] end = context.computeOnClient(minecraft -> new long[] {IMAGES.get(), System.nanoTime(), ShotRenderer.nanos, ShotRenderer.frames});
		return new double[] {(end[1] - start[1]) / 1e6 / Math.max(1, end[0] - start[0]), (end[2] - start[2]) / 1e6 / Math.max(1, end[3] - start[3])};
	}

	private static final java.util.concurrent.atomic.AtomicLong IMAGES = new java.util.concurrent.atomic.AtomicLong();

	/** Écran de réglage de chaque sorte de bloc, à bord, page par page. */
	private static void blockScreens(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("gamemode creative @a");
		context.getInput().holdKeyFor(options -> options.keyShift, 5);
		context.waitTicks(10);
		Map<String, Integer> pages = new java.util.LinkedHashMap<>();
		pages.put("ion", 3);
		pages.put(CombatContent.DISTRIBUTOR, 3);
		pages.put(CombatContent.RELAY, 1);
		pages.put("turret", 1);
		pages.put("targeting_computer_military", 1);
		server.runOnServer(s -> fighter.part(CombatContent.DISTRIBUTOR, com.spacecraftcombat.control.DeviceBlockEntity.class).setProfile(1));
		pages.forEach((name, count) -> {
			server.runOnServer(s -> {
				var player = s.getPlayerList().getPlayers().getFirst();
				fly(player);
				Vec3 at = fighter.ship.gridContext().toWorld(Vec3.atCenterOf(fighter.parts.get(name)));
				player.teleportTo(at.x, at.y, at.z + 1);
				check(com.spacecraft.logic.config.BlockConfigService.open(player, fighter.ship.gridContext(), fighter.parts.get(name)), name + " : écran refusé");
			});
			context.waitForScreen(com.spacecraft.client.logic.BlockConfigScreen.class);
			for (int page = 1; page <= count; page++) {
				context.getInput().setCursorPos(5, 5);
				context.waitTicks(12);
				context.takeScreenshot("11_bloc_" + name + "_" + page);
				if (page < count) {
					double[] next = context.computeOnClient(minecraft -> {
						double scale = minecraft.getWindow().getGuiScale();
						return new double[] {((minecraft.getWindow().getGuiScaledWidth() - 236) / 2 + 236 - 8 - 5) * scale,
							((minecraft.getWindow().getGuiScaledHeight() - 232) / 2 + 157 + 3) * scale};
					});
					context.getInput().setCursorPos(next[0], next[1]);
					context.waitTicks(2);
					context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
				}
			}
			context.setScreen(() -> null);
			context.waitTicks(5);
		});
	}
}
