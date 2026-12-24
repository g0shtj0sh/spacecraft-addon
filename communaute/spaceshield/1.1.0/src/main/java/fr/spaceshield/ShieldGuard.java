package fr.spaceshield;

import com.spacecraft.combat.Shooter;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionSettings;
import com.spacecraft.grid.construction.GridDamage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.collision.ShipImpact;
import fr.spaceshield.cloak.CloakBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Là où les coups de SpaceCraft rencontrent le bouclier, juste avant la coque. */
public final class ShieldGuard {
	/** Usure de la réserve par point arrêté : une explosion touche beaucoup de blocs à la fois, un choc abîme toute une face. */
	private static final double SHOT = 1.0, BLAST = 0.2, CRASH = 0.5;
	private static boolean stopped, blasting;
	private static Vec3 blastAt = Vec3.ZERO, blastLocal = Vec3.ZERO;
	private static int blastShip = -1;

	private ShieldGuard() {
	}

	/** Un coup sur le bloc {@code pos} : rend les points qui atteignent la coque. {@code origin} : le vaisseau d'où part le coup. */
	public static float block(GridContext context, BlockPos pos, float points, @Nullable Shooter shooter, boolean blast, @Nullable ShipEntity origin) {
		return context.ship().orElse(null) instanceof ShipEntity ship && ship != origin ? block(ship, pos, points, shooter, blast) : points;
	}

	/** Le bloc vanilla qui suit est touché par une explosion, pas par une balle. */
	public static void blasting(boolean yes) {
		blasting = yes;
	}

	public static float vanilla(ShipEntity ship, BlockPos pos, float points, Shooter shooter) {
		return block(ship, pos, points, shooter, blasting);
	}

	private static float block(ShipEntity ship, BlockPos pos, float points, @Nullable Shooter shooter, boolean blast) {
		ShieldBlockEntity shield = ShieldBlockEntity.of(ship);
		// Ses propres tirs et ses propres flammes partent de l'intérieur du bouclier.
		if (shooter != null && shooter.excludes(ship)) {
			return points;
		}
		if (shield == null) {
			seen(ship, points);
			return points;
		}
		float left = (float) shield.absorb(points, blast ? BLAST : SHOT, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		stopped |= !blast && left <= 0.01F;
		return left <= 0.01F ? 0 : left;
	}

	/** Une explosion au point {@code center} du monde, pour l'un des blocs qu'elle touche. */
	public static float blast(ShipEntity ship, Vec3 center, float points) {
		ShieldBlockEntity shield = points > 0 ? ShieldBlockEntity.of(ship) : null;
		if (shield == null) {
			seen(ship, points);
			return points;
		}
		if (center != blastAt || ship.getId() != blastShip) { // la même explosion revient pour chaque bloc touché
			blastAt = center;
			blastShip = ship.getId();
			blastLocal = ship.getTransform().toLocal(center);
		}
		float left = (float) shield.absorb(points, BLAST, blastLocal.x, blastLocal.y, blastLocal.z);
		return left <= 0.01F ? 0 : left;
	}

	/** Un coup sur la coque d'un vaisseau camouflé le montre un instant. */
	private static void seen(ShipEntity ship, double points) {
		if (points > 0) {
			CloakBlockEntity.struck(ship);
		}
	}

	/** Le dernier tir s'est-il arrêté sur un bouclier ? Il ne fait alors pas d'éclats de coque. */
	public static boolean takeStopped() {
		boolean was = stopped;
		stopped = false;
		return was;
	}

	/** Les chocs du tick : le bouclier en retire ce qu'il encaisse. */
	public static List<ShipImpact> crash(ShipEntity ship, List<ShipImpact> impacts) {
		double fastest = 0;
		boolean shielded = false;
		for (ShipImpact impact : impacts) {
			fastest = Math.max(fastest, impact.approachSpeed());
			ShipEntity hit = impact.owner() == null ? ship : impact.owner();
			shielded |= ShieldBlockEntity.of(hit) != null || CloakBlockEntity.of(hit) != null;
		}
		if (!shielded) {
			return impacts;
		}
		List<ShipImpact> passed = new ArrayList<>(impacts.size());
		for (ShipImpact impact : impacts) {
			ShieldBlockEntity shield = ShieldBlockEntity.of(impact.owner() == null ? ship : impact.owner());
			double points = GridDamage.dissipatedEnergy(impact.impulse(), fastest, ConstructionSettings.impactSafeSpeed) / Math.max(1.0, ConstructionSettings.impactEnergyPerPoint);
			if (shield == null || !(points > 0)) {
				seen(impact.owner() == null ? ship : impact.owner(), points);
				passed.add(impact);
				continue;
			}
			Vec3 at = impact.localPoint();
			double left = shield.absorb(points, CRASH, at.x, at.y, at.z) / points;
			if (left > 0.001) {
				passed.add(new ShipImpact(impact.localPoint(), impact.worldPoint(), impact.normal(), impact.impulse() * left, impact.approachSpeed(), impact.owner(), impact.otherShip()));
			}
		}
		return passed;
	}
}
