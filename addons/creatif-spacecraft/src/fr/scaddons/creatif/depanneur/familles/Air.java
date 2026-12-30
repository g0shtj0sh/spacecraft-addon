package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.life.AirVentBlock;
import com.spacecraft.content.block.ship.ControlSeat;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.life.AirVentBlockEntity;
import com.spacecraft.content.blockentity.life.GasGeneratorBlockEntity;
import com.spacecraft.content.blockentity.life.GravityGeneratorBlockEntity;
import com.spacecraft.content.blockentity.life.MedicalRoomBlockEntity;
import com.spacecraft.content.block.life.VentStatus;
import com.spacecraft.content.blockentity.ship.CockpitBlockEntity;
import com.spacecraft.content.blockentity.ship.PassengerSeatBlockEntity;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import com.spacecraft.grid.gas.GasPool;
import com.spacecraft.grid.gas.GasType;
import com.spacecraft.pressure.Airtightness;
import com.spacecraft.pressure.PressureHooks;
import com.spacecraft.pressure.Room;
import com.spacecraft.registry.ModBlocks;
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
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** La cabine : chaque bouche, la coque autour d'elle (tous les trous), son oxygène ; la gravité et la salle médicale. */
public final class Air implements Controle {
	private static final int FICHES = 6;

	@Override public Famille famille() { return Famille.AIR; }

	/** Là où l'air se respire dehors, la fiche dit que ce ne sera pas le cas dans l'espace. */
	private static Panne respirable(Panne p, String code, boolean dehors) { return dehors ? p.detail(t(code + ".detail").append(" ").append(t("air.respirable"))) : p; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		return new Passage(vue, rapport).etapes();
	}

	private static final class Passage {
		final Vue vue;
		final Rapport rapport;
		final AirFuites fuites;
		/** Pièces déjà vues : une seule enquête par pièce, même avec plusieurs bouches. */
		final LongOpenHashSet faites = new LongOpenHashSet();
		final Map<String, List<SEBlockEntity>> bouches = new java.util.LinkedHashMap<>();
		int pieces;

		Passage(Vue vue, Rapport rapport) { this.vue = vue; this.rapport = rapport; this.fuites = new AirFuites(vue); }

		List<Etape> etapes() {
			List<AirVentBlockEntity> vents = vue.machines(AirVentBlockEntity.class);
			List<Etape> l = new ArrayList<>();
			if (!vents.isEmpty() || !cabines().isEmpty()) {
				l.add(Etape.pourChaque(vue::cases, (Long c) -> fuites.noter(c)));
				l.add(Etape.pourChaque(() -> vue.machines(ThrusterBlockEntity.class), fuites::tuyere));
			}
			List<AirVentBlockEntity> aEnqueter = new ArrayList<>();
			l.add(Etape.une(() -> {
				for (AirVentBlockEntity v : vents) if (etat(v)) aEnqueter.add(v);
				// Grille relevée en partie : des murs manquent au relevé, aucune fuite ne serait sûre.
				if (vue.coupee() && !aEnqueter.isEmpty()) { aEnqueter.clear(); rapport.impossible(Famille.AIR, t("air.trop_gros")); }
			}));
			l.add(enquetes(aEnqueter));
			l.add(Etape.une(() -> { bouches(); gravite(); medical(); }));
			if (vents.isEmpty() && !vue.coupee()) l.add(sansBouche());
			return l;
		}

		// --- La bouche elle-même -------------------------------------------------------------------------

		private static Direction avant(AirVentBlockEntity v) { return SEBlock.facing(v.getBlockState()); }

		/** Vrai quand il faut chercher une fuite derrière cette bouche. */
		boolean etat(AirVentBlockEntity v) {
			Vue.Muet muet = vue.muet(v);
			if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return false;
			BlockPos sortie = v.gridPos().relative(avant(v));
			Room piece = vue.ctx.rooms().roomAt(sortie);
			boolean respire = piece != null && piece.breathable() || AirFuites.dehorsRespirable(vue, v.gridPos());
			if (muet == Vue.Muet.ETEINT) { groupe(respire ? "air.eteinte.note" : "air.eteinte", v); return false; }
			BlockState etat = v.getBlockState();
			if (etat.hasProperty(AirVentBlock.DEPRESSURIZE) && etat.getValue(AirVentBlock.DEPRESSURIZE)) {
				// Elle remplit les réservoirs avec l'air du dehors : voulu.
				groupe(v.status() == VentStatus.INTAKE ? "air.prise" : "air.depressurise", v);
				return false;
			}
			if (piece == null && Airtightness.profile(vue.etat(sortie)).wall()) { groupe("air.bouchee", v); return false; }
			return true;
		}

		/** Les bouches qui ont le même défaut tiennent dans une fiche. */
		void groupe(String code, SEBlockEntity be) { bouches.computeIfAbsent(code, k -> new ArrayList<>()).add(be); }

		void bouches() {
			for (var e : bouches.entrySet()) {
				List<SEBlockEntity> l = e.getValue();
				List<BlockPos> ou = l.stream().map(SEBlockEntity::gridPos).toList();
				switch (e.getKey()) {
					case "air.eteinte", "air.eteinte.note" -> ajouter(fiche("air.eteinte", "eteintes", e.getKey().equals("air.eteinte") ? Gravite.ATTENTION : Gravite.NOTE, ou.getFirst(), l.size())
						.forme(Forme.boites(Forme.ORANGE, ou)).remede(Remede.allumer(t("air.eteinte.question"), null, l)));
					case "air.prise" -> ajouter(fiche("air.prise", "prise", Gravite.NOTE, ou.getFirst(), l.size()).forme(Forme.boites(Forme.VERT, ou)));
					case "air.depressurise" -> ajouter(fiche("air.depressurise", "depressurise", AirFuites.dehorsRespirable(vue, ou.getFirst()) ? Gravite.NOTE : Gravite.ATTENTION, ou.getFirst(), l.size())
						.forme(Forme.boites(Forme.ORANGE, ou)).remede(Remede.reglages(t("bouton.regler"), t("air.depressurise.question"), t("air.depressurise.suite"),
							l.stream().map(b -> mode(b)).toList())));
					case "air.bouchee" -> ajouter(respirable(fiche("air.bouchee", "bouchees", AirFuites.dehorsRespirable(vue, ou.getFirst()) ? Gravite.ATTENTION : Gravite.PANNE, ou.getFirst(), l.size()),
						"air.bouchee", AirFuites.dehorsRespirable(vue, ou.getFirst()))
						.forme(Forme.boites(Forme.ROUGE, ou)).forme(Forme.boites(Forme.ORANGE, l.stream().map(b -> b.gridPos().relative(avant((AirVentBlockEntity) b))).toList())));
					default -> {}
				}
			}
		}

		private Remede.Reglage<Boolean> mode(SEBlockEntity b) {
			return new Remede.Reglage<>(b, () -> b.getBlockState().getValue(AirVentBlock.DEPRESSURIZE),
				v -> vue.ctx.setBlockState(b.gridPos(), b.getBlockState().setValue(AirVentBlock.DEPRESSURIZE, v), Block.UPDATE_ALL), false);
		}

		// --- La pièce -------------------------------------------------------------------------------------

		Etape enquetes(List<AirVentBlockEntity> vents) {
			return new Etape() {
				int i;
				Enquete en;
				@Override public boolean avancer(long fin) {
					while (true) {
						if (en == null) {
							if (i >= vents.size()) return true;
							AirVentBlockEntity v = vents.get(i++);
							BlockPos s = v.gridPos().relative(avant(v));
							if (faites.contains(s.asLong()) || Airtightness.profile(vue.etat(s)).wall()) continue;
							en = new Enquete(v, s);
						}
						if (!en.pas()) en = null;
						if (System.nanoTime() >= fin) return false;
					}
				}
			};
		}

		/**
		 * Parcours répétés : à chaque sortie trouvée, la brèche est bouchée en idée, jusqu'à ce que la pièce tienne. Au sol, le
		 * jeu juge au ciel : d'abord savoir s'il fuit, puis chercher les trous dans la coque, puis prouver qu'ils suffisent.
		 */
		private final class Enquete {
			private static final int CIEL = 0, COQUE = 1, PREUVE = 2;
			/** Au-delà, la porte traversée est plutôt une porte intérieure : ce qui suit est une vraie brèche. */
			private static final int PORCHE = 4;
			final AirVentBlockEntity vent;
			final BlockPos sortie;
			final LongOpenHashSet bouchons = new LongOpenHashSet();
			final Map<Integer, LongArrayList> trous = new java.util.HashMap<>();
			final List<List<BlockPos>> chemins = new ArrayList<>();
			AirFuites.Parcours p, coque;
			List<BlockPos> auCiel;
			int phase, total, portesVues;

			Enquete(AirVentBlockEntity vent, BlockPos sortie) {
				this.vent = vent; this.sortie = sortie;
				phase = vue.vaisseau == null ? CIEL : COQUE;
				p = parcours(phase == CIEL);
			}

			private AirFuites.Parcours parcours(boolean parCiel) { return fuites.new Parcours(sortie.asLong(), bouchons, parCiel); }

			/** Faux quand l'enquête est finie. */
			boolean pas() {
				if (p.pas()) return true;
				if (phase == CIEL) {
					if (!p.sorti && !p.departDehors) { conclure(p); return false; }
					auCiel = p.sorti ? p.chemin() : null;
					phase = COQUE; p = parcours(false);
					return true;
				}
				if (phase == PREUVE) {
					if (p.sorti || p.departDehors) base(p.sorti ? p.chemin() : auCiel);
					else conclure(coque);
					return false;
				}
				if (p.departDehors) { if (auCiel != null) base(auCiel); else dehors(); return false; }
				if (p.sorti) return reboucher();
				if (vue.vaisseau == null && !p.inconnu && !p.tropGrand()) { coque = p; phase = PREUVE; p = parcours(true); return true; }
				conclure(p);
				return false;
			}

			private boolean reboucher() {
				List<BlockPos> chemin = p.chemin();
				if (chemins.size() < 3) chemins.add(chemin);
				int porte = chemin.size() - 1;
				while (porte > 0 && !fuites.porte(chemin.get(porte).asLong())) porte--;
				LongArrayList b;
				if (porte > 0 && chemin.size() - 1 - porte <= PORCHE && ouverture(p.trou())) {
					// La sortie est juste derrière une porte ouverte (porche, coque épaisse, sas) : c'est elle, rien à murer.
					b = fuites.passage(chemin.get(porte).asLong());
					trous.computeIfAbsent(AirFuites.PORTE, k -> new LongArrayList()).addAll(b);
					if (++portesVues > 8) { ouvert(); return false; }
				} else {
					long trou = p.trou();
					b = fuites.breche(trou, p.dehors());
					trous.computeIfAbsent(fuites.sorte(trou), k -> new LongArrayList()).addAll(b);
					total += b.size();
					bouchons.addAll(b);
					if (total > AirFuites.TROUS_MAX || bouchons.contains(sortie.asLong())) { ouvert(); return false; }
				}
				bouchons.addAll(b);
				p = parcours(false);
				return true;
			}

			/** La case de sortie est une porte, ou un vide plus large qu'un trou d'une case. */
			private boolean ouverture(long trou) {
				BlockPos t = BlockPos.of(trou);
				return fuites.porte(trou) || vue.etat(t).isAir() && !fuites.isole(t);
			}

			private boolean respirableDehors() { return AirFuites.dehorsRespirable(vue, vent.gridPos()); }
			private Gravite fuite() { return respirableDehors() ? Gravite.ATTENTION : Gravite.PANNE; }
			private Panne precise(Panne panne, String code) { return Air.respirable(panne, code, respirableDehors()); }

			private void dehors() {
				BlockPos pos = vent.gridPos();
				ajouter(fiche("air.dehors", "dehors:" + pos.asLong(), respirableDehors() ? Gravite.NOTE : Gravite.ATTENTION, pos, 1)
					.forme(Forme.boite(Forme.ORANGE, pos)).forme(Forme.chemin(Forme.BLEU, List.of(pos, sortie))));
			}

			private void base(List<BlockPos> chemin) {
				if (chemin == null) { dehors(); return; }
				faites.addAll(p.vues);
				BlockPos bout = chemin.getLast();
				ajouter(precise(fiche("air.base", "piece:" + sortie.asLong(), fuite(), bout, 1), "air.base")
					.forme(Forme.boite(Forme.ROUGE, bout)).forme(Forme.chemin(Forme.BLEU, chemin)).poids(9));
			}

			private void ouvert() {
				LongArrayList tout = new LongArrayList();
				trous.values().forEach(tout::addAll);
				ajouter(fiche("air.ouvert", "piece:" + sortie.asLong(), respirableDehors() ? Gravite.NOTE : Gravite.ATTENTION, vent.gridPos(), total)
					.forme(Forme.boites(Forme.ORANGE, positions(tout))).forme(Forme.chemin(Forme.BLEU, chemins.getFirst())).poids(8));
			}

			private void conclure(AirFuites.Parcours fin) {
				faites.addAll(fin.vues);
				if (fin.inconnu) { rapport.impossible(Famille.AIR, t("air.pas_charge")); return; }
				String piece = "piece:" + sortie.asLong();
				boolean tropGrand = fin.tropGrand();
				if (tropGrand) ajouter(precise(fiche("air.trop_grande", piece, fuite(), vent.gridPos(), com.spacecraft.pressure.PressureSettings.maxRoomCells), "air.trop_grande")
					.forme(Forme.boite(Forme.ROUGE, vent.gridPos())).poids(8));
				boolean fuite = false;
				fuite |= trou(piece, AirFuites.INACHEVE, "air.inacheve");
				fuite |= trou(piece, AirFuites.FORME, "air.forme");
				fuite |= trou(piece, AirFuites.PAS_ETANCHE, "air.non_etanche");
				fuite |= trouVide(piece);
				LongArrayList portes = trous.get(AirFuites.PORTE);
				if (portes != null && !fuite) ajouter(fiche("air.porte", piece, Gravite.NOTE, BlockPos.of(portes.getLong(0)), 1)
					.forme(Forme.boites(Forme.ORANGE, positions(portes))));
				if (!fuite && portes == null && !tropGrand) oxygene(vent, sortie);
			}

			private boolean trou(String piece, int sorte, String code) {
				LongArrayList l = trous.get(sorte);
				if (l == null) return false;
				List<BlockPos> ou = positions(l);
				Object quoi = Textes.nom(vue.etat(ou.getFirst()));
				ajouter(precise(fiche(code, piece, fuite(), ou.getFirst(), quoi), code)
					.forme(Forme.boites(Forme.ROUGE, ou)).forme(Forme.chemin(Forme.BLEU, vers(ou.getFirst()))).poids(9));
				return true;
			}

			private boolean trouVide(String piece) {
				LongArrayList l = new LongArrayList(), voulus = trous.get(AirFuites.VOULU), vides = trous.get(AirFuites.VIDE);
				if (vides != null) l.addAll(vides);
				if (voulus != null) l.addAll(voulus);
				if (l.isEmpty()) return false;
				List<BlockPos> ou = positions(l);
				Panne panne = precise(fiche("air.trou", piece, fuite(), ou.getFirst(), ou.size()), "air.trou")
					.forme(Forme.boites(Forme.ROUGE, ou)).poids(10);
				for (BlockPos p : ou.subList(0, Math.min(3, ou.size()))) panne.forme(Forme.chemin(Forme.BLEU, vers(p)));
				if (vides != null) {
					List<BlockPos> aPoser = positions(vides);
					if (aPoser.size() <= 64 && aPoser.stream().allMatch(fuites::isole))
						panne.remede(Remede.poser(t("air.trou.question", aPoser.size()), aPoser.stream().map(p -> new Remede.Pose(p, plein(p))).toList()));
					else panne.texte(t("air.trou.cause", ou.size()), t("air.trou.geste_large"));
				}
				ajouter(panne);
				return true;
			}

			private List<BlockPos> vers(BlockPos trou) {
				for (List<BlockPos> c : chemins) if (c.contains(trou)) return c;
				return chemins.getFirst();
			}
		}

		private static List<BlockPos> positions(LongArrayList l) { List<BlockPos> r = new ArrayList<>(l.size()); for (long c : l) r.add(BlockPos.of(c)); return r; }

		/** Le bloc plein le plus courant autour du trou, sinon l'armure légère. */
		private BlockState plein(BlockPos pos) {
			List<Block> sortes = List.of(ModBlocks.LIGHT_ARMOR_BLOCK, ModBlocks.HEAVY_ARMOR_BLOCK, ModBlocks.WINDOW_BLOCK);
			Block mieux = ModBlocks.LIGHT_ARMOR_BLOCK; int n = 0;
			for (Block b : sortes) {
				int k = 0;
				for (Direction d : Direction.values()) if (vue.etat(pos.relative(d)).is(b)) k++;
				if (k > n) { n = k; mieux = b; }
			}
			BlockState etat = mieux.defaultBlockState();
			return etat.hasProperty(BuildStage.PROPERTY) ? etat.setValue(BuildStage.PROPERTY, BuildStage.COMPLETE) : etat;
		}

		// --- L'oxygène ------------------------------------------------------------------------------------

		private void oxygene(AirVentBlockEntity vent, BlockPos sortie) {
			Room piece = vue.ctx.rooms().roomAt(sortie);
			boolean respire = piece != null && piece.breathable();
			BlockPos pos = vent.gridPos();
			var reserve = PressureHooks.oxygenSupply(vue.ctx, pos);
			ConveyorNetwork reseau = vue.ctx.grid().conveyorNetwork(pos);
			// Moins que ce que la bouche prend en un tick : rien en réserve (le tampon d'un générateur garde toujours quelques litres).
			if (reserve != null && reserve.available() > com.spacecraft.pressure.PressureSettings.ventFlowLitresPerTick) return;
			// À un autre : ce que le réseau contient en plus de ce que la bouche a le droit de prendre.
			boolean autrui = reseau != null && (reserve == null ? reseau.gas().handles(GasType.OXYGEN)
				: reseau.gas().available(GasType.OXYGEN) - reserve.available() > com.spacecraft.pressure.PressureSettings.ventFlowLitresPerTick);
			boolean dehors = AirFuites.dehorsRespirable(vue, pos);
			Gravite gravite = respire ? Gravite.NOTE : dehors ? Gravite.ATTENTION : Gravite.PANNE;
			Panne panne;
			if (autrui) panne = fiche("air.autrui", "o2", gravite, pos, 1);
			else if (reserve == null) panne = fiche("air.sans_reservoir", "o2", gravite, pos, 1).cacheePar("h2.coupe_o2", "h2.cuve_eteinte_o2");
			else {
				GasGeneratorBlockEntity gen = null;
				for (GasGeneratorBlockEntity g : vue.machines(GasGeneratorBlockEntity.class)) if (reseau.sameAs(vue.ctx.grid().conveyorNetwork(g.gridPos()))) gen = g;
				if (gen != null && gen.status() == GasGeneratorBlockEntity.Status.WORKING) panne = fiche("air.remplit", "o2", Gravite.NOTE, pos, 1);
				else {
					panne = respirable(fiche("air.vide", "o2", gravite, pos, 1), "air.vide", gravite == Gravite.ATTENTION);
					if (gen != null) panne.cacheePar("h2.gen_sans_glace", "h2.gen_eteint", "h2.coupe_glace", "h2.cuve_eteinte_o2");
					else panne.cacheePar("h2.cuve_eteinte_o2");
				}
			}
			if (gravite == Gravite.ATTENTION && (autrui || reserve == null)) respirable(panne, autrui ? "air.autrui" : "air.sans_reservoir", true);
			ajouter(panne.forme(Forme.boite(gravite == Gravite.PANNE ? Forme.ROUGE : Forme.ORANGE, pos)).poids(7));
		}

		// --- Une cabine sans bouche -----------------------------------------------------------------------

		private List<SEBlockEntity> cabines() {
			return vue.machines.stream().filter(b -> b instanceof CockpitBlockEntity || b instanceof PassengerSeatBlockEntity || b instanceof MedicalRoomBlockEntity).limit(8).toList();
		}

		private Etape sansBouche() {
			return new Etape() {
				java.util.ArrayDeque<BlockPos[]> graines;
				AirFuites.Parcours p;
				BlockPos siege;
				boolean dit;
				@Override public boolean avancer(long fin) {
					if (graines == null) {
						graines = new java.util.ArrayDeque<>();
						for (SEBlockEntity b : cabines()) for (BlockPos c : AirFuites.cellules(vue, b.gridPos())) for (Direction d : Direction.values()) if (vue.etat(c.relative(d)).isAir()) graines.add(new BlockPos[] {c.relative(d), b.gridPos()});
					}
					while (!dit) {
						if (p == null) {
							BlockPos[] g = graines.poll();
							if (g == null) return true;
							if (faites.contains(g[0].asLong())) continue;
							p = fuites.new Parcours(g[0].asLong(), new LongOpenHashSet(), vue.vaisseau == null); siege = g[1];
						}
						if (!p.pas()) {
							faites.addAll(p.vues);
							if (!p.sorti && !p.departDehors && !p.tropGrand() && !p.inconnu && !aSonAir(siege)) {
								ajouter(fiche("air.sans_bouche", "cabine", Gravite.NOTE, siege, 1).forme(Forme.boite(Forme.ORANGE, siege)));
								dit = true;
							}
							p = null;
						}
						if (System.nanoTime() >= fin) return false;
					}
					return true;
				}
			};
		}

		/** Un poste fermé relié à de l'oxygène le donne lui-même au pilote. */
		private boolean aSonAir(BlockPos siege) {
			if (!(ControlSeat.of(vue.etat(siege)) instanceof ControlSeat s) || !s.suppliesLifeSupport() || vue.vaisseau == null) return false;
			return oxygeneDe(siege) > 1.0E-6;
		}

		private double oxygeneDe(BlockPos pos) {
			ConveyorNetwork n = vue.ctx.grid().conveyorNetwork(pos);
			if (n == null) return 0;
			GasPool pool = vue.vaisseau != null ? n.gasFor(vue.niveau, vue.vaisseau.owner(), vue.vaisseau.ownerName())
				: vue.ctx.getBlockEntity(pos) instanceof SEBlockEntity be ? n.gasFor(be) : GasPool.empty();
			return pool.available(GasType.OXYGEN);
		}

		// --- Gravité et salle médicale --------------------------------------------------------------------

		private void gravite() {
			List<GravityGeneratorBlockEntity> eteints = new ArrayList<>();
			Map<GravityGeneratorBlockEntity.Status, List<BlockPos>> autres = new EnumMap<>(GravityGeneratorBlockEntity.Status.class);
			for (GravityGeneratorBlockEntity g : vue.machines(GravityGeneratorBlockEntity.class)) {
				Vue.Muet m = vue.muet(g);
				if (m == Vue.Muet.ETEINT) eteints.add(g);
				else if (m == Vue.Muet.NON) autres.computeIfAbsent(g.status(), k -> new ArrayList<>()).add(g.gridPos());
			}
			if (!eteints.isEmpty()) {
				List<BlockPos> ou = eteints.stream().map(SEBlockEntity::gridPos).toList();
				ajouter(fiche("air.gravite_eteinte", "gravite", Gravite.NOTE, ou.getFirst(), ou.size())
					.forme(Forme.boites(Forme.ORANGE, ou)).remede(Remede.allumer(t("air.gravite_eteinte.question"), null, eteints)));
			}
			for (var e : autres.entrySet()) {
				String code = switch (e.getKey()) {
					case TOO_MANY_FIELDS -> "air.gravite_trop";
					case CANCELLED -> "air.gravite_annulee";
					case NO_EFFECT_OUTSIDE_SHIP, PARTIAL_OUTSIDE_SHIP -> "air.gravite_dehors";
					case ATTENUATED, PARTIAL_ATTENUATED -> "air.gravite_faible";
					default -> null;
				};
				if (code != null) ajouter(fiche(code, code, code.equals("air.gravite_trop") ? Gravite.ATTENTION : Gravite.NOTE, e.getValue().getFirst(), e.getValue().size())
					.forme(Forme.boites(Forme.ORANGE, e.getValue())));
			}
		}

		private void medical() {
			List<MedicalRoomBlockEntity> eteintes = new ArrayList<>();
			List<BlockPos> sans = new ArrayList<>();
			for (MedicalRoomBlockEntity m : vue.machines(MedicalRoomBlockEntity.class)) {
				Vue.Muet muet = vue.muet(m);
				if (muet == Vue.Muet.ETEINT) eteintes.add(m);
				else if (muet == Vue.Muet.NON && oxygeneDe(m.gridPos()) <= 1.0E-6) sans.add(m.gridPos());
			}
			if (!eteintes.isEmpty()) ajouter(fiche("air.medical_eteinte", "medical", Gravite.NOTE, eteintes.getFirst().gridPos(), 1)
				.forme(Forme.boites(Forme.ORANGE, eteintes.stream().map(SEBlockEntity::gridPos).toList())).remede(Remede.allumer(t("air.medical_eteinte.question"), null, eteintes)));
			if (!sans.isEmpty()) ajouter(fiche("air.medical_o2", "medical_o2", Gravite.NOTE, sans.getFirst(), 1).forme(Forme.boites(Forme.ORANGE, sans)));
		}

		// --- Fiches ---------------------------------------------------------------------------------------

		private Panne fiche(String code, String sujet, Gravite gravite, BlockPos cible, Object quoi) {
			return Panne.de(Famille.AIR, code, sujet, gravite, cible)
				.noms(t(code + ".titre", quoi), t(code + ".court"), t(code + ".etiquette"))
				.texte(t(code + ".cause", quoi), t(code + ".geste")).detail(t(code + ".detail"))
				.repare(t(code + ".repare"), t(code + ".repare_texte"));
		}

		private void ajouter(Panne p) { if (pieces++ < FICHES) rapport.ajouter(vue, p); }
	}
}
