package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.MachineBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.MultiCellBlock;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Blocs pas finis ou abîmés, puis chaque machine : pourquoi elle ne travaille pas. Sans courant : Énergie en parle. */
public final class Mach implements Controle {
	/** Une fiche par bloc jusque-là ; au-delà, une seule fiche pour tous. */
	private static final int SEPARES = 4;

	@Override public Famille famille() { return Famille.MACH; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		List<BlockPos> arretes = new ArrayList<>(), marchent = new ArrayList<>();
		List<BlockPos> debris = new ArrayList<>();
		MachFiche fiches = new MachFiche(Famille.MACH);
		MachProduction production = new MachProduction(vue, fiches);
		MachBord bord = new MachBord(vue, fiches);
		MachPortes portes = new MachPortes(vue, fiches);
		MachPostes postes = new MachPostes(vue, fiches);
		return List.of(
			Etape.pourChaque(vue::cases, (Long c) -> {
				BlockPos pos = BlockPos.of(c);
				BlockState etat = vue.etat(pos);
				if (MultiCellBlock.isDebris(vue.ctx, pos)) { debris.add(pos); return; }
				postes.siege(pos);
				if (BuildStage.isComplete(etat) || !MultiCellBlock.owner(vue.ctx, pos).equals(pos)) return;
				// Base partagée : la machine d'un autre joueur n'est pas lue, ni proposée à la réparation.
				if (vue.ctx.getBlockEntity(pos) instanceof SEBlockEntity a && !vue.lisible(a)) return;
				boolean marche = vue.ctx.getBlockEntity(pos) instanceof SEBlockEntity be ? be.isFunctional() : BuildStage.isOperational(etat);
				(marche ? marchent : arretes).add(pos);
			}),
			Etape.pourChaque(() -> vue.machines, (SEBlockEntity be) -> {
				if (be instanceof MachineBlockEntity m) production.noter(m);
				bord.noter(be);
				portes.noter(be);
				postes.station(be);
			}),
			Etape.une(() -> {
				production.conclure();
				bord.conclure();
				portes.conclure();
				postes.conclure();
				if (!debris.isEmpty()) fiches.ajouter("mach.debris", "mach.debris", "debris", Gravite.NOTE, debris, null, debris.size());
				fiches.rendre(vue, rapport);
				blocs(vue, rapport, arretes, "mach.inacheve", Gravite.PANNE);
				blocs(vue, rapport, marchent, "mach.abime", Gravite.ATTENTION);
			}));
	}

	private static void blocs(Vue vue, Rapport rapport, List<BlockPos> cases, String code, Gravite gravite) {
		if (cases.isEmpty()) return;
		if (cases.size() <= SEPARES) { for (BlockPos p : cases) fiche(vue, rapport, List.of(p), code, code, gravite, "bloc:" + p.asLong()); return; }
		fiche(vue, rapport, cases, code, code + ".lot", gravite, "blocs");
	}

	private static void fiche(Vue vue, Rapport rapport, List<BlockPos> cases, String code, String cle, Gravite gravite, String sujet) {
		Object quoi = cases.size() == 1 ? nom(vue, cases.getFirst()) : cases.size();
		rapport.ajouter(vue, Panne.de(Famille.MACH, code, sujet, gravite, cases.getFirst())
			.noms(t(cle + ".titre", quoi), t(cle + ".court"), t(cle + ".etiquette"))
			.texte(t(cle + ".cause", quoi), t(cle + ".geste")).detail(t(cle + ".detail"))
			.repare(t(cle + ".repare"), t(cle + ".repare_texte"))
			.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases))
			.remede(Remede.souder(t(cle + ".question", quoi), cases, vue.joueur.hasInfiniteMaterials())).poids(8));
	}

	private static net.minecraft.network.chat.Component nom(Vue vue, BlockPos pos) { return vue.ctx.getBlockEntity(pos) instanceof SEBlockEntity be ? Textes.nom(be) : Textes.nom(vue.etat(pos)); }
}
