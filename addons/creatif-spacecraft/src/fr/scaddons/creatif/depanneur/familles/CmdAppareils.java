package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.comms.TransmitterBlockEntity;
import com.spacecraft.content.blockentity.ship.CameraBlockEntity;
import com.spacecraft.content.blockentity.ship.RemoteControlBlockEntity;
import com.spacecraft.gps.TransmitterKind;
import com.spacecraft.logic.ActionList;
import com.spacecraft.logic.ActionListHolder;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.logic.ButtonPanelBlockEntity;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.EventControllerBlockEntity;
import com.spacecraft.logic.GridProperties;
import com.spacecraft.logic.PropertyDef;
import com.spacecraft.logic.PropertyRegistry;
import com.spacecraft.logic.SensorBlockEntity;
import com.spacecraft.logic.TimerBlockEntity;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.program.ProgrammableBlockEntity;
import com.spacecraft.logic.screen.ScreenNotice;
import com.spacecraft.logic.screen.ScreenSize;
import com.spacecraft.logic.screen.TextScreenBlockEntity;
import com.spacecraft.remote.RemoteSettings;
import com.spacecraft.remote.autopilot.AutopilotController;
import com.spacecraft.remote.autopilot.AutopilotData;
import com.spacecraft.remote.autopilot.AutopilotMode;
import com.spacecraft.remote.autopilot.AutopilotStop;
import com.spacecraft.remote.autopilot.Waypoint;
import com.spacecraft.script.ScreenPage;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Les blocs de commande eux-mêmes : éteints, minuteries, capteurs, contrôleurs, commande à distance, antennes, écrans. */
final class CmdAppareils {
	private static final Set<String> RATIOS = Set.of("charge", "fill");
	/** Raisons d'arrêt du pilote qui disent un ennui ; les autres sont des arrêts normaux. */
	private static final Set<AutopilotStop> ENNUIS = Set.of(AutopilotStop.INSUFFICIENT_THRUST, AutopilotStop.WRONG_DIMENSION, AutopilotStop.CAP,
		AutopilotStop.TARGET_EXPIRED, AutopilotStop.TARGET_LOST, AutopilotStop.TARGET_OTHER_LEVEL, AutopilotStop.TARGET_TOO_FAR, AutopilotStop.EXTERNAL, AutopilotStop.UNPOWERED);
	private static final int RELANCES_MAX = 200;

	private final Vue vue;
	private final Rapport rapport;
	private final CmdListes listes;
	/** Une fiche par code, avec tous les blocs qui ont ce défaut. */
	private final Map<String, List<SEBlockEntity>> lots = new LinkedHashMap<>();
	private final Map<Long, TimerBlockEntity> minuteries = new HashMap<>();
	private final List<RemoteControlBlockEntity> commandes = new ArrayList<>();
	private final List<TransmitterBlockEntity> antennes = new ArrayList<>();
	private final List<TextScreenBlockEntity> ecrans = new ArrayList<>();
	private boolean programmes;

	CmdAppareils(Vue vue, Rapport rapport, CmdListes listes) { this.vue = vue; this.rapport = rapport; this.listes = listes; }

	private void noter(String code, SEBlockEntity be) { lots.computeIfAbsent(code, k -> new ArrayList<>()).add(be); }

	private static boolean vide(ActionListHolder h) {
		for (int i = 0; i < h.actionListCount(); i++) if (!h.actionList(i).isEmpty()) return false;
		return true;
	}

	void lire(SEBlockEntity be) {
		if (be instanceof ProgrammableBlockEntity) programmes = true;
		if (be instanceof TimerBlockEntity m && m.isFunctional()) minuteries.put(m.blockId(), m);
		Vue.Muet muet = vue.muet(be);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		if (muet == Vue.Muet.ETEINT) { eteint(be); return; }
		switch (be) {
			case TimerBlockEntity m -> { if (m.failed()) noter("cmd.minuterie_erreur", m); }
			case ButtonPanelBlockEntity b -> { if (vide(b)) noter("cmd.boutons_vides", b); }
			/* Aucun filtre qui voie quelque chose : « vaisseaux étrangers » ne fait que trier « vaisseaux ». */
			case SensorBlockEntity s -> { if ((s.filters() & ~SensorBlockEntity.SHIPS_FOREIGN) == 0) noter(vide(s) ? "cmd.capteur_libre" : "cmd.capteur_filtres", s); }
			case EventControllerBlockEntity e -> { if (!vide(e)) controleur(e); }
			case RemoteControlBlockEntity r -> commandes.add(r);
			case TextScreenBlockEntity s -> ecrans.add(s);
			default -> {}
		}
	}

	private void eteint(SEBlockEntity be) {
		if (be instanceof RemoteControlBlockEntity || be instanceof ActionListHolder h && (be instanceof TimerBlockEntity || be instanceof SensorBlockEntity
			|| be instanceof EventControllerBlockEntity || be instanceof ButtonPanelBlockEntity) && !vide(h)) noter("cmd.eteint", be);
		else if (be instanceof TransmitterBlockEntity t && t.kind() == TransmitterKind.ANTENNA) noter("cmd.antenne_eteinte", be);
		else if (be instanceof TransmitterBlockEntity || be instanceof CameraBlockEntity || be instanceof TextScreenBlockEntity) noter("cmd.eteint_note", be);
	}

	// --- Contrôleur d'événements --------------------------------------------------------------------

	private void controleur(EventControllerBlockEntity e) {
		if (e.property().isEmpty() || e.targets().isEmpty()) { noter("cmd.controleur_vide", e); return; }
		if (vue.coupee()) return;
		boolean lisible = false, ratio = RATIOS.contains(e.property()), ouiNon = false;
		List<Integer> perdues = new ArrayList<>();
		List<ActionTarget> cibles = e.targets();
		for (int i = 0; i < cibles.size(); i++) {
			List<SEBlockEntity> blocs = new ArrayList<>();
			switch (cibles.get(i)) {
				case ActionTarget.BlockRef b -> { if (vue.construction.find(b.blockId()) instanceof Construct.Located l) blocs.add(l.blockEntity()); }
				case ActionTarget.GroupRef g -> vue.construction.group(g.name()).forEach(l -> blocs.add(l.blockEntity()));
				case ActionTarget.GridRef g -> {
					GridProperties.Def def = GridProperties.find(e.property());
					if (def != null) { lisible = true; ouiNon |= def.kind() == PropertyDef.Kind.BOOL; }
					continue;
				}
			}
			if (blocs.isEmpty()) perdues.add(i);
			for (SEBlockEntity b : blocs) if (PropertyRegistry.find(b.getType(), e.property()) instanceof PropertyDef def) { lisible = true; ouiNon |= def.kind() == PropertyDef.Kind.BOOL; }
		}
		if (!perdues.isEmpty()) cibleControleur(e, perdues);
		else if (!lisible) noter("cmd.controleur_propriete", e);
		else if ((ratio || ouiNon) && impossible(e)) seuil(e, ratio);
	}

	private static double champ(EventControllerBlockEntity e, int champ) { return e.configValue(champ) instanceof ConfigValue.Num n ? n.value() : 0; }
	/** Comparaison 0 : « au moins » ; les valeurs vont de 0 à 1. */
	private static boolean impossible(EventControllerBlockEntity e) {
		double seuil = champ(e, EventControllerBlockEntity.FIELD_THRESHOLD);
		return champ(e, EventControllerBlockEntity.FIELD_COMPARATOR) == 0 ? seuil > 1 : seuil < 0;
	}

	private void seuil(EventControllerBlockEntity e, boolean ratio) {
		double avant = champ(e, EventControllerBlockEntity.FIELD_THRESHOLD), voulu = avant / 100;
		List<BlockPos> ou = List.of(e.gridPos());
		Panne p = Cmd.fiche("cmd.controleur_seuil", "cmd.controleur_seuil", "bloc:" + e.blockId(), Gravite.ATTENTION, ou, Textes.nom(e), Textes.nombre(avant));
		if (ratio && avant > 1 && avant <= 100) p.repare(t("cmd.controleur_seuil.repare"), t("cmd.controleur_seuil.repare_texte"))
			.remede(regler(e, t("bouton.regler"), t("cmd.controleur_seuil.question", Textes.nombre(avant), Double.toString(voulu)), EventControllerBlockEntity.FIELD_THRESHOLD, () -> champ(e, EventControllerBlockEntity.FIELD_THRESHOLD), voulu));
		rapport.ajouter(vue, p);
	}

	private void cibleControleur(EventControllerBlockEntity e, List<Integer> perdues) {
		List<ActionTarget> retirees = perdues.stream().map(e.targets()::get).toList();
		Panne p = Cmd.fiche("cmd.controleur_cible", "cmd.controleur_cible", "bloc:" + e.blockId(), Gravite.ATTENTION, List.of(e.gridPos()), Textes.nom(e), perdues.size())
			.repare(t("cmd.controleur_cible.repare"), t("cmd.controleur_cible.repare_texte"));
		p.remede(Remede.libre(t("cmd.bouton.retirer"), t("cmd.controleur_cible.question", perdues.size()), null, List.of(), (joueur, v) -> {
			Component refus = Droits.bloc(joueur, e);
			if (refus != null) return Remede.Resultat.refus(refus);
			List<ActionTarget> la = e.targets();
			if (!new HashSet<>(la).containsAll(retirees)) return Remede.Resultat.refus(t("refus.perime"));
			for (int i = la.size() - 1; i >= 0; i--) if (retirees.contains(la.get(i))) e.removeTarget(i);
			return Remede.Resultat.fait(j -> {
				Component non = Droits.bloc(j, e);
				if (non != null) return non;
				for (ActionTarget c : retirees) e.addTarget(c);
				return null;
			});
		}));
		rapport.ajouter(vue, p);
	}

	/** Un réglage du jeu, avec ses bornes. */
	private static Remede regler(SEBlockEntity be, Component bouton, Component question, int champ, DoubleSupplier lire, double voulu) {
		double avant = lire.getAsDouble();
		return Remede.libre(bouton, question, null, List.of(), (joueur, v) -> {
			Component refus = Droits.bloc(joueur, be);
			if (refus != null) return Remede.Resultat.refus(refus);
			if (lire.getAsDouble() != avant) return Remede.Resultat.refus(t("refus.perime"));
			BlockConfigService.apply(joueur, be, champ, new ConfigValue.Num(voulu));
			double mis = lire.getAsDouble();
			if (mis == avant) return Remede.Resultat.refus(t("refus.perime"));
			return Remede.Resultat.fait(j -> {
				Component non = Droits.bloc(j, be);
				if (non != null) return non;
				if (lire.getAsDouble() != mis) return t("annuler.change");
				BlockConfigService.apply(j, be, champ, new ConfigValue.Num(avant));
				return null;
			});
		});
	}

	// --- Fin ----------------------------------------------------------------------------------------

	void conclure() {
		arretees();
		lots.forEach(this::lot);
		for (RemoteControlBlockEntity r : commandes) commande(r);
		ecrans();
	}

	private void lot(String code, List<SEBlockEntity> blocs) {
		Gravite gravite = switch (code) {
			case "cmd.minuterie_erreur" -> Gravite.PANNE;
			case "cmd.eteint", "cmd.controleur_vide", "cmd.controleur_propriete", "cmd.capteur_filtres" -> Gravite.ATTENTION;
			case "cmd.antenne_eteinte" -> commandes.isEmpty() ? Gravite.NOTE : Gravite.ATTENTION;
			default -> Gravite.NOTE;
		};
		List<BlockPos> ou = blocs.stream().map(SEBlockEntity::gridPos).toList();
		Panne p = Cmd.fiche(code, code, "lot", gravite, ou, Textes.nom(blocs.getFirst()), blocs.size());
		switch (code) {
			case "cmd.eteint", "cmd.eteint_note", "cmd.antenne_eteinte" -> p.repare(t("cmd.eteint.repare"), t("cmd.eteint.repare_texte"))
				.remede(Remede.allumer(t("cmd.eteint.question", blocs.size()), t("cmd.eteint.suite"), blocs));
			case "cmd.capteur_filtres", "cmd.capteur_libre" -> {
				List<Remede.Reglage<Integer>> r = blocs.stream().map(b -> (SensorBlockEntity) b)
					.map(s -> new Remede.Reglage<>(s, s::filters, s::setFilters, SensorBlockEntity.DEFAULT_FILTERS)).toList();
				p.repare(t("cmd.capteur_filtres.repare"), t("cmd.capteur_filtres.repare_texte"))
					.remede(Remede.reglages(t("bouton.regler"), t("cmd.capteur_filtres.question", blocs.size()), null, r));
			}
			case "cmd.minuterie_erreur", "cmd.minuterie_jamais", "cmd.boucle_arretee" -> {
				List<TimerBlockEntity> m = blocs.stream().map(b -> (TimerBlockEntity) b).toList();
				/* Une boucle n'a besoin que d'un départ. */
				if (code.equals("cmd.boucle_arretee")) m = List.of(m.getFirst());
				p.repare(t("cmd.minuterie.repare"), t("cmd.minuterie.repare_texte")).remede(lancer(m, code));
			}
			default -> {}
		}
		rapport.ajouter(vue, p.poids(code.equals("cmd.minuterie_erreur") ? 8 : 5));
	}

	private Remede lancer(List<TimerBlockEntity> m, String code) {
		return Remede.libre(t("cmd.bouton.lancer"), t(code + ".question", m.size()), t("cmd.minuterie.suite"), List.of(), (joueur, v) -> {
			for (TimerBlockEntity x : m) {
				Component refus = Droits.bloc(joueur, x);
				if (refus != null) return Remede.Resultat.refus(refus);
			}
			List<TimerBlockEntity> lancees = m.stream().filter(TimerBlockEntity::start).toList();
			if (lancees.isEmpty()) return Remede.Resultat.refus(t("refus.perime"));
			return Remede.Resultat.fait(j -> {
				for (TimerBlockEntity x : lancees) { Component non = Droits.bloc(j, x); if (non != null) return non; }
				for (TimerBlockEntity x : lancees) x.stop();
				return null;
			});
		});
	}

	// --- Minuteries ---------------------------------------------------------------------------------

	private static boolean enMarche(TimerBlockEntity m) { return m.running() || m.triggerArmed(); }

	private void arretees() {
		Set<Long> vues = new HashSet<>();
		int tours = 0;
		for (TimerBlockEntity m : minuteries.values()) {
			if (vue.muet(m) != Vue.Muet.NON || m.failed() || enMarche(m)) continue;
			/* Sans rien qui la lance : un programme le pourrait, alors on ne dit rien s'il y en a un. */
			if (!listes.lancees.contains(m.blockId())) {
				if (!vide(m) && m.fired() == 0 && !programmes) noter("cmd.minuterie_jamais", m);
				continue;
			}
			if (vues.contains(m.blockId()) || tours++ >= RELANCES_MAX) continue;
			/* Tout ce qu'elle relance, et ce qui revient jusqu'à elle. */
			Set<Long> aval = new HashSet<>();
			ArrayDeque<Long> file = new ArrayDeque<>(listes.boucles.getOrDefault(m.blockId(), Set.of()));
			while (!file.isEmpty() && aval.size() < RELANCES_MAX) { long id = file.poll(); if (aval.add(id)) file.addAll(listes.boucles.getOrDefault(id, Set.of())); }
			if (!aval.contains(m.blockId())) continue;
			vues.addAll(aval);
			if (aval.stream().map(minuteries::get).noneMatch(x -> x != null && (enMarche(x) || x.failed()))) noter("cmd.boucle_arretee", m);
		}
	}

	// --- Commande à distance -------------------------------------------------------------------------

	private void commande(RemoteControlBlockEntity r) {
		List<BlockPos> ou = List.of(r.gridPos());
		if (vue.vaisseau == null) { simple("cmd.pas_vaisseau", Gravite.NOTE, ou); return; }
		if (!RemoteSettings.enabled()) { simple("cmd.distance_coupee", Gravite.NOTE, ou); return; }
		if (vue.vaisseau.commander() instanceof net.minecraft.server.level.ServerPlayer pilote && pilote != vue.joueur) simple("cmd.occupe", Gravite.NOTE, ou);
		AutopilotData d = r.autopilot();
		if (d.engaged()) return;
		AutopilotStop arret = d.stop().orElse(null);
		if (arret != null && ENNUIS.contains(arret)) rapport.ajouter(vue, Cmd.fiche("cmd.pilote_arret", "cmd.pilote_arret", "bloc:" + r.blockId(), Gravite.NOTE, ou,
			Component.translatable("gui.spacecraft.autopilot.stop." + arret.getSerializedName())));
		if (d.mode() == AutopilotMode.TARGET) return;
		if (d.points().isEmpty()) { simple("cmd.sans_point", Gravite.NOTE, ou); return; }
		Waypoint w = d.current() != null ? d.current() : d.points().getFirst();
		if (!w.dimension().equals(vue.niveau.dimension())) simple("cmd.point_ailleurs", Gravite.ATTENTION, ou);
		else if (AutopilotController.refusal(vue.vaisseau, r, d, vue.joueur.getUUID()) == AutopilotController.Refusal.CAP)
			rapport.ajouter(vue, Cmd.fiche("cmd.pilote_limite", "cmd.pilote_limite", "bloc:" + r.blockId(), Gravite.ATTENTION, ou, RemoteSettings.MAX_AUTOPILOTS_PER_OWNER.get()));
	}

	private void simple(String code, Gravite gravite, List<BlockPos> ou) { rapport.ajouter(vue, Cmd.fiche(code, code, "lot", gravite, ou)); }

	/** Les antennes de toute la construction, seulement s'il y a une commande à distance ici. */
	List<SEBlockEntity> antennesAVoir() {
		List<SEBlockEntity> l = new ArrayList<>();
		if (vue.vaisseau != null && !commandes.isEmpty()) for (Construct.Member m : vue.construction.members()) for (SEBlockEntity be : m.context().grid().blockEntities()) if (be instanceof TransmitterBlockEntity) l.add(be);
		return l;
	}
	void antenne(SEBlockEntity be) { if (be instanceof TransmitterBlockEntity t && !t.isRemoved() && t.kind() == TransmitterKind.ANTENNA) antennes.add(t); }

	/** Aucune antenne, ou aucune dont la portée arrive jusqu'au joueur. */
	void distance() {
		if (vue.vaisseau == null || commandes.isEmpty() || !RemoteSettings.enabled()) return;
		List<BlockPos> ou = List.of(commandes.getFirst().gridPos());
		if (antennes.isEmpty()) { simple("cmd.sans_antenne", Gravite.NOTE, ou); return; }
		TransmitterBlockEntity proche = null;
		double manque = Double.MAX_VALUE, loin = 0;
		for (TransmitterBlockEntity a : antennes) {
			if (!a.isFunctional() || !a.isEnabled() || a.gridContext() == null) continue;
			double d = Math.sqrt(a.gridContext().toWorld(Vec3.atCenterOf(a.gridPos())).distanceToSqr(vue.joueur.position()));
			if (d <= a.range()) return;
			if (d - a.range() < manque) { manque = d - a.range(); proche = a; loin = d; }
		}
		if (proche == null) return;
		TransmitterBlockEntity a = proche;
		int max = a.kind().definition().maxRange(), voulu = Math.min(max, ((int) loin / 50 + 1) * 50);
		Panne p = Cmd.fiche("cmd.hors_portee", "cmd.hors_portee", "lot", Gravite.NOTE, List.of(a.gridContext().grid() == vue.ctx.grid() ? a.gridPos() : ou.getFirst()), Textes.nombre(loin), a.range())
			.cacheePar("elec.sans_courant");
		if (loin <= max) p.repare(t("cmd.hors_portee.repare"), t("cmd.hors_portee.repare_texte"))
			.remede(regler(a, t("bouton.regler"), t("cmd.hors_portee.question", voulu), TransmitterBlockEntity.FIELD_RANGE, a::range, voulu));
		rapport.ajouter(vue, p);
	}

	// --- Écrans -------------------------------------------------------------------------------------

	private void ecrans() {
		List<SEBlockEntity> vides = new ArrayList<>(), coupes = new ArrayList<>();
		for (TextScreenBlockEntity s : ecrans) {
			ScreenPage page = s.page();
			if (page == null) { if (!programmes) vides.add(s); }
			else if (s.notice() == ScreenNotice.NONE && coupe(page, s.size())) coupes.add(s);
		}
		/* Un programme ailleurs dans la construction peut écrire cet écran. */
		if (!vides.isEmpty() && vue.construction.members().size() == 1) lot("cmd.ecran_vide", vides);
		if (!coupes.isEmpty()) lot("cmd.ecran_coupe", coupes);
	}

	/** Trop de lignes, ou une ligne nettement plus large que l'écran (environ 5 points par lettre ; calculé). */
	private static boolean coupe(ScreenPage page, ScreenSize taille) {
		int rangees = 0;
		for (ScreenPage.Line l : page.lines()) {
			rangees += l.size();
			if (l instanceof ScreenPage.Text texte && texte.text().length() * 5 * l.size() * ScreenSize.ROW / 12 > taille.width() - 4) return true;
		}
		return rangees > taille.rows();
	}
}
