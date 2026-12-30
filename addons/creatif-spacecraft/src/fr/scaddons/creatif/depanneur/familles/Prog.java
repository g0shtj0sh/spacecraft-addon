package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.grid.GridContext;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.logic.ActionArg;
import com.spacecraft.logic.ActionListHolder;
import com.spacecraft.logic.ActionSlot;
import com.spacecraft.logic.ActionTarget;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.GridOwners;
import com.spacecraft.logic.GridProperties;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.logic.PropertyRegistry;
import com.spacecraft.logic.TimerBlockEntity;
import com.spacecraft.logic.program.ProgramSettings;
import com.spacecraft.logic.program.ProgrammableBlockEntity;
import com.spacecraft.script.CompiledScript;
import com.spacecraft.script.ScriptAction;
import com.spacecraft.script.ScriptCompiler;
import com.spacecraft.script.ScriptError;
import com.spacecraft.script.ScriptHost;
import com.spacecraft.script.ScriptValue;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Ligne;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import fr.scaddons.creatif.depanneur.programme.Arbre;
import fr.scaddons.creatif.depanneur.programme.Cause;
import fr.scaddons.creatif.depanneur.programme.Conflits;
import fr.scaddons.creatif.depanneur.programme.Correction;
import fr.scaddons.creatif.depanneur.programme.Noms;
import fr.scaddons.creatif.depanneur.programme.Suivi;
import fr.scaddons.creatif.depanneur.programme.Zones;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Les blocs programmables : texte qui ne passe pas, échec, quota, arrêt, pièges muets, lignes mortes et ordres contraires. */
public final class Prog implements Controle {
	/** Fiches au plus par grille. */
	private static final int FICHES = 6;
	private static final java.util.Set<String> REPARABLES = java.util.Set.of("prog.eteint", "prog.compile", "prog.erreur", "prog.passee", "prog.arrete", "prog.muet", "prog.interne", "prog.reservee");

	@Override public Famille famille() { return Famille.PROG; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		Verif v = new Verif(vue, rapport);
		return List.of(
			Etape.pourChaque(() -> vue.construction.members().stream().flatMap(m -> m.grid().blockEntities().stream().map(b -> new Construct.Located(m, b))).toList(), v::relever),
			Etape.une(v::prevoir),
			// Un essai à blanc ne se coupe pas : un seul travail par tick.
			fin -> { v.un(fin); return v.travaux.isEmpty(); });
	}

	/** Au démarrage du serveur : les chemins d'une vraie vérification, sur un programme d'essai (voir {@link fr.scaddons.creatif.depanneur.Prechauffe}). */
	public static void preparer(Vue vue, ProgrammableBlockEntity p, String source) {
		p.setSource(source);
		Verif v = new Verif(vue, new Rapport());
		CompiledScript script = p.compiled();
		if (script == null) v.compilation(p); else v.pret(p);
		while (!v.travaux.isEmpty()) v.un(Long.MAX_VALUE);
	}

	/** Une case d'une liste d'actions, et le bloc qui la porte. */
	private record Lien(Construct.Located porteur, ActionSlot slot) {}

	private static final class Verif {
		final Vue vue;
		final Rapport rapport;
		final ArrayDeque<Etape> travaux = new ArrayDeque<>();
		final List<Lien> liens = new ArrayList<>();
		final List<Construct.Located> programmes = new ArrayList<>(), minuteries = new ArrayList<>();
		final List<Conflits.Ordre> ordres = new ArrayList<>();
		/** Un autre programme lance des programmes : on ne dit plus d'aucun qu'il n'est jamais lancé. */
		boolean lanceParProgramme;
		private int fiches;
		private final java.util.Map<ProgrammableBlockEntity, ProgOutils> lexiques = new java.util.IdentityHashMap<>();

		Verif(Vue vue, Rapport rapport) { this.vue = vue; this.rapport = rapport; }

		void un(long fin) { Etape e = travaux.poll(); if (e != null && !e.avancer(fin)) travaux.addFirst(e); }
		/** Un travail de plus, après tous les autres. */
		private void apres(Runnable r) { travaux.add(Etape.une(r)); }
		/** La suite du travail en cours, au passage suivant. */
		private void ensuite(Runnable r) { travaux.addFirst(Etape.une(r)); }

		void relever(Construct.Located l) {
			SEBlockEntity be = l.blockEntity();
			if (be instanceof ProgrammableBlockEntity p) { programmes.add(l); if (p.source().contains("\"run") || p.source().contains("'run")) lanceParProgramme = true; }
			if (be instanceof TimerBlockEntity) minuteries.add(l);
			if (be instanceof ActionListHolder h) for (int i = 0; i < h.actionListCount(); i++) for (var s : h.actionList(i).slots()) s.ifPresent(x -> liens.add(new Lien(l, x)));
		}

		void prevoir() {
			List<ProgrammableBlockEntity> ici = new ArrayList<>(vue.machines(ProgrammableBlockEntity.class));
			// Les programmes en panne d'abord : la place des fiches leur revient.
			ici.sort(Comparator.comparingInt(p -> switch (p.state()) { case ERROR, COMPILE_ERROR -> 0; case READY -> 1; default -> 2; }));
			for (ProgrammableBlockEntity p : ici) apres(() -> analyser(p));
			if (!vue.principale) return;
			List<Construct.Located> permanents = programmes.stream().filter(l -> l.blockEntity() instanceof ProgrammableBlockEntity p && p.frequency().period() > 0 && p.canRun()).toList();
			List<Construct.Located> boucles = minuteries.stream().filter(this::boucle).toList();
			if (permanents.size() + boucles.size() < 2) return;
			for (Construct.Located l : permanents) if (l.context().grid() != vue.ctx.grid()) apres(() -> apres(() -> ordresDe(l)));
			for (Construct.Located l : boucles) apres(() -> ordresMinuterie(l));
			// Après tous les autres travaux, ceux ajoutés en route compris.
			apres(() -> apres(() -> apres(this::conflits)));
		}

		private boolean vise(ActionTarget cible, SEBlockEntity be) {
			return cible instanceof ActionTarget.BlockRef b ? b.blockId() == be.assignedBlockId() : cible instanceof ActionTarget.GroupRef g && be.inGroup(g.name());
		}
		private boolean boucle(Construct.Located l) {
			return l.blockEntity() instanceof TimerBlockEntity m && m.running() && !m.failed()
				&& liens.stream().anyMatch(x -> x.porteur.blockEntity() == m && x.slot.actionId().equals("start") && vise(x.slot.target(), m));
		}
		private @Nullable List<String> arguments(ProgrammableBlockEntity p) {
			List<String> l = new ArrayList<>();
			for (Lien x : liens) if ((x.slot.actionId().equals("run") || x.slot.actionId().equals("run_default")) && vise(x.slot.target(), p))
				l.add(x.slot.arg() instanceof ActionArg.Text a ? a.value() : "");
			return l.isEmpty() ? null : l;
		}
		/** L'argument avec lequel il part vraiment : vide à fréquence fixe, sinon celui de la première case qui le lance. */
		private String argument(ProgrammableBlockEntity p) {
			List<String> l = arguments(p);
			return p.frequency().period() > 0 || l == null ? "" : l.getFirst();
		}

		private @Nullable Suivi essai(ProgrammableBlockEntity p, CompiledScript script) {
			ScriptHost hote = ProgOutils.hote(p.gridContext(), p);
			return hote == null ? null : Suivi.essayer(script, hote, ProgramSettings.limits(), argument(p), p.persisted());
		}

		private boolean voit(GridContext ctx, SEBlockEntity be) { return LogicPermissions.mayConfigure(vue.joueur, ctx, be.gridPos()); }

		private void analyser(ProgrammableBlockEntity p) {
			Vue.Muet muet = vue.muet(p);
			if (p.isRemoved() || p.gridContext() == null || muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME || !voit(vue.ctx, p)) return;
			if (muet == Vue.Muet.ETEINT && !p.source().isBlank()) {
				ajouter(fiche("prog.eteint", p, Gravite.ATTENTION, "prog.eteint", Textes.nom(p)).remede(Remede.allumer(t("prog.eteint.question", Textes.nom(p)), t("prog.eteint.suite"), List.of(p))));
			}
			switch (p.state()) {
				case EMPTY -> ajouter(fiche("prog.vide", p, Gravite.NOTE, "prog.vide", Textes.nom(p)));
				case COMPILE_ERROR -> compilation(p);
				case DISABLED -> ajouter(Panne.de(Famille.PROG, "prog.desactive", "serveur", Gravite.ATTENTION, p.gridPos())
					.noms(t("prog.desactive.titre"), t("prog.desactive.court"), t("prog.desactive.etiquette")).texte(t("prog.desactive.cause"), t("prog.desactive.geste"))
					.forme(Forme.boite(Forme.ORANGE, p.gridPos())));
				case ERROR -> echec(p);
				case STOPPED -> { if (muet == Vue.Muet.NON) arrete(p); }
				case READY -> { if (muet == Vue.Muet.NON) pret(p); }
				// Sans courant : la famille Énergie en parle.
				case OFF -> {}
			}
		}

		private void compilation(ProgrammableBlockEntity p) {
			ScriptError e = p.error();
			if (e == null) return;
			Component message = Component.translatable(e.translationKey(), e.args().toArray());
			Panne f = fiche("prog.compile", p, Gravite.PANNE, "prog.compile", Textes.nom(p))
				.texte(t("prog.compile.cause", e.line(), message), t("prog.compile.geste", Math.max(1, e.line()))).programme(ProgOutils.extrait(p.source(), e.line(), 0)).poids(8);
			corriger(p, f, null, e);
		}

		/** Un programme arrêté par une erreur : l'essai à blanc dit où elle en est aujourd'hui. */
		private void echec(ProgrammableBlockEntity p) {
			ScriptError gardee = p.error();
			if (gardee == null) return;
			if (gardee.kind() == ScriptError.Kind.INTERNAL) {
				ajouter(fiche("prog.interne", p, Gravite.PANNE, "prog.interne", Textes.nom(p)).remede(relancerErreur(p)).poids(8));
				return;
			}
			CompiledScript script = p.compiled();
			Suivi s = script == null ? null : essai(p, script);
			ensuite(() -> { if (encore(p)) echec(p, s, gardee); });
		}

		/** Toujours là au passage suivant. */
		private static boolean encore(ProgrammableBlockEntity p) { return !p.isRemoved() && p.gridContext() != null; }

		private void echec(ProgrammableBlockEntity p, @Nullable Suivi s, ScriptError gardee) {
			if (s != null && s.resultat().error() == null) {
				ajouter(fiche("prog.erreur", p, Gravite.PANNE, "prog.passee", Textes.nom(p))
					.detail(t("prog.passee.detail", gardee.line(), Component.translatable(gardee.translationKey(), gardee.args().toArray())))
					.programme(ProgOutils.extrait(p.source(), gardee.line(), 0)).remede(relancerErreur(p)).poids(8));
				return;
			}
			erreur(p, s, s == null ? gardee : s.resultat().error(), Gravite.PANNE);
		}

		/** Quota, action réservée aux joueurs ou échec : une fiche avec la vraie cause, puis les corrections possibles. */
		private void erreur(ProgrammableBlockEntity p, @Nullable Suivi s, ScriptError e, Gravite gravite) {
			Component message = Component.translatable(e.translationKey(), e.args().toArray());
			String code = e.kind() == ScriptError.Kind.QUOTA ? "prog.quota" : e.key().equals(ScriptError.PLAYER_ONLY_ACTION) ? "prog.reservee" : "prog.erreur";
			ScriptHost hote = s == null ? null : ProgOutils.hote(p.gridContext(), p);
			Cause cause = hote == null ? null : Cause.chercher(s, hote);
			Component phrase = cause == null ? null : phrase(cause);
			if (phrase == null) phrase = t("prog.compile.cause", e.line(), message);
			int ligne = cause == null ? e.line() : cause.ligne();
			Panne f = fiche(code, p, gravite, code, Textes.nom(p)).texte(phrase, t(code + ".geste", Math.max(1, ligne)))
				.programme(ProgOutils.extrait(p.source(), ligne, e.line())).poids(gravite == Gravite.PANNE ? 8 : 6);
			Component detail = s == null || !s.disponible() ? t("prog.sans_pas", e.line(), message) : t(gravite == Gravite.PANNE ? "prog.detail_erreur" : "prog.detail_prevu", e.line(), message);
			List<String> valeurs = s == null ? List.of() : s.valeurs(4, Math.max(1, ligne), e.line());
			f.detail(valeurs.isEmpty() ? detail : t("prog.valeurs", String.join(" ; ", valeurs)).append(" ").append(detail));
			if (cause != null && cause.bloc() != null && vue.construction.find(cause.bloc().id()) instanceof Construct.Located l && l.context().grid() == vue.ctx.grid())
				f.forme(Forme.boite(Forme.ORANGE, l.blockEntity().gridPos()));
			if (e.kind() == ScriptError.Kind.QUOTA) ajouter(f);
			else corriger(p, f, cause, e);
		}

		private static @Nullable Component phrase(Cause c) {
			String cle = switch (c.genre()) {
				case BLOC_INTROUVABLE -> "prog.c.introuvable";
				case BLOC_DISPARU -> "prog.c.disparu";
				case GROUPE_VIDE -> "prog.c.groupe";
				case TYPE_ABSENT -> "prog.c.type";
				case PROPRIETE_INCONNUE -> "prog.c.propriete";
				case PROPRIETE_VAISSEAU_INCONNUE -> "prog.c.vaisseau";
				case ACTION_INCONNUE -> "prog.c.action";
				case COULEUR_INCONNUE -> "prog.c.couleur";
				case INDICE_HORS_LISTE -> "prog.c.indice";
				case TEXTE_PAS_NOMBRE -> "prog.c.nombre";
				case SANS_RESULTAT -> "prog.c.resultat";
				case NIL_ECRIT -> "prog.c.nil";
				case GARDEE -> "prog.c.gardee";
				case VALEUR -> null;
			};
			if (cle == null) return null;
			List<String> a = c.args();
			Object un = a.isEmpty() ? "" : court(a.getFirst()), deux = a.size() < 2 ? "" : court(a.get(1));
			// Ces phrases nomment le bloc avant ce qui lui manque.
			return switch (c.genre()) {
				case PROPRIETE_INCONNUE, ACTION_INCONNUE -> t(cle, c.ligne(), deux, un);
				default -> t(cle, c.ligne(), un, deux);
			};
		}

		private static String court(String s) { return s.length() > 28 ? s.substring(0, 27) + "…" : s; }

		/** Le programme est à ce joueur (ou à personne) : les autres ne sont jamais réécrits, même par un opérateur. */
		private boolean aLui(ProgrammableBlockEntity p) {
			var proprietaire = GridOwners.ownerOf(p.gridContext(), p);
			return proprietaire == null || proprietaire.equals(vue.joueur.getUUID());
		}

		/** Essaie jusqu'à trois corrections, un essai par passage ; la fiche part après, avec les deux meilleures qui vont au bout. */
		private ProgOutils mots(ProgrammableBlockEntity p) { return lexiques.computeIfAbsent(p, x -> new ProgOutils(vue.construction, vue.niveau, x)); }

		private void corriger(ProgrammableBlockEntity p, Panne f, @Nullable Cause cause, ScriptError e) {
			if (!aLui(p)) { ajouter(f); return; }
			String avant = p.source(), argument = argument(p);
			List<Correction> bonnes = new ArrayList<>();
			ProgOutils mots = mots(p);
			// Le bloc peut disparaître entre deux ticks : sa grille est relue à chaque essai.
			ensuite(() -> {
				for (String apres : Correction.candidats(avant, cause, e.kind() == ScriptError.Kind.COMPILE ? e : null, mots, e.key().equals("muet"))) ensuite(() -> {
					ScriptHost hote = p.isRemoved() || p.gridContext() == null ? null : ProgOutils.hote(p.gridContext(), p);
					Correction c = hote == null ? null : Correction.essayer(avant, apres, e, hote, ProgramSettings.limits(), argument, p.persisted());
					if (c != null && c.suffit()) bonnes.addFirst(c);
				});
			});
			travaux.addFirst(mots::relever);
			apres(() -> {
				for (Correction c : bonnes) f.remede(correction(p, c, avant));
				ajouter(f);
			});
		}

		private Remede correction(ProgrammableBlockEntity p, Correction c, String avant) {
			return Remede.libre(t("bouton.corriger"), t("prog.corriger.question", c.ligne()), t("prog.corriger.suite"),
				List.of(new Ligne(c.ligne(), c.avant(), Ligne.Style.AVANT), new Ligne(c.ligne(), c.apres(), Ligne.Style.APRES)), (joueur, vueDuGeste) -> {
					var refus = Droits.bloc(joueur, p);
					if (refus == null) refus = autrui(joueur, p);
					if (refus == null && !p.source().equals(avant)) refus = t("prog.refus.change");
					if (refus != null) return Remede.Resultat.refus(refus);
					ecrire(p, c.source());
					return Remede.Resultat.fait(j -> {
						Component non = Droits.bloc(j, p);
						if (non == null) non = autrui(j, p);
						if (non == null && !p.source().equals(c.source())) non = t("annuler.change");
						if (non == null) ecrire(p, avant);
						return non;
					});
				});
		}

		/** Écrire un texte remet en marche un programme arrêté à la main : on le rend arrêté. */
		private static void ecrire(ProgrammableBlockEntity p, String texte) {
			boolean arrete = p.stopped();
			p.setSource(texte);
			if (arrete) p.stop();
		}

		private static @Nullable Component autrui(net.minecraft.server.level.ServerPlayer joueur, ProgrammableBlockEntity p) {
			var proprietaire = GridOwners.ownerOf(p.gridContext(), p);
			return proprietaire == null || proprietaire.equals(joueur.getUUID()) ? null : t("prog.refus.autrui");
		}

		/** Réécrire le même texte efface l'erreur et garde les variables ; rien n'est lancé tout de suite. */
		private @Nullable Remede relancerErreur(ProgrammableBlockEntity p) {
			if (!aLui(p)) return null;
			String texte = p.source();
			return Remede.libre(t("prog.bouton.effacer"), t("prog.effacer.question", Textes.nom(p)), t("prog.effacer.suite"), List.of(), (joueur, vueDuGeste) -> {
				var refus = Droits.bloc(joueur, p);
				if (refus == null) refus = autrui(joueur, p);
				if (refus == null && !p.source().equals(texte)) refus = t("prog.refus.change");
				if (refus != null) return Remede.Resultat.refus(refus);
				ecrire(p, texte);
				return Remede.Resultat.fait(null);
			});
		}

		private void arrete(ProgrammableBlockEntity p) {
			Panne f = fiche("prog.arrete", p, Gravite.ATTENTION, "prog.arrete", Textes.nom(p)).poids(6);
			if (aLui(p)) f.remede(Remede.libre(t("prog.bouton.relancer"), t("prog.arrete.question", Textes.nom(p)), t("prog.arrete.suite"), List.of(), (joueur, vueDuGeste) -> {
				var refus = Droits.bloc(joueur, p);
				if (refus == null) refus = autrui(joueur, p);
				if (refus != null) return Remede.Resultat.refus(refus);
				if (!p.stopped() || !p.runFromEditor(argument(p))) return Remede.Resultat.refus(t("prog.refus.change"));
				return Remede.Resultat.fait(j -> {
					Component non = Droits.bloc(j, p);
					if (non == null) non = autrui(j, p);
					if (non == null && p.stopped()) non = t("annuler.change");
					if (non == null) p.stop();
					return non;
				});
			}));
			ajouter(f);
		}

		private void pret(ProgrammableBlockEntity p) {
			CompiledScript script = p.compiled();
			if (script == null) return;
			Suivi s = essai(p, script);
			if (s == null) { rapport.impossible(Famille.PROG, t("prog.impossible")); return; }
			ensuite(() -> { if (encore(p)) pret(p, script, s); });
		}

		private void pret(ProgrammableBlockEntity p, CompiledScript script, Suivi s) {
			ScriptError e = s.resultat().error();
			if (p.frequency().period() > 0) ordres(p, s);
			if (e != null) {
				// Lancé sans argument connu, un programme qui en attend un échoue à l'essai sans être faux.
				boolean devine = p.frequency().period() == 0 && arguments(p) == null && p.source().contains("arg(");
				erreur(p, s, e, devine ? Gravite.NOTE : Gravite.ATTENTION);
				return;
			}
			ProgOutils mots = mots(p);
			ensuite(() -> { if (encore(p)) finir(p, script, s); });
			ensuite(() -> { if (encore(p)) muets(p, s); });
			travaux.addFirst(mots::relever);
		}

		private void finir(ProgrammableBlockEntity p, CompiledScript script, Suivi s) {
			if (s.disponible()) mortes(p, script, s);
			if (p.frequency().period() == 0 && p.runs() == 0 && arguments(p) == null && !lanceParProgramme)
				ajouter(fiche("prog.jamais", p, Gravite.NOTE, "prog.jamais", Textes.nom(p)));
		}

		/** Ce que le jeu tait : nom inconnu, groupe vide, propriété qui n'existe pas, ordre refusé. Le plus grave seulement. */
		private void muets(ProgrammableBlockEntity p, Suivi s) {
			ScriptHost hote = ProgOutils.hote(p.gridContext(), p);
			if (hote == null) return;
			ProgOutils mots = mots(p);
			Cause douteux = null;
			for (Cause c : Cause.muettes(s, hote)) {
				String voulu = c.args().isEmpty() ? "" : c.args().getFirst();
				Boolean sur = switch (c.genre()) {
					// Le même nom mal écrit. Sinon le programme le prévoit peut-être.
					case BLOC_INTROUVABLE -> !Noms.surs(voulu, mots.blocs(), 1).isEmpty();
					case GROUPE_VIDE -> !Noms.surs(voulu, mots.groupes(), 1).isEmpty();
					case TYPE_ABSENT -> !sorteDuJeu(voulu);
					case PROPRIETE_INCONNUE -> c.bloc() != null && vue.construction.find(c.bloc().id()) instanceof Construct.Located l
						&& PropertyRegistry.find(l.blockEntity().getType(), voulu) == null ? true : null;
					case PROPRIETE_VAISSEAU_INCONNUE -> GridProperties.find(voulu) == null ? true : null;
					default -> null;
				};
				if (sur == null) continue;
				if (sur) { muet(p, c, Gravite.ATTENTION); return; }
				if (douteux == null) douteux = c;
			}
			if (douteux != null) muet(p, douteux, Gravite.NOTE);
			else for (Suivi.Pas pas : s.pas()) for (Suivi.Lue lue : pas.lues) if ((lue.texte().startsWith("act(") || lue.texte().startsWith("gridact(")) && lue.valeur().equals("false")) {
				ajouter(fiche("prog.sans_effet", p, Gravite.NOTE, "prog.sans_effet", Textes.nom(p)).texte(t("prog.sans_effet.cause", pas.ligne()), t("prog.sans_effet.geste", pas.ligne()))
					.programme(ProgOutils.extrait(p.source(), pas.ligne(), 0)));
				return;
			}
		}

		private static boolean sorteDuJeu(String type) {
			Identifier id = Identifier.tryBuild("spacecraft", type.toLowerCase(java.util.Locale.ROOT).replaceFirst("^spacecraft:", ""));
			return id != null && (BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(id));
		}

		private void muet(ProgrammableBlockEntity p, Cause c, Gravite gravite) {
			Component phrase = phrase(c);
			if (phrase == null) return;
			Panne f = fiche("prog.muet", p, gravite, "prog.muet", Textes.nom(p)).texte(phrase, t("prog.muet.geste", c.ligne())).programme(ProgOutils.extrait(p.source(), c.ligne(), 0));
			// Un essai à blanc ne dit pas d'erreur ici : la correction est bonne si elle va au bout.
			if (gravite == Gravite.ATTENTION) corriger(p, f, c, new ScriptError(ScriptError.Kind.RUNTIME, 0, 0, "muet", List.of()));
			else ajouter(f);
		}

		/** Seulement les lignes mortes quel que soit l'état du vaisseau. */
		private void mortes(ProgrammableBlockEntity p, CompiledScript script, Suivi s) {
			for (Zones.Zone z : Zones.chercher(script, s)) if (z.raison().sure()) {
				ajouter(fiche("prog.jamais_atteint", p, Gravite.NOTE, "prog.mortes", Textes.nom(p)).texte(t("prog.mortes.cause", z.de(), z.a()), t("prog.mortes.geste", z.ligneRaison()))
					.programme(ProgOutils.extrait(p.source(), z.de(), z.ligneRaison())));
				return;
			}
		}

		private void ordresDe(Construct.Located l) {
			ProgrammableBlockEntity p = (ProgrammableBlockEntity) l.blockEntity();
			if (p.isRemoved() || !p.canRun() || !voit(l.context(), p) || p.compiled() == null) return;
			Suivi s = essai(p, p.compiled());
			if (s != null) ensuite(() -> ordres(p, s));
		}

		private void ordres(ProgrammableBlockEntity p, Suivi s) {
			if (!vue.principale) return;
			for (ScriptAction a : s.resultat().actions()) {
				ActionTarget cible = switch (a.target()) {
					case ScriptAction.Block b -> new ActionTarget.BlockRef(b.id());
					case ScriptAction.Group g -> new ActionTarget.GroupRef(g.name());
					case ScriptAction.Grid g -> ActionTarget.GridRef.INSTANCE;
				};
				ordre(p, true, cible, a.action(), Arbre.valeur(a.arg()));
			}
		}

		private void ordresMinuterie(Construct.Located l) {
			SEBlockEntity m = l.blockEntity();
			if (!voit(l.context(), m)) return;
			for (Lien x : liens) if (x.porteur.blockEntity() == m && !(x.slot.actionId().equals("start") && vise(x.slot.target(), m)))
				ordre(m, false, x.slot.target(), x.slot.actionId(), valeur(x.slot.arg()));
		}

		/** Écrit comme l'argument d'un programme, pour les comparer. */
		private static String valeur(ActionArg arg) {
			return switch (arg) {
				case ActionArg.None n -> "";
				case ActionArg.Bool b -> Arbre.valeur(ScriptValue.of(b.value()));
				case ActionArg.Num n -> Arbre.valeur(new ScriptValue.Num(n.value()));
				case ActionArg.Text s -> Arbre.valeur(new ScriptValue.Str(s.value()));
			};
		}

		/** {@code programme} : vrai pour un programme, faux pour une minuterie qui se relance. */
		private void ordre(SEBlockEntity source, boolean programme, ActionTarget cible, String action, String arg) {
			List<Construct.Located> blocs = switch (cible) {
				case ActionTarget.BlockRef b -> vue.construction.find(b.blockId()) instanceof Construct.Located l ? List.of(l) : List.of();
				case ActionTarget.GroupRef g -> vue.construction.group(g.name());
				case ActionTarget.GridRef g -> List.of();
			};
			String nom = source.customName().isEmpty() ? source.getBlockState().getBlock().getName().getString() : source.customName();
			if (ordres.size() > 512) return;
			if (cible instanceof ActionTarget.GridRef) ordres.add(new Conflits.Ordre(source.blockId(), nom, programme ? 1 : 0, true, -1, "", action, arg));
			for (Construct.Located l : blocs) ordres.add(new Conflits.Ordre(source.blockId(), nom, programme ? 1 : 0, true, l.blockEntity().blockId(), l.blockEntity().customName(), action, arg));
		}

		/** Deux programmes à fréquence fixe se battent pour de bon ; avec une minuterie, ce peut être un clignotant voulu. */
		private void conflits() {
			for (Conflits.Conflit c : Conflits.chercher(ordres)) {
				Construct.Located cible = c.a().cible() < 0 ? null : vue.construction.find(c.a().cible());
				Construct.Located source = vue.construction.find(c.a().source());
				BlockPos pos = cible != null && cible.context().grid() == vue.ctx.grid() ? cible.blockEntity().gridPos()
					: source != null && source.context().grid() == vue.ctx.grid() ? source.blockEntity().gridPos() : vue.visee;
				Component quoi = cible == null ? t("prog.conflit.vaisseau") : Textes.nom(cible.blockEntity());
				Gravite gravite = c.a().ligne() == 1 && c.b().ligne() == 1 ? Gravite.ATTENTION : Gravite.NOTE;
				Panne f = Panne.de(Famille.PROG, "prog.conflit", "cible:" + c.a().cible(), gravite, pos)
					.noms(t("prog.conflit.titre"), t("prog.conflit.court"), t("prog.conflit.etiquette"))
					.texte(t("prog.conflit.cause", quoi), t("prog.conflit.geste"))
					.detail(t("prog.conflit.detail", court(c.a().nomSource()), c.a().action(), court(c.b().nomSource()), c.b().action()))
					.forme(Forme.boite(Forme.ORANGE, pos));
				ajouter(f);
			}
		}

		private Panne fiche(String code, SEBlockEntity be, Gravite gravite, String cle, Object quoi) {
			Panne f = Panne.de(Famille.PROG, code, "bloc:" + be.gridPos().asLong(), gravite, be.gridPos())
				.noms(t(cle + ".titre"), t(cle + ".court"), t(cle + ".etiquette")).texte(t(cle + ".cause", quoi), t(cle + ".geste"))
				.forme(Forme.boite(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, be.gridPos()));
			return REPARABLES.contains(cle) ? f.repare(t(cle + ".repare"), t(cle + ".repare_texte")) : f;
		}

		private void ajouter(Panne f) {
			if (fiches >= FICHES) return;
			fiches++;
			rapport.ajouter(vue, f);
		}
	}
}
