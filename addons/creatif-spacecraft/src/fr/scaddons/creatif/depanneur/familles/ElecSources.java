package fr.scaddons.creatif.depanneur.familles;

import com.spacecraft.content.block.power.SolarPanel;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.SolarPanelBlockEntity;
import com.spacecraft.content.blockentity.power.HydrogenEngineBlockEntity;
import com.spacecraft.content.blockentity.power.ReactorBlockEntity;
import com.spacecraft.space.solar.SunDirection;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.depanneur.Vue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Pourquoi une source ou une batterie n'aide pas le réseau. */
final class ElecSources {
	private ElecSources() {}

	enum Cause {
		REACTEUR_ETEINT("reacteur_eteint", true), REACTEUR_VIDE("reacteur_vide", true), MOTEUR_ETEINT("moteur_eteint", true),
		BATTERIE_ETEINTE("batterie_eteinte", true), BATTERIE_RECHARGE("batterie_recharge", true), BATTERIE_DECHARGE("batterie_decharge", false),
		BATTERIE_VIDE("batterie_vide", true), SOLAIRE_ORIENTE("solaire_oriente", true), SOLAIRE_OMBRE("solaire_ombre", true),
		SOLAIRE_NUIT("solaire_ombre", true), SOLAIRE_PLUIE("solaire_pluie", false);
		final String code;
		/** Peut expliquer à elle seule une coupure ou un manque. */
		final boolean bloque;
		Cause(String code, boolean bloque) { this.code = "elec." + code; this.bloque = bloque; }
		/** Clé des textes : la nuit a ses phrases, sous le même code que l'ombre. */
		String cle() { return "elec." + name().toLowerCase(java.util.Locale.ROOT); }
	}

	/** Un bloc créatif ne s'épuise pas et se moque du mode de charge : seul l'interrupteur l'arrête. La cause propre à ce bloc ; les batteries vides se jugent toutes ensemble, pas ici. */
	static @Nullable Cause cause(Vue vue, SEBlockEntity be) {
		Vue.Muet muet = vue.muet(be);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return null;
		boolean eteint = muet == Vue.Muet.ETEINT;
		return switch (be) {
			case ReactorBlockEntity r -> eteint ? Cause.REACTEUR_ETEINT : !Creatif.is(r) && r.ingots() == 0 && r.fuelMWh() <= 0 ? Cause.REACTEUR_VIDE : null;
			case HydrogenEngineBlockEntity m -> eteint ? Cause.MOTEUR_ETEINT : null;
			case BatteryBlockEntity b -> eteint ? Cause.BATTERIE_ETEINTE : Creatif.is(b) ? null : switch (b.chargeMode()) {
				case RECHARGE -> Cause.BATTERIE_RECHARGE;
				case DISCHARGE -> Cause.BATTERIE_DECHARGE;
				case AUTO -> null;
			};
			case SolarPanelBlockEntity p -> eteint ? null : soleil(vue, p);
			default -> null;
		};
	}

	private static @Nullable Cause soleil(Vue vue, SolarPanelBlockEntity p) {
		if (!p.computed() || !(p.getBlockState().getBlock() instanceof SolarPanel panneau)) return null;
		Direction face = panneau.cellFace(p.getBlockState());
		BlockPos monde = BlockPos.containing(vue.ctx.toWorld(Vec3.atCenterOf(p.gridPos())));
		boolean ciel = vue.niveau.dimensionType().hasSkyLight();
		if (p.exposure() > 1.0E-6) return ciel && vue.niveau.isRaining() && vue.niveau.isRainingAt(monde.above()) ? Cause.SOLAIRE_PLUIE : null;
		Vec3 normale = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
		if (vue.vaisseau != null) normale = vue.vaisseau.getTransform().toWorldDir(normale);
		Vec3 soleil = SunDirection.at(vue.niveau, monde);
		if (ciel && soleil.y <= 0) return Cause.SOLAIRE_NUIT;
		return normale.dot(soleil) <= 0.01 ? Cause.SOLAIRE_ORIENTE : Cause.SOLAIRE_OMBRE;
	}
}
