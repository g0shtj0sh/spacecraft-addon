package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.List;
import net.minecraft.core.BlockPos;

/** Les listes d'actions (ce que font minuteries, boutons, capteurs, contrôleurs, postes), puis les blocs de commande eux-mêmes. */
public final class Cmd implements Controle {
	@Override public Famille famille() { return Famille.CMD; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		CmdListes listes = new CmdListes(vue, rapport);
		CmdAppareils appareils = new CmdAppareils(vue, rapport, listes);
		return List.of(
			Etape.pourChaque(() -> vue.machines, listes::lire), Etape.une(listes::conclure),
			Etape.pourChaque(() -> vue.machines, appareils::lire), Etape.une(appareils::conclure),
			Etape.pourChaque(appareils::antennesAVoir, appareils::antenne), Etape.une(appareils::distance));
	}

	/** Titre, court, étiquette, cause, geste et détail pris sous {@code cle} ; les mêmes valeurs servent à chaque phrase. */
	static Panne fiche(String code, String cle, String sujet, Gravite gravite, List<BlockPos> cases, Object... args) {
		return Panne.de(Famille.CMD, code, sujet, gravite, cases.getFirst())
			.noms(t(cle + ".titre", args), t(cle + ".court", args), t(cle + ".etiquette", args))
			.texte(t(cle + ".cause", args), t(cle + ".geste", args)).detail(t(cle + ".detail", args))
			.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases));
	}
}
