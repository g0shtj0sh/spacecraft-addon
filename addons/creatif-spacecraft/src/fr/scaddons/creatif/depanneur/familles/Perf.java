package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.nombre;
import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.config.ServerConfigData;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.mech.WheelSuspensionBlockEntity;
import com.spacecraft.grid.staticgrid.StaticGrid;
import com.spacecraft.logic.ActionSlot;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.logic.InteriorLightBlockEntity;
import com.spacecraft.logic.TimerBlockEntity;
import com.spacecraft.logic.program.ProgrammableBlockEntity;
import com.spacecraft.logic.terminal.TerminalSettings;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.light.ShipLightEngine;
import com.spacecraft.ship.physics.world.ShipPhysicsWorld;
import com.spacecraft.ship.wheel.WheelSet;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Droits;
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
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Ce qui pèse sur le serveur ou approche une limite. Rien n'est cassé ici : notes et alertes seulement. */
public final class Perf implements Controle {
	/** Repères de confort, sans limite du jeu derrière : une note. */
	private static final int BEAUCOUP_DE_MACHINES = 500, BEAUCOUP_DE_PARTIES = 10;
	/** Sous ce délai (ticks), une minuterie qui se relance tourne « vite » ; à partir de tant de boucles, c'est une alerte. */
	private static final int BOUCLE_RAPIDE = 20, BEAUCOUP_DE_MINUTERIES = 8, BEAUCOUP_DE_PROGRAMMES = 4;

	@Override public Famille famille() { return Famille.PERF; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		List<BlockPos> minuteries = new ArrayList<>(), programmes = new ArrayList<>(), roues = new ArrayList<>(), lampes = new ArrayList<>();
		return List.of(
			Etape.pourChaque(() -> vue.machines, (SEBlockEntity be) -> {
				switch (be) {
					case TimerBlockEntity m when boucle(m) -> minuteries.add(m.gridPos());
					case ProgrammableBlockEntity p when p.frequency() == ProgrammableBlockEntity.Frequency.TICK_1 && p.state() == ProgrammableBlockEntity.State.READY -> programmes.add(p.gridPos());
					case WheelSuspensionBlockEntity r -> roues.add(r.gridPos());
					case InteriorLightBlockEntity l -> lampes.add(l.gridPos());
					default -> {}
				}
			}),
			Etape.une(() -> {
				if (!minuteries.isEmpty()) blocs(vue, rapport, "perf.minuteries", minuteries.size() >= BEAUCOUP_DE_MINUTERIES ? Gravite.ATTENTION : Gravite.NOTE, minuteries, minuteries.size());
				if (!programmes.isEmpty()) blocs(vue, rapport, "perf.programmes", programmes.size() >= BEAUCOUP_DE_PROGRAMMES ? Gravite.ATTENTION : Gravite.NOTE, programmes, programmes.size());
				// À bord, la famille Assemblage le dit déjà (assem.trop_roues).
				if (vue.vaisseau == null && roues.size() > WheelSet.MAX_WHEELS) blocs(vue, rapport, "perf.roues", Gravite.ATTENTION, roues, roues.size(), WheelSet.MAX_WHEELS);
				taille(vue, rapport);
				if (vue.vaisseau != null) lumiere(vue, rapport, vue.vaisseau, lampes);
			}),
			Etape.une(() -> { if (vue.vaisseau != null) portes(vue, rapport, vue.vaisseau); }),
			Etape.une(() -> { if (vue.principale) construction(vue, rapport); }));
	}

	/** Une minuterie qui se relance elle-même très vite. */
	private static boolean boucle(TimerBlockEntity m) {
		if (!m.isWorking() || m.failed() || m.delayTicks() >= BOUCLE_RAPIDE || !m.running() && m.fired() == 0) return false;
		for (int i = 0; i < m.actionListCount(); i++) for (var caze : m.actionList(i).slots())
			if (caze.isPresent() && relance(caze.get(), m.assignedBlockId())) return true;
		return false;
	}
	private static boolean relance(ActionSlot caze, long id) { return id != 0 && caze.actionId().equals("start") && caze.target() instanceof ActionTarget.BlockRef bloc && bloc.blockId() == id; }

	private static Panne fiche(Vue vue, String code, Gravite gravite, List<BlockPos> cases, Object... args) {
		return Panne.de(Famille.PERF, code, "grille", gravite, cases.isEmpty() ? vue.visee : cases.getFirst())
			.noms(t(code + ".titre"), t(code + ".court"), t(code + ".etiquette"))
			.texte(t(code + ".cause", args), t(code + ".geste")).detail(t(code + ".detail"))
			.repare(t(code + ".repare"), t(code + ".repare_texte"))
			.forme(Forme.boites(Forme.ORANGE, cases)).poids(3);
	}
	private static void blocs(Vue vue, Rapport rapport, String code, Gravite gravite, List<BlockPos> cases, Object... args) { rapport.ajouter(vue, fiche(vue, code, gravite, cases, args)); }

	/** Taille face aux réglages du serveur ; base au sol plus grande que ce que le jeu relie. */
	private static void taille(Vue vue, Rapport rapport) {
		if (vue.vaisseau == null) {
			if (vue.ctx.grid() instanceof StaticGrid base && base.truncated()) blocs(vue, rapport, "perf.base_coupee", Gravite.ATTENTION, List.of(), com.spacecraft.grid.GridMembership.MAX_GRID_BLOCKS);
			return;
		}
		int blocs = vue.vaisseau.getStorage().blockCount(), max = ShipSettings.MAX_BLOCKS.get(), assemblage = ShipSettings.assemblyLimit();
		if (max > 0 && blocs >= max) rapport.ajouter(vue, fiche(vue, "perf.taille", Gravite.ATTENTION, List.of(), blocs, max));
		else if (max > 0 && blocs >= max * 0.9) rapport.ajouter(vue, fiche(vue, "perf.taille", Gravite.NOTE, List.of(), blocs, max));
		if (blocs > assemblage) rapport.ajouter(vue, fiche(vue, "perf.reassemblage", Gravite.NOTE, List.of(), blocs, assemblage));
	}

	private static void lumiere(Vue vue, Rapport rapport, ShipEntity vaisseau, List<BlockPos> lampes) {
		BoundingBox b = vaisseau.getStorage().bounds();
		if (b == null || (long) (b.getXSpan() + 2) * (b.getYSpan() + 2) * (b.getZSpan() + 2) <= ShipLightEngine.MAX_CELLS) return;
		rapport.ajouter(vue, fiche(vue, "perf.lumiere", lampes.isEmpty() ? Gravite.NOTE : Gravite.ATTENTION, lampes, b.getXSpan(), b.getYSpan(), b.getZSpan()));
	}

	/** Objets et créatures que le vaisseau emporte, face aux maximums du serveur. */
	private static void portes(Vue vue, Rapport rapport, ShipEntity vaisseau) {
		int[] n = new int[2];
		for (Entity e : vue.niveau.getEntities((Entity) null, vaisseau.getBoundingBox().inflate(8), e -> e instanceof ItemEntity || e instanceof Mob)) {
			var attache = ShipAttachable.of(e);
			if (attache != null && attache.shipId == vaisseau.getId()) n[e instanceof ItemEntity ? 0 : 1]++;
		}
		porte(vue, rapport, "perf.objets", n[0], ShipSettings.carriedItemsPerShip);
		porte(vue, rapport, "perf.creatures", n[1], ShipSettings.carriedMobsPerShip);
	}
	private static void porte(Vue vue, Rapport rapport, String code, int combien, int max) {
		if (combien > 0 && combien >= max * 3 / 4) rapport.ajouter(vue, fiche(vue, code, combien >= max ? Gravite.ATTENTION : Gravite.NOTE, List.of(), combien, max));
	}

	/** Ce qui compte pour la construction entière, et les chiffres du rapport. */
	private static void construction(Vue vue, Rapport rapport) {
		int machines = 0;
		for (var membre : vue.construction.members()) machines += membre.grid().blockEntities().size();
		int parties = vue.construction.members().size(), listees = TerminalSettings.MAX_BLOCKS.get();
		if (machines >= BEAUCOUP_DE_MACHINES) rapport.ajouter(vue, fiche(vue, "perf.machines", Gravite.NOTE, List.of(), machines));
		if (parties >= BEAUCOUP_DE_PARTIES) rapport.ajouter(vue, fiche(vue, "perf.parties", Gravite.NOTE, List.of(), parties));
		if (machines > listees) rapport.ajouter(vue, fiche(vue, "perf.terminal", Gravite.ATTENTION, List.of(), machines, listees).remede(liste(vue, machines)));

		if (vue.vaisseau != null) {
			rapport.chiffre(t("perf.chiffre.vaisseau", vue.vaisseau.getStorage().blockCount(), nombre(vue.vaisseau.getMass() / 1000), vue.vaisseau.getStorage().sectionKeys().size()));
			rapport.chiffre(t("perf.chiffre.vitesse", nombre(ShipSettings.maxLinearSpeed)));
			var physique = ShipPhysicsWorld.get(vue.niveau);
			rapport.chiffre(t("perf.chiffre.physique", nombre(physique.lastStepNanos() / 1.0E6)));
		} else rapport.chiffre(t("perf.chiffre.base", vue.cases().size()));
		rapport.chiffre(t("perf.chiffre.machines", machines, parties));
	}

	/** Monter la limite du menu K, pour les opérateurs. */
	private static Remede liste(Vue vue, int machines) {
		var reglage = TerminalSettings.MAX_BLOCKS;
		if (machines > reglage.max() || !ShipOwnership.isOperator(vue.joueur)) return null;
		int voulu = Math.min(reglage.max(), (machines / 500 + 1) * 500);
		Component question = t("perf.terminal.question", voulu);
		return Remede.libre(Textes.t("bouton.regler"), question, t("perf.terminal.suite"), List.of(), (joueur, v) -> {
			Component non = Droits.operateur(joueur);
			if (non != null) return Remede.Resultat.refus(non);
			int avant = reglage.get();
			regler(joueur, voulu);
			return Remede.Resultat.fait(j -> {
				Component n = Droits.operateur(j);
				if (n != null) return n;
				if (reglage.get() != voulu) return Textes.t("annuler.change");
				regler(j, avant);
				return null;
			});
		});
	}
	private static void regler(ServerPlayer joueur, int valeur) {
		TerminalSettings.MAX_BLOCKS.set(valeur);
		ServerConfigData.store(joueur.level().getServer());
	}
}
