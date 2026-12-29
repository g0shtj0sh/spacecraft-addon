package com.spacecraftcombat.combat;

import com.spacecraft.combat.Shooter;
import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.combat.WeaponGeometry;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.defense.Interceptors;
import com.spacecraftcombat.net.CombatEffects;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Projectiles de l'addon dans un niveau. Le serveur décide seul ; le client ne reçoit que des effets. */
public final class ShotSystem {
	private static final double TICK = 0.05;
	private static final double EPSILON = 1e-6;
	private static long nextId;

	private final ServerLevel level;
	private final Interceptors interceptors;
	private final List<Shot> shots = new ArrayList<>();
	private CombatBridge.@Nullable Scene scene;
	private long sceneTick = Long.MIN_VALUE;
	private long departures;
	private long impacts;
	private long failures;
	private long nanos;

	public ShotSystem(ServerLevel level) {
		this.level = level;
		this.interceptors = new Interceptors(level);
	}

	public Interceptors interceptors() {
		return interceptors;
	}

	public List<Shot> shots() {
		return shots;
	}

	public long departures() {
		return departures;
	}

	public long impacts() {
		return impacts;
	}

	public long failures() {
		return failures;
	}

	public long nanos() {
		return nanos;
	}

	public boolean hasCapacity(WeaponDef def) {
		return def.hitscan() || shots.size() + def.projectiles() <= CombatConfig.options().maxShots();
	}

	public CombatBridge.Scene scene() {
		if (scene == null || sceneTick != level.getGameTime()) {
			scene = CombatBridge.scene(level);
			sceneTick = level.getGameTime();
		}
		return scene;
	}

	public static synchronized long newId() {
		return ++nextId;
	}

	/** Un départ validé : tous les projectiles d'une même munition partent ensemble. Rend l'identifiant du tir. */
	public long launch(GridContext context, WeaponDef def, BlockPos cell, Vec3 breech, Vec3 muzzle, Vec3 gridAxis, Shooter shooter, @Nullable UUID domain) {
		long id = newId();
		long now = level.getGameTime();
		departures++;
		Vec3 start = context.toWorld(breech);
		Vec3 mouth = context.toWorld(muzzle);
		Vec3 axis = context.toWorldDir(gridAxis).normalize();
		Vec3 inherited = WeaponGeometry.pointVelocity(context, muzzle);
		ShipEntity ship = context.ship().orElse(null) instanceof ShipEntity found ? found : null;
		List<Vec3> directions = Dispersion.cone(axis, def.projectiles(), def.coneHalfAngleDeg(), id);
		// Le trajet du bloc à la bouche dessinée ne doit pas traverser un mur collé au canon.
		CombatBridge.Hit stuck = CombatBridge.trace(scene(), start, mouth, shooter, 1, true);
		boolean blocked = stuck.kind() != CombatBridge.Kind.NONE;
		for (int i = 0; i < directions.size(); i++) {
			Shot shot = new Shot(id, i, def, shooter, domain, mouth, directions.get(i), inherited, now);
			if (def.hitscan()) {
				Vec3 end = mouth.add(shot.axis.scale(def.range()));
				CombatBridge.Hit hit = blocked ? stuck : CombatBridge.trace(scene(), mouth, end, shooter, 1, true);
				Vec3 stop = hit.kind() == CombatBridge.Kind.NONE || hit.kind() == CombatBridge.Kind.LOST ? end : hit.point();
				CombatEffects.beam(level, def, ship, cell, muzzle, mouth, stop);
				resolve(shot, hit, mouth, end);
				continue;
			}
			CombatEffects.shot(level, shot, ship, cell, muzzle, mouth);
			if (blocked) {
				resolve(shot, stuck, start, mouth);
			} else {
				shots.add(shot);
			}
		}
		return id;
	}

	/** Avance tous les projectiles d'un tick. */
	public void step() {
		long begin = System.nanoTime();
		if (!shots.isEmpty() || interceptors.busy()) {
			// Une copie : un impact peut retirer d'autres projectiles.
			for (Shot shot : List.copyOf(shots)) {
				if (!shot.done) {
					advance(shot);
				}
			}
			interceptors.step();
			shots.removeIf(shot -> shot.done);
		}
		nanos = System.nanoTime() - begin;
	}

	private void advance(Shot shot) {
		double step = shot.def.speed() * TICK;
		double left = shot.def.range() - shot.travelled;
		double limit = Math.min(1, left / step);
		Vec3 from = shot.position;
		Vec3 to = from.add(shot.velocity.scale(TICK));
		CombatBridge.Hit hit = CombatBridge.trace(scene(), from, to, shot.shooter, limit, false);
		boolean struck = hit.kind() != CombatBridge.Kind.NONE;
		double length = from.distanceTo(to);
		double at = struck && length > EPSILON ? Math.min(limit, hit.point().distanceTo(from) / length) : limit;
		if (shot.def.empPoints() > 0 && interceptors.meets(shot, from, to, at, struck)) {
			shot.done = true;
			return;
		}
		if (struck) {
			shot.done = true;
			resolve(shot, hit, from, to);
			return;
		}
		shot.travelled += step * limit;
		shot.position = from.add(shot.velocity.scale(TICK * limit));
		if (shot.travelled >= shot.def.range() - EPSILON) {
			// Portée épuisée : disparition sans détonation.
			shot.done = true;
			CombatEffects.gone(level, shot, shot.position);
		}
	}

	private void resolve(Shot shot, CombatBridge.Hit hit, Vec3 from, Vec3 to) {
		if (hit.kind() == CombatBridge.Kind.NONE || hit.kind() == CombatBridge.Kind.LOST) {
			CombatEffects.gone(level, shot, shot.position);
			return;
		}
		impacts++;
		try {
			Impacts.resolve(level, this, shot, hit, to);
		} catch (RuntimeException exception) {
			// Un impact qui échoue suspend ce seul tir ; il ne donne pas de dégâts gratuits et n'arrête pas le serveur.
			failures++;
			SpaceCraftCombat.LOGGER.error("Impact abandonné ({}, tir {})", shot.def.id(), shot.id, exception);
			CombatEffects.gone(level, shot, hit.point());
		}
	}
}
