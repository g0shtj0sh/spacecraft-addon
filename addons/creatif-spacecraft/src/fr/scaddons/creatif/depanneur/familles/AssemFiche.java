package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import java.util.Collection;
import net.minecraft.core.BlockPos;

/** Les fiches d'Assemblage : titre, cause, geste et détail se lisent sous le code. */
final class AssemFiche {
	private AssemFiche() {}

	static Panne fiche(String code, String sujet, Gravite gravite, BlockPos cible, Object... args) {
		return Panne.de(Famille.ASSEM, code, sujet, gravite, cible)
			.noms(t(code + ".titre"), t(code + ".court"), t(code + ".etiquette"))
			.texte(t(code + ".cause", args), t(code + ".geste", args)).detail(t(code + ".detail", args));
	}

	static Panne boites(String code, Gravite gravite, Collection<BlockPos> cases, Object... args) {
		return fiche(code, "blocs", gravite, cases.iterator().next(), args).forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases));
	}

	static Panne repare(Panne p, String code) { return p.repare(t(code + ".repare"), t(code + ".repare_texte")); }
}
