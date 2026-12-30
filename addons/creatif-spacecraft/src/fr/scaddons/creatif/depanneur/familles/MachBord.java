package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.logic.InteriorLightBlockEntity;
import com.spacecraft.tools.ShipToolBlockEntity;
import com.spacecraft.tools.ShipToolKind;
import com.spacecraft.tools.ShipToolStatus;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Outils de bord, projecteur, lampes, conteneurs. */
final class MachBord {
	private final Vue vue;
	private final MachFiche fiches;
	private final Map<String, List<SEBlockEntity>> groupes = new LinkedHashMap<>();

	MachBord(Vue vue, MachFiche fiches) { this.vue = vue; this.fiches = fiches; }

	private void dans(String code, SEBlockEntity be) { groupes.computeIfAbsent(code, c -> new ArrayList<>()).add(be); }

	void noter(SEBlockEntity be) {
		Vue.Muet muet = vue.muet(be);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		boolean eteint = muet == Vue.Muet.ETEINT;
		switch (be) {
			case InteriorLightBlockEntity l -> { if (eteint) dans("mach.lampe_eteinte", l); }
			case ProjectorBlockEntity p -> { if (eteint && p.plan() != null) dans("mach.projecteur_eteint", p); }
			case CargoContainerBlockEntity c -> { if (!Creatif.is(c) && plein(c)) dans("mach.cargo_plein", c); }
			case ShipToolBlockEntity o -> outil(o, eteint);
			default -> {}
		}
	}

	private static boolean plein(CargoContainerBlockEntity c) {
		for (int i = 0; i < c.getContainerSize(); i++) { ItemStack s = c.getItem(i); if (s.isEmpty() || s.getCount() < c.getMaxStackSize(s)) return false; }
		return c.getContainerSize() > 0;
	}

	/** Un outil qui ne travaille pas n'a pas d'état fiable : seuls le courant coupé et l'absence de tube se voient au repos. */
	private void outil(ShipToolBlockEntity o, boolean eteint) {
		if (eteint) { dans("mach.outil_eteint", o); return; }
		ShipToolStatus etat = o.isActive() ? o.status() : ShipToolStatus.IDLE;
		boolean sansTube = MachFiche.seule(vue, o.gridPos(), o);
		switch (etat) {
			case CARGO_FULL -> dans(sansTube ? "mach.outil_sans_cargo" : "mach.outil_plein", o);
			case MISSING -> { if (o.missing() != null) fiches.ajouter("mach.outil_manque", "mach.outil_manque", "bloc:" + o.gridPos().asLong(), Gravite.PANNE,
				List.of(o.gridPos()), null, Textes.nom(o), new ItemStack(o.missing()).getHoverName()).poids(6); }
			case NO_OWNER -> dans("mach.outil_proprio", o);
			case OBSTRUCTED -> dans("mach.outil_gene", o);
			case SHIP_LIMIT, SHIP_SIZE -> dans("mach.outil_limite", o);
			case HEAD_REFUSED -> dans("mach.outil_tete", o);
			case NO_TARGET -> { if (o.kind() == ShipToolKind.WELDER && o.isContinuous()) dans("mach.outil_rien", o); }
			case IDLE -> { if (sansTube && !(o.kind() == ShipToolKind.WELDER && Creatif.is(o))) dans("mach.outil_relie", o); }
			default -> {}
		}
	}

	void conclure() {
		groupes.forEach((code, l) -> {
			Gravite gravite = switch (code) {
				case "mach.outil_sans_cargo", "mach.outil_plein", "mach.outil_gene", "mach.outil_limite", "mach.outil_tete" -> Gravite.ATTENTION;
				case "mach.outil_proprio" -> Gravite.PANNE;
				default -> Gravite.NOTE;
			};
			@Nullable Remede remede = code.endsWith("_eteint") || code.endsWith("_eteinte") ? Remede.allumer(question(code, l.size()), null, l) : null;
			fiches.ajouter(code, code, "groupe", gravite, l.stream().map(SEBlockEntity::gridPos).toList(), remede, l.size() == 1 ? Textes.nom(l.getFirst()) : t("mach.machines", l.size()), l.size());
		});
	}

	private static Component question(String code, int n) {
		return switch (code) {
			case "mach.lampe_eteinte" -> t("mach.lampe_eteinte.question", n);
			case "mach.projecteur_eteint" -> t("mach.projecteur_eteint.question", n);
			default -> t("mach.outil_eteint.question", n);
		};
	}
}
