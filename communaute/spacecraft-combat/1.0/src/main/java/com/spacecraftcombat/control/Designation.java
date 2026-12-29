package com.spacecraftcombat.control;

import com.spacecraft.combat.WeaponGeometry;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.seat.SeatSession;
import com.spacecraftcombat.bridge.ShieldBridge;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/** Grille désignée par un pilote : un vaisseau, ou un point d'une station. Jamais sauvegardée. */
public record Designation(@Nullable UUID ship, BlockPos station) {
	/** Distance maximale d'une désignation, au-delà de la plus longue portée du catalogue. */
	public static final double RANGE = 1500;

	/** Première grille externe sur la ligne de vue, ou null. */
	static @Nullable Designation find(ServerLevel level, SeatSession session, ShipEntity own, Vec3 origin, Vec3 direction) {
		Vec3 end = origin.add(direction.scale(RANGE));
		BlockHitResult ground = clip(level, origin, end);
		Vec3 stop = ground.getType() == HitResult.Type.MISS ? end : ground.getLocation();
		ShipRaycast.Hit hit = ShipManager.get(level).raycast(origin, stop, ship -> ShieldBridge.root(ship) == own).orElse(null);
		if (hit != null) {
			return new Designation(hit.ship().getUUID(), BlockPos.ZERO);
		}
		return ground.getType() != HitResult.Type.MISS && StaticGridManager.get(level).gridAt(ground.getBlockPos()) != null
			? new Designation(null, ground.getBlockPos()) : null;
	}

	private static BlockHitResult clip(ServerLevel level, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
	}

	public @Nullable ShipEntity entity(ServerLevel level) {
		return ship != null && level.getEntity(ship) instanceof ShipEntity found && !found.isRemoved() ? found : null;
	}

	public @Nullable Vec3 center(ServerLevel level) {
		if (ship == null) {
			return Vec3.atCenterOf(station);
		}
		ShipEntity target = entity(level);
		return target == null ? null : target.getWorldBounds().getCenter();
	}

	/** Vitesse du point suivi en m/s. */
	public Vec3 velocity(ServerLevel level) {
		ShipEntity target = entity(level);
		if (target == null || target.gridContext() == null) {
			return Vec3.ZERO;
		}
		return WeaponGeometry.pointVelocity(target.gridContext(), target.getTransform().toLocal(target.getWorldBounds().getCenter()));
	}

	/** Visible depuis le poste : ni relief ni autre vaisseau devant. */
	boolean visible(ServerLevel level, SeatSession session, ShipEntity own) {
		Vec3 center = center(level);
		if (center == null || ship == null && (!level.isLoaded(station) || StaticGridManager.get(level).gridAt(station) == null)) {
			return false;
		}
		Vec3 eye = session.context().toWorld(Vec3.atCenterOf(session.seat()));
		if (eye.distanceTo(center) > RANGE) {
			return false;
		}
		return clear(level, eye, center, own);
	}

	/** Ligne droite dégagée entre ce point et la cible, sans tenir compte du vaisseau du pilote. */
	public boolean clear(ServerLevel level, Vec3 from, Vec3 to, ShipEntity own) {
		ShipRaycast.Hit hit = ShipManager.get(level).raycast(from, to, other -> ShieldBridge.root(other) == own).orElse(null);
		if (hit != null && !hit.ship().getUUID().equals(ship)) {
			return false;
		}
		Vec3 end = hit == null ? to : hit.location();
		BlockHitResult ground = clip(level, from, end);
		return ground.getType() == HitResult.Type.MISS || ship == null && ground.getLocation().distanceTo(to) < 3;
	}
}
