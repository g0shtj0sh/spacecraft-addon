package com.spacecraftmobs.client.compat;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraftmobs.HullDweller;
import com.spacecraftmobs.HullEater;
import com.spacecraftmobs.compat.Hulls;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Seul endroit, côté client, qui parle au code de SpaceCraft. Colle un mangeur à la coque avec la pose de rendu du vaisseau,
 * sinon il tremblerait ou traînerait derrière un vaisseau rapide, et lisse son passage d'un bloc à l'autre.
 */
public final class HullFollower {
	/** Position du point de contact et orientation du modèle, dans le monde. */
	public record View(Vec3 position, Quaternionf rotation, Vector3f shift) {}

	/** Décalage du modèle accroché : il a la coque un bloc devant lui, bouche à 13/16 de haut. */
	private static final Vector3f BITING = new Vector3f(0, -13 / 16f, 1), FLAT = new Vector3f();

	private static final class Track {
		int ship = -1;
		Vec3 previous, current;
		Quaternionf previousRotation, rotation;
		/** 0 : bouche contre la coque ; 1 : à plat ventre dessus. */
		float previousFlat, flat;
		/** Dernière cible et direction de reptation, dans le repère du vaisseau. */
		Vec3 target;
		Vector3f way = new Vector3f();
	}

	private HullFollower() {}

	public static void tick(HullDweller mob) {
		ShipEntity ship = mob.holding() ? Hulls.ship(mob.level(), mob.shipId()) : null;

		// Accroché à un bloc posé dans le monde : la coque ne bouge pas.
		boolean placed = mob.holding() && mob.shipId() == HullDweller.PLACED;

		if (ship == null && !placed) {
			mob.clientData = null;
			return;
		}

		Vec3 target = Hulls.contact(mob.heldBlock(), mob.heldFace());
		Quaternionf rotation = mob.upright() ? standing(mob.heldFace()) : rotation(mob.heldFace());
		boolean flat = mob instanceof HullEater eater && eater.state() == HullEater.CRAWLING;

		Track track = mob.clientData instanceof Track known && known.ship == mob.shipId() ? known : null;

		if (track == null) {
			track = new Track();
			track.ship = mob.shipId();
			track.previous = track.current = target;
			track.previousRotation = track.rotation = rotation;
			track.target = target;
			mob.clientData = track;
		}
		else {
			if (!track.target.equals(target)) {
				Vector3f normal = mob.heldFace().step();
				Vector3f way = target.subtract(track.target).toVector3f();
				way.sub(new Vector3f(normal).mul(way.dot(normal)));

				if (way.lengthSquared() > 1e-4)
					track.way = way.normalize();

				track.target = target;
			}

			if (flat && track.way.lengthSquared() > 0.5)
				rotation = lying(mob.heldFace(), track.way);

			track.previousFlat = track.flat;
			track.flat += ((flat ? 1 : 0) - track.flat) * 0.3f;
			track.previous = track.current;
			track.previousRotation = track.rotation;
			track.current = track.current.distanceToSqr(target) < 1e-5 ? target : track.current.lerp(target, flat ? 0.35 : 0.25);
			track.rotation = new Quaternionf(track.rotation).slerp(rotation, flat ? 0.4f : 0.25f);
		}

		// Boîte de collision au même endroit que l'image, pour pouvoir le frapper.
		ShipTransform pose = placed ? null : pose(ship, 1);
		Vec3 normal = mob.heldFace().getUnitVec3();
		Vec3 at = (placed ? track.current : pose.toWorld(track.current)).add((placed ? normal : pose.toWorldDir(normal)).scale(mob.offset()));
		mob.setPos(at.x, at.y - mob.getBbHeight() / 2, at.z);
		mob.setDeltaMovement(Vec3.ZERO);
	}

	public static @Nullable View view(HullDweller mob, float partialTick) {
		// Ponte ou flaque posée sur un astéroïde ou au sol : base contre le bloc.
		Vector3f raised = new Vector3f(0, mob.raise(), 0);

		if (mob.grounded())
			return new View(Hulls.contact(mob.heldBlock(), mob.heldFace()), standing(mob.heldFace()), raised);

		if (!mob.holding() || !(mob.clientData instanceof Track track))
			return null;

		ShipEntity ship = Hulls.ship(mob.level(), track.ship);

		if (ship == null && track.ship != HullDweller.PLACED)
			return null;

		Quaternionf rotation = new Quaternionf(track.previousRotation).slerp(track.rotation, partialTick);
		Vec3 position = track.previous.lerp(track.current, partialTick);

		if (ship != null) {
			ShipTransform pose = pose(ship, partialTick);
			rotation = new Quaternionf(pose.rotation()).mul(rotation);
			position = pose.toWorld(position);
		}

		return new View(position, rotation,
				mob.upright() ? raised : new Vector3f(BITING).lerp(FLAT, Mth.lerp(partialTick, track.previousFlat, track.flat)));
	}

	private static ShipTransform pose(ShipEntity ship, float partialTick) {
		return ship.getClientExtension() instanceof ClientShipState state ? state.renderTransform(partialTick) : ship.getTransform();
	}

	/** Oriente un modèle posé debout : son haut suit la normale. */
	public static Quaternionf standing(Direction face) {
		return new Quaternionf().rotationTo(new Vector3f(0, 1, 0), face.step());
	}

	/** À plat ventre : dos vers la normale, tête vers {@code way}. */
	public static Quaternionf lying(Direction face, Vector3f way) {
		Vector3f y = face.step(), z = new Vector3f(way).sub(new Vector3f(y).mul(way.dot(y))).normalize().negate();
		return new Matrix3f(new Vector3f(y).cross(z), y, z).getNormalizedRotation(new Quaternionf());
	}

	/** Oriente le modèle, qui regarde vers -Z, face à la coque : son +Z suit la normale. */
	public static Quaternionf rotation(Direction face) {
		Vector3f z = face.step();
		Vector3f up = face.getAxis() == Direction.Axis.Y ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0);
		Vector3f x = new Vector3f(up).cross(z);
		return new Matrix3f(x, new Vector3f(z).cross(x), z).getNormalizedRotation(new Quaternionf());
	}
}
