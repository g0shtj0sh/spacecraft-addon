package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.grid.gas.GasPool;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Les fiches que seul « Décollage » montre : ailleurs, ce ne sont pas des pannes. */
public final class VolFiche {
	private VolFiche() {}

	public static Panne aucun(Vue vue) { return PoussFiche.fiche("pouss.aucun", "vaisseau", Gravite.PANNE, vue.visee).poids(7); }
	public static Panne poste(Vue vue) {
		return Panne.de(Famille.CMD, "cmd.sans_poste", "vaisseau", Gravite.PANNE, vue.visee).noms(t("cmd.sans_poste.titre"), t("cmd.sans_poste.court"), t("cmd.sans_poste.etiquette"))
			.texte(t("cmd.sans_poste.cause"), t("cmd.sans_poste.geste")).detail(t("cmd.sans_poste.detail")).poids(10);
	}
	/** {@code porte} : ce que les propulseurs qui marchent soulèvent ici (kg). */
	public static Panne force(Vue vue, double masse, double porte) { return PoussFiche.fiche("pouss.force", "vaisseau", Gravite.PANNE, vue.visee, Textes.nombre(masse / 1000), Textes.nombre(porte / 1000)).poids(9); }
	public static Panne peu(Vue vue, double minutes) { return PoussFiche.fiche("pouss.peu_h2", "vaisseau", Gravite.ATTENTION, vue.visee, Textes.nombre(Math.max(.1, minutes))).poids(6); }
	/** L'hydrogène que ce propulseur peut atteindre ; null sans tube. */
	public static @Nullable GasPool cuves(Vue vue, ThrusterBlockEntity p, Map<ConveyorNetwork, GasPool> lues) { return Pouss.cuves(vue, p, lues); }
}
