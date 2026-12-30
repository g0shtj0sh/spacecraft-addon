package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.nombre;
import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.combat.AbstractWeaponBlockEntity;
import com.spacecraft.combat.TurretAim;
import com.spacecraft.combat.TurretBlockEntity;
import com.spacecraft.combat.TurretTargeting;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.combat.WeaponSettingsData;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.forcefield.ForceFieldFrameBlockEntity;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import fr.scaddons.creatif.depanneur.Controle;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Etape;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Armes, bouclier, champ de force. Sans courant : Énergie en parle. */
public final class Def implements Controle {
	/** Au-delà, chercher des monstres autour d'une tourelle coûterait trop. */
	private static final double GUET = 160;
	private static final double VUE_TOURELLE = 12, PLAFOND = 6;
	private static final double DEVANT_ARME = 12;

	@Override public Famille famille() { return Famille.DEF; }

	@Override public List<Etape> etapes(Vue vue, Rapport rapport) {
		MachFiche fiches = new MachFiche(Famille.DEF);
		DefChamp champs = new DefChamp(vue, fiches);
		Armes armes = new Armes(vue, fiches, WeaponSettings.active(vue.niveau.getServer()));
		return List.of(
			Etape.une(armes::serveur),
			Etape.pourChaque(() -> vue.machines(AbstractWeaponBlockEntity.class), armes::noter),
			Etape.pourChaque(() -> armes.visees, Runnable::run),
			Etape.pourChaque(() -> vue.machines(ForceFieldFrameBlockEntity.class), champs::noter),
			champs.chercher(),
			Etape.une(() -> {
				armes.conclure();
				champs.conclure();
				bouclier(vue, fiches);
				fiches.rendre(vue, rapport);
			}));
	}

	/** Au démarrage du serveur : les armes du vaisseau d'essai, même si le serveur les a désactivées (voir {@link fr.scaddons.creatif.depanneur.Prechauffe}). */
	public static void preparer(Vue vue) {
		MachFiche fiches = new MachFiche(Famille.DEF);
		Armes armes = new Armes(vue, fiches, true);
		vue.machines(AbstractWeaponBlockEntity.class).forEach(armes::noter);
		armes.visees.forEach(Runnable::run);
		armes.conclure();
		fiches.rendre(vue, new Rapport());
	}

	private static final class Armes {
		private final Vue vue;
		private final MachFiche fiches;
		private final Map<String, List<AbstractWeaponBlockEntity>> groupes = new LinkedHashMap<>();
		private final boolean actives;
		private double distance, portee;
		/** Lignes de vue des tourelles, une par morceau : neuf d'un coup coûtaient 3 ms la première fois. */
		private final List<Runnable> visees = new ArrayList<>();

		Armes(Vue vue, MachFiche fiches, boolean actives) { this.vue = vue; this.fiches = fiches; this.actives = actives; }

		private void dans(String code, AbstractWeaponBlockEntity a) { groupes.computeIfAbsent(code, c -> new ArrayList<>()).add(a); }

		/** Une seule fiche pour toute la construction, et plus rien d'autre sur les armes. */
		void serveur() {
			if (actives || !vue.principale) return;
			for (var m : vue.construction.members()) for (var be : m.grid().blockEntities()) {
				if (!(be instanceof AbstractWeaponBlockEntity) || !vue.lisible(be)) continue;
				fiches.ajouter("def.serveur", "def.serveur", "serveur", Gravite.NOTE, List.of(m.grid() == vue.ctx.grid() ? be.gridPos() : vue.visee), activer()).poids(9);
				return;
			}
		}

		private Remede activer() {
			return Remede.libre(t("def.bouton.activer"), t("def.serveur.question"), t("def.serveur.suite"), List.of(), (joueur, v) -> {
				Component non = Droits.operateur(joueur);
				if (non != null) return Remede.Resultat.refus(non);
				MinecraftServer serveur = joueur.level().getServer();
				WeaponSettings.Mode avant = WeaponSettings.mode;
				WeaponSettingsData.store(serveur, WeaponSettings.rules().withMode(WeaponSettings.Mode.ON));
				return Remede.Resultat.fait(j -> {
					Component n = Droits.operateur(j);
					if (n != null) return n;
					if (WeaponSettings.mode != WeaponSettings.Mode.ON) return Textes.t("annuler.change");
					WeaponSettingsData.store(serveur, WeaponSettings.rules().withMode(avant));
					return null;
				});
			});
		}

		void noter(AbstractWeaponBlockEntity a) {
			Vue.Muet muet = vue.muet(a);
			if (!actives || muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
			if (muet == Vue.Muet.ETEINT) { dans("def.arme_eteinte", a); return; }
			boolean sansTube = MachFiche.seule(vue, a.gridPos(), a);
			if (a.availableRounds() <= 0) dans(sansTube ? "def.arme_relie" : "def.munitions", a);
			else if (sansTube) dans("def.reserve", a);
			if (a instanceof TurretBlockEntity tourelle) tourelle(tourelle);
			else devant(a);
		}

		/** Au sol, un bloc devant la bouche arrête les tirs. À bord, les balles d'une arme fixe traversent sa propre coque. */
		private void devant(AbstractWeaponBlockEntity a) {
			if (vue.vaisseau != null) return;
			BlockPos soi = a.gridPos();
			for (int k = 1; k <= DEVANT_ARME; k++) {
				BlockPos p = soi.relative(a.facing(), k);
				if (!vue.ctx.grid().contains(p) || vue.etat(p).isAir() || MultiCellBlock.owner(vue.ctx, p).equals(soi)) continue;
				if (!vue.etat(p).getCollisionShape(vue.niveau, p).isEmpty()) dans("def.masque", a);
				return;
			}
		}

		private void tourelle(TurretBlockEntity a) {
			if (!a.targetsMobs() && !(a.targetsPlayers() && WeaponSettings.turretsTargetPlayers) && !(a.targetsShips() && WeaponSettings.turretsTargetShips)) dans("def.cibles_aucune", a);
			else if (a.targetsPlayers() && !WeaponSettings.turretsTargetPlayers || a.targetsShips() && !WeaponSettings.turretsTargetShips) dans("def.cibles_regle", a);
			vues(a);
			visees.add(() -> guet(a));
		}

		private boolean libre(TurretBlockEntity a, Vec3 dirGrille, double longueur) {
			Vec3 dir = vue.ctx.toWorldDir(dirGrille);
			double depart = a.geometry().sightStart(a.frame(), Vec3.ZERO, dirGrille);
			Vec3 pivot = vue.ctx.toWorld(a.pivot());
			return TurretTargeting.lineOfSight(vue.niveau, pivot.add(dir.scale(depart)), pivot.add(dir.scale(depart + longueur)), null);
		}

		private void vues(TurretBlockEntity a) {
			int[] bouchees = {0};
			for (int i = 0; i < 8; i++) {
				double angle = i * Math.PI / 4;
				visees.add(() -> { if (!a.isRemoved() && !libre(a, TurretAim.directionOf(a.frame(), new TurretAim.Angles(angle, 0)), VUE_TOURELLE)) bouchees[0]++; });
			}
			visees.add(() -> {
				// Retirée entre deux ticks : plus rien à en dire.
				if (a.isRemoved()) return;
				boolean toit = !libre(a, a.frame().up(), PLAFOND);
				if (bouchees[0] == 8 && toit) dans("def.enfermee", a);
				else if (bouchees[0] >= 5) dans("def.tir_gene", a);
				else if (toit) dans("def.plafond", a);
			});
		}

		private void guet(TurretBlockEntity a) {
			if (a.isRemoved() || !a.targetsMobs() || a.hasTarget() || a.range() >= GUET) return;
			Vec3 pivot = vue.ctx.toWorld(a.pivot());
			double proche = Double.MAX_VALUE, loin = Math.min(GUET, a.profile().maxRange());
			for (LivingEntity e : vue.niveau.getEntitiesOfClass(LivingEntity.class, new AABB(pivot, pivot).inflate(loin), e -> e instanceof Enemy && e.isAlive()))
				proche = Math.min(proche, e.position().distanceTo(pivot));
			if (proche <= a.range() || proche > loin) return;
			dans("def.hors_portee", a);
			distance = proche; portee = a.range();
		}

		void conclure() {
			groupes.forEach((code, l) -> {
				Gravite gravite = switch (code) {
					case "def.arme_eteinte", "def.arme_relie", "def.munitions", "def.masque", "def.cibles_aucune", "def.enfermee" -> Gravite.ATTENTION;
					default -> Gravite.NOTE;
				};
				Remede remede = switch (code) {
					case "def.arme_eteinte" -> Remede.allumer(t("def.arme_eteinte.question", l.size()), t("def.arme_eteinte.suite"), l);
					case "def.cibles_aucune" -> Remede.reglages(Textes.t("bouton.regler"), t("def.cibles_aucune.question", l.size()), t("def.cibles_aucune.suite"),
						l.stream().map(TurretBlockEntity.class::cast).map(a -> new Remede.Reglage<>(a, a::targetsMobs, a::setTargetMobs, true)).toList());
					case "def.munitions" -> vue.joueur.getAbilities().instabuild ? charger(List.copyOf(l)) : null;
					default -> null;
				};
				Object quoi = l.size() == 1 ? Textes.nom(l.getFirst()) : t("def.armes", l.size());
				List<BlockPos> cases = l.stream().map(SEBlockEntity::gridPos).toList();
				if (code.equals("def.hors_portee")) fiches.ajouter(code, code, "armes", gravite, cases, remede, quoi, nombre(distance), nombre(portee));
				else fiches.ajouter(code, code, "armes", gravite, cases, remede, quoi, l.size());
			});
		}

		/** Créatif seulement : les munitions viennent de nulle part. */
		private Remede charger(List<AbstractWeaponBlockEntity> armes) {
			return Remede.libre(t("def.bouton.charger"), t("def.munitions.question", armes.size()), t("def.munitions.suite"), List.of(), (joueur, v) -> {
				if (!joueur.getAbilities().instabuild) return Remede.Resultat.refus(t("def.refus_creatif"));
				for (var a : armes) { Component non = Droits.bloc(joueur, a); if (non != null) return Remede.Resultat.refus(non); }
				Map<AbstractWeaponBlockEntity, ItemStack> faites = new LinkedHashMap<>();
				for (var a : armes) if (a.getItem(0).isEmpty()) { a.setItem(0, new ItemStack(a.kind().ammo(), a.getMaxStackSize())); faites.put(a, a.getItem(0).copy()); }
				if (faites.isEmpty()) return Remede.Resultat.refus(t("def.refus_plein"));
				return Remede.Resultat.fait(j -> {
					for (var a : faites.keySet()) { Component non = Droits.bloc(j, a); if (non != null) return non; }
					/* Elle a tiré ou quelqu'un l'a servie : ce qui reste n'est plus notre pile. */
					for (var a : faites.entrySet()) if (!ItemStack.matches(a.getKey().getItem(0), a.getValue())) return Textes.t("annuler.change");
					for (var a : faites.keySet()) a.consumeAmmunition();
					return null;
				});
			});
		}
	}

	private static void bouclier(Vue vue, MachFiche fiches) {
		List<ShieldGeneratorBlockEntity> eteints = new ArrayList<>(), allumes = new ArrayList<>(), doubles = new ArrayList<>();
		for (ShieldGeneratorBlockEntity b : vue.machines(ShieldGeneratorBlockEntity.class)) {
			Vue.Muet muet = vue.muet(b);
			if (muet == Vue.Muet.ETEINT) eteints.add(b);
			else if (muet == Vue.Muet.NON) allumes.add(b);
		}
		if (vue.vaisseau == null) {
			if (!allumes.isEmpty()) fiches.ajouter("def.bouclier_sol", "def.bouclier_sol", "bouclier", Gravite.ATTENTION, positions(allumes), null);
			return;
		}
		for (ShieldGeneratorBlockEntity b : allumes) if (b.statusDetail().key().endsWith("status.other")) doubles.add(b);
		if (!doubles.isEmpty()) fiches.ajouter("def.bouclier_double", "def.bouclier_double", "bouclier", Gravite.ATTENTION, positions(doubles),
			Remede.reglages(Textes.t("bouton.regler"), t("def.bouclier_double.question", doubles.size()), null,
				doubles.stream().map(b -> new Remede.Reglage<>(b, b::isEnabled, b::setEnabled, false)).toList()), doubles.size());
		/* Un autre générateur allumé protège déjà la construction. */
		boolean protege = !allumes.isEmpty() || vue.construction.members().stream().anyMatch(m -> m.grid().blockEntities().stream()
			.anyMatch(be -> be instanceof ShieldGeneratorBlockEntity g && g.isProtecting()));
		if (!protege && !eteints.isEmpty()) fiches.ajouter("def.bouclier_eteint", "def.bouclier_eteint", "bouclier", Gravite.ATTENTION, positions(eteints),
			Remede.allumer(t("def.bouclier_eteint.question"), t("def.bouclier_eteint.suite"), eteints.subList(0, 1)));
		for (ShieldGeneratorBlockEntity b : allumes) {
			if (doubles.contains(b)) continue;
			var bilan = vue.ctx.grid().power().lastReport();
			if (b.maxDemand() > bilan.generationAvailable()) fiches.ajouter("def.bouclier_gourmand", "def.bouclier_gourmand", "gourmand", Gravite.NOTE,
				List.of(b.gridPos()), null, nombre(b.maxDemand()), nombre(bilan.generationAvailable()));
			String etat = b.statusDetail().key();
			if (etat.endsWith("status.charging") || etat.endsWith("status.recharging") || etat.endsWith("status.broken"))
				fiches.ajouter("def.bouclier_charge", "def.bouclier_charge", "charge", Gravite.NOTE, List.of(b.gridPos()), null, (int) (b.charge() * 100), (int) Math.ceil(b.pauseTicks() / 20.0));
		}
	}

	private static List<BlockPos> positions(List<? extends SEBlockEntity> l) { return l.stream().map(SEBlockEntity::gridPos).toList(); }
}
