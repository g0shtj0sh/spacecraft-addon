package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.blockentity.ConveyorSorterBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.life.AirVentBlockEntity;
import com.spacecraft.content.blockentity.life.GasGeneratorBlockEntity;
import com.spacecraft.content.blockentity.life.GasTankBlockEntity;
import com.spacecraft.content.blockentity.life.MedicalRoomBlockEntity;
import com.spacecraft.content.blockentity.power.HydrogenEngineBlockEntity;
import com.spacecraft.content.blockentity.power.ReactorBlockEntity;
import com.spacecraft.content.blockentity.ship.CockpitBlockEntity;
import com.spacecraft.content.blockentity.ship.PassengerSeatBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.conveyor.ConveyorEndpoint;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.grid.gas.GasPool;
import com.spacecraft.grid.gas.GasType;
import com.spacecraft.logic.Construct;
import com.spacecraft.registry.ModTags;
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
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** Gaz et tubes : réseaux coupés, réservoirs, générateurs, trieurs, machines isolées. */
public final class H2 implements Controle {
	private static final double RIEN = 1.0E-6;

	@Override public Famille famille() { return Famille.H2; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		return new Passage(vue, rapport).etapes();
	}

	/** Une fiche à compléter par un chemin de tubes. */
	private record Coupure(String code, String sujet, Gravite gravite, List<SEBlockEntity> de, List<SEBlockEntity> vers) {}

	private static final class Passage {
		final Vue vue;
		final Rapport rapport;
		final H2Chemins chemins;
		final List<Coupure> coupures = new ArrayList<>();
		/** Toutes les fiches ; les six plus graves partent à la fin. */
		final List<Panne> fiches = new ArrayList<>();
		/** Relevé une fois par vérification : réseau et réserve de chaque machine. */
		private final Map<SEBlockEntity, ConveyorNetwork> reseaux = new IdentityHashMap<>();
		private final Map<SEBlockEntity, GasPool> reserves = new IdentityHashMap<>();
		private final Map<GasType, List<SEBlockEntity>> besoins = new EnumMap<>(GasType.class), cuves = new EnumMap<>(GasType.class), eteintes = new EnumMap<>(GasType.class);
		private final Map<GasType, Map<ConveyorNetwork, List<SEBlockEntity>>> eteintesPar = new EnumMap<>(GasType.class);
		/** La plus petite réserve qu'un consommateur du réseau peut prendre. */
		private final Map<GasType, Map<ConveyorNetwork, Double>> dispo = new EnumMap<>(GasType.class);
		private final List<GasGeneratorBlockEntity> generateurs = new ArrayList<>();
		private final Map<ConveyorNetwork, GasGeneratorBlockEntity> genPar = new IdentityHashMap<>();
		private final Map<ConveyorNetwork, List<ConveyorEndpoint>> glacePar = new IdentityHashMap<>();

		Passage(Vue vue, Rapport rapport) {
			this.vue = vue; this.rapport = rapport; this.chemins = new H2Chemins(vue);
			for (GasType g : GasType.values()) {
				besoins.put(g, new ArrayList<>()); cuves.put(g, new ArrayList<>()); eteintes.put(g, new ArrayList<>());
				eteintesPar.put(g, new IdentityHashMap<>()); dispo.put(g, new IdentityHashMap<>());
			}
		}

		List<Etape> etapes() {
			boolean utile = vue.machines.stream().anyMatch(b -> b instanceof ConveyorEndpoint || b instanceof ConveyorSorterBlockEntity || consomme(b, GasType.HYDROGEN) || consomme(b, GasType.OXYGEN) || b instanceof GasTankBlockEntity);
			if (!utile) return List.of();
			return List.of(
				Etape.pourChaque(vue::cases, (Long c) -> chemins.noter(c)),
				Etape.pourChaque(() -> vue.machines(ThrusterBlockEntity.class), chemins::tuyere),
				Etape.pourChaque(() -> vue.machines, this::relever),
				Etape.une(this::hydrogene),
				Etape.une(this::oxygene),
				Etape.pourChaque(() -> generateurs, this::generateur),
				Etape.une(this::generateurs),
				Etape.une(this::reservoirs),
				Etape.une(this::trieurs),
				Etape.une(this::isoles),
				routes(),
				Etape.une(() -> fiches.stream().sorted(Comparator.comparing(Panne::gravite)).limit(6).forEach(p -> rapport.ajouter(vue, p))));
		}

		// --- Le relevé ------------------------------------------------------------------------------------

		private void relever(SEBlockEntity b) {
			ConveyorNetwork n = vue.ctx.grid().conveyorNetwork(b.gridPos());
			if (n != null) reseaux.put(b, n);
			if (b instanceof PassengerSeatBlockEntity || b instanceof CockpitBlockEntity || b instanceof MedicalRoomBlockEntity) chemins.poste(cellules(b));
			if (b instanceof GasTankBlockEntity c) {
				if (marche(c)) cuves.get(c.gas()).add(c);
				else if (vue.muet(c) == Vue.Muet.ETEINT) {
					eteintes.get(c.gas()).add(c);
					if (n != null) eteintesPar.get(c.gas()).computeIfAbsent(n, k -> new ArrayList<>()).add(c);
				}
			}
			if (b instanceof GasGeneratorBlockEntity g) {
				generateurs.add(g);
				if (n != null) genPar.putIfAbsent(n, g);
			}
			for (GasType gaz : GasType.values()) if (consomme(b, gaz) && marche(b)) {
				besoins.get(gaz).add(b);
				if (n != null) dispo.get(gaz).merge(n, reserve(b).available(gaz), Math::min);
			}
		}

		@Nullable ConveyorNetwork reseau(SEBlockEntity b) { return reseaux.get(b); }

		/** La réserve que le propriétaire a le droit d'utiliser, comme le jeu. */
		GasPool reserve(SEBlockEntity b) {
			return reserves.computeIfAbsent(b, x -> {
				ConveyorNetwork n = reseau(x);
				if (n == null) return GasPool.empty();
				return vue.vaisseau != null ? n.gasFor(vue.niveau, vue.vaisseau.owner(), vue.vaisseau.ownerName()) : n.gasFor(x);
			});
		}

		private boolean marche(SEBlockEntity b) { return vue.muet(b) == Vue.Muet.NON; }

		private boolean consomme(SEBlockEntity b, GasType gaz) {
			if (gaz == GasType.HYDROGEN) return b instanceof ThrusterBlockEntity p && p.thrusterType().usesHydrogen() || b instanceof HydrogenEngineBlockEntity;
			return b instanceof AirVentBlockEntity || b instanceof MedicalRoomBlockEntity;
		}

		/** Réservoirs de ce gaz, sinon les générateurs. */
		private List<SEBlockEntity> sources(GasType gaz) {
			List<SEBlockEntity> l = new ArrayList<>(cuves.get(gaz));
			if (l.isEmpty()) generateurs.stream().filter(this::marche).forEach(l::add);
			return l;
		}

		private boolean ailleurs(GasType gaz) {
			for (Construct.Member m : vue.construction.members()) for (var be : m.grid().blockEntities())
				if (be instanceof GasTankBlockEntity c && c.gas() == gaz || be instanceof GasGeneratorBlockEntity) return true;
			return false;
		}

		/** Les réservoirs éteints qui privent cette machine : ceux de son réseau, ou tous s'il n'y en a aucun en marche. */
		private List<SEBlockEntity> eteintesPour(SEBlockEntity b, GasType gaz) {
			ConveyorNetwork n = reseau(b);
			List<SEBlockEntity> l = n == null ? null : eteintesPar.get(gaz).get(n);
			if (l != null && (!reserve(b).handles(gaz) || l.stream().anyMatch(c -> ((GasTankBlockEntity) c).litres() > RIEN))) return l;
			return cuves.get(gaz).isEmpty() ? eteintes.get(gaz) : List.of();
		}

		private void eteinte(GasType gaz, Set<SEBlockEntity> cuvesCoupees, Gravite g) {
			if (cuvesCoupees.isEmpty()) return;
			List<SEBlockEntity> l = List.copyOf(cuvesCoupees);
			String code = gaz == GasType.HYDROGEN ? "h2.cuve_eteinte" : "h2.cuve_eteinte_o2";
			Panne p = fiche(code, code, g, l).poids(8).remede(Remede.allumer(t(code + ".question"), null, l));
			fiches.add(gaz == GasType.OXYGEN && g == Gravite.ATTENTION ? air(p, code) : p);
		}

		private Panne air(Panne p, String code) { return p.detail(t(code + ".detail").append(" ").append(t("air.respirable"))); }

		private void hydrogene() {
			List<SEBlockEntity> coupes = new ArrayList<>(), sans = new ArrayList<>(), autrui = new ArrayList<>(), vides = new ArrayList<>(), remplit = new ArrayList<>();
			Set<SEBlockEntity> coupees = new LinkedHashSet<>();
			boolean generateurPartout = true;
			List<SEBlockEntity> sources = sources(GasType.HYDROGEN);
			for (SEBlockEntity b : besoins.get(GasType.HYDROGEN)) {
				if (b instanceof HydrogenEngineBlockEntity m && m.buffer() > RIEN) continue;
				GasPool pool = reserve(b);
				ConveyorNetwork n = reseau(b);
				if (n != null && pool.available(GasType.HYDROGEN) > RIEN) continue;
				List<SEBlockEntity> off = eteintesPour(b, GasType.HYDROGEN);
				if (!off.isEmpty()) coupees.addAll(off);
				else if (n != null && n.gas().available(GasType.HYDROGEN) > RIEN) autrui.add(b);
				else if (pool.handles(GasType.HYDROGEN)) {
					GasGeneratorBlockEntity gen = genPar.get(n);
					if (gen != null && gen.status() == GasGeneratorBlockEntity.Status.WORKING) remplit.add(b);
					else { vides.add(b); generateurPartout &= gen != null; }
				}
				else if (!sources.isEmpty()) coupes.add(b);
				else if (!ailleurs(GasType.HYDROGEN)) sans.add(b);
				else coupes.add(b);
			}
			eteinte(GasType.HYDROGEN, coupees, Gravite.PANNE);
			if (!coupes.isEmpty()) coupures.add(new Coupure("h2.coupe", "h2", Gravite.PANNE, coupes, sources));
			if (!sans.isEmpty()) simple("h2.sans_reservoir", "h2", Gravite.PANNE, sans);
			if (!autrui.isEmpty()) simple("h2.autrui", "h2", Gravite.PANNE, autrui);
			if (!remplit.isEmpty()) fiches.add(fiche("h2.remplit", "remplit", Gravite.NOTE, remplit).tranquille());
			if (!vides.isEmpty()) {
				Panne p = fiche("h2.vide", "vide", Gravite.PANNE, vides);
				if (generateurPartout) p.cacheePar("h2.gen_sans_glace", "h2.gen_eteint", "h2.coupe_glace");
				fiches.add(p);
			}
		}

		/** Sans aucun réservoir d'oxygène, c'est Air qui parle. */
		private void oxygene() {
			if (cuves.get(GasType.OXYGEN).isEmpty() && eteintes.get(GasType.OXYGEN).isEmpty()) return;
			List<SEBlockEntity> coupes = new ArrayList<>();
			Set<SEBlockEntity> coupees = new LinkedHashSet<>();
			boolean grave = false, graveEteinte = false, dehors = false;
			for (SEBlockEntity b : besoins.get(GasType.OXYGEN)) {
				GasPool pool = reserve(b);
				if (pool.available(GasType.OXYGEN) > RIEN) continue;
				List<SEBlockEntity> off = eteintesPour(b, GasType.OXYGEN);
				boolean bouche = b instanceof AirVentBlockEntity && !respire((AirVentBlockEntity) b);
				if (!off.isEmpty()) { coupees.addAll(off); graveEteinte |= bouche; }
				else if (!pool.handles(GasType.OXYGEN) && !(reseau(b) != null && reseau(b).gas().handles(GasType.OXYGEN)) && !cuves.get(GasType.OXYGEN).isEmpty()) { coupes.add(b); grave |= bouche; }
				else continue;
				dehors |= AirFuites.dehorsRespirable(vue, b.gridPos());
			}
			eteinte(GasType.OXYGEN, coupees, !graveEteinte ? Gravite.NOTE : dehors ? Gravite.ATTENTION : Gravite.PANNE);
			if (!coupes.isEmpty()) coupures.add(new Coupure("h2.coupe_o2", "o2", !grave ? Gravite.NOTE : dehors ? Gravite.ATTENTION : Gravite.PANNE, coupes, sources(GasType.OXYGEN)));
		}

		private boolean respire(AirVentBlockEntity v) {
			var piece = vue.ctx.rooms().roomAt(v.gridPos().relative(SEBlock.facing(v.getBlockState())));
			return piece != null && piece.breathable();
		}

		// --- Générateurs et réservoirs --------------------------------------------------------------------

		/** De la glace dedans, ou dans un stock de son réseau (les deux premiers suffisent à le savoir). */
		private boolean glace(GasGeneratorBlockEntity g) {
			if (g.iceReserve() > RIEN || ModTags.iceUnits(g.getItem(GasGeneratorBlockEntity.SLOT_ICE)) > 0) return true;
			ConveyorNetwork n = reseau(g);
			return n != null && glacePar.computeIfAbsent(n, k -> k.endpoints().stream().filter(Passage::aDeLaGlace).limit(2).toList()).stream().anyMatch(e -> e != g);
		}

		private static boolean aDeLaGlace(ConveyorEndpoint e) {
			var c = e.conveyorInventory();
			for (int i = 0; i < c.getContainerSize(); i++) if (e.canConveyorExtract(i) && ModTags.iceUnits(c.getItem(i)) > 0) return true;
			return false;
		}

		private final List<SEBlockEntity> genEteints = new ArrayList<>(), secs = new ArrayList<>(), seuls = new ArrayList<>(), horsGlace = new ArrayList<>(), horsCuve = new ArrayList<>();
		private Gravite eteintG = Gravite.NOTE, secG = Gravite.NOTE, glaceG = Gravite.NOTE;
		private @Nullable List<SEBlockEntity> stocks;

		private List<SEBlockEntity> stocks() {
			if (stocks == null) stocks = vue.machines.stream().filter(b -> b instanceof ConveyorEndpoint e && !(b instanceof GasGeneratorBlockEntity) && aDeLaGlace(e)).toList();
			return stocks;
		}

		private void generateur(GasGeneratorBlockEntity g) {
			Vue.Muet m = vue.muet(g);
			if (m == Vue.Muet.ETEINT) { genEteints.add(g); eteintG = pire(eteintG, besoin(g)); return; }
			if (m != Vue.Muet.NON) return;
			GasPool pool = reserve(g);
			if (!glace(g)) {
				if (!stocks().isEmpty()) { horsGlace.add(g); glaceG = pire(glaceG, besoin(g)); }
				else { secs.add(g); secG = pire(secG, besoin(g)); }
			}
			if (pool.capacity(GasType.OXYGEN) + pool.capacity(GasType.HYDROGEN) > 0) return;
			// Son réservoir est là mais éteint : c'est la fiche du réservoir.
			ConveyorNetwork n = reseau(g);
			if (n != null && (eteintesPar.get(GasType.HYDROGEN).containsKey(n) || eteintesPar.get(GasType.OXYGEN).containsKey(n))) return;
			if (cuves.get(GasType.HYDROGEN).isEmpty() && cuves.get(GasType.OXYGEN).isEmpty()) seuls.add(g);
			else horsCuve.add(g);
		}

		private void generateurs() {
			if (!horsGlace.isEmpty()) coupures.add(new Coupure("h2.coupe_glace", "glace", glaceG, horsGlace, stocks()));
			if (!horsCuve.isEmpty()) {
				List<SEBlockEntity> vers = new ArrayList<>(cuves.get(GasType.HYDROGEN)); vers.addAll(cuves.get(GasType.OXYGEN));
				coupures.add(new Coupure("h2.coupe_gen", "gen", Gravite.ATTENTION, horsCuve, vers));
			}
			if (!genEteints.isEmpty()) fiches.add(fiche("h2.gen_eteint", "gen_eteint", eteintG, genEteints).remede(Remede.allumer(t("h2.gen_eteint.question"), null, genEteints)));
			if (!secs.isEmpty()) simple("h2.gen_sans_glace", "gen_glace", secG, secs);
			if (!seuls.isEmpty()) simple("h2.gen_seul", "gen_seul", Gravite.NOTE, seuls);
		}

		private static Gravite pire(Gravite a, Gravite b) { return a.ordinal() < b.ordinal() ? a : b; }

		/** Ce qui manque à cause de ce générateur arrêté : une panne si une machine n'a plus rien. */
		private Gravite besoin(GasGeneratorBlockEntity g) {
			ConveyorNetwork n = reseau(g);
			for (GasType gaz : GasType.values()) {
				Double reste = n == null ? null : dispo.get(gaz).get(n);
				if (reste != null && reste <= RIEN + g.gasAmount(gaz)) return Gravite.PANNE;
			}
			GasPool pool = reserve(g);
			for (GasType gaz : GasType.values()) if (pool.capacity(gaz) > 0 && pool.stored(gaz) <= RIEN) return Gravite.ATTENTION;
			return Gravite.NOTE;
		}

		/** Un réservoir qui ne sert à rien alors que des machines de ce gaz tournent ailleurs. */
		private void reservoirs() {
			for (GasType gaz : GasType.values()) {
				if (coupures.stream().anyMatch(c -> c.code().equals(gaz == GasType.HYDROGEN ? "h2.coupe" : "h2.coupe_o2") || c.code().equals("h2.coupe_gen"))) continue;
				List<SEBlockEntity> utiles = new ArrayList<>(besoins.get(gaz));
				utiles.addAll(generateurs);
				if (utiles.isEmpty()) continue;
				Set<ConveyorNetwork> servis = Collections.newSetFromMap(new IdentityHashMap<>());
				for (SEBlockEntity u : utiles) if (reseau(u) != null) servis.add(reseau(u));
				List<SEBlockEntity> isolees = cuves.get(gaz).stream().filter(c -> reseau(c) == null || !servis.contains(reseau(c))).toList();
				if (!isolees.isEmpty()) coupures.add(new Coupure("h2.cuve_isolee", "cuve_" + gaz.id(), Gravite.NOTE, isolees, utiles));
			}
		}

		// --- Trieurs, stocks ------------------------------------------------------------------------------

		private void trieurs() {
			Map<String, List<SEBlockEntity>> l = new LinkedHashMap<>();
			for (ConveyorSorterBlockEntity s : vue.machines(ConveyorSorterBlockEntity.class)) {
				Vue.Muet m = vue.muet(s);
				String code = m == Vue.Muet.ETEINT ? "h2.trieur_eteint" : m != Vue.Muet.NON ? null : switch (s.status()) {
					case EMPTY_FILTER -> "h2.trieur_filtre";
					case LOOP -> "h2.trieur_boucle";
					case UNLINKED -> "h2.trieur_seul";
					case FRONT_FULL -> "h2.trieur_plein";
					case NO_DESTINATION -> "h2.trieur_sortie";
					default -> null;
				};
				if (code != null) l.computeIfAbsent(code, k -> new ArrayList<>()).add(s);
			}
			for (var e : l.entrySet()) {
				String code = e.getKey();
				Gravite g = code.equals("h2.trieur_filtre") || code.equals("h2.trieur_boucle") || code.equals("h2.trieur_seul") ? Gravite.ATTENTION : Gravite.NOTE;
				Panne p = fiche(code, code, g, e.getValue());
				if (code.equals("h2.trieur_eteint")) p.remede(Remede.allumer(t("h2.trieur_eteint.question"), null, e.getValue()));
				fiches.add(p);
			}
		}

		/** Conteneurs et machines à stock sans aucun voisin de réseau, quand le vaisseau a des tubes. */
		private void isoles() {
			if (chemins.convoyeurs.stream().noneMatch(p -> vue.etat(p).is(com.spacecraft.registry.ModBlocks.CONVEYOR_TUBE))) return;
			List<SEBlockEntity> seuls = new ArrayList<>(), relies = new ArrayList<>();
			for (SEBlockEntity b : vue.machines) {
				if (!(b instanceof ConveyorEndpoint) || b instanceof GasGeneratorBlockEntity || b instanceof ReactorBlockEntity || !marche(b)) continue;
				ConveyorNetwork n = reseau(b);
				if (n == null) continue;
				(n.endpoints().size() + n.gasNodes().size() + n.gates().size() <= 1 && n.sinks().isEmpty() ? seuls : relies).add(b);
			}
			if (seuls.isEmpty() || relies.isEmpty()) return;
			coupures.add(new Coupure("h2.isole", "isoles", Gravite.NOTE, seuls, relies));
		}

		// --- Fiches et chemins ----------------------------------------------------------------------------

		private void simple(String code, String sujet, Gravite g, List<SEBlockEntity> l) { fiches.add(fiche(code, sujet, g, l)); }

		private Panne fiche(String code, String sujet, Gravite gravite, List<SEBlockEntity> l) {
			List<BlockPos> ou = l.stream().map(SEBlockEntity::gridPos).toList();
			Object quoi = quoi(l);
			String cle = l.size() == 1 ? code : code + ".lot";
			return Panne.de(Famille.H2, code, sujet, gravite, ou.getFirst())
				.noms(t(code + ".titre"), t(code + ".court"), t(code + ".etiquette"))
				.texte(t(cle + ".cause", quoi), t(code + ".geste")).detail(t(code + ".detail"))
				.repare(t(code + ".repare"), t(code + ".repare_texte"))
				.forme(Forme.boites(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, ou)).poids(6);
		}

		private List<BlockPos> cellules(SEBlockEntity b) { return AirFuites.cellules(vue, b.gridPos()); }

		private Object quoi(List<SEBlockEntity> l) { return l.size() == 1 ? Textes.nom(l.getFirst()) : l.size(); }

		/**
		 * Les machines d'une coupure, une à une : chaque chemin peut rejoindre les tubes déjà prévus. Soixante-quatre poses au
		 * plus ; on dit ce qui restera. Sans chemin sûr, on montre seulement un trait.
		 */
		private final class Liaison {
			private static final int ESSAIS = 16, POSES = 64;
			final Coupure c;
			final List<ConveyorNetwork> buts = new ArrayList<>(), faits = new ArrayList<>();
			final LongOpenHashSet prevus = new LongOpenHashSet();
			final List<List<BlockPos>> trajets = new ArrayList<>();
			@Nullable List<BlockPos> montre;
			@Nullable H2Chemins.Recherche r;
			int i, essais, reste;
			boolean sur = true;

			Liaison(Coupure c) {
				this.c = c;
				for (SEBlockEntity v : c.vers()) { ConveyorNetwork n = reseau(v); if (n != null && buts.stream().noneMatch(n::sameAs)) buts.add(n); }
			}

			/** Faux quand la coupure est finie. */
			boolean pas() {
				if (r == null) {
					if (i >= c.de().size()) return false;
					ConveyorNetwork depart = reseau(c.de().get(i));
					if (depart != null && faits.stream().anyMatch(depart::sameAs)) { i++; return true; }
					if (essais++ >= ESSAIS) { reste += c.de().size() - i; i = c.de().size(); return false; }
					r = recherche(c.de().get(i), depart, true);
				}
				if (r.pas()) return true;
				H2Chemins.Route route = r.route;
				ConveyorNetwork depart = reseau(c.de().get(i));
				if (sur && route != null) {
					long neufs = route.neufs().stream().filter(p -> !prevus.contains(p.asLong())).count();
					if (prevus.size() + neufs <= POSES) {
						for (BlockPos p : route.neufs()) prevus.add(p.asLong());
						trajets.add(route.trajet());
						if (depart != null) faits.add(depart);
					} else { reste++; if (montre == null) montre = route.trajet(); }
				} else if (sur && montre == null) {
					sur = false; r = recherche(c.de().get(i), depart, false);
					return true;
				} else { reste++; if (route != null && montre == null) montre = route.trajet(); }
				sur = true; r = null; i++;
				return true;
			}

			/** Depuis la machine et tout son réseau, jusqu'au réseau d'une des cibles ou aux tubes déjà prévus. */
			private H2Chemins.Recherche recherche(SEBlockEntity b, @Nullable ConveyorNetwork depart, boolean strict) {
				List<BlockPos> departs = new ArrayList<>(cellules(b));
				if (depart != null) for (BlockPos p : chemins.convoyeurs) if (depart.sameAs(vue.ctx.grid().conveyorNetwork(p))) departs.add(p);
				List<ConveyorNetwork> autres = buts.stream().filter(n -> !n.sameAs(depart)).toList();
				return chemins.new Recherche(departs, p -> {
					ConveyorNetwork n = vue.ctx.grid().conveyorNetwork(p);
					return n != null && autres.stream().anyMatch(n::sameAs);
				}, prevus, strict);
			}

			void conclure() {
				// Seuls des tubes pas finis séparent les deux : Machines le dit déjà.
				if (!trajets.isEmpty() && prevus.isEmpty() && reste == 0) return;
				Panne p = fiche(c.code(), c.sujet(), c.gravite(), c.de());
				if (c.gravite() == Gravite.ATTENTION && c.code().equals("h2.coupe_o2")) air(p, c.code());
				String cause = c.code() + (c.de().size() == 1 ? ".cause" : ".lot.cause");
				if (chemins.tubeContre(cellules(c.de().getFirst()))) p.texte(t(cause, quoi(c.de())), t("h2.face.geste"));
				for (List<BlockPos> trajet : trajets) p.forme(Forme.chemin(Forme.BLEU, trajet));
				if (!prevus.isEmpty()) {
					List<Remede.Pose> poses = chemins.poses(prevus);
					Remede base = Remede.poser(t("h2.poser.question", poses.size()), poses);
					p.remede(reste == 0 ? base : new Remede(base.bouton(), base.question(), t("h2.poser.reste", reste), base.poses(), base.code(), base.action()));
				} else {
					if (montre != null) p.forme(Forme.chemin(Forme.BLEU, montre));
					p.texte(t(cause, quoi(c.de())), t(montre == null ? "h2.sans_chemin.geste" : "h2.a_la_main.geste"));
				}
				fiches.add(p);
			}
		}

		private Etape routes() {
			return new Etape() {
				int i;
				Liaison l;
				@Override public boolean avancer(long fin) {
					while (i < coupures.size()) {
						if (l == null) l = new Liaison(coupures.get(i));
						if (!l.pas()) { l.conclure(); l = null; i++; }
						if (System.nanoTime() >= fin) return i >= coupures.size();
					}
					return true;
				}
			};
		}
	}
}
