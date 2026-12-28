package fr.spacebounty.test;

import fr.spacebounty.BountyPayloads.Act;
import fr.spacebounty.SpaceBounty;
import fr.spacebounty.client.BountyScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * Le tournage de la vidéo : FILM=1, 2 ou 3 pour chaque partie, FILM_STEP=n pour ne garder qu'une image sur n.
 * FILM_SHOTS=ab ne garde que les plans a et b : l'outil de capture remplit la mémoire après 600 images environ.
 */
final class Film {
	private static final double FPS = 30;
	private final BountyClientTest test;
	private final ClientGameTestContext context;
	private final String part = System.getenv("FILM");
	/** Tous les plans voulus sont tournés. */
	private static final class Cut extends RuntimeException {
	}

	private final String shots = System.getenv().getOrDefault("FILM_SHOTS", "abcdefgh");
	private final int step = Integer.parseInt(System.getenv().getOrDefault("FILM_STEP", "1"));
	private final List<String> rows = new ArrayList<>();
	private final Map<String, UUID> cast = new LinkedHashMap<>();
	private TestSingleplayerContext world;
	private String scene = "";
	private int number, total, length;
	private double mouseX = -1, mouseY = -1;
	private volatile long clock = 5_000_000_000_000L;
	private int x0, z0;
	private UUID self;
	private String name;

	Film(BountyClientTest test) {
		this.test = test;
		context = test.context;
	}

	void run() {
		try (TestSingleplayerContext single = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setSeed("spacebounty");
			s.setAllowCommands(true);
		}).create()) {
			world = test.world = single;
			self = test.server();
			name = test.me(ServerPlayer::getScoreboardName);
			context.runOnClient(mc -> {
				mc.getLanguageManager().setSelected("fr_fr");
				mc.options.languageCode = "fr_fr";
				mc.options.autoJump().set(true);
				mc.options.renderDistance().set(9);
			});
			var reload = context.computeOnClient(mc -> mc.reloadResourcePacks());
			context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null, 1200);
			// Les animations du mod suivent le temps de la vidéo, pas celui de l'ordinateur. Le reste du jeu garde la vraie heure.
			var real = source();
			var walker = StackWalker.getInstance();
			context.runOnClient(mc -> Util.setTimeSource(() -> walker.walk(f -> f.limit(12).anyMatch(e -> e.getClassName().startsWith("fr.spacebounty.client"))) ? clock : real.getAsLong()));
			for (String rule : List.of("send_command_feedback false", "log_admin_commands false", "advance_time false", "advance_weather false", "spawn_mobs false", "show_advancement_messages false")) {
				command("gamerule " + rule);
			}
			command("time set 1500");
			command("gamemode survival @a");
			command("kill @e[type=!player]");
			meadow();
			FakeBank.MONEY.put(name, 64_250L);
			memory("début");
			try {
				switch (part) {
					case "1" -> menu();
					case "2" -> hunt();
					default -> rest();
				}
				fill();
			} catch (Cut done) {
				System.out.println("FILM plans " + shots + " finis");
			}
			memory("fin");
			context.runOnClient(mc -> Util.setTimeSource(real));
			Files.write(Path.of("cursor-" + part + ".csv"), rows);
			System.out.println("FILM " + total + " images, erreurs : " + test.failures);
			if (test.failures.isEmpty()) {
				// Rien à garder de ce monde : on sort sans l'enregistrer.
				System.out.flush();
				Runtime.getRuntime().halt(0);
			}
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
		System.out.println("FILM " + total + " images");
		if (!test.failures.isEmpty()) {
			throw new AssertionError("Film : " + String.join(" | ", test.failures));
		}
	}

	/** La vraie source : Util.timeSource() renvoie seulement vers celle qui est en place. */
	private static net.minecraft.util.TimeSource.NanoTimeSource source() {
		try {
			var field = Util.class.getDeclaredField("timeSource");
			field.setAccessible(true);
			return (net.minecraft.util.TimeSource.NanoTimeSource) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void memory(String when) {
		System.gc();
		Runtime r = Runtime.getRuntime();
		System.out.println("FILM mémoire " + when + " : " + (r.totalMemory() - r.freeMemory() >> 20) + " Mo");
	}

	// ---------- Partie 1 : le menu ----------

	private void menu() {
		join("Lyra", 0, 240, 1200);
		join("Orion", 300, 200, 8000);
		join("Vega", 400, -100, 45_000);
		join("Nova", -300, 100, 12_500);
		join("Atlas", -200, -200, 3300);
		join("Castor", 100, -300, 0);
		join("Rigel", 200, -300, 0);
		ready(0, 4);
		shot("a1");
		hold(20);
		context.getInput().pressKey(o -> o.keyChat);
		hold(8);
		for (char c : "/primes".toCharArray()) {
			context.getInput().typeChar(c);
			hold(4);
		}
		hold(14);
		context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		hold(14);
		shot("a2");
		mouseX = 900;
		mouseY = 700;
		hold(20);
		click("row:Nova", 18);
		hold(24);
		click("row:Orion", 12);
		hold(24);
		shot("a3");
		click("row:Vega", 16);
		hold(16);
		moveTo("stage", 18);
		context.getInput().holdMouse(0);
		double from = mouseX;
		for (int i = 0; i < 44; i++) {
			mouseX = from + Math.sin(i / 43.0 * Math.PI * 2) * 110;
			context.getInput().setCursorPos(mouseX, mouseY);
			frame(false);
		}
		context.getInput().releaseMouse(0);
		hold(10);
		shot("a4");
		click("sort", 20);
		hold(22);
		click("sort", 4);
		hold(12);
		search();
		for (char c : "ly".toCharArray()) {
			context.getInput().typeChar(c);
			hold(6);
		}
		hold(26);
		context.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
		hold(4);
		context.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
		hold(12);

		shot("b1");
		click("tab:post", 20);
		hold(16);
		click("row:Castor", 18);
		hold(12);
		click("plus1000", 18);
		hold(8);
		click("plus1000", 3);
		hold(20);
		shot("b2");
		hold(80);
		shot("b3");
		click("confirm", 18);
		hold(26);
		click("confirm", 3);
		hold(50);
		test.check(FakeBank.MONEY.get(name) == 62_250, "prime de la vidéo non payée : " + FakeBank.MONEY.get(name));
		shot("b4");
		moveTo("cancel", 18);
		hold(65);

		shot("c1");
		click("tab:list", 20);
		hold(12);
		click("row:Lyra", 18);
		hold(20);
		click("accept", 18);
		hold(45);
		test.check(test.hunted(cast.get("Lyra")), "Lyra non traquée dans la vidéo");
		shot("c2");
		hold(85);
	}

	// ---------- Partie 2 : la traque ----------

	private void hunt() {
		join("Lyra", 0, 330, 1200);
		join("Astra", 60, 60, 25_000);
		join("Ember", 90, 90, 5000);
		join("Rigel", -300, -300, 0);
		platform("Astra", "spacecraft:space", 1200);
		platform("Ember", "minecraft:the_nether", 70);
		ready(0, 2);
		take("Lyra");
		look(-35, 6);
		skip(40);
		shot("d1");
		turn(20, 4, 70);
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		skip(3);
		hold(50);
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		skip(3);
		shot("d2");
		turn(-50, 3, 40);
		turn(0, 3, 40);
		context.getInput().holdKey(o -> o.keyUp);
		hold(80);
		context.getInput().releaseKey(o -> o.keyUp);
		// Plus près : la cible est à 45 blocs, et le palet passe au vert.
		put(id(), x0, z0);
		look(0, 4);
		for (int i = 0; i < 15; i++) {
			put(cast.get("Lyra"), x0, z0 + 900);
			rescan();
			skip(25);
			put(cast.get("Lyra"), x0, z0 + 45);
			rescan();
			skip(25);
			var signal = tracker();
			if (signal.radius() == 150 && Math.hypot(signal.x() - x0, signal.z() - z0 - 10) < 120) {
				break;
			}
		}
		test.check(Math.hypot(tracker().x() - x0, tracker().z() - z0) < 150, "pas dans la zone : " + tracker());
		shot("d3");
		context.getInput().holdKey(o -> o.keyUp);
		hold(50);
		turn(35, 3, 25);
		turn(-20, 3, 40);
		context.getInput().releaseKey(o -> o.keyUp);
		hold(15);

		put(id(), x0, z0);
		test.act(test.server(), Act.ABANDON, bounty("Lyra"), 0);
		take("Astra");
		look(40, -8);
		skip(40);
		test.check(tracker().world().equals("space"), "palet pas dans l'espace : " + tracker());
		shot("e1");
		// Le palet alterne le relevé et les coordonnées toutes les 4 secondes : on filme surtout les coordonnées.
		while (clock / 1_000_000L % 100_000L / 1000F % 8 < 3) {
			clock += 100_000_000L;
		}
		turn(60, -14, 135);
		fill();
		world.getServer().runOnServer(s -> {
			ServerPlayer astra = s.getPlayerList().getPlayer(cast.get("Astra"));
			s.getPlayerList().getPlayer(id()).teleportTo(astra.level(), astra.getX() + 14, astra.getY() + 3, astra.getZ() + 9, Set.of(), 120, 12, true);
		});
		skip(80);
		shot("e2");
		turn(100, 8, 70);
		put(id(), x0, z0);
		skip(60);
		test.act(test.server(), Act.ABANDON, bounty("Astra"), 0);
		take("Ember");
		look(-40, 0);
		skip(40);
		shot("e3");
		turn(-20, 0, 108);
		fill();
		world.getServer().runOnServer(s -> s.getPlayerList().remove(s.getPlayerList().getPlayer(cast.get("Ember"))));
		skip(30);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		test.check(tracker().radius() == 0, "palet pas rouge : " + tracker());
		shot("e4");
		turn(10, 0, 80);
	}

	// ---------- Partie 3 : la cible, la mort, l'argent ----------

	private void rest() {
		join("Rigel", -300, -300, 0);
		join("Nova", 300, 300, 12_500);
		join("Lyra", 0, 400, 1200);
		test.act(cast.get("Rigel"), Act.POST, id(), 6000);
		ready(0, 2);
		give(Items.DIAMOND_SWORD, 0);
		context.waitTicks(10);
		shot("f1");
		hold(15);
		test.act(cast.get("Nova"), Act.ACCEPT, test.bounty(id()), 0);
		turn(25, 2, 85);
		skip(60);
		put(cast.get("Nova"), x0 - 5, z0 + 60);
		skip(22);
		shot("f2");
		for (int i = 0; i < 112; i++) {
			walk("Nova", x0 - 5 + i * 0.045, z0 + 60 - i * 0.48);
			look(i < 40 ? 25 - i * 0.6F : 1, 2);
			frame(false);
		}
		test.act(cast.get("Nova"), Act.ABANDON, test.bounty(id()), 0);
		put(cast.get("Nova"), x0 + 300, z0 + 300);
		put(cast.get("Lyra"), x0, z0 + 9);
		take("Lyra");
		give(Items.DIAMOND_SWORD, 0);
		look(0, 5);
		skip(200);
		shot("g1");
		hold(14);
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		context.getInput().holdKey(o -> o.keyUp);
		for (int i = 0; i < 90 && me(p -> p.distanceTo(p.level().getServer().getPlayerList().getPlayer(cast.get("Lyra")))) > 2.6; i++) {
			frame(false);
		}
		context.getInput().releaseKey(o -> o.keyUp);
		for (int i = 0; i < 8 && test.hunted(cast.get("Lyra")); i++) {
			context.getInput().pressMouse(0);
			hold(14);
		}
		test.check(!test.hunted(cast.get("Lyra")) && bounty("Lyra") != null, "Lyra ne meurt pas dans la vidéo");
		command("execute at " + name + " run tp @e[type=item,nbt={Item:{id:\"spacebounty:tag\"}}] ^0.5 ^0.4 ^2.4");
		shot("g2");
		for (int i = 0; i < 80; i++) {
			look(-Math.min(i, 30) * 0.3F, 5 + Math.min(i, 30) * 0.9F);
			frame(false);
		}
		fill();
		command("execute at " + name + " run tp @e[type=item,nbt={Item:{id:\"spacebounty:tag\"}}] ~ ~0.3 ~0.8");
		skip(6);
		for (int i = 0; i < 40 && test.count(id(), SpaceBounty.TAG) == 0; i++) {
			context.waitTicks(2);
		}
		test.check(test.count(id(), SpaceBounty.TAG) == 1, "plaque non ramassée dans la vidéo");
		select(SpaceBounty.TAG);
		look(0, 5);
		skip(12);
		shot("g3");
		turn(-15, 4, 75);
		shot("h1");
		context.getInput().pressMouse(1);
		mouseX = 900;
		mouseY = 700;
		hold(22);
		click("row:Lyra", 18);
		hold(16);
		moveTo("redeem", 18);
		hold(10);
		shot("h2");
		click("redeem", 1);
		hold(75);
		test.check(FakeBank.MONEY.get(name) == 65_330, "prime non touchée dans la vidéo : " + FakeBank.MONEY.get(name));
		test.respawn(cast.get("Lyra"));
		put(cast.get("Lyra"), x0 + 100, z0 + 100);
		shot("h3");
		click("tab:post", 16);
		hold(8);
		click("row:Lyra", 14);
		click("plus1000", 14);
		click("confirm", 14);
		hold(5);
		click("confirm", 2);
		hold(60);
	}

	// ---------- Images et souris ----------

	private void frame(boolean click) {
		tickFakes();
		if (shots.indexOf(scene.charAt(0)) >= 0 && (total % step == 0 || click)) {
			String file = part + scene + "-" + String.format("%04d", number);
			context.takeScreenshot(file);
			rows.add(file + "," + (int) mouseX + "," + (int) mouseY + "," + (click ? 1 : 0));
		}
		number++;
		length++;
		total++;
		clock += (long) (1e9 / FPS);
		context.runOnClient(mc -> mc.gui.toastManager().clear());
		context.waitTicks(1);
	}

	/** Un plan dure au moins le temps de lire sa légende. */
	private void shot(String next) {
		fill();
		if (next.charAt(0) > shots.charAt(shots.length() - 1)) {
			throw new Cut();
		}
		scene = next;
		length = 0;
	}

	private void fill() {
		while (!scene.isEmpty() && length < 108) {
			frame(false);
		}
	}

	private void hold(int count) {
		for (int i = 0; i < count; i++) {
			frame(false);
		}
	}

	/** Le temps passe sans être filmé. */
	private void skip(int ticks) {
		fill();
		mouseX = mouseY = -1;
		for (int i = 0; i < ticks; i++) {
			tickFakes();
			clock += 50_000_000L;
			context.waitTicks(1);
		}
	}

	private void moveTo(String key, int frames) {
		double[] at = context.computeOnClient(mc -> {
			int[] spot = mc.gui.screen() instanceof BountyScreen screen ? screen.find(key) : null;
			double scale = mc.getWindow().getGuiScale();
			return spot == null ? null : new double[] {spot[0] * scale, spot[1] * scale};
		});
		if (at == null) {
			test.failures.add("bouton absent dans la vidéo : " + key);
			return;
		}
		slide(at[0], at[1], frames);
	}

	private void slide(double x, double y, int frames) {
		double sx = mouseX < 0 ? 800 : mouseX, sy = mouseY < 0 ? 700 : mouseY;
		for (int i = 1; i <= frames; i++) {
			double t = i / (double) frames, e = t * t * (3 - 2 * t);
			mouseX = sx + (x - sx) * e;
			mouseY = sy + (y - sy) * e;
			context.getInput().setCursorPos(mouseX, mouseY);
			frame(false);
		}
	}

	private void click(String key, int frames) {
		moveTo(key, frames);
		context.getInput().pressMouse(0);
		frame(true);
	}

	private void search() {
		double[] at = context.computeOnClient(mc -> {
			for (var child : mc.gui.screen().children()) {
				if (child instanceof EditBox box && box.isVisible() && box.getX() < mc.getWindow().getGuiScaledWidth() / 2) {
					double scale = mc.getWindow().getGuiScale();
					return new double[] {(box.getX() + 40) * scale, (box.getY() + 5) * scale};
				}
			}
			return null;
		});
		slide(at[0], at[1], 18);
		context.getInput().pressMouse(0);
		frame(true);
	}

	private void look(float yaw, float pitch) {
		context.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
	}

	private void turn(float yaw, float pitch, int frames) {
		float[] from = context.computeOnClient(mc -> new float[] {mc.player.getYRot(), mc.player.getXRot()});
		for (int i = 1; i <= frames; i++) {
			float t = i / (float) frames, e = t * t * (3 - 2 * t);
			look(from[0] + (yaw - from[0]) * e, from[1] + (pitch - from[1]) * e);
			frame(false);
		}
	}

	// ---------- Décor et figurants ----------

	private void command(String line) {
		world.getServer().runCommand(line);
	}

	private UUID id() {
		return self;
	}

	private <T> T me(java.util.function.Function<ServerPlayer, T> question) {
		return test.me(question);
	}

	private UUID bounty(String name) {
		return test.bounty(cast.get(name));
	}

	private fr.spacebounty.Signal tracker() {
		return me(p -> BountyClientTest.find(p, SpaceBounty.TRACKER).getOrDefault(SpaceBounty.SIGNAL, fr.spacebounty.Signal.LOST));
	}

	/** Un coin de prairie plat, sans eau. */
	private void meadow() {
		int[] at = world.getServer().computeOnServer(s -> {
			ServerLevel level = s.overworld();
			var found = level.findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.PLAINS) || b.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS), new BlockPos(0, 80, 0), 3000, 64, 64);
			BlockPos center = found == null ? BlockPos.ZERO : found.getFirst();
			int[] best = {center.getX(), center.getZ()};
			double score = Double.MAX_VALUE;
			for (int i = -5; i <= 5; i++) {
				for (int j = -5; j <= 5; j++) {
					int x = center.getX() + i * 40, z = center.getZ() + j * 40, low = 999, high = -99, bad = 0;
					for (int k = 0; k <= 6; k++) {
						for (int side = -12; side <= 12; side += 6) {
							level.getChunk(x + side >> 4, z + k * 8 >> 4);
							int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + side, z + k * 8);
							low = Math.min(low, y);
							high = Math.max(high, y);
							bad += level.getFluidState(new BlockPos(x + side, y - 1, z + k * 8)).isEmpty() ? 0 : 5;
						}
					}
					if (high - low + bad < score) {
						score = high - low + bad;
						best = new int[] {x, z};
					}
				}
			}
			System.out.println("FILM décor " + best[0] + " " + best[1] + " dénivelé " + score);
			return best;
		});
		x0 = at[0];
		z0 = at[1];
		put(id(), x0, z0);
		context.waitTicks(20);
		settle();
	}

	/** Laisse le paysage se dessiner, sans exiger le dernier morceau. */
	private void settle() {
		int same = 0;
		boolean done = false;
		for (int i = 0; i < 40 && same < 3; i++) {
			context.waitTicks(10);
			done = context.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections());
			same = done ? same + 1 : 0;
		}
		System.out.println("FILM paysage " + (done ? "complet" : "presque complet"));
	}

	private void ready(float yaw, float pitch) {
		look(yaw, pitch);
		context.waitTicks(20);
		settle();
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
	}

	private void join(String name, int x, int z, long prize) {
		UUID id = UUID.nameUUIDFromBytes(("essai:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
		cast.put(name, id);
		FakeBank.MONEY.put(name, 1_000_000L);
		test.join(id, name);
		world.getServer().runOnServer(s -> {
			ServerPlayer fake = s.getPlayerList().getPlayer(id);
			fake.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			fake.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		});
		put(id, x0 + x, z0 + z);
		if (prize > 0) {
			// Le commanditaire est un autre figurant : la prime sur lui n'est jamais prise.
			UUID poster = cast.entrySet().stream().filter(e -> !e.getKey().equals(name)).map(Map.Entry::getValue).findFirst().orElse(null);
			if (poster == null) {
				poster = UUID.nameUUIDFromBytes("essai:Altair".getBytes(java.nio.charset.StandardCharsets.UTF_8));
				test.join(poster, "Altair");
				FakeBank.MONEY.put("Altair", 1_000_000L);
				put(poster, x0 - 400, z0 - 400);
				cast.put("Altair", poster);
			}
			test.act(poster, Act.POST, id, prize);
			test.check(test.bounty(id) != null, "prime absente : " + name);
		}
	}

	private void put(UUID who, double x, double z) {
		fill();
		world.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayer(who);
			ServerLevel level = s.overworld();
			level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
			player.teleportTo(level, x + 0.5, y, z + 0.5, Set.of(), who.equals(id()) ? player.getYRot() : 180, 0, true);
		});
	}

	private void platform(String name, String dimension, int y) {
		world.getServer().runOnServer(s -> {
			ServerPlayer fake = s.getPlayerList().getPlayer(cast.get(name));
			ServerLevel level = s.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dimension)));
			BlockPos floor = new BlockPos(x0 + 60, y, z0 + 60);
			for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-4, 0, -4), floor.offset(4, 4, 4))) {
				level.setBlockAndUpdate(pos, (pos.getY() == y ? Blocks.SMOOTH_STONE : Blocks.AIR).defaultBlockState());
			}
			fake.teleportTo(level, floor.getX() + 0.5, y + 1, floor.getZ() + 0.5, Set.of(), -50, 0, true);
			fake.hasChangedDimension();
		});
	}

	private void walk(String name, double x, double z) {
		world.getServer().runOnServer(s -> {
			ServerPlayer fake = s.getPlayerList().getPlayer(cast.get(name));
			int y = s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
			float yaw = (float) Math.toDegrees(Math.atan2(-(x - fake.getX()), z - fake.getZ()));
			fake.snapTo(x, y, z, yaw, 0);
			fake.setYHeadRot(yaw);
			s.overworld().getChunkSource().move(fake);
		});
	}

	/** Les faux joueurs n'ont pas de client pour vivre à leur place. */
	private void tickFakes() {
		world.getServer().runOnServer(s -> {
			for (UUID id : cast.values()) {
				ServerPlayer fake = s.getPlayerList().getPlayer(id);
				if (fake != null && fake.level().dimension() == Level.OVERWORLD) {
					fake.doTick();
				}
			}
		});
	}

	private void take(String name) {
		test.act(id(), Act.ACCEPT, bounty(name), 0);
		context.waitTicks(25);
		test.check(test.hunted(cast.get(name)), "traque refusée : " + name);
		select(SpaceBounty.TRACKER);
	}

	private void select(net.minecraft.world.item.Item item) {
		context.runOnClient(mc -> {
			for (int i = 0; i < 9; i++) {
				if (mc.player.getInventory().getItem(i).is(item)) {
					mc.player.getInventory().setSelectedSlot(i);
				}
			}
		});
	}

	private void give(net.minecraft.world.item.Item item, int slot) {
		world.getServer().runOnServer(s -> {
			var inventory = s.getPlayerList().getPlayer(id()).getInventory();
			ItemStack before = inventory.getItem(slot);
			if (!before.is(item)) {
				inventory.setItem(slot, new ItemStack(item));
				if (!before.isEmpty()) {
					inventory.add(before);
				}
			}
		});
		context.waitTicks(3);
	}

	/** Le prochain relevé, tout de suite : la vidéo n'attend pas deux minutes. */
	private void rescan() {
		world.getServer().runOnServer(s -> {
			try {
				var zones = Class.forName("fr.spacebounty.BountyService").getDeclaredField("ZONES");
				zones.setAccessible(true);
				for (Object zone : ((Map<?, ?>) zones.get(null)).values()) {
					var next = zone.getClass().getDeclaredField("next");
					next.setAccessible(true);
					next.setLong(zone, 0);
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}
}
