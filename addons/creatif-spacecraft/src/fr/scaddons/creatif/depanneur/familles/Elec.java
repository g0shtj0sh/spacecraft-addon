package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.nombre;
import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.SolarPanelBlockEntity;
import com.spacecraft.content.blockentity.power.HydrogenEngineBlockEntity;
import com.spacecraft.content.blockentity.power.ReactorBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.BlockGrid;
import com.spacecraft.grid.link.PowerLinks;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.PowerProducer;
import com.spacecraft.grid.power.PowerReport;
import com.spacecraft.grid.power.PowerStorage;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.depanneur.Annulation;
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
import fr.scaddons.creatif.depanneur.familles.ElecSources.Cause;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Énergie. Une fiche par cause sur la grille qui porte le bloc ; la coupure, le manque, l'autonomie et la pointe une seule fois par
 * groupe de grilles qui partagent leur courant, sur la première d'entre elles.
 */
public final class Elec implements Controle {
	/** Ticks d'attente d'une résolution du réseau avant de dire qu'on ne sait pas ; les panneaux neufs ont droit à plus. */
	private static final int ATTENTE = 10, ATTENTE_SOLEIL = 40;
	private static final double RIEN = 1.0E-9;
	/** Minutes de batterie sous lesquelles on prévient. */
	private static final double AUTONOMIE_COURTE = 10;

	@Override public Famille famille() { return Famille.ELEC; }

	/** Ce qu'on a lu du groupe, au fil des étapes. */
	private static final class Groupe {
		List<BlockGrid> grilles = List.of();
		int attente, lectures;
		boolean lu, noir = true, manque = true;
		PowerReport bilan = PowerReport.EMPTY;
		boolean representant;
		/** Un réacteur créatif, une batterie créative : rien à épuiser. */
		boolean sansFin, batterieSansFin;
		final List<SEBlockEntity> allumes = new ArrayList<>();
		/** Demande en marche, hors usines : ce qui doit être servi pendant le vol. */
		final double[] tuyeres = new double[Direction.values().length];
		double pointeFixe;
		boolean affames, sourceInachevee, moteurSec;
		final Set<Cause> causes = new LinkedHashSet<>();
		double stocke, capacite;
		int producteurs, stockages, reacteurs, moteurs;
		double uranium;
	}

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		if (vue.ctx.grid().power().isEmpty()) return List.of();
		Groupe g = new Groupe();
		return List.of(
			fin -> mesurer(vue, rapport, g),
			Etape.une(() -> { if (g.lu) sources(vue, g); }),
			Etape.pourChaque(() -> g.lu ? consommateurs(g) : List.<PowerConsumer>of(), (PowerConsumer c) -> compter(vue, g, c)),
			Etape.une(() -> { if (g.lu) conclure(vue, rapport, g); }));
	}

	/** Deux résolutions de suite : une demande du premier tick de travail ne fait jamais une coupure. */
	private static boolean mesurer(Vue vue, Rapport rapport, Groupe g) {
		var reseau = vue.ctx.grid().power();
		if (g.attente++ == 0) { reseau.requestReading(); return false; }
		if (reseau.reading(vue.niveau.getGameTime()) == null) {
			if (g.attente > ATTENTE && g.lectures == 0 || g.attente > ATTENTE_SOLEIL) {
				if (vue.principale) rapport.impossible(Famille.ELEC, t("elec.impossible"));
				return true;
			}
			if (!reseau.readingRequested()) reseau.requestReading();
			return false;
		}
		PowerReport b = reseau.lastReport();
		g.bilan = b;
		boolean noir = b.generationAvailable() + b.batteryOutputAvailable() <= RIEN;
		if (noir && g.attente < ATTENTE_SOLEIL && vue.machines(SolarPanelBlockEntity.class).stream().anyMatch(p -> p.isWorking() && !p.computed())) { reseau.requestReading(); return false; }
		g.noir &= noir;
		g.manque &= !noir && b.totalDemand() - b.totalSupplied() > 1.0E-6;
		if (++g.lectures < 2) { reseau.requestReading(); return false; }
		g.lu = true;
		return true;
	}

	private static void sources(Vue vue, Groupe g) {
		g.grilles = PowerLinks.sharing(vue.ctx.level(), vue.ctx.grid());
		g.representant = vue.ctx.grid() == representant(vue, g.grilles);
		for (BlockGrid grille : g.grilles) {
			for (PowerProducer p : grille.power().producers()) {
				if (!(p instanceof SEBlockEntity be)) continue;
				g.producteurs++;
				Vue.Muet muet = vue.muet(be);
				if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) { g.sourceInachevee = true; continue; }
				if (be instanceof ReactorBlockEntity r && muet == Vue.Muet.NON) { g.reacteurs++; g.sansFin |= Creatif.is(r); g.uranium += r.fuelMWh() + r.ingots() * r.definition().ingotMWh(); }
				if (be instanceof HydrogenEngineBlockEntity m && muet == Vue.Muet.NON) { g.moteurs++; g.moteurSec |= m.buffer() <= 0; }
				Cause c = ElecSources.cause(vue, be);
				if (c != null) g.causes.add(c);
			}
			for (PowerStorage s : grille.power().storages()) {
				if (!(s instanceof BatteryBlockEntity b)) continue;
				g.stockages++;
				Vue.Muet muet = vue.muet(b);
				if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) { g.sourceInachevee = true; continue; }
				Cause c = ElecSources.cause(vue, b);
				if (c != null) g.causes.add(c);
				if (c == null || c == Cause.BATTERIE_DECHARGE) { g.stocke += b.stored(); g.capacite += b.capacity(); g.batterieSansFin |= Creatif.is(b); }
			}
		}
		if (videes(g)) g.causes.add(Cause.BATTERIE_VIDE);
	}

	private static boolean videes(Groupe g) { return g.capacite > 0 && g.stocke < g.capacite / 100; }

	/** La première grille du groupe, dans l'ordre de la construction, qui a quelque chose d'électrique. */
	private static BlockGrid representant(Vue vue, List<BlockGrid> grilles) {
		for (var m : vue.construction.members()) if (!m.grid().power().isEmpty() && grilles.contains(m.grid())) return m.grid();
		return vue.ctx.grid();
	}

	private static List<PowerConsumer> consommateurs(Groupe g) {
		List<PowerConsumer> l = new ArrayList<>();
		for (BlockGrid grille : g.grilles) l.addAll(grille.power().consumers());
		return l;
	}

	/** Allumé : en état, pas éteint, et capable de demander du courant. */
	private static void compter(Vue vue, Groupe g, PowerConsumer c) {
		if (!c.usesPower()) return;
		double max = c.maxDemand();
		/* La machine d'un autre compte dans la demande, mais ne se montre pas. */
		if (c instanceof SEBlockEntity be && vue.lisible(be)) {
			if (vue.muet(be) != Vue.Muet.NON || max <= 0) return;
			g.allumes.add(be);
		} else if (c.demand() <= 0) return;
		else g.affames = true;
		if (c instanceof ThrusterBlockEntity p) g.tuyeres[p.nozzle().ordinal()] += max;
		else if (c.priority().ordinal() <= PowerPriority.THRUSTERS.ordinal()) g.pointeFixe += max;
	}

	private static void conclure(Vue vue, Rapport rapport, Groupe g) {
		PowerReport b = g.bilan;
		boolean coupure = g.noir && (!g.allumes.isEmpty() || g.affames);
		boolean demande = b.totalDemand() > RIEN;
		PowerPriority servieEnDernier = null;
		boolean privee = false;
		for (PowerPriority p : PowerPriority.values()) {
			if (b.demand(p) <= RIEN || b.satisfaction(p) >= 0.999) continue;
			servieEnDernier = p;
			privee |= b.satisfaction(p) < 0.01;
		}
		boolean manque = g.manque && servieEnDernier != null;
		Gravite souci = coupure ? demande ? Gravite.PANNE : Gravite.ATTENTION : manque ? privee ? Gravite.PANNE : Gravite.ATTENTION : Gravite.NOTE;
		blocs(vue, rapport, g, souci, coupure);
		if (!g.representant) return;
		rapport.chiffre(t("elec.chiffre", mw(b.generationAvailable() + b.batteryOutputAvailable()), mw(b.totalDemand())));
		String[] bloquantes = g.causes.stream().filter(c -> c.bloque && c != Cause.BATTERIE_VIDE).map(c -> c.code).distinct().toArray(String[]::new);
		if (coupure) coupure(vue, rapport, g, souci, bloquantes);
		else if (manque) {
			Panne p = fiche(vue, "elec.manque", "reseau", souci, marques(vue, g), "elec.manque", mw(b.totalDemand() - b.totalSupplied()),
				Component.translatable("priority.spacecraft." + servieEnDernier.id()));
			rapport.ajouter(vue, p.cacheePar(bloquantes).poids(9));
		} else {
			autonomie(vue, rapport, g);
			pointe(vue, rapport, g, bloquantes);
		}
	}

	private static void coupure(Vue vue, Rapport rapport, Groupe g, Gravite gravite, String[] bloquantes) {
		String cas = g.producteurs == 0 && g.stockages == 0 ? "rien" : g.moteurSec && g.moteurs > 0 && g.reacteurs == 0 ? "moteur" : "autre";
		Set<String> caches = new LinkedHashSet<>(List.of(bloquantes));
		if (bloquantes.length == 0 && !g.moteurSec && g.causes.contains(Cause.BATTERIE_VIDE)) caches.add(Cause.BATTERIE_VIDE.code);
		if (g.sourceInachevee) caches.add("mach.inacheve");
		/* Seul un moteur à sec peut produire : la raison est dans les gaz. */
		if (bloquantes.length == 0 && cas.equals("moteur")) caches.addAll(List.of("h2.coupe", "h2.sans_reservoir", "h2.cuve_eteinte", "h2.autrui", "h2.vide"));
		List<BlockPos> cases = marques(vue, g);
		Panne p = Panne.de(Famille.ELEC, "elec.sans_courant", "reseau", gravite, cases.isEmpty() ? vue.visee : cases.getFirst())
			.noms(t("elec.sans_courant.titre"), t("elec.sans_courant.court"), t("elec.sans_courant.etiquette"))
			.texte(t("elec.sans_courant." + cas + ".cause"), t("elec.sans_courant." + cas + ".geste")).detail(t("elec.sans_courant.detail", g.allumes.size()))
			.repare(t("elec.sans_courant.repare"), t("elec.sans_courant.repare_texte"))
			.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases)).cacheePar(caches.toArray(String[]::new)).poids(10);
		rapport.ajouter(vue, p);
	}

	/** Les appareils allumés de cette grille. */
	private static List<BlockPos> marques(Vue vue, Groupe g) {
		List<BlockPos> l = new ArrayList<>();
		for (SEBlockEntity be : g.allumes) {
			if (l.size() >= Forme.MAX) break;
			var ctx = be.gridContext();
			if (ctx != null && ctx.grid() == vue.ctx.grid()) l.add(be.gridPos());
		}
		return l;
	}

	/** Fiche sans remède : textes rangés sous {@code cle}. */
	private static Panne fiche(Vue vue, String code, String sujet, Gravite gravite, List<BlockPos> cases, String cle, Object... args) {
		return Panne.de(Famille.ELEC, code, sujet, gravite, cases.isEmpty() ? vue.visee : cases.getFirst())
			.noms(t(cle + ".titre"), t(cle + ".court"), t(cle + ".etiquette"))
			.texte(t(cle + ".cause", args), t(cle + ".geste")).detail(t(cle + ".detail"))
			.repare(t(cle + ".repare"), t(cle + ".repare_texte"))
			.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases));
	}

	/** Une fiche par cause pour les sources et batteries de cette grille. */
	private static void blocs(Vue vue, Rapport rapport, Groupe g, Gravite souci, boolean coupure) {
		Map<Cause, List<SEBlockEntity>> par = new EnumMap<>(Cause.class);
		int panneaux = 0, panneauxMuets = 0;
		boolean videes = videes(g);
		for (SEBlockEntity be : vue.machines) {
			if (!(be instanceof PowerProducer || be instanceof PowerStorage)) continue;
			if (be instanceof SolarPanelBlockEntity p && p.isWorking()) { panneaux++; if (p.exposure() <= 1.0E-6) panneauxMuets++; }
			Cause c = ElecSources.cause(vue, be);
			if (c != null) par.computeIfAbsent(c, k -> new ArrayList<>()).add(be);
			if (videes && be instanceof BatteryBlockEntity && vue.muet(be) == Vue.Muet.NON && (c == null || c == Cause.BATTERIE_DECHARGE))
				par.computeIfAbsent(Cause.BATTERIE_VIDE, k -> new ArrayList<>()).add(be);
		}
		boolean autreCause = g.causes.stream().anyMatch(c -> c.bloque && c != Cause.BATTERIE_VIDE);
		for (var e : par.entrySet()) {
			Cause c = e.getKey();
			Gravite gravite = c.bloque ? souci : Gravite.NOTE;
			boolean noir = coupure && c.bloque;
			if (c == Cause.BATTERIE_VIDE && autreCause) { gravite = Gravite.NOTE; noir = false; }
			if (c == Cause.REACTEUR_VIDE && gravite == Gravite.NOTE && g.bilan.generationAvailable() <= RIEN) gravite = Gravite.ATTENTION;
			/* Un panneau à l'ombre parmi d'autres qui produisent, sur un réseau bien servi : rien à dire. */
			if (gravite == Gravite.NOTE && (c == Cause.SOLAIRE_ORIENTE || c == Cause.SOLAIRE_OMBRE || c == Cause.SOLAIRE_NUIT) && panneauxMuets < panneaux) continue;
			bloc(vue, rapport, c, e.getValue(), gravite, noir);
		}
	}

	private static void bloc(Vue vue, Rapport rapport, Cause cause, List<SEBlockEntity> blocs, Gravite gravite, boolean noir) {
		String cle = cause.cle();
		List<BlockPos> cases = blocs.stream().map(SEBlockEntity::gridPos).toList();
		int n = blocs.size();
		Panne p = Panne.de(Famille.ELEC, cause.code, "grille", gravite, cases.getFirst())
			.noms(t(cle + ".titre"), t(cle + ".court"), t(cle + ".etiquette"))
			.texte(t(cle + (noir ? ".noir" : ".cause"), n), t(cle + ".geste")).detail(t(cle + ".detail"))
			.repare(t(cle + ".repare"), t(cle + ".repare_texte"))
			.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, cases)).poids(noir ? 10 : 7);
		rapport.ajouter(vue, p.remede(remede(vue, cause, cle, blocs)));
	}

	private static Remede remede(Vue vue, Cause cause, String cle, List<SEBlockEntity> blocs) {
		return switch (cause) {
			case REACTEUR_ETEINT, MOTEUR_ETEINT, BATTERIE_ETEINTE -> Remede.allumer(t(cle + ".question", blocs.size()), null, blocs);
			case BATTERIE_RECHARGE, BATTERIE_DECHARGE -> Remede.reglages(Textes.t("bouton.regler"), t(cle + ".question", blocs.size()), t(cle + ".suite"),
				blocs.stream().map(BatteryBlockEntity.class::cast).map(b -> new Remede.Reglage<>(b, b::chargeMode, b::setChargeMode, BatteryBlockEntity.ChargeMode.AUTO)).toList());
			case REACTEUR_VIDE -> vue.joueur.getAbilities().instabuild ? uranium(t(cle + ".question", blocs.size()), blocs.stream().map(ReactorBlockEntity.class::cast).toList()) : null;
			case BATTERIE_VIDE -> vue.joueur.getAbilities().instabuild ? remplir(t(cle + ".question", blocs.size()), blocs.stream().map(BatteryBlockEntity.class::cast).toList()) : null;
			default -> null;
		};
	}

	private static Component refus(net.minecraft.server.level.ServerPlayer joueur, List<? extends SEBlockEntity> blocs) {
		if (!joueur.getAbilities().instabuild) return t("elec.refus_creatif");
		for (SEBlockEntity be : blocs) { Component non = Droits.bloc(joueur, be); if (non != null) return non; }
		return null;
	}

	/** Créatif seulement : la matière vient de nulle part, comme dans l'inventaire créatif. */
	private static Remede uranium(Component question, List<ReactorBlockEntity> reacteurs) {
		return Remede.libre(t("elec.bouton.charger"), question, t("elec.reacteur_vide.suite"), List.of(), (joueur, v) -> {
			Component non = refus(joueur, reacteurs);
			if (non != null) return Remede.Resultat.refus(non);
			var lingot = com.spacecraft.registry.ModItems.refined(com.spacecraft.core.OreType.URANIUM);
			List<ReactorBlockEntity> charges = new ArrayList<>();
			java.util.Map<ReactorBlockEntity, Double> avant = new java.util.IdentityHashMap<>();
			for (ReactorBlockEntity r : reacteurs) if (r.getItem(0).isEmpty()) { r.setItem(0, new ItemStack(lingot, 8)); charges.add(r); avant.put(r, r.fuelMWh()); }
			if (charges.isEmpty()) return Remede.Resultat.refus(t("elec.refus_plein"));
			Annulation retour = j -> {
				Component n = refus(j, charges);
				if (n != null) return n;
				for (ReactorBlockEntity r : charges) if (!r.getItem(0).isEmpty() && !r.getItem(0).is(lingot) || r.getItem(0).getCount() > 8 || r.getItem(0).getCount() < 7) return Textes.t("annuler.change");
				for (ReactorBlockEntity r : charges) { r.removeItemNoUpdate(0); r.setFuelMWh(avant.get(r)); }
				return null;
			};
			return Remede.Resultat.fait(retour);
		});
	}

	private static Remede remplir(Component question, List<BatteryBlockEntity> batteries) {
		return Remede.libre(t("elec.bouton.charger"), question, t("elec.batterie_vide.suite"), List.of(), (joueur, v) -> {
			Component non = refus(joueur, batteries);
			if (non != null) return Remede.Resultat.refus(non);
			double[] avant = batteries.stream().mapToDouble(BatteryBlockEntity::stored).toArray();
			batteries.forEach(b -> b.setStored(b.capacity()));
			return Remede.Resultat.fait(j -> {
				Component n = refus(j, batteries);
				if (n != null) return n;
				for (int i = 0; i < avant.length; i++) batteries.get(i).setStored(Math.min(avant[i], batteries.get(i).stored()));
				return null;
			});
		});
	}

	private static void autonomie(Vue vue, Rapport rapport, Groupe g) {
		double tire = g.bilan.batteryDischarge();
		if (tire > 1.0E-6 && !g.batterieSansFin) {
			double minutes = g.stocke / tire * 60;
			if (minutes < AUTONOMIE_COURTE) {
				rapport.ajouter(vue, fiche(vue, "elec.autonomie", "batteries", Gravite.ATTENTION, marques(vue, g), "elec.autonomie", duree(minutes)).poids(8));
				return;
			}
			rapport.chiffre(t("elec.chiffre_batteries", duree(minutes)));
		}
		double brule = g.bilan.fuelUsed();
		if (!g.sansFin && g.moteurs == 0 && g.reacteurs > 0 && brule > 1.0E-6 && g.uranium / brule * 60 < AUTONOMIE_COURTE / 2)
			rapport.ajouter(vue, fiche(vue, "elec.autonomie", "uranium", Gravite.ATTENTION, marques(vue, g), "elec.uranium", duree(g.uranium / brule * 60)).poids(8));
	}

	/** Tout pousser d'un côté par axe, gyroscopes et survie compris. Trois axes à fond à la fois est rare : simple note tant qu'une direction seule passe. */
	private static void pointe(Vue vue, Rapport rapport, Groupe g, String[] bloquantes) {
		if (vue.vaisseau == null && !vue.decollage) return;
		double pointe = g.pointeFixe, uneDirection = g.pointeFixe + java.util.Arrays.stream(g.tuyeres).max().orElse(0);
		for (Direction d : new Direction[] {Direction.UP, Direction.NORTH, Direction.EAST}) pointe += Math.max(g.tuyeres[d.ordinal()], g.tuyeres[d.getOpposite().ordinal()]);
		double dispo = g.bilan.generationAvailable() + g.bilan.batteryOutputAvailable();
		if (g.noir || pointe <= dispo + 1.0E-6) return;
		Panne p = fiche(vue, "elec.pointe", "reseau", uneDirection > dispo + 1.0E-6 ? Gravite.ATTENTION : Gravite.NOTE, marques(vue, g), "elec.pointe", mw(pointe), mw(dispo));
		rapport.ajouter(vue, p.cacheePar(bloquantes).poids(6));
	}

	private static String mw(double v) { return v >= 1 ? nombre(v) + " MW" : nombre(v * 1000) + " kW"; }
	private static String duree(double minutes) { return nombre(Math.max(0.1, minutes)) + " min"; }
}
