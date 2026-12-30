package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.blueprint.BlueprintLibrary;
import com.spacecraft.blueprint.BlueprintRef;
import com.spacecraft.blueprint.BlueprintFileNames;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.ProtectedBlueprints;
import com.spacecraft.blueprint.UploadedBlueprints;
import com.spacecraft.blueprint.BlueprintSettings;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.blueprint.ProjectedPlan;
import com.spacecraft.blueprint.ProjectionCompare;
import com.spacecraft.blueprint.ProjectionLayers;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.tools.ShipToolBlockEntity;
import com.spacecraft.tools.ShipToolKind;
import com.spacecraft.tools.ShipToolStatus;
import fr.scaddons.creatif.Creatif;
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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Plan tenu en main et projecteurs : pourquoi la construction n'avance pas. */
public final class Plan implements Controle {
	@Override public Famille famille() { return Famille.PLAN; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		List<Etape> etapes = new ArrayList<>();
		if (vue.principale) etapes.add(enMain(vue, rapport));
		List<Projet> projets = new ArrayList<>();
		for (ProjectorBlockEntity p : vue.machines(ProjectorBlockEntity.class)) {
			Vue.Muet muet = vue.muet(p);
			if (muet != Vue.Muet.INACHEVE && muet != Vue.Muet.ABIME && projets.size() < 3) projets.add(new Projet(vue, rapport, p));
		}
		for (Projet j : projets) {
			etapes.add(Etape.une(j::ouvrir));
			etapes.add(Etape.pourChaque(() -> j.cases, j::comparer));
			etapes.add(Etape.une(j::aligner));
			etapes.add(Etape.pourChaque(() -> j.autres, j::comparerAlignee));
			etapes.add(Etape.une(j::conclure));
		}
		return etapes;
	}

	/** Au démarrage du serveur : le bilan d'un projecteur, sans attendre qu'il ait du courant (voir {@link fr.scaddons.creatif.depanneur.Prechauffe}). */
	public static void preparer(Vue vue, ProjectorBlockEntity p, BlueprintData plan) {
		p.setPlan(plan);
		Projet j = new Projet(vue, new Rapport(), p);
		ProjectedPlan projection = p.projection();
		if (projection != null) j.lire(projection);
		j.cases.stream().limit(400).forEach(j::comparer);
		j.aligner();
		j.autres.stream().limit(400).forEach(j::comparerAlignee);
		j.conclure();
		// Un plan qui n'existe pas : cherché puis demandé pour de vrai, la réponse ne sert à rien.
		UUID absent = new UUID(0, 0);
		fichier(vue.niveau.getServer(), absent);
		demander(BlueprintLibrary.get(vue.niveau.getServer()).root().resolve(absent + BlueprintFileNames.EXTENSION));
		fiche("plan.illisible", "main", Gravite.ATTENTION, vue.visee);
	}

	private record Case(BlockPos pos, ProjectedPlan.Cell cell) {}

	private static List<Case> cases(ProjectedPlan projection) {
		List<Case> l = new ArrayList<>();
		projection.forEachCell((pos, cell) -> l.add(new Case(pos.immutable(), cell)));
		return l;
	}

	/** Ce que dit le fichier d'un plan : le plan ; sinon {@code absent}, ou refusé. */
	private record Lu(@Nullable BlueprintData plan, boolean absent) {}

	/** Le plan en main : introuvable, d'une autre version, trop grand ou troué. Son fichier est lu dans un autre fil : jusqu'à 30 ms pour un gros vaisseau. */
	private static Etape enMain(Vue vue, Rapport rapport) {
		return new Etape() {
			private CompletableFuture<Lu> lecture;
			private BlueprintRef ref;
			@Override public boolean avancer(long fin) {
				if (lecture == null) {
					for (InteractionHand main : InteractionHand.values()) if (ref == null) ref = BlueprintItem.ref(vue.joueur.getItemInHand(main));
					if (ref == null) return true;
					Path fichier = fichier(vue.niveau.getServer(), ref.id());
					if (fichier == null) { rapport.ajouter(vue, fiche("plan.introuvable", "main", Gravite.NOTE, vue.visee)); return true; }
					lecture = demander(fichier);
				}
				if (!lecture.isDone()) return false;
				Lu lu = lecture.isCompletedExceptionally() ? null : lecture.join();
				if (lu == null) rapport.impossible(Famille.PLAN, t("erreur_interne", "BlueprintFiles"));
				// Comme le jeu : un fichier qui porte un autre plan compte pour absent.
				else if (lu.absent || lu.plan != null && !lu.plan.id().equals(ref.id())) rapport.ajouter(vue, fiche("plan.introuvable", "main", Gravite.NOTE, vue.visee));
				else if (lu.plan == null) rapport.ajouter(vue, fiche("plan.illisible", "main", Gravite.ATTENTION, vue.visee));
				else juger(vue, rapport, ref, lu.plan);
				return true;
			}
		};
	}

	/** Le fichier d'un plan, cherché où le jeu le cherche et dans le même ordre : copies protégées, plans reçus des joueurs, bibliothèque. */
	private static @Nullable Path fichier(MinecraftServer serveur, UUID id) {
		for (UploadedBlueprints depot : List.of(ProtectedBlueprints.store(serveur), UploadedBlueprints.get(serveur))) {
			UploadedBlueprints.Entry e = depot.entry(id).orElse(null);
			if (e != null) return depot.root().resolve(e.owner().toString()).resolve(id + BlueprintFileNames.EXTENSION);
		}
		return BlueprintLibrary.get(serveur).file(id).orElse(null);
	}

	private static CompletableFuture<Lu> demander(Path fichier) { return CompletableFuture.supplyAsync(() -> lire(fichier), Util.ioPool()).completeOnTimeout(null, 10, TimeUnit.SECONDS); }

	private static Lu lire(Path fichier) {
		try {
			BlueprintData plan = BlueprintFiles.read(fichier).data();
			// Comptés ici : le plan les garde, le fil du serveur ne fait que les lire.
			plan.totalBlockCount(); plan.totalSectionCount();
			return new Lu(plan, false);
		} catch (BlueprintFiles.PlanFileException e) { return new Lu(null, e.problem() == BlueprintFiles.Problem.MISSING); }
	}

	private static void juger(Vue vue, Rapport rapport, BlueprintRef ref, BlueprintData plan) {
		BlueprintSettings.Limits limites = BlueprintSettings.Limits.current();
		int blocs = plan.totalBlockCount();
		if (blocs > limites.maxBlocks() || plan.totalSectionCount() > limites.maxSections()) {
			boolean nombre = blocs > limites.maxBlocks();
			Object a = nombre ? blocs : plan.totalSectionCount(), b = nombre ? limites.maxBlocks() : limites.maxSections();
			rapport.ajouter(vue, fiche("plan.trop_grand", "main", Gravite.ATTENTION, vue.visee).texte(t(nombre ? "plan.trop_grand.cause" : "plan.trop_grand.cause_etale", a, b), t("plan.trop_grand.geste")));
		} else if (blocs < ref.blocks()) {
			rapport.ajouter(vue, fiche("plan.incomplet", "main", Gravite.ATTENTION, vue.visee).texte(t("plan.incomplet.cause", ref.blocks() - blocs), t("plan.incomplet.geste")));
		}
	}

	private static Panne fiche(String cle, String sujet, Gravite gravite, BlockPos pos, Object... args) {
		return Panne.de(Famille.PLAN, cle, sujet, gravite, pos).noms(t(cle + ".titre"), t(cle + ".court"), t(cle + ".etiquette"))
			.texte(t(cle + ".cause", args), t(cle + ".geste"));
	}

	/** Un projecteur et le bilan de sa projection, case par case. */
	private static final class Projet {
		final Vue vue;
		final Rapport rapport;
		final ProjectorBlockEntity p;
		final List<Case> cases = new ArrayList<>(), autres = new ArrayList<>();
		private final List<BlockPos> conflits = new ArrayList<>(), impossibles = new ArrayList<>(), flottants = new ArrayList<>(), main_ = new ArrayList<>();
		/** Composants à fournir pour les cases montrées. */
		private final Map<Item, Integer> besoin = new LinkedHashMap<>();
		private ProjectionLayers.@Nullable Filter couches;
		private ProjectionCompare.@Nullable Reader lecteur;
		private ProjectionCompare.@Nullable Rules regles;
		private int bons, restants, caches, poser, souder, bonsAlignes, conflitsAlignes;
		private boolean reglagesPerdus, eteint;

		Projet(Vue vue, Rapport rapport, ProjectorBlockEntity p) { this.vue = vue; this.rapport = rapport; this.p = p; }

		private String sujet() { return "projecteur:" + p.gridPos().asLong(); }
		private Panne fiche(String cle, Gravite gravite, Object... args) {
			return Plan.fiche(cle, sujet(), gravite, p.gridPos(), args).forme(Forme.boite(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, p.gridPos()));
		}

		void ouvrir() {
			if (p.isRemoved() || p.gridContext() == null) return;
			if (p.plan() == null) { rapport.ajouter(vue, fiche("plan.vide", Gravite.NOTE)); return; }
			ProjectedPlan projection = p.projection();
			if (projection == null) return;
			eteint = vue.muet(p) == Vue.Muet.ETEINT;
			if (!eteint && !p.isProjecting()) {
				rapport.ajouter(vue, fiche("plan.sans_courant", Gravite.ATTENTION).cacheePar("elec.sans_courant", "elec.manque"));
				return;
			}
			lire(projection);
		}

		private void lire(ProjectedPlan projection) {
			couches = p.layers().filter(projection);
			lecteur = ProjectionService.reader(p.gridContext());
			regles = ProjectionService.rules(p.gridContext());
			cases.addAll(cases(projection));
		}

		void comparer(Case c) {
			ProjectionCompare.Status s = ProjectionCompare.status(c.cell, c.pos, lecteur, regles);
			if (s == ProjectionCompare.Status.BUILT) { bons++; return; }
			if (s == ProjectionCompare.Status.UNKNOWN || s == ProjectionCompare.Status.WAITING) return;
			if (s == ProjectionCompare.Status.INDICATIVE) { main_.add(c.pos); return; }
			restants++;
			if (!couches.cell(c.pos, c.cell)) { caches++; return; }
			BlockState voulu = c.cell.projected();
			if (voulu != null && regle(voulu.getBlock())) reglagesPerdus = true;
			switch (s) {
				case CONFLICT -> conflits.add(c.pos);
				case UNROTATABLE -> impossibles.add(c.pos);
				case FLOATING -> { flottants.add(c.pos); composants(voulu, 0); }
				case MISSING -> { poser++; composants(voulu, 0); }
				case WELD -> {
					souder++;
					ConstructionState etat = ConstructionService.read(p.gridContext(), c.pos);
					if (etat != null && MultiCellBlock.owner(p.gridContext(), c.pos).equals(c.pos)) composants(p.gridContext().getBlockState(c.pos), etat.mounted());
				}
				default -> {}
			}
		}

		private static boolean regle(Block b) {
			return b == ModBlocks.PROGRAMMABLE_BLOCK || b == ModBlocks.TIMER_BLOCK || b == ModBlocks.SENSOR || b == ModBlocks.EVENT_CONTROLLER || b == ModBlocks.BUTTON_PANEL;
		}

		private void composants(@Nullable BlockState etat, int montes) {
			if (etat == null || MultiCellBlock.isSecondary(etat)) return;
			ConstructionDefinition def = ConstructionDefinitions.get(etat);
			if (def != null) for (int i = montes; i < def.unitCount(); i++) besoin.merge(def.unit(i), 1, Integer::sum);
		}

		/** Décalée ou tournée : on compare aussi la position d'origine. */
		void aligner() {
			BlueprintData plan = p.plan();
			if (lecteur == null || plan == null || p.offset().equals(BlockPos.ZERO) && p.rotationIndex() == 0) return;
			autres.addAll(cases(new ProjectedPlan(plan, BlueprintTransform.of(p.gridPos(), p.facing(), plan.anchor(), plan.anchorFacing(), BlockPos.ZERO, AxisRotation.byIndex(0)))));
		}

		void comparerAlignee(Case c) {
			ProjectionCompare.Status s = ProjectionCompare.status(c.cell, c.pos, lecteur, regles);
			if (s == ProjectionCompare.Status.BUILT) bonsAlignes++;
			else if (s == ProjectionCompare.Status.CONFLICT) conflitsAlignes++;
		}

		void conclure() {
			if (lecteur == null) return;
			if (eteint) {
				if (restants > 0) rapport.ajouter(vue, fiche("plan.eteint", Gravite.ATTENTION, restants)
					.repare(t("plan.eteint.repare"), t("plan.eteint.repare_texte")).remede(Remede.allumer(t("plan.eteint.question"), null, List.of(p))));
				return;
			}
			if (!autres.isEmpty() && bonsAlignes >= bons + 3 && conflitsAlignes <= conflits.size()) {
				List<Remede.Reglage<?>> reglages = List.of(new Remede.Reglage<>(p, p::offset, p::setOffset, BlockPos.ZERO), new Remede.Reglage<>(p, p::rotationIndex, p::setRotationIndex, 0));
				BlockPos o = p.offset();
				rapport.ajouter(vue, fiche("plan.decale", Gravite.ATTENTION, o.getX(), o.getY(), o.getZ()).poids(8)
					.repare(t("plan.decale.repare"), t("plan.decale.repare_texte")).remede(Remede.reglages(t("bouton.regler"), t("plan.decale.question"), t("plan.decale.suite"), reglages)));
				return;
			}
			if (!conflits.isEmpty()) rapport.ajouter(vue, fiche("plan.case_prise", Gravite.ATTENTION, conflits.size()).forme(Forme.boites(Forme.ROUGE, conflits)).poids(7));
			if (!impossibles.isEmpty()) rapport.ajouter(vue, fiche("plan.sens", Gravite.ATTENTION, impossibles.size()).forme(Forme.boites(Forme.ORANGE, impossibles)).poids(6));
			if (caches > 0) {
				boolean bloque = caches == restants;
				rapport.ajouter(vue, fiche("plan.couches", bloque ? Gravite.ATTENTION : Gravite.NOTE, caches).repare(t("plan.couches.repare"), t("plan.couches.repare_texte"))
					.remede(Remede.reglage(t("bouton.regler"), t("plan.couches.question"), t("plan.couches.suite"), p, p::layers, p::setLayers, ProjectionLayers.ALL)));
			}
			if (!flottants.isEmpty() && poser == 0 && souder == 0) rapport.ajouter(vue, fiche("plan.flottants", Gravite.ATTENTION, flottants.size()).forme(Forme.boites(Forme.ORANGE, flottants)));
			if (!main_.isEmpty()) rapport.ajouter(vue, fiche("plan.a_la_main", Gravite.NOTE, main_.size()).forme(Forme.boites(Forme.ORANGE, main_)));
			int parties = p.report().waitingParts();
			if (parties > 0) rapport.ajouter(vue, fiche("plan.tete", Gravite.NOTE, parties));
			if (reglagesPerdus) rapport.ajouter(vue, fiche("plan.sans_reglages", Gravite.NOTE));
			if (restants > caches && vue.joueur.isCreative() && ProjectionService.creativeRefusal(vue.joueur, p) != null) rapport.ajouter(vue, fiche("plan.creatif", Gravite.NOTE));
			soudure();
		}

		/** Soudeuses de la construction : réseau, composants, refus du jeu. */
		private void soudure() {
			if (poser + souder + flottants.size() == 0) return;
			List<ShipToolBlockEntity> actives = new ArrayList<>();
			Map<Item, Integer> stock = new LinkedHashMap<>();
			for (var membre : vue.construction.members()) for (SEBlockEntity be : membre.grid().blockEntities()) {
				if (be instanceof ShipToolBlockEntity o && o.kind() == ShipToolKind.WELDER && o.isActive()) actives.add(o);
				if (be instanceof Container c) compter(c, stock, be instanceof CargoContainerBlockEntity && Creatif.is(be));
			}
			compter(vue.joueur.getInventory(), stock, false);
			// La soudeuse créative ne prend aucun composant.
			boolean gratuite = actives.stream().anyMatch(Creatif::is);
			for (ShipToolBlockEntity o : actives) {
				ShipToolStatus s = o.status();
				if (s == ShipToolStatus.SHIP_LIMIT || s == ShipToolStatus.SHIP_SIZE || s == ShipToolStatus.OBSTRUCTED || s == ShipToolStatus.HEAD_REFUSED) {
					rapport.ajouter(vue, fiche("plan.soudeuse_refus", Gravite.ATTENTION, Component.translatable(s.translationKey())));
					break;
				}
			}
			List<Map.Entry<Item, Integer>> manque = besoin.entrySet().stream().map(e -> Map.entry(e.getKey(), e.getValue() - stock.getOrDefault(e.getKey(), 0)))
				.filter(e -> e.getValue() > 0).sorted(Comparator.comparingInt((Map.Entry<Item, Integer> e) -> -e.getValue())).toList();
			if (manque.isEmpty() || gratuite) return;
			if (!actives.isEmpty() && actives.stream().allMatch(this::isolee)) {
				rapport.ajouter(vue, fiche("plan.soudeuse_reseau", Gravite.ATTENTION).forme(Forme.boites(Forme.ORANGE, actives.stream().filter(o -> o.gridContext() == vue.ctx).map(SEBlockEntity::gridPos).toList())));
				return;
			}
			var premier = manque.getFirst();
			Component liste = Component.empty();
			for (var e : manque.stream().limit(4).toList()) liste = liste.copy().append(liste.getSiblings().isEmpty() ? "" : ", ").append(t("plan.composants.un", e.getValue(), new ItemStack(e.getKey()).getHoverName()));
			rapport.ajouter(vue, fiche("plan.composants", actives.isEmpty() ? Gravite.NOTE : Gravite.ATTENTION, premier.getValue(), new ItemStack(premier.getKey()).getHoverName())
				.detail(t("plan.composants.detail", liste)));
		}

		/** Rien en réserve et aucun autre stock au bout de ses tubes. */
		private boolean isolee(ShipToolBlockEntity o) {
			if (!o.isEmpty() || o.gridContext() == null) return false;
			ConveyorNetwork reseau = o.gridContext().grid().conveyorNetwork(o.gridPos());
			return reseau == null || reseau.endpoints().stream().allMatch(e -> e == o);
		}

		/** {@code sansFin} : conteneur créatif, ce qu'on y prend ne diminue jamais. */
		private static void compter(Container c, Map<Item, Integer> stock, boolean sansFin) {
			for (int i = 0; i < c.getContainerSize(); i++) {
				ItemStack s = c.getItem(i);
				if (!s.isEmpty()) stock.merge(s.getItem(), sansFin ? 1_000_000 : s.getCount(), Integer::sum);
			}
		}
	}
}
