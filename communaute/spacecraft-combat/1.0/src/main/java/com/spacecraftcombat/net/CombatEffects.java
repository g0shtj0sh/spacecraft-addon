package com.spacecraftcombat.net;

import com.spacecraftcombat.bridge.CombatBridge;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraftcombat.combat.Shot;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.net.EffectsPayload.Effect;
import com.spacecraftcombat.net.EffectsPayload.Kind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.spacecraft.grid.GridContext;
import com.spacecraftcombat.weapon.CombatArm;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** File des effets d'un niveau (images et sons, tous deux produits par le client), envoyée une fois par tick aux joueurs proches. */
public final class CombatEffects {
	/** Ce qu'un impact a produit ; le tireur n'apprend rien de plus que ce qui se voit. */
	public enum Result {
		HULL, SHIELD, ENTITY, DENIED, EMP_IGNORED, EMP_CHARGED, EMP_DISABLED
	}

	private record Queued(Effect effect, Vec3 at) {
	}

	/** Distance d'annonce d'un départ, en mètres : les vaisseaux se voient jusqu'à 256. */
	private static final double DEPARTURE_RANGE = 384;
	/** La fin d'un tir est annoncée à qui a pu voir son départ, même au bout de la plus longue portée. */
	private static final double END_RANGE = DEPARTURE_RANGE + 1200;

	private static final Map<ServerLevel, List<Queued>> QUEUES = new HashMap<>();

	private CombatEffects() {
	}

	private static void add(ServerLevel level, Effect effect, Vec3 at) {
		QUEUES.computeIfAbsent(level, key -> new ArrayList<>()).add(new Queued(effect, at));
	}

	private static int index(WeaponDef def) {
		return Catalog.WEAPON_IDS.indexOf(def.id());
	}

	/** Identifiant visuel unique d'un éclat. */
	private static long visual(Shot shot) {
		return shot.id * 32 + shot.shard;
	}

	public static void shot(ServerLevel level, Shot shot, @Nullable ShipEntity ship, BlockPos cell, Vec3 muzzle, Vec3 world) {
		add(level, new Effect(Kind.SHOT, index(shot.def), ship == null ? -1 : ship.getId(), visual(shot), cell.asLong(), 0, ship == null ? world : muzzle, shot.velocity,
			(float) shot.def.range()), world);
	}

	public static void beam(ServerLevel level, WeaponDef def, @Nullable ShipEntity ship, BlockPos cell, Vec3 muzzle, Vec3 world, Vec3 end) {
		add(level, new Effect(Kind.BEAM, index(def), ship == null ? -1 : ship.getId(), 0, cell.asLong(), 0, ship == null ? world : muzzle, end.subtract(world), 0), world);
	}

	/** Mouvement d'une arme sans départ : maintien (step : quart accompli, 0 à 3) ou panne électronique. */
	public static void arm(ServerLevel level, Kind kind, CombatArm arm, GridContext context, int step) {
		ShipEntity ship = context.ship().orElse(null) instanceof ShipEntity found ? found : null;
		add(level, new Effect(kind, index(arm.combat$core().def()), ship == null ? -1 : ship.getId(), 0, arm.combat$block().gridPos().asLong(), step,
			ship == null ? context.toWorld(arm.combat$muzzle()) : arm.combat$muzzle(), Vec3.ZERO, 0), context.toWorld(arm.combat$muzzle()));
	}

	public static void impact(ServerLevel level, Shot shot, Vec3 at, Result result) {
		// Une explosion suit le vaisseau touché : sa case d'impact est donnée dans la grille de celui-ci.
		ShipEntity ship = shot.def.explosive() ? ShipManager.get(level).nearest(at, 1.5).orElse(null) : null;
		add(level, new Effect(Kind.IMPACT, index(shot.def), ship == null ? -1 : ship.getId(), visual(shot), 0, result.ordinal(), at,
			ship == null ? Vec3.ZERO : ship.getTransform().toLocal(at), (float) shot.def.blastRadius()), at);
		if (!shot.def.explosive() && result == Result.HULL && !shot.def.hitscan()) {
			CombatBridge.impactEffects(level, at, null, shot.velocity);
		}
	}

	public static void gone(ServerLevel level, Shot shot, Vec3 at) {
		add(level, new Effect(Kind.GONE, index(shot.def), -1, visual(shot), 0, 0, at, Vec3.ZERO, 0), at);
	}

	public static void interceptor(ServerLevel level, long id, Vec3 at, Vec3 velocity, double range) {
		add(level, new Effect(Kind.INTERCEPTOR, -1, -1, id * 32, 0, 0, at, velocity, (float) range), at);
	}

	public static void intercepted(ServerLevel level, Shot shot, long interceptor, Vec3 at) {
		add(level, new Effect(Kind.INTERCEPTED, index(shot.def), -1, visual(shot), interceptor * 32, 0, at, Vec3.ZERO, 0), at);
	}

	public static void aim(ServerLevel level, AntiEmpBlockEntity turret, Vec3 aim) {
		if (turret.gridContext() == null) {
			return;
		}
		ShipEntity ship = turret.gridContext().ship().orElse(null) instanceof ShipEntity found ? found : null;
		Vec3 cell = Vec3.atLowerCornerOf(turret.gridPos());
		add(level, new Effect(Kind.AIM, -1, ship == null ? -1 : ship.getId(), 0, 0, 0, cell, aim, 0), turret.gridContext().toWorld(cell));
	}

	/** Recul de la tourelle anti-IEM : un « maintien » sans arme du catalogue. */
	public static void recoil(ServerLevel level, AntiEmpBlockEntity turret) {
		if (turret.gridContext() != null) {
			ShipEntity ship = turret.gridContext().ship().orElse(null) instanceof ShipEntity found ? found : null;
			add(level, new Effect(Kind.HOLD, -1, ship == null ? -1 : ship.getId(), 0, turret.gridPos().asLong(), 0, Vec3.ZERO, Vec3.ZERO, 0),
				turret.gridContext().toWorld(Vec3.atLowerCornerOf(turret.gridPos())));
		}
	}

	public static double range(Kind kind) {
		return Math.max(WeaponSettings.fireBroadcastRange, switch (kind) {
			case IMPACT, GONE, INTERCEPTED -> END_RANGE;
			case SHOT, BEAM, INTERCEPTOR -> DEPARTURE_RANGE;
			default -> 0;
		});
	}

	public static void flush(ServerLevel level) {
		List<Queued> queue = QUEUES.remove(level);
		if (queue == null || queue.isEmpty()) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (!ServerPlayNetworking.canSend(player, EffectsPayload.TYPE)) {
				continue;
			}
			List<Effect> near = new ArrayList<>();
			for (Queued queued : queue) {
				double range = range(queued.effect().kind());
				if (queued.at().distanceToSqr(player.position()) <= range * range) {
					near.add(queued.effect());
				}
			}
			for (int i = 0; i < near.size(); i += EffectsPayload.MAX) {
				ServerPlayNetworking.send(player, new EffectsPayload(near.subList(i, Math.min(near.size(), i + EffectsPayload.MAX))));
			}
		}
	}
}
