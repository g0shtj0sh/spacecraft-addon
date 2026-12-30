package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.SEBlockEntity;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import net.minecraft.core.BlockPos;
import java.util.List;

/** Les fiches de Propulsion : titre, cause, geste et détail se lisent sous le code. */
final class PoussFiche {
	private PoussFiche() {}

	static Panne fiche(String code, String sujet, Gravite gravite, BlockPos cible, Object... args) {
		return Panne.de(Famille.POUSS, code, sujet, gravite, cible)
			.noms(t(code + ".titre"), t(code + ".court"), t(code + ".etiquette"))
			.texte(t(code + ".cause", args), t(code + ".geste", args)).detail(t(code + ".detail", args));
	}

	/** Fiche sur des blocs de la grille vérifiée : boîtes autour, visée sur le premier. */
	static Panne blocs(String code, Gravite gravite, List<? extends SEBlockEntity> blocs, Object... args) {
		List<BlockPos> cases = blocs.stream().map(SEBlockEntity::gridPos).toList();
		return fiche(code, "blocs", gravite, cases.getFirst(), args).forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases));
	}
}
