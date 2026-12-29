package com.spacecraftcombat.client.render;

import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Mouvement en cours de chaque arme, déduit des seuls départs annoncés à tous les clients. Temps en ticks de jeu. */
public final class ArmMotions {
	private static final long KEEP_TICKS = 1200;
	/** Les pannes sont répétées toutes les 10 ticks : sans rappel, l'arme redémarre. */
	private static final double DOWN_TTL = 15;
	private static final Map<Key, Motion> MOTIONS = new HashMap<>();

	/** {@code ship} vaut −1 dans le monde. */
	public record Key(int ship, long cell) {
	}

	/** Un clip et l'instant atteint, en secondes. */
	public record Pose(String clip, float time) {
	}

	public static final class Motion {
		private double touched;
		private String clip = "";
		private double clipStart = Double.NEGATIVE_INFINITY;
		private double lastShot = Double.NEGATIVE_INFINITY;
		private int series;
		private int shots;
		private boolean reload;
		private double downSince = Double.NaN;
		private double downSeen = Double.NEGATIVE_INFINITY;
		private Vec3 aim = Vec3.ZERO;
		private Vec3 aimBefore = Vec3.ZERO;
		private double aimTime;

		/** Avancement de l'extinction en secondes : monte jusqu'à la fin du clip, redescend au redémarrage. */
		float down(double now, float length) {
			if (Double.isNaN(downSince)) {
				return 0;
			}
			double end = downSeen + DOWN_TTL;
			double reached = Math.min(length, (Math.min(now, end) - downSince) / 20);
			return (float) Math.max(0, now <= end ? reached : reached - (now - end) / 20);
		}

		@Nullable Pose pose(ArmModel model, double now) {
			if (clip.isEmpty()) {
				return null;
			}
			float time = (float) ((now - clipStart) / 20);
			ArmModel.Clip playing = model.clips().get(clip);
			if (playing == null || time < 0) {
				return null;
			}
			if (clip.equals("tir") && Double.isFinite(hold) && time > HOLD_SECONDS + 0.3F && lastShot < hold) {
				return null;
			}
			if (time < playing.length()) {
				return new Pose(clip, time);
			}
			ArmModel.Clip loading = reload ? model.clips().get("rechargement") : null;
			return loading != null && time - playing.length() < loading.length() ? new Pose("rechargement", time - playing.length()) : null;
		}

		private double hold = Double.NEGATIVE_INFINITY;

		Vec3 aim(double now) {
			double k = Math.clamp((now - aimTime) / 2, 0, 1);
			Vec3 mixed = aimBefore.lerp(aim, k);
			return mixed.lengthSqr() < 1e-6 ? aim : mixed.normalize();
		}
	}

	private static final float HOLD_SECONDS = 2;

	private ArmMotions() {
	}

	private static Motion touch(Key key, double now) {
		Motion motion = MOTIONS.computeIfAbsent(key, k -> new Motion());
		motion.touched = now;
		return motion;
	}

	public static @Nullable Motion get(int ship, long cell) {
		return MOTIONS.get(new Key(ship, cell));
	}

	/** Un départ : {@code weapon} vaut −1 pour la tourelle anti-IEM. */
	public static void shot(Key key, int weapon, double now) {
		Motion motion = touch(key, now);
		if (motion.lastShot == now) {
			// Les éclats d'une même cartouche.
			return;
		}
		String id = weapon < 0 ? "" : Catalog.WEAPON_IDS.get(weapon);
		var spec = weapon < 0 ? null : CombatConfig.catalog().weapon(id).spec();
		int size = weapon < 0 ? CombatConfig.catalog().antiEmp().magazine() : spec.seriesSize();
		int pause = weapon < 0 ? CombatConfig.catalog().antiEmp().reloadTicks() : spec.seriesReloadTicks();
		if (now - motion.lastShot >= pause) {
			motion.series = 0;
		}
		motion.series++;
		motion.shots++;
		motion.reload = size <= 1 || motion.series >= size;
		if (motion.reload) {
			motion.series = 0;
		}
		motion.lastShot = now;
		if (spec != null && spec.holdTicks() > 0) {
			// Le maintien fait déjà partie du clip : le départ y est à 2 s.
			motion.clip = "tir";
			motion.clipStart = now - HOLD_SECONDS * 20;
			return;
		}
		motion.clip = id.equals("light_missile") ? motion.shots % 2 == 1 ? "tir_gauche" : "tir_droite" : "tir";
		motion.clipStart = now;
	}

	public static void hold(Key key, double now) {
		Motion motion = touch(key, now);
		motion.clip = "tir";
		motion.clipStart = now;
		motion.hold = now;
		motion.reload = false;
	}

	public static void down(Key key, double now) {
		Motion motion = touch(key, now);
		if (now > motion.downSeen + DOWN_TTL || Double.isNaN(motion.downSince)) {
			motion.downSince = now;
		}
		motion.downSeen = now;
	}

	public static void aim(Key key, Vec3 direction, double now) {
		Motion motion = touch(key, now);
		motion.aimBefore = motion.aim.lengthSqr() < 1e-6 ? direction : motion.aim(now);
		motion.aim = direction;
		motion.aimTime = now;
	}

	public static void prune(double now) {
		MOTIONS.values().removeIf(motion -> now - motion.touched > KEEP_TICKS || motion.touched > now + 20);
	}

	public static void clear() {
		MOTIONS.clear();
	}

	public static int count() {
		return MOTIONS.size();
	}
}
