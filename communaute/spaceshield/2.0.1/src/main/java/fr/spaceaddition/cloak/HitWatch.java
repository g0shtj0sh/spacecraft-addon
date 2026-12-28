package fr.spaceaddition.cloak;

import com.spacecraft.combat.Shooter;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ConstructionSettings;
import com.spacecraft.grid.construction.GridDamage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.collision.ShipImpact;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Un coup sur la coque d'un vaisseau camouflé le montre un instant. Les coups passent ici sans être changés. */
public final class HitWatch {
	private HitWatch() {
	}

	/** Un coup sur un bloc. {@code origin} : le vaisseau d'où part le coup. */
	public static void shot(GridContext context, float points, @Nullable Shooter shooter, @Nullable ShipEntity origin) {
		if (context.ship().orElse(null) instanceof ShipEntity ship && ship != origin) {
			hit(ship, points, shooter);
		}
	}

	/** Ses propres tirs et ses propres flammes ne le montrent pas. */
	public static void hit(ShipEntity ship, double points, @Nullable Shooter shooter) {
		if (points > 0 && (shooter == null || !shooter.excludes(ship))) {
			CloakBlockEntity.struck(ship);
		}
	}

	/** Les chocs du tick : seulement ceux qui abîment. */
	public static void crash(ShipEntity ship, List<ShipImpact> impacts) {
		double fastest = 0;
		boolean cloaked = false;
		for (ShipImpact impact : impacts) {
			fastest = Math.max(fastest, impact.approachSpeed());
			cloaked |= CloakBlockEntity.of(impact.owner() == null ? ship : impact.owner()) != null;
		}
		if (!cloaked) {
			return;
		}
		for (ShipImpact impact : impacts) {
			hit(impact.owner() == null ? ship : impact.owner(), GridDamage.dissipatedEnergy(impact.impulse(), fastest, ConstructionSettings.impactSafeSpeed), null);
		}
	}
}
