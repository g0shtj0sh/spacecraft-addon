package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** Fiches des familles Machines et Armement : une par cause, et six au plus par grille, les plus graves d'abord. */
final class MachFiche {
	private static final int FICHES = 6;
	private final Famille famille;
	private final List<Panne> pretes = new ArrayList<>();
	private final List<Gravite> gravites = new ArrayList<>();

	MachFiche(Famille famille) { this.famille = famille; }

	/** {@code quoi} : ce que reprennent le titre et la cause (nom ou nombre), puis les valeurs suivantes de la cause. */
	Panne ajouter(String code, String cle, String sujet, Gravite gravite, List<BlockPos> cases, @Nullable Remede remede, Object... quoi) {
		Panne p = Panne.de(famille, code, sujet, gravite, cases.getFirst())
			.noms(t(cle + ".titre", quoi), t(cle + ".court"), t(cle + ".etiquette"))
			.texte(t(cle + ".cause", quoi), t(cle + ".geste", quoi)).detail(t(cle + ".detail", quoi))
			.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases))
			.remede(remede);
		if (remede != null) p.repare(t(cle + ".repare"), t(cle + ".repare_texte"));
		pretes.add(p); gravites.add(gravite);
		return p;
	}

	/** Ni tube utile ni voisin : rien ne peut entrer ni sortir tout seul. */
	static boolean seule(Vue vue, BlockPos pos, Object soi) {
		var n = vue.ctx.grid().conveyorNetwork(pos);
		return n == null || n.gates().isEmpty() && n.sinks().isEmpty() && n.endpoints().stream().allMatch(e -> e == soi);
	}

	void rendre(Vue vue, Rapport rapport) {
		List<Integer> ordre = new ArrayList<>();
		for (int i = 0; i < pretes.size(); i++) ordre.add(i);
		ordre.sort(Comparator.comparing(gravites::get));
		for (int i : ordre.subList(0, Math.min(FICHES, ordre.size()))) rapport.ajouter(vue, pretes.get(i));
		pretes.clear(); gravites.clear();
	}
}
