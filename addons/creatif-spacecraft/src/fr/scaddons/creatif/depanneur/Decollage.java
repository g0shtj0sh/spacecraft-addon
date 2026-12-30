package fr.scaddons.creatif.depanneur;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.ship.RemoteControlBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.life.AirVentBlockEntity;
import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.core.definition.BlockDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.grid.gas.GasPool;
import com.spacecraft.grid.gas.GasType;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.power.PowerReport;
import com.spacecraft.logic.Construct;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.control.ShipController;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.Endpoint;
import com.spacecraft.ship.dock.ShipCluster;
import com.spacecraft.ship.physics.AtmosphereModel;
import com.spacecraft.ship.physics.GravityField;
import com.spacecraft.content.block.ship.ThrusterType;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.depanneur.familles.VolFiche;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * « Décollage » : ce vaisseau peut-il partir et fonctionner ? Lit ce que les familles ont trouvé, et compare la poussée au poids avec les
 * mêmes valeurs que le jeu ({@code ShipController.capacities}). Ne démarre rien.
 */
public final class Decollage {
	public enum Verdict { PRET, MAIS, BLOQUE, A_ASSEMBLER, PARTIEL }
	/** Les dix points, dans l'ordre d'affichage. */
	public enum Point { ASSEMBLAGE, PILOTAGE, ENERGIE, HYDROGENE, POUSSEE, FREINAGE, ROTATION, PROPULSEURS, AIR, RESTE }
	public enum Etat { BON, ATTENTION, BLOQUANT, PAS_LU, SANS_OBJET }
	/** {@code ton} : 0 normal, 1 bloquant, 2 attention. */
	public record Chiffre(Component nom, Component valeur, int ton) {}
	/** Sous cette durée à pleine poussée, l'hydrogène est dit bas (minutes). */
	private static final double PEU_H2 = 2;
	/** Remarques ordinaires qui comptent au moment de partir. */
	private static final Set<String> PREVENIR = Set.of("pouss.juste", "pouss.freinage", "pouss.gyro_faible", "air.porte");

	private final Vue vue;
	private final List<Vue> vues;
	private final Rapport rapport;
	private final Map<ConveyorNetwork, GasPool> reseaux = new IdentityHashMap<>();
	/** Débit à fond vers le haut de chaque réserve atteinte (L/tick). */
	private final Map<GasPool, Double> debits = new IdentityHashMap<>();
	private boolean mesurable, hydrogene;
	private double masse, hauteur, gravite, air;
	private @Nullable Direction haut;
	private int propulseurs;
	/** Poussée vers le haut (ou de tous côtés sans gravité) : par sorte de propulseur, sans compter le manque de courant. */
	private double atmo, ion, h2, demande;
	/** Ce que rendrait chaque réparation. */
	private double eteints, brides, inacheves, secs;
	private double part = 1;

	private final List<Panne> bloquants = new ArrayList<>(), attentions = new ArrayList<>();
	private List<Panne> ordre = List.of();
	private final List<Component> pasVus = new ArrayList<>();
	private final List<Chiffre> chiffres = new ArrayList<>();
	private final Etat[] points = new Etat[Point.values().length];
	private Verdict verdict = Verdict.PARTIEL;
	private double rapportPoussee = -1, minutes = -1, plafond = -1;

	Decollage(Vue vue, List<Vue> vues, Rapport rapport) { this.vue = vue; this.vues = vues; this.rapport = rapport; }

	/** Le vaisseau (ou la base) dont cette grille est une pièce mobile ; elle-même sinon. */
	public static GridContext coque(Construct construction, GridContext ctx) {
		for (int i = 0; i < Verification.GRILLES_MAX; i++) {
			if (!(ctx.ship().orElse(null) instanceof ShipEntity s)) return ctx;
			GridContext parent = null;
			for (DockLink l : s.dock().links()) if (l.kind() == DockLink.Kind.JOINT && l.joint() != null && !l.joint().base()) {
				for (Construct.Member m : construction.members()) {
					ShipEntity autre = m.context().ship().orElse(null) instanceof ShipEntity x ? x : null;
					if (autre != null ? autre.getUUID().equals(l.other().shipOrNull()) : l.other() instanceof Endpoint.WorldEndpoint && m.grid().contains(l.otherPos())) parent = m.context();
				}
			}
			if (parent == null) return ctx;
			ctx = parent;
		}
		return ctx;
	}

	List<Etape> etapes() {
		return List.of(Etape.une(this::preparer), Etape.pourChaque(() -> vue.machines(ThrusterBlockEntity.class), this::compter), Etape.une(this::mesurer), Etape.une(this::conclure));
	}

	private void preparer() {
		ShipEntity s = vue.vaisseau;
		if (s != null && s.isUnreadable()) return;
		// En partie à un autre joueur : ses propulseurs et ses postes ne se lisent pas, on ne conclut rien de leur absence.
		if (s == null && (vue.corps == null || vue.partielle)) return;
		mesurable = true;
		masse = s == null ? vue.corps.masse() : s.physicsMass();
		hauteur = s == null ? vue.corps.hauteur() : s.getY();
		haut = (s == null ? vue.corps.sens() : ShipController.controlOrientation(s)).up();
		gravite = ShipSettings.gravityEnabled ? GravityField.magnitude(vue.niveau, hauteur) : 0;
		air = AtmosphereModel.density(vue.niveau, hauteur);
	}

	private void compter(ThrusterBlockEntity p) {
		propulseurs++;
		if (!mesurable) return;
		ThrusterType sorte = p.thrusterType();
		hydrogene |= sorte.usesHydrogen();
		// Sans gravité, partir c'est pouvoir pousser d'un côté quelconque.
		if (gravite > 0 && p.nozzle().getOpposite() != haut) return;
		double force = p.definition().maxThrustN(), ici = force * sorte.efficiency(air);
		if (!p.isFunctional()) { inacheves += ici; return; }
		if (!p.isEnabled()) { eteints += ici; return; }
		if (p.powerLimit() <= 0) { brides += ici; return; }
		if (!p.isWorking()) return;
		if (p.powerLimit() < 1) brides += ici * (1 - p.powerLimit());
		force *= p.powerLimit();
		if (!sorte.usesHydrogen()) {
			if (sorte == ThrusterType.ATMOSPHERIC) atmo += force; else ion += force;
			demande += p.maxDemand();
			return;
		}
		GasPool cuves = VolFiche.cuves(vue, p, reseaux);
		if (cuves == null || cuves.available(GasType.HYDROGEN) <= 1.0e-6) { secs += force; return; }
		h2 += force;
		debits.merge(cuves, BlockDefinitions.hydrogenFlow(p.definition()) * p.powerLimit(), Double::sum);
	}

	/** Courant qui reste aux propulseurs une fois servi ce qui passe avant eux. */
	private static double reste(PowerReport b) {
		double d = b.renewableAvailable() + b.fuelAvailable() + b.batteryOutputAvailable();
		for (PowerPriority p : PowerPriority.values()) if (p.ordinal() < PowerPriority.THRUSTERS.ordinal()) d -= b.demand(p) * b.satisfaction(p);
		return Math.max(0, d);
	}

	private double electrique(double air) { return (atmo * ThrusterType.ATMOSPHERIC.efficiency(air) + ion * ThrusterType.ION.efficiency(air)) * part; }

	private void mesurer() {
		if (!mesurable) return;
		// Énergie pas lue : on ne l'accuse pas, le verdict dit « pas tout vérifié ».
		if (demande > 0 && !rapport.nonControlees().containsKey(Famille.ELEC)) part = Math.min(1, reste(vue.ctx.grid().power().lastReport()) / demande);
		double poussee = electrique(air) + h2;
		if (gravite > 0) {
			rapportPoussee = poussee / (masse * gravite);
			if (rapportPoussee >= 1) plafond = plafond();
		} else rapportPoussee = poussee > 0 ? Double.POSITIVE_INFINITY : 0;
		double stock = 0, debit = 0;
		// Un réservoir créatif sert le premier et reste plein : cette réserve-là ne s'épuise pas.
		for (GasTankBlockEntity c : vue.machines(GasTankBlockEntity.class)) if (c.providesGas(GasType.HYDROGEN) && Creatif.is(c)) debits.remove(reseaux.get(vue.ctx.grid().conveyorNetwork(c.gridPos())));
		for (var e : debits.entrySet()) { stock += e.getKey().available(GasType.HYDROGEN); debit += e.getValue(); }
		if (debit > 0) minutes = stock / debit / 1200;
	}

	/** Hauteur où la poussée passe sous le poids ; infini si jamais. Entre deux seuils du jeu, poussée et poids suivent chacun une droite : le croisement est exact. */
	private double plafond() {
		if (vue.niveau.dimension() != Level.OVERWORLD) return Double.POSITIVE_INFINITY;
		double[] seuils = {ShipSettings.atmosphereFullUntilY, ShipSettings.gravityFullUntilY, ShipSettings.atmosphereZeroY, ShipSettings.orbitAltitudeY};
		java.util.Arrays.sort(seuils);
		double y = hauteur, marge = marge(y);
		for (double s : seuils) {
			if (s <= y) continue;
			double la = marge(s);
			if (la < -1.0e-6 * masse) return marge <= 0 ? y : y + (s - y) * marge / (marge - la);
			y = s; marge = la;
		}
		return Double.POSITIVE_INFINITY;
	}
	private double marge(double y) { return electrique(AtmosphereModel.density(vue.niveau, y)) + h2 - masse * GravityField.magnitude(vue.niveau, y); }

	// ---- le verdict

	private void conclure() {
		ajouts();
		List<Panne> vus = new ArrayList<>(rapport.visibles());
		Set<Panne> retient = Collections.newSetFromMap(new IdentityHashMap<>());
		Set<String> codes = new LinkedHashSet<>(Set.of("pouss.ancre", "pouss.retenu", "pouss.autre_commande", "assem.trop_gros", "assem.bloc_refuse", "assem.acces", "cmd.sans_poste", "pouss.aucun"));
		if (tenu()) codes.add("pouss.tenu");
		if (vue.postesLibres == 0 && !distance()) codes.add("mach.siege_tete");
		for (Panne p : vus) if (p.grille == vue.grille() && codes.contains(p.code)) retient.add(p);
		if (mesurable && propulseurs > 0 && rapportPoussee < 1) {
			List<Panne> causes = new ArrayList<>();
			for (Panne p : vus) if (cause(p)) causes.add(p);
			if (causes.isEmpty()) {
				rapport.ajouter(vue, VolFiche.force(vue, masse, gravite <= 0 ? 0 : rapportPoussee * masse));
				vus = new ArrayList<>(rapport.visibles());
				for (Panne p : vus) if (p.code.equals("pouss.force")) causes.add(p);
			}
			retient.addAll(causes);
		}
		boolean base = vue.vaisseau == null;
		Panne assembler = null;
		for (Panne p : vus) {
			if (retient.contains(p)) { p.gravite = Gravite.PANNE; bloquants.add(p); }
			else if (base && p.code.equals("assem.pas_assemble")) assembler = p;
			else if (p.gravite != Gravite.NOTE || PREVENIR.contains(p.code) && p.grille == vue.grille()) { if (p.gravite == Gravite.NOTE) p.gravite = Gravite.ATTENTION; attentions.add(p); }
		}
		pasVus(vus);
		if (assembler != null) { assembler.gravite = Gravite.ATTENTION; attentions.addFirst(assembler); }
		verdict = !bloquants.isEmpty() ? Verdict.BLOQUE : !pasVus.isEmpty() ? Verdict.PARTIEL : base ? Verdict.A_ASSEMBLER : attentions.isEmpty() ? Verdict.PRET : Verdict.MAIS;
		List<Panne> l = new ArrayList<>(bloquants);
		l.addAll(attentions);
		for (Panne p : vus) if (!l.contains(p)) l.add(p);
		ordre = l;
		pointer();
		chiffrer();
	}

	/** Ce que les familles ne disent pas, parce que ce n'est un souci qu'au moment de partir. */
	private void ajouts() {
		if (vue.partielle) return;
		if (vue.vaisseau == null && vue.postesLibres + vue.postesGenes == 0 && !distance() || vue.vaisseau != null && !vue.vaisseau.isUnreadable() && !vue.vaisseau.seats().hasControls()) rapport.ajouter(vue, VolFiche.poste(vue));
		if (propulseurs == 0) rapport.ajouter(vue, VolFiche.aucun(vue));
		if (minutes >= 0 && minutes < PEU_H2) rapport.ajouter(vue, VolFiche.peu(vue, minutes));
	}

	private boolean distance() { return vue.machines.stream().anyMatch(be -> be.getBlockState().getBlock() instanceof RemoteControlBlock && be.isFunctional()); }

	/** Amarré à du fixe. Un train verrouillé tout seul à l'atterrissage saute à la première commande : il ne retient pas. */
	private boolean tenu() {
		if (vue.vaisseau == null) return false;
		ShipCluster groupe = vue.vaisseau.dock().cluster();
		if (groupe == null || groupe.isDynamic()) return false;
		return vue.vaisseau.dock().links().stream().anyMatch(l -> l.kind() == DockLink.Kind.CONNECTOR || l.kind() == DockLink.Kind.GEAR && l.mode().manual())
			|| vue.vaisseau.dock().links().stream().noneMatch(l -> l.kind() == DockLink.Kind.GEAR);
	}

	/** Cette panne explique-t-elle le manque de poussée ? */
	private boolean cause(Panne p) {
		String c = p.code;
		if (p.grille != vue.grille() && !c.startsWith("elec.")) return false;
		boolean courant = part < 1 && atmo + ion > 0;
		return switch (c) {
			case "pouss.trop_lourd" -> true;
			case "pouss.eteint" -> eteints > 0;
			case "pouss.bride" -> brides > 0;
			case "mach.inacheve", "mach.abime" -> inacheves > 0;
			case "pouss.hydrogene_relie", "pouss.hydrogene_vide" -> secs > 0;
			case "pouss.sans_courant" -> courant;
			default -> c.startsWith("h2.") ? secs > 0 && p.gravite != Gravite.NOTE && !oxygene(c) && !c.startsWith("h2.trieur") : c.startsWith("elec.") && courant && p.gravite != Gravite.NOTE && !c.equals("elec.autonomie");
		};
	}

	private static boolean oxygene(String c) { return c.endsWith("_o2") || c.startsWith("h2.trieur"); }

	private void pasVus(List<Panne> vus) {
		Set<Component> dits = new LinkedHashSet<>();
		if (vues.stream().anyMatch(v -> v.partielle)) dits.add(t("decollage.partie.autrui"));
		if (vus.stream().anyMatch(p -> p.code.equals("assem.zone"))) dits.add(t("decollage.partie.zone"));
		if (vues.stream().anyMatch(v -> v.coupee() && !v.partielle)) dits.add(t("decollage.partie.grand"));
		if (vue.construction.members().size() > Verification.GRILLES_MAX) dits.add(t("decollage.partie.trop"));
		if (dits.isEmpty()) for (Famille f : rapport.nonControlees().keySet()) dits.add(t("decollage.partie.famille", f.nom()));
		pasVus.addAll(dits.stream().limit(3).toList());
	}

	private static Point point(String c) {
		return switch (c) {
			case "pouss.ancre", "pouss.retenu", "pouss.tenu", "pouss.autre_commande", "pouss.train", "pouss.sous_monde", "pouss.gele" -> Point.ASSEMBLAGE;
			case "cmd.sans_poste", "mach.siege_tete", "mach.siege_sortie" -> Point.PILOTAGE;
			case "pouss.sans_courant" -> Point.ENERGIE;
			case "pouss.hydrogene_relie", "pouss.hydrogene_vide", "pouss.peu_h2" -> Point.HYDROGENE;
			case "pouss.trop_lourd", "pouss.juste", "pouss.aucun", "pouss.altitude", "pouss.force" -> Point.POUSSEE;
			case "pouss.freinage", "pouss.direction", "pouss.amortisseurs" -> Point.FREINAGE;
			case "pouss.sans_gyro", "pouss.gyro_eteint", "pouss.gyro_faible" -> Point.ROTATION;
			default -> c.startsWith("assem.") ? Point.ASSEMBLAGE : c.startsWith("elec.") ? Point.ENERGIE : c.startsWith("pouss.") ? Point.PROPULSEURS : c.startsWith("air.") || c.startsWith("h2.") && c.endsWith("_o2") ? Point.AIR
				: c.startsWith("h2.") ? Point.HYDROGENE : Point.RESTE;
		};
	}

	private void pointer() {
		java.util.Arrays.fill(points, Etat.BON);
		if (!hydrogene && vue.machines(GasTankBlockEntity.class).stream().noneMatch(c -> c.gas() == GasType.HYDROGEN)) points[Point.HYDROGENE.ordinal()] = Etat.SANS_OBJET;
		if (vues.stream().allMatch(v -> v.machines(AirVentBlockEntity.class).isEmpty())) points[Point.AIR.ordinal()] = Etat.SANS_OBJET;
		Map<Famille, Component> non = rapport.nonControlees();
		pasLu(non, Famille.ASSEM, Point.ASSEMBLAGE); pasLu(non, Famille.CMD, Point.PILOTAGE); pasLu(non, Famille.ELEC, Point.ENERGIE); pasLu(non, Famille.H2, Point.HYDROGENE); pasLu(non, Famille.AIR, Point.AIR);
		pasLu(non, Famille.POUSS, Point.POUSSEE, Point.FREINAGE, Point.ROTATION, Point.PROPULSEURS);
		for (Famille f : new Famille[] {Famille.MACH, Famille.PROG, Famille.DEF, Famille.PLAN, Famille.DROIT, Famille.PERF}) pasLu(non, f, Point.RESTE);
		for (Panne p : attentions) points[point(p.code).ordinal()] = Etat.ATTENTION;
		for (Panne p : bloquants) points[point(p.code).ordinal()] = Etat.BLOQUANT;
	}
	private void pasLu(Map<Famille, Component> non, Famille f, Point... la) { if (non.containsKey(f)) for (Point p : la) points[p.ordinal()] = Etat.PAS_LU; }

	private void chiffrer() {
		if (!mesurable || propulseurs == 0) return;
		if (gravite > 0) {
			// Arrondi vers le bas : jamais « 1 fois le poids » pour un vaisseau qui ne monte pas.
			double r = Math.floor(rapportPoussee * 10) / 10;
			chiffres.add(new Chiffre(t("decollage.poussee"), t("decollage.fois", decimal(r)), rapportPoussee < 1 ? 1 : rapportPoussee < 1.1 ? 2 : 0));
		}
		if (rapportPoussee < 1) return;
		if (minutes >= 0) chiffres.add(new Chiffre(t("decollage.hydrogene"), t("decollage.minutes", decimal(minutes < 10 ? Math.max(.1, Math.floor(minutes * 10) / 10) : Math.floor(minutes))), minutes < PEU_H2 ? 2 : 0));
		if (gravite > 0) chiffres.add(new Chiffre(t("decollage.altitude"), Double.isInfinite(plafond) ? t("decollage.espace") : t("decollage.jusqua", (long) plafond), plafond < hauteur + 100 ? 2 : 0));
	}

	/** Virgule en français, point en anglais. */
	private static Component decimal(double v) {
		long dixiemes = Math.round(v * 10);
		return dixiemes % 10 == 0 ? Component.literal(String.valueOf(dixiemes / 10)) : t("decollage.decimal", dixiemes / 10, dixiemes % 10);
	}

	public Verdict verdict() { return verdict; }
	/** Les pannes, les bloquantes d'abord, puis les attentions, puis le reste. */
	List<Panne> ordre() { return ordre; }
	public List<Panne> bloquants() { return bloquants; }
	public List<Panne> attentions() { return attentions; }
	public List<Component> nonVus() { return pasVus; }
	public List<Chiffre> chiffres() { return chiffres; }
	public Etat[] points() { return points; }
	/** Poussée vers le haut divisée par le poids ; -1 pas mesurée, infini sans gravité. */
	public double poussee() { return rapportPoussee; }
	public double minutes() { return minutes; }
	public double altitude() { return plafond; }
	public double masse() { return masse; }
}
