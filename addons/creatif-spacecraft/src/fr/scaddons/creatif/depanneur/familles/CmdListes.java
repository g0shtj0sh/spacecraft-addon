package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.ship.CockpitBlockEntity;
import com.spacecraft.content.blockentity.ConveyorSorterBlockEntity;
import com.spacecraft.content.blockentity.MachineBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.ship.RemoteControlBlockEntity;
import com.spacecraft.logic.ActionArg;
import com.spacecraft.logic.ActionDef;
import com.spacecraft.logic.ActionGate;
import com.spacecraft.logic.ActionList;
import com.spacecraft.logic.ActionListHolder;
import com.spacecraft.logic.ActionListService;
import com.spacecraft.logic.ActionSlot;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.logic.Agent;
import com.spacecraft.logic.BlockActions;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.EquipService;
import com.spacecraft.logic.EventControllerBlockEntity;
import com.spacecraft.logic.GridActions;
import com.spacecraft.logic.LogicSettings;
import com.spacecraft.logic.SensorBlockEntity;
import com.spacecraft.logic.TargetRights;
import com.spacecraft.logic.TimerBlockEntity;
import com.spacecraft.remote.autopilot.AutopilotActions;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import fr.scaddons.creatif.depanneur.programme.Noms;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Chaque case de chaque liste d'actions : sa cible existe-t-elle, sait-elle faire l'action, et la fera-t-elle ? */
final class CmdListes {
	/** Une case d'une liste. */
	private record Case(SEBlockEntity porteur, int liste, int place, ActionSlot slot) {}
	/** Les cases qui ont le même défaut ; {@code vers} : la seule cible évidente pour les relier. */
	private static final class Defaut {
		final String code; final List<Case> cases = new ArrayList<>(); @Nullable ActionTarget vers; @Nullable Component ancien, nouveau;
		Defaut(String code) { this.code = code; }
	}
	/** Cibles disparues ou groupes inconnus montrés chacun à part, au plus. */
	private static final int SEPARES = 3;
	private static final Set<String> BASCULES = Set.of("onoff", "toggle", "lock_toggle", "shoot_toggle", "autopilot_toggle", "handbrake_toggle", "dampeners_toggle", "light_toggle");
	private static final Map<String, String> CONTRAIRES = Map.of("on", "off", "off", "on", "open", "close", "close", "open", "lock", "unlock", "unlock", "lock", "autopilot_on", "autopilot_off", "autopilot_off", "autopilot_on");

	private final Vue vue;
	private final Rapport rapport;
	private final Map<String, Defaut> defauts = new LinkedHashMap<>();
	/** Minuteries qu'une case lance ; et de quelle minuterie vers laquelle. */
	final Set<Long> lancees = new HashSet<>();
	final Map<Long, Set<Long>> boucles = new HashMap<>();
	private final Map<String, List<Construct.Located>> groupes = new HashMap<>();
	private final Map<String, List<SEBlockEntity>> capables = new HashMap<>();
	private @Nullable List<String> nomsGroupes;

	CmdListes(Vue vue, Rapport rapport) { this.vue = vue; this.rapport = rapport; }

	/** Une liste que le jeu exécute seul : ni joueur, ni droits d'un joueur. */
	private static boolean automatique(SEBlockEntity porteur) { return porteur instanceof TimerBlockEntity || porteur instanceof SensorBlockEntity || porteur instanceof EventControllerBlockEntity; }

	private List<Construct.Located> groupe(String nom) { return groupes.computeIfAbsent(nom, vue.construction::group); }

	void lire(SEBlockEntity porteur) {
		if (!(porteur instanceof ActionListHolder h) || !porteur.isFunctional()) return;
		/* Une touche de poste de pilotage part seule, quand le joueur la presse : ses cases ne se suivent pas. */
		boolean barre = porteur instanceof CockpitBlockEntity;
		for (int l = 0; l < h.actionListCount(); l++) {
			ActionList liste = h.actionList(l);
			if (liste.isEmpty()) continue;
			List<Case> vues = new ArrayList<>();
			int actions = 0;
			for (int i = 0; i < ActionList.SIZE; i++) {
				ActionSlot slot = liste.get(i).orElse(null);
				if (slot == null) continue;
				Case c = new Case(porteur, l, i, slot);
				lancements(porteur, slot);
				actions += juger(h, c);
				if (!barre) enchainer(c, vues);
				vues.add(c);
			}
			if (!barre && actions > LogicSettings.actionsPerConstructPerTick) noter("cmd.trop", "", new Case(porteur, l, 0, vues.getFirst().slot));
		}
	}

	/** Deux cases de la même liste partent au même tick : la seconde est perdue, ou défait la première. */
	private void enchainer(Case c, List<Case> avant) {
		ActionDef def = definition(c.slot);
		for (int i = avant.size() - 1; i >= 0; i--) {
			Case a = avant.get(i);
			if (!a.slot.target().equals(c.slot.target())) continue;
			ActionDef autre = definition(a.slot);
			if (def != null && autre != null && def.deferred() && autre.deferred()) { noter("cmd.doublon", "", c); return; }
			if (c.slot.actionId().equals(CONTRAIRES.get(a.slot.actionId()))) { noter("cmd.annule", "", a); return; }
			if (BASCULES.contains(c.slot.actionId()) && c.slot.actionId().equals(a.slot.actionId())) { noter("cmd.bascule", "", c); return; }
		}
	}

	private @Nullable ActionDef definition(ActionSlot slot) {
		return switch (slot.target()) {
			case ActionTarget.BlockRef b -> vue.construction.find(b.blockId()) instanceof Construct.Located l ? BlockActions.find(l.blockEntity().getType(), slot.actionId()) : null;
			case ActionTarget.GroupRef g -> {
				for (Construct.Located l : groupe(g.name())) if (BlockActions.find(l.blockEntity().getType(), slot.actionId()) instanceof ActionDef d) yield d;
				yield null;
			}
			case ActionTarget.GridRef grille -> GridActions.find(slot.actionId());
		};
	}

	private void lancements(SEBlockEntity porteur, ActionSlot slot) {
		if (!slot.actionId().equals("start") && !slot.actionId().equals("trigger_now")) return;
		List<Long> cibles = new ArrayList<>();
		if (slot.target() instanceof ActionTarget.BlockRef b) cibles.add(b.blockId());
		else if (slot.target() instanceof ActionTarget.GroupRef g) for (Construct.Located l : groupe(g.name())) cibles.add(l.blockEntity().blockId());
		lancees.addAll(cibles);
		if (porteur instanceof TimerBlockEntity) boucles.computeIfAbsent(porteur.blockId(), k -> new HashSet<>()).addAll(cibles);
	}

	/** Note le défaut de la case et rend le nombre d'actions qu'elle demande au jeu. */
	private int juger(ActionListHolder h, Case c) {
		ActionSlot slot = c.slot;
		if (slot.actionId().equals(EquipService.EQUIP)) {
			if (EquipService.targets(vue.construction, slot.target(), null).isEmpty()) disparue(h, c);
			return 0;
		}
		switch (slot.target()) {
			case ActionTarget.GridRef grille -> {
				ActionDef def = GridActions.find(slot.actionId());
				if (def == null) noter("cmd.action", "", c);
				else if (!def.arg().accepts(slot.arg())) noter("cmd.argument", "", c);
				return 1;
			}
			case ActionTarget.BlockRef bloc -> {
				Construct.Located l = vue.construction.find(bloc.blockId());
				if (l == null) { disparue(h, c); return 0; }
				ActionDef def = BlockActions.find(l.blockEntity().getType(), slot.actionId());
				if (def == null) noter("cmd.action", "", c);
				else if (!def.arg().accepts(slot.arg()) || refusee(c.porteur, l.blockEntity(), slot.actionId(), slot.arg())) noter("cmd.argument", "", c);
				else if (automatique(c.porteur) && BlockActions.isPlayerOnly(l.blockEntity().getType(), slot.actionId())) noter("cmd.joueur", "", c);
				else if (automatique(c.porteur) && !droits(c.porteur).allows(l.context(), l.blockEntity())) noter("cmd.interdit", "", c);
				return 1;
			}
			case ActionTarget.GroupRef g -> {
				List<Construct.Located> membres = groupe(g.name());
				if (membres.isEmpty()) { disparue(h, c); return 0; }
				int savent = 0; boolean bon = false, main = true, permis = false;
				TargetRights droits = automatique(c.porteur) ? droits(c.porteur) : null;
				for (Construct.Located l : membres) {
					ActionDef def = BlockActions.find(l.blockEntity().getType(), slot.actionId());
					if (def == null) continue;
					savent++;
					if (!def.arg().accepts(slot.arg())) continue;
					bon = true;
					if (droits == null) continue;
					main &= BlockActions.isPlayerOnly(l.blockEntity().getType(), slot.actionId());
					permis |= droits.allows(l.context(), l.blockEntity());
				}
				if (savent == 0) noter("cmd.action", "", c);
				else if (!bon) noter("cmd.argument", "", c);
				else if (droits != null && main) noter("cmd.joueur", "", c);
				else if (droits != null && !permis) noter("cmd.interdit", "", c);
				return savent;
			}
		}
	}

	private TargetRights droits(SEBlockEntity porteur) { return new TargetRights(new Agent.BlockAgent(porteur), vue.niveau); }

	/** Refus propres à la cible : objet inconnu, point illisible. Les armes coupées et la commande à distance coupée se disent ailleurs. */
	private boolean refusee(SEBlockEntity porteur, SEBlockEntity cible, String action, ActionArg arg) {
		if (cible instanceof RemoteControlBlockEntity r) return AutopilotActions.refusesPoint(r, action, arg);
		if (!(cible instanceof MachineBlockEntity || cible instanceof ConveyorSorterBlockEntity)) return false;
		return ((ActionGate) cible).refuses(action, automatique(porteur) ? new Agent.BlockAgent(porteur) : new Agent.PlayerAgent(vue.joueur), arg);
	}

	/** La cible n'existe plus : chercher par quoi la remplacer. */
	private void disparue(ActionListHolder h, Case c) {
		if (vue.coupee()) return;
		if (c.slot.target() instanceof ActionTarget.GroupRef g) {
			Defaut d = noter("cmd.groupe", g.name(), c);
			if (d.cases.size() > 1) return;
			d.ancien = Component.literal(g.name());
			if (nomsGroupes == null) nomsGroupes = vue.construction.groupNames(64);
			List<String> proches = Noms.surs(g.name(), nomsGroupes, 2);
			if (proches.size() == 1) { d.vers = new ActionTarget.GroupRef(proches.getFirst()); d.nouveau = Component.literal(proches.getFirst()); }
		} else if (c.slot.target() instanceof ActionTarget.BlockRef b) {
			Defaut d = noter("cmd.cible", Long.toString(b.blockId()), c);
			String action = c.slot.actionId();
			/* Une action que tous les blocs connaissent ne désigne personne. */
			if (d.cases.size() > 1 || Set.of("on", "off", "onoff", EquipService.EQUIP).contains(action)) return;
			List<SEBlockEntity> l = capables.computeIfAbsent(action, a -> vue.machines.stream().filter(m -> m != c.porteur && BlockActions.find(m.getType(), a) != null).limit(2).toList());
			/* Ce bloc reçoit déjà l'ordre d'à côté : ce n'est pas lui qui a disparu. */
			if (l.size() == 1 && h.actionList(c.liste).slots().stream().flatMap(Optional::stream).anyMatch(x -> x.target() instanceof ActionTarget.BlockRef r && r.blockId() == l.getFirst().blockId())) return;
			if (l.size() == 1) { d.vers = new ActionTarget.BlockRef(l.getFirst().blockId()); d.nouveau = Textes.nom(l.getFirst()); }
		}
	}

	private Defaut noter(String code, String sujet, Case c) {
		Defaut d = defauts.computeIfAbsent(code + ':' + sujet, k -> new Defaut(code));
		d.cases.add(c);
		return d;
	}

	void conclure() {
		Map<String, Integer> parCode = new HashMap<>();
		defauts.forEach((sujet, d) -> {
			if (parCode.merge(d.code, 1, Integer::sum) > SEPARES) return;
			Case c = d.cases.getFirst();
			List<BlockPos> ou = d.cases.stream().map(x -> x.porteur.gridPos()).distinct().toList();
			Component porteur = Textes.nom(c.porteur);
			Gravite gravite = d.code.equals("cmd.joueur") ? Gravite.PANNE : Gravite.ATTENTION;
			Panne p = Cmd.fiche(d.code, d.code, sujet, gravite, ou, porteur, d.cases.size(), c.place + 1, d.ancien == null ? Component.empty() : d.ancien, c.slot.actionId()).poids(7);
			if (d.vers != null && relierPermis(d)) {
				p.repare(t(d.code + ".relie"), t(d.code + ".relie_texte"));
				Component question = d.ancien == null ? t("cmd.cible.relier", d.nouveau, d.cases.size()) : t("cmd.groupe.relier", d.ancien, d.nouveau, d.cases.size());
				p.remede(changer(t("bouton.relier"), question, d.cases, x -> Optional.of(x.withTarget(d.vers))));
			}
			switch (d.code) {
				case "cmd.cible", "cmd.groupe", "cmd.action", "cmd.argument", "cmd.joueur", "cmd.doublon", "cmd.annule", "cmd.bascule" -> {
					if (p.remedes().isEmpty()) p.repare(t(d.code + ".repare"), t(d.code + ".repare_texte"));
					p.remede(changer(t("cmd.bouton.retirer"), t(d.code + ".question", porteur, d.cases.size()), d.cases, x -> Optional.empty()));
				}
				default -> {}
			}
			rapport.ajouter(vue, p);
		});
	}

	private boolean relierPermis(Defaut d) {
		TargetRights droits = new TargetRights(new Agent.PlayerAgent(vue.joueur), vue.niveau);
		for (Case c : d.cases) if (ActionListService.validate(vue.construction, (ActionListHolder) c.porteur, c.slot.withTarget(d.vers), droits) != ActionListService.Outcome.CHANGED) return false;
		return true;
	}

	/** Change des cases, seulement si elles n'ont pas bougé ; l'annulation les remet de la même façon. */
	private Remede changer(Component bouton, Component question, List<Case> cases, java.util.function.Function<ActionSlot, Optional<ActionSlot>> voulu) {
		List<Case> copie = List.copyOf(cases);
		List<Optional<ActionSlot>> avant = copie.stream().map(c -> Optional.of(c.slot)).toList();
		List<Optional<ActionSlot>> apres = copie.stream().map(c -> voulu.apply(c.slot)).toList();
		return Remede.libre(bouton, question, null, List.of(), (joueur, v) -> {
			Component refus = ecrire(joueur, copie, avant, apres, "refus.perime");
			return refus != null ? Remede.Resultat.refus(refus) : Remede.Resultat.fait(j -> ecrire(j, copie, apres, avant, "annuler.change"));
		});
	}

	private static @Nullable Component ecrire(ServerPlayer joueur, List<Case> cases, List<Optional<ActionSlot>> attendu, List<Optional<ActionSlot>> nouveau, String change) {
		for (int i = 0; i < cases.size(); i++) {
			Case c = cases.get(i);
			Component refus = Droits.bloc(joueur, c.porteur);
			if (refus != null) return refus;
			if (!((ActionListHolder) c.porteur).actionList(c.liste).get(c.place).equals(attendu.get(i))) return t(change);
		}
		for (int i = 0; i < cases.size(); i++) {
			Case c = cases.get(i); ActionListHolder h = (ActionListHolder) c.porteur;
			h.setActionList(c.liste, h.actionList(c.liste).with(c.place, nouveau.get(i)));
		}
		return null;
	}
}
