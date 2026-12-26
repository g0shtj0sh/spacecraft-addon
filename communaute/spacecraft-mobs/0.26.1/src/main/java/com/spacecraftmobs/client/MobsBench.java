package com.spacecraftmobs.client;

import com.spacecraftmobs.MobKind;
import com.spacecraftmobs.SpaceCraftMobs;
import com.spacecraftmobs.SpaceMob;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Test de FPS : /mobsbench. Les créatures n'existent que sur le client, rien n'est écrit dans le monde.
 * Chaque essai est comparé aux mesures sans mob faites juste avant et juste après.
 */
public final class MobsBench {
	private static final Logger LOGGER = LoggerFactory.getLogger("spacecraft_mobs/bench");
	private static final double SETTLE = 1.5, MEASURE = 4;
	private static final int MAX_WAIT = 20;

	private record Case(String name, MobKind[] kinds, int count, double distance) {}

	/** fps moyens et temps par image (ms) ; low = moyenne des 1 % d'images les plus lentes */
	record Stats(double fps, double ms, double low, int gameFps, double drawn) {}

	private static final Case[] CASES = {
			new Case("Mangeur x20", new MobKind[]{MobKind.MANGEUR_JEUNE}, 20, 12),
			new Case("Mangeur evolue x20", new MobKind[]{MobKind.MANGEUR_EVOLUE}, 20, 12),
			new Case("Maxi x1", new MobKind[]{MobKind.MANGEUR_MAXI}, 1, 110),
			new Case("Beant x1", new MobKind[]{MobKind.BEANT}, 1, 140),
			new Case("Beant x1 tout pres", new MobKind[]{MobKind.BEANT}, 1, 55),
			new Case("Trou noir x1", new MobKind[]{MobKind.TROU_NOIR}, 1, 140),
			new Case("Beant + trou noir", new MobKind[]{MobKind.BEANT, MobKind.TROU_NOIR}, 1, 140),
			new Case("Maxi + Beant + trou noir", new MobKind[]{MobKind.MANGEUR_MAXI, MobKind.BEANT, MobKind.TROU_NOIR}, 1, 140),
			new Case("Pallastre x1", new MobKind[]{MobKind.PALLASTRE}, 1, 5),
			new Case("Pallastre x10", new MobKind[]{MobKind.PALLASTRE}, 10, 14),
			new Case("Mangeur x1", new MobKind[]{MobKind.MANGEUR_JEUNE}, 1, 4),
	};

	private static final List<SpaceMob> MOBS = new ArrayList<>();
	private static final List<Stats> RESULTS = new ArrayList<>();
	private static long[] frames = new long[1 << 16];
	private static int frameCount;
	private static int phase = -1;
	private static long phaseStart;
	private static boolean restartPhase;
	private static int nextId = -730_000;
	private static ClientLevel level;
	private static Vec3 eye;
	private static float yaw;
	private static int oldLimit;
	private static boolean oldVsync;
	private static boolean oldPause;
	private static long blockedSince;
	private static final List<String> notes = new ArrayList<>();
	private static InactivityFpsLimit oldInactivity;

	private MobsBench() {}

	static void init() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
				ClientCommands.literal("mobsbench")
						.executes(context -> start())
						.then(ClientCommands.literal("stop").executes(context -> {
							if (phase >= 0)
								report(Minecraft.getInstance(), "Test arrêté.");
							return 1;
						}))));
		ClientTickEvents.END_CLIENT_TICK.register(MobsBench::tick);
		LevelRenderEvents.END_MAIN.register(context -> frame());
		// Jeu fermé pendant un test : on remet quand même les réglages du joueur.
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (phase >= 0) {
				report(mc, "Test arrêté.");
				mc.options.save();
			}
		});
	}

	private static int start() {
		Minecraft mc = Minecraft.getInstance();

		if (phase >= 0 || mc.player == null || mc.level == null)
			return 0;

		level = mc.level;
		eye = mc.player.getEyePosition();
		yaw = mc.player.getYRot();
		oldLimit = mc.options.framerateLimit().get();
		oldVsync = mc.options.enableVsync().get();
		oldInactivity = mc.options.inactivityFpsLimit().get();
		// Sinon le jeu se bride à 30 FPS après 60 s sans toucher au clavier.
		mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
		mc.options.enableVsync().set(false);
		mc.options.framerateLimit().set(net.minecraft.client.Options.UNLIMITED_FRAMERATE_CUTOFF);
		oldPause = mc.options.pauseOnLostFocus;
		mc.options.pauseOnLostFocus = false;
		RESULTS.clear();
		notes.clear();
		phase = 0;
		beginPhase();
		say("Test lancé (environ 2 min 10). Laisse le jeu affiché et n'ouvre pas de menu. /mobsbench stop pour arrêter.");
		return 1;
	}

	private static void beginPhase() {
		clearMobs();

		if (phase % 2 == 1) {
			LOGGER.info("Essai : {}", CASES[phase / 2].name());
			spawn(CASES[phase / 2]);
		}

		frameCount = 0;
		restartPhase = false;
		phaseStart = System.nanoTime();
	}

	private static void spawn(Case test) {
		double yawRad = Math.toRadians(yaw);
		Vec3 forward = new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad)), side = new Vec3(forward.z, 0, -forward.x);

		// Au-delà des chunks chargés, le jeu n'afficherait pas la créature.
		double distance = Math.min(test.distance(), Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 * 0.7);

		for (int i = 0; i < test.count(); i++) {
			// 5 par rangée, centrés devant le joueur
			int columns = Math.min(5, test.count()), row = i / columns, rows = (test.count() + columns - 1) / columns;
			double right = (i % columns - (columns - 1) / 2d) * 2.8, up = ((rows - 1) / 2d - row) * 2.6;

			for (MobKind kind : test.kinds()) {
				SpaceMob mob = new SpaceMob(SpaceCraftMobs.TYPES.get(kind), level, kind);
				double offset = kind == MobKind.MANGEUR_MAXI && test.kinds().length > 1 ? 60 : 0;
				Vec3 pos = eye.add(forward.scale(distance - offset * 0.5)).add(side.scale(right + offset)).add(0, up - center(kind) * kind.scale(), 0);

				mob.setId(nextId--);
				mob.snapTo(pos.x, pos.y, pos.z, yaw + 180f, 0f);
				mob.yBodyRot = mob.yBodyRotO = mob.yHeadRot = mob.yHeadRotO = yaw + 180f;
				level.addEntity(mob);
				MOBS.add(mob);
			}
		}
	}

	/** Hauteur du centre du modèle, à l'échelle 1. */
	private static double center(MobKind kind) {
		return kind == MobKind.MANGEUR_MAXI ? 5.4 : kind == MobKind.BEANT || kind == MobKind.TROU_NOIR ? 6.2 : kind == MobKind.PALLASTRE ? 1 : 0.5;
	}

	private static void clearMobs() {
		for (SpaceMob mob : MOBS) {
			if (level != null)
				level.removeEntity(mob.getId(), Entity.RemovalReason.DISCARDED);
		}

		MOBS.clear();
	}

	private static void frame() {
		if (phase < 0)
			return;

		LocalPlayer player = Minecraft.getInstance().player;

		if (player != null) {
			player.setYRot(yaw);
			player.setXRot(0);
		}

		long now = System.nanoTime();

		if (now - phaseStart < SETTLE * 1e9)
			return;

		if (frameCount == frames.length)
			frames = Arrays.copyOf(frames, frames.length * 2);

		if (frameCount == 0)
			SpaceMobRenderer.submitted = 0;

		frames[frameCount++] = now;
	}

	private static void tick(Minecraft mc) {
		if (phase < 0)
			return;

		if (mc.level != level || mc.player == null) {
			finish("Test annulé : monde quitté.");
			return;
		}

		String blocker = blocker(mc);

		if (blocker != null) {
			// L'essai en cours sera refait. On dit toujours pourquoi on attend, et on n'attend pas sans fin.
			if (!restartPhase) {
				restartPhase = true;
				blockedSince = System.nanoTime();

				// Au premier essai, c'est simplement le chat qui se ferme après la commande.
				if (phase > 0)
					notes.add("Essai " + (phase + 1) + " interrompu : " + blocker);

				LOGGER.warn("Test en attente, essai {} : {}", phase + 1, blocker);
			}

			if (System.nanoTime() - blockedSince > MAX_WAIT * 1e9) {
				notes.add("Test arrêté après " + MAX_WAIT + " s d'attente : " + blocker);
				report(mc, "Arrêté : " + blocker + ".");
			}

			return;
		}

		if (restartPhase) {
			beginPhase();
			return;
		}

		if (mc.player.tickCount % 10 == 0)
			mc.player.sendOverlayMessage(Component.literal("Test " + (phase + 1) + "/" + (CASES.length * 2 + 1) + " : " + (phase % 2 == 0 ? "sans mob" : CASES[phase / 2].name())));

		if (System.nanoTime() - phaseStart < (SETTLE + MEASURE) * 1e9)
			return;

		RESULTS.add(stats(frames, frameCount, mc.getFps()));
		// Écrit au fur et à mesure : si l'affichage se fige, le journal montre à quel essai.
		LOGGER.info("{} : {}", phase % 2 == 0 ? "sans mob" : CASES[phase / 2].name(), RESULTS.getLast());

		if (++phase > CASES.length * 2) {
			report(mc, "Terminé.");
			return;
		}

		beginPhase();
	}

	static Stats stats(long[] times, int count, int gameFps) {
		if (count < 3)
			return new Stats(0, 0, 0, gameFps, 0);

		double[] deltas = new double[count - 1];

		for (int i = 1; i < count; i++)
			deltas[i - 1] = (times[i] - times[i - 1]) / 1e6;

		double mean = Arrays.stream(deltas).average().orElse(0);
		Arrays.sort(deltas);
		int worst = Math.max(1, deltas.length / 100);
		double slow = Arrays.stream(deltas, deltas.length - worst, deltas.length).average().orElse(mean);

		return new Stats(1000 / mean, mean, 1000 / slow, gameFps, (double)SpaceMobRenderer.submitted / count);
	}

	/** Ce qui fausserait la mesure, ou null. Perdre le focus ne gêne pas : seul un écran ouvert ou une fenêtre réduite compte. */
	private static @Nullable String blocker(Minecraft mc) {
		if (mc.getWindow().isMinimized())
			return "fenêtre réduite";

		if (mc.gui.screen() != null)
			return "écran ouvert (" + mc.gui.screen().getClass().getName() + ")";

		return mc.isPaused() ? "jeu en pause" : null;
	}

	private static void report(Minecraft mc, String status) {
		List<String> lines = new ArrayList<>();
		lines.add("SpaceCraft Mobs, test de FPS du " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
		lines.add("Shaders : " + shaders() + " | distance d'affichage : " + mc.options.renderDistance().get()
				+ " | fenetre : " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + " | coeurs : " + Runtime.getRuntime().availableProcessors());
		lines.add("");
		lines.add(String.format(Locale.ROOT, "%-26s %9s %9s %9s %11s %9s %s", "Essai", "sans mob", "avec", "perte", "ms/image", "1% bas", "  affiches/image"));

		// Les essais complets seulement : un test arrêté en route donne quand même ses résultats.
		int complete = Math.min(CASES.length, Math.max(0, (RESULTS.size() - 1) / 2));

		for (int i = 0; i < complete; i++) {
			Stats before = RESULTS.get(i * 2), with = RESULTS.get(i * 2 + 1), after = RESULTS.get(i * 2 + 2);
			double baseMs = (before.ms() + after.ms()) / 2, base = 1000 / baseMs;
			boolean unstable = Math.max(before.ms(), after.ms()) > 1.4 * Math.min(before.ms(), after.ms());
			String warning = (with.drawn() < CASES[i].count() * CASES[i].kinds().length * 0.9 ? " (!) pas affiché en entier" : "") + (unstable ? " (!) mesure instable" : "");
			int expected = CASES[i].count() * CASES[i].kinds().length;
			lines.add(String.format(Locale.ROOT, "%-26s %9.0f %9.0f %8.0f%% %+11.2f %9.0f   %.1f sur %d%s", CASES[i].name(), base, with.fps(), 100 * (1 - with.fps() / base), with.ms() - baseMs, with.low(), with.drawn(), expected, warning));
			say(String.format(Locale.ROOT, "%s : %.0f -> %.0f FPS (%+.2f ms, 1%% bas %.0f)%s", CASES[i].name(), base, with.fps(), with.ms() - baseMs, with.low(), warning));
		}

		if (complete < CASES.length)
			lines.add("(!) Test incomplet : " + complete + " essais sur " + CASES.length);

		notes.forEach(note -> lines.add("Note : " + note));
		lines.add("");
		lines.add("Mesures brutes (sans mob / avec, en alternance) : fps | ms | 1% bas | compteur du jeu");

		for (int i = 0; i < RESULTS.size(); i++) {
			Stats s = RESULTS.get(i);
			lines.add(String.format(Locale.ROOT, "%-26s %.1f | %.3f | %.1f | %d", i % 2 == 0 ? "-" : CASES[i / 2].name(), s.fps(), s.ms(), s.low(), s.gameFps()));
		}

		Path file = mc.gameDirectory.toPath().resolve("logs").resolve("mobsbench_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".txt");

		try {
			Files.createDirectories(file.getParent());
			Files.write(file, lines);
			finish(status + " Résultats : logs/" + file.getFileName());
		}
		catch (IOException e) {
			LOGGER.error("Écriture impossible", e);
			finish(status + " Le fichier n'a pas pu être écrit.");
		}

		lines.forEach(LOGGER::info);
	}

	private static String shaders() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object instance = api.getMethod("getInstance").invoke(null);
			return (Boolean)api.getMethod("isShaderPackInUse").invoke(instance) ? "oui" : "non";
		}
		catch (ReflectiveOperationException | LinkageError e) {
			return "non (Iris absent)";
		}
	}

	private static void finish(String message) {
		Minecraft mc = Minecraft.getInstance();
		clearMobs();
		phase = -1;
		level = null;
		mc.options.pauseOnLostFocus = oldPause;
		mc.options.framerateLimit().set(oldLimit);
		mc.options.enableVsync().set(oldVsync);
		mc.options.inactivityFpsLimit().set(oldInactivity);
		say(message);
	}

	private static void say(String text) {
		LocalPlayer player = Minecraft.getInstance().player;

		if (player != null)
			player.sendSystemMessage(Component.literal("[Mobs] " + text));
	}
}
