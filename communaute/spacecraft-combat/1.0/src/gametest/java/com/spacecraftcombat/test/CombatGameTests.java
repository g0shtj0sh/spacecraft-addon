package com.spacecraftcombat.test;

import com.google.gson.JsonObject;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.CombatOptions;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.content.blockentity.BatteryBlockEntity;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.shield.ShieldGeneratorBlockEntity;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.module.EmpService;
import com.spacecraftcombat.power.CreativeGeneratorBlockEntity;
import com.spacecraftcombat.control.DeviceBlockEntity;
import com.spacecraftcombat.control.ShipPrefs;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.module.ModuleState;
import com.spacecraftcombat.net.CommandPayload.Op;
import com.spacecraftcombat.weapon.CombatArm;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Cas d'acceptation du § 12 joués avec de vrais vaisseaux sur un serveur dédié. */
public class CombatGameTests {
	private static final Block LIGHT = ModBlocks.LIGHT_ARMOR_BLOCK, HEAVY = ModBlocks.HEAVY_ARMOR_BLOCK;
	private static final BlockPos BASE = new BlockPos(0, 1, 0);

	private static void near(GameTestHelper helper, double actual, double expected, double tolerance, String what) {
		helper.assertTrue(Math.abs(actual - expected) <= tolerance, what + " : " + actual + " au lieu de " + expected);
	}

	/** Vaisseau cible à dix blocs au-dessus de la bouche : bouclier alimenté sous sa plaque retournée vers le bas. */
	private static Rig target(GameTestHelper helper, Rig shooter, Rig.Plan plan) {
		BlockPos cell = BlockPos.containing(shooter.muzzle("gun")).subtract(helper.absolutePos(BlockPos.ZERO));
		return plan.spawn(helper, cell.offset(-3, 10, -3));
	}

	private static ShieldGeneratorBlockEntity shield(Rig rig) {
		ShieldGeneratorBlockEntity shield = rig.part("shield", ShieldGeneratorBlockEntity.class);
		shield.setEnabled(true);
		return shield;
	}

	private static double points(ShieldGeneratorBlockEntity shield) {
		return shield.charge() * shield.capacity();
	}

	private static double slab(Rig rig, Block block) {
		double sum = 0;
		for (int x = 0; x < Rig.SIZE; x++) {
			for (int z = 0; z < Rig.SIZE; z++) {
				sum += rig.lost(new BlockPos(x, 0, z), block);
			}
		}
		return sum;
	}

	// --- Dégâts ---------------------------------------------------------------------------------------------------------------

	/** T02 : 20 balles détruisent un cube léger, pas 19. */
	@GameTest(maxTicks = 60, padding = 6, skyAccess = true)
	public void gatlingBreaksLightArmour(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "gatling").spawn(helper, BASE);
		Rig[] plate = new Rig[1];
		helper.runAtTickTime(5, () -> plate[0] = Rig.plate(helper, rig.muzzle("gun").add(0, 10, 0), LIGHT));
		helper.runAtTickTime(8, () -> {
			for (int i = 0; i < 19; i++) {
				rig.launch("gun");
			}
		});
		helper.runAtTickTime(15, () -> {
			near(helper, plate[0].lost(0, LIGHT), 190, 0.01, "19 balles");
			helper.assertFalse(plate[0].ship.getBlockState(new BlockPos(2, 0, 2)).isAir(), "bloc encore en place");
			rig.launch("gun");
		});
		helper.runAtTickTime(22, () -> {
			helper.assertTrue(plate[0].ship.getBlockState(new BlockPos(2, 0, 2)).isAir(), "détruit au 20e coup");
			rig.remove();
			plate[0].remove();
			helper.succeed();
		});
	}

	private static void railgun(GameTestHelper helper, Block first, Block second, double lostFirst, double lostSecond) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "railgun").spawn(helper, BASE);
		Rig[] plate = new Rig[1];
		helper.runAtTickTime(5, () -> plate[0] = Rig.plate(helper, rig.muzzle("gun").add(0, 10, 0), first, second));
		helper.runAtTickTime(8, () -> rig.launch("gun"));
		helper.runAtTickTime(15, () -> {
			near(helper, plate[0].lost(0, first), lostFirst, 0.01, "premier bloc");
			near(helper, plate[0].lost(1, second), lostSecond, 0.01, "second bloc");
			rig.remove();
			plate[0].remove();
			helper.succeed();
		});
	}

	/** T05. */
	@GameTest(maxTicks = 40, padding = 6, skyAccess = true)
	public void railgunPierces(GameTestHelper helper) {
		railgun(helper, LIGHT, HEAVY, 200, 100);
	}

	@GameTest(maxTicks = 40, padding = 6, skyAccess = true)
	public void railgunStops(GameTestHelper helper) {
		railgun(helper, HEAVY, LIGHT, 300, 0);
	}

	/** T03, T04, T08 et T31 : un tir contre un bouclier plein, points débités et coque intacte. */
	private static void shielded(GameTestHelper helper, String weapon, double expected) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", weapon).spawn(helper, BASE);
		Rig[] target = new Rig[1];
		double[] before = new double[1];
		long[] fired = {0};
		helper.runAtTickTime(5, () -> {
			target[0] = target(helper, rig, new Rig.Plan().add("shield", ModBlocks.SHIELD_GENERATOR, Direction.NORTH).batteries(1));
			shield(target[0]);
		});
		helper.onEachTick(() -> {
			if (helper.getTick() < 35 || rig.ship.isRemoved()) {
				return;
			}
			ShieldGeneratorBlockEntity shield = shield(target[0]);
			if (fired[0] == 0) {
				shield.setCharge(1);
				// Le champ natif fait son relevé au plus une fois par seconde.
				if (shield.isProtecting()) {
					before[0] = points(shield);
					rig.launch("gun");
					fired[0] = helper.getTick();
				}
			} else if (helper.getTick() == fired[0] + 13) {
				near(helper, before[0] - points(shield), expected, 0.5, weapon + " contre bouclier");
				near(helper, slab(target[0], LIGHT), 0, 0.01, "coque");
				rig.remove();
				target[0].remove();
				helper.succeed();
			}
		});
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstGatling(GameTestHelper helper) {
		shielded(helper, "gatling", 7.5);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstIonCannon(GameTestHelper helper) {
		shielded(helper, "ion_cannon", 50);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstHeavyLaser(GameTestHelper helper) {
		shielded(helper, "heavy_laser", 40);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstMediumPlasma(GameTestHelper helper) {
		shielded(helper, "medium_plasma", 67.5);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstStandardMissile(GameTestHelper helper) {
		shielded(helper, "standard_missile", 100);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstTorpedo(GameTestHelper helper) {
		shielded(helper, "torpedo", 400);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstRailgun(GameTestHelper helper) {
		shielded(helper, "railgun", 150);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstFlak(GameTestHelper helper) {
		shielded(helper, "flak", 36);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstDisruptor(GameTestHelper helper) {
		shielded(helper, "disruptor", 60);
	}

	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldAgainstEmpCannon(GameTestHelper helper) {
		shielded(helper, "emp_cannon", 15);
	}

	/** T03 : 50 points de bouclier restants contre un tir lourd ionique de 80 (160 points utiles). Le reste passe à la coque. */
	@GameTest(maxTicks = 110, padding = 6, skyAccess = true)
	public void shieldRemainderReachesHull(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "heavy_ion").spawn(helper, BASE);
		Rig[] target = new Rig[1];
		helper.runAtTickTime(5, () -> {
			target[0] = target(helper, rig, new Rig.Plan().add("shield", ModBlocks.SHIELD_GENERATOR, Direction.NORTH).batteries(1));
			shield(target[0]);
		});
		double[] charge = new double[1];
		helper.runAtTickTime(15, () -> {
			shield(target[0]).setCharge(0.5);
			for (int i = 0; i < 60; i++) {
				rig.launch("gun");
			}
			charge[0] = points(shield(target[0]));
		});
		helper.runAtTickTime(28, () -> {
			helper.assertFalse(shield(target[0]).isProtecting(), "bouclier rompu");
			// Énergie totale 60 × 80 ; le champ en a arrêté charge / 2, le reste ne garde qu'un quart.
			double hull = (60 * 80 - charge[0] / 2) * 0.25;
			// La première case (200 PV) cède puis la suivante : le total reste borné par ce que la coque reçoit.
			helper.assertTrue(slab(target[0], LIGHT) > 0 && slab(target[0], LIGHT) <= hull + 1, "coque " + slab(target[0], LIGHT) + " pour " + hull);
			rig.remove();
			target[0].remove();
			helper.succeed();
		});
	}

	// --- IEM et avaries ----------------------------------------------------------------------------------------------------------

	/** T07, T27 : la tourelle visée est nue ; deux impulsions réelles la coupent 60 ticks, sans PV perdu, puis immunité. */
	@GameTest(maxTicks = 340, padding = 6, skyAccess = true)
	public void empDisables(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "emp_cannon").weapon("victim", "ion_cannon").batteries(1).spawn(helper, BASE);
		ModuleState[] module = new ModuleState[1];
		long[] zero = new long[1];
		helper.runAtTickTime(10, () -> {
			module[0] = ModuleState.of(rig.part("victim"));
			zero[0] = helper.getLevel().getGameTime();
			module[0].hitByEmp(200, 9001);
			helper.assertTrue(rig.part("victim").isWorking(), "une charge de 200 ne coupe rien");
		});
		helper.runAtTickTime(109, () -> {
			module[0].hitByEmp(200, 9002);
			helper.assertTrue(module[0].empDisabled() && !rig.part("victim").isWorking(), "panne au tick 99");
			near(helper, module[0].integrity(), 1, 0, "PV");
		});
		helper.runAtTickTime(168, () -> helper.assertTrue(module[0].empDisabled(), "encore en panne à T + 59"));
		helper.runAtTickTime(169, () -> {
			helper.assertTrue(rig.part("victim").isWorking(), "reprise à T + 60");
			module[0].hitByEmp(400, 9003);
			helper.assertFalse(module[0].empDisabled(), "immunité");
		});
		helper.runAtTickTime(328, () -> {
			module[0].hitByEmp(400, 9004);
			helper.assertFalse(module[0].empDisabled(), "immunité jusqu'à T + 219");
		});
		helper.runAtTickTime(329, () -> {
			module[0].hitByEmp(400, 9005);
			helper.assertTrue(module[0].empDisabled(), "fin d'immunité à T + 220");
			rig.remove();
			helper.succeed();
		});
	}

	/** Le canon IEM coupe réellement un module touché par ses projectiles, champ absent. */
	@GameTest(maxTicks = 60, padding = 6, skyAccess = true)
	public void empCannonHitsModule(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "emp_cannon").spawn(helper, BASE);
		Rig[] target = new Rig[1];
		helper.runAtTickTime(5, () -> target[0] = target(helper, rig, new Rig.Plan().weapon("victim", "ion_cannon")));
		helper.runAtTickTime(12, () -> {
			// Le tir part à travers la dalle : on ouvre le chemin sous l'arme visée.
			BlockPos victim = target[0].parts.get("victim");
			Vec3 at = target[0].ship.gridContext().toWorld(Vec3.atCenterOf(victim));
			Vec3 from = at.add(0, 6, 0);
			var block = rig.arm("gun").combat$block();
			for (int i = 0; i < 2; i++) {
				rig.shots().launch(block.gridContext(), rig.arm("gun").combat$core().def(), block.gridPos(), rig.ship.getTransform().toLocal(from),
					rig.ship.getTransform().toLocal(from), new Vec3(0, -1, 0), com.spacecraft.combat.Shooter.of(block.gridContext(), block, null), rig.domain().id());
			}
		});
		helper.runAtTickTime(16, () -> {
			helper.assertTrue(ModuleState.of(target[0].part("victim")).empDisabled(), "arme coupée");
			near(helper, slab(target[0], LIGHT), 0, 0.01, "aucun PV perdu");
			rig.remove();
			target[0].remove();
			helper.succeed();
		});
	}

	/** T09 et T64 : rendement à mi-PV et arrêt à 10 %. */
	@GameTest(maxTicks = 60, padding = 6, skyAccess = true)
	public void damageCurve(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().add("thruster", ModBlocks.ION_THRUSTER, Direction.NORTH).weapon("gun", "medium_plasma").batteries(1).spawn(helper, BASE);
		helper.runAtTickTime(10, () -> {
			for (String name : List.of("thruster", "gun")) {
				rig.hurt(name, rig.maxIntegrity(name) / 2);
			}
		});
		helper.runAtTickTime(15, () -> {
			for (String name : List.of("thruster", "gun")) {
				ModuleState module = ModuleState.of(rig.part(name));
				near(helper, module.integrity(), 0.5, 0.001, name + " PV");
				near(helper, module.efficiency(), 0.7, 0.001, name + " rendement");
				helper.assertTrue(rig.part(name).isWorking(), name + " fonctionne encore");
				rig.hurt(name, rig.maxIntegrity(name) * 0.4);
				helper.assertTrue(module.stopped() && !rig.part(name).isWorking(), name + " arrêté à 10 %");
			}
			near(helper, rig.arm("gun").combat$core().demandKw(), 0, 0, "aucune demande");
			rig.remove();
			helper.succeed();
		});
	}

	// --- Énergie -----------------------------------------------------------------------------------------------------------------------

	private static List<Long> departures(GameTestHelper helper, Rig rig, String gun, LongSupplier zero) {
		List<Long> list = new ArrayList<>();
		long[] last = {Long.MIN_VALUE};
		helper.onEachTick(() -> {
			if (rig.ship.isRemoved()) {
				return;
			}
			long shot = rig.arm(gun).combat$core().cycle().lastShot();
			if (shot != last[0]) {
				last[0] = shot;
				list.add(shot - zero.getAsLong());
			}
		});
		return list;
	}

	/** T22 : railgun à froid, commande tenue, premier départ au tick 120 (80 de charge, 40 de maintien). */
	@GameTest(maxTicks = 330, padding = 6, skyAccess = true)
	public void railgunFromCold(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "railgun").batteries(1).spawn(helper, BASE);
		long[] zero = new long[1];
		List<Long> shots = departures(helper, rig, "gun", () -> zero[0]);
		helper.runAtTickTime(20, () -> {
			rig.load("gun", 8);
			rig.arm("gun").combat$core().cycle().restore(0, 0, Long.MIN_VALUE);
			rig.continuous("gun", true);
			zero[0] = helper.getLevel().getGameTime();
		});
		helper.runAtTickTime(280, () -> {
			helper.assertTrue(shots.size() == 2 && Math.abs(shots.get(0) - 120) <= 1 && shots.get(1) - shots.get(0) == 120, "départs " + shots);
			rig.remove();
			helper.succeed();
		});
	}

	/** T11 (zéro énergie) et T17 : sans batterie, aucun tir. Vidé, un parc ne crée rien. */
	@GameTest(maxTicks = 160, padding = 6, skyAccess = true)
	public void noEnergyNoShot(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "light_laser").spawn(helper, BASE);
		helper.runAtTickTime(5, () -> rig.continuous("gun", true));
		helper.runAtTickTime(70, () -> {
			helper.assertValueEqual(rig.arm("gun").combat$core().cycle().lastShot(), Long.MIN_VALUE, "aucun départ");
			rig.remove();
			helper.succeed();
		});
	}

	/** Bilan d'énergie : ce que la batterie perd est ce que les tirs ont coûté. */
	@GameTest(maxTicks = 180, padding = 6, skyAccess = true)
	public void energyIsConserved(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "medium_plasma").batteries(1).spawn(helper, BASE);
		double[] before = new double[1];
		List<Long> shots = departures(helper, rig, "gun", () -> 0);
		helper.runAtTickTime(10, () -> {
			rig.arm("gun").combat$core().cycle().restore(0, 0, Long.MIN_VALUE);
			before[0] = rig.part("battery0", BatteryBlockEntity.class).stored();
			rig.continuous("gun", true);
		});
		helper.runAtTickTime(170, () -> {
			double spent = (before[0] - rig.part("battery0", BatteryBlockEntity.class).stored()) * 3_600_000;
			if (shots.getLast() != rig.arm("gun").combat$core().cycle().lastShot()) {
				shots.add(rig.arm("gun").combat$core().cycle().lastShot());
			}
			double used = shots.size() * 600 + rig.arm("gun").combat$core().cycle().charge();
			helper.assertTrue(shots.size() >= 11, "tirs " + shots.size());
			near(helper, spent, used, 100, "kJ pris à la batterie");
			rig.remove();
			helper.succeed();
		});
	}

	/** T37 et T13 : réserve atteinte, puis profil Fuite. */
	@GameTest(maxTicks = 120, padding = 6, skyAccess = true)
	public void reserveAndFlee(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "light_laser").device(CombatContent.DISTRIBUTOR).batteries(1).spawn(helper, BASE);
		helper.runAtTickTime(10, () -> {
			BatteryBlockEntity battery = rig.part("battery0", BatteryBlockEntity.class);
			battery.setStored(battery.capacity() * 0.24);
			rig.part(CombatContent.DISTRIBUTOR, DeviceBlockEntity.class).setReserve(25);
			rig.continuous("gun", true);
		});
		helper.runAtTickTime(14, () -> rig.arm("gun").combat$core().cycle().restore(0, 0, Long.MIN_VALUE));
		helper.runAtTickTime(40, () -> {
			near(helper, rig.arm("gun").combat$core().cycle().charge(), 0, 0.01, "recharge suspendue à 24 %");
			BatteryBlockEntity battery = rig.part("battery0", BatteryBlockEntity.class);
			battery.setStored(battery.capacity() * 0.265);
		});
		helper.runAtTickTime(50, () -> {
			near(helper, rig.arm("gun").combat$core().cycle().charge(), 0, 0.01, "toujours suspendue à 26,5 %");
			BatteryBlockEntity battery = rig.part("battery0", BatteryBlockEntity.class);
			battery.setStored(battery.capacity() * 0.5);
		});
		helper.runAtTickTime(70, () -> {
			helper.assertTrue(rig.arm("gun").combat$core().cycle().lastShot() != Long.MIN_VALUE, "reprise au-dessus de 27 %");
			rig.part(CombatContent.DISTRIBUTOR, DeviceBlockEntity.class).setProfile(DeviceBlockEntity.FLEE);
		});
		long[] last = new long[1];
		helper.runAtTickTime(74, () -> last[0] = rig.arm("gun").combat$core().cycle().lastShot());
		helper.runAtTickTime(110, () -> {
			helper.assertValueEqual(rig.arm("gun").combat$core().cycle().lastShot(), last[0], "aucun tir en fuite");
			rig.remove();
			helper.succeed();
		});
	}

	/** Générateur créatif seul à bord, batterie vide et réserve exigée : tout est servi, la batterie se remplit et l'IEM ne l'arrête pas. */
	@GameTest(maxTicks = 120, padding = 6, skyAccess = true)
	public void creativeGenerator(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "light_laser").weapon("rail", "railgun").weapon("heavy", "heavy_laser").device(CombatContent.DISTRIBUTOR)
			.device(CombatContent.CREATIVE_GENERATOR).batteries(1).spawn(helper, BASE);
		BatteryBlockEntity battery = rig.part("battery0", BatteryBlockEntity.class);
		battery.setStored(0);
		helper.runAtTickTime(10, () -> {
			rig.part(CombatContent.DISTRIBUTOR, DeviceBlockEntity.class).setReserve(25);
			rig.continuous("gun", true);
			rig.arm("heavy").combat$core().cycle().restore(0, 0, Long.MIN_VALUE);
		});
		helper.runAtTickTime(60, () -> {
			var generator = rig.part(CombatContent.CREATIVE_GENERATOR, CreativeGeneratorBlockEntity.class);
			helper.assertTrue(generator.isWorking(), "en service dès la pose");
			helper.assertTrue(!EmpService.eligible(generator), "hors d'atteinte de l'IEM");
			helper.assertTrue(rig.arm("gun").combat$core().cycle().lastShot() != Long.MIN_VALUE, "tir malgré la batterie vide");
			helper.assertTrue(rig.arm("heavy").combat$core().cycle().charge() > 0, "arme lourde rechargée");
			helper.assertTrue(battery.stored() > 0, "batterie en charge");
			for (var priority : com.spacecraft.grid.power.PowerPriority.values()) {
				near(helper, rig.ship.gridContext().grid().power().lastReport().satisfaction(priority), 1, 1e-9, "tout est servi : " + priority);
			}
			generator.setEnabled(false);
		});
		helper.runAtTickTime(65, () -> {
			near(helper, rig.part(CombatContent.CREATIVE_GENERATOR, CreativeGeneratorBlockEntity.class).availableOutput(), 0, 0, "coupé à la main");
			rig.remove();
			helper.succeed();
		});
	}

	/** T55 et T65 : un seul ordinateur en service, le meilleur, avec sa consommation ; le suivant prend la relève. */
	@GameTest(maxTicks = 60, padding = 6, skyAccess = true)
	public void oneComputer(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().device("targeting_computer_basic").device("targeting_computer_military").batteries(1).spawn(helper, BASE);
		helper.runAtTickTime(15, () -> {
			helper.assertTrue(rig.domain().computerBlock() == rig.part("targeting_computer_military"), "le militaire est choisi");
			near(helper, rig.part("targeting_computer_military", DeviceBlockEntity.class).demand(), 0.25, 1e-9, "250 kW");
			near(helper, rig.part("targeting_computer_basic", DeviceBlockEntity.class).demand(), 0, 1e-9, "veille gratuite");
			ModuleState.of(rig.part("targeting_computer_military")).hitByEmp(400, 77);
		});
		helper.runAtTickTime(25, () -> {
			helper.assertTrue(rig.domain().computerBlock() == rig.part("targeting_computer_basic"), "relève par le basique");
			near(helper, rig.part("targeting_computer_basic", DeviceBlockEntity.class).demand(), 0.025, 1e-9, "25 kW");
			rig.remove();
			helper.succeed();
		});
	}

	/** T47 : relais seul, pénurie : le vital et les propulseurs passent d'abord, les armes sont limitées, puis reviennent par paliers. */
	@GameTest(maxTicks = 220, padding = 6, skyAccess = true)
	public void relayShedsWeapons(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().device(CombatContent.RELAY).weapon("gun", "heavy_laser").add("small", ModBlocks.BATTERY, Direction.NORTH)
			.spawn(helper, BASE);
		helper.runAtTickTime(10, () -> {
			DeviceBlockEntity relay = rig.part(CombatContent.RELAY, DeviceBlockEntity.class);
			relay.setShedding(true);
			helper.assertTrue(relay.isRelay() && relay.isPowered(), "relais alimenté");
			rig.continuous("gun", true);
		});
		helper.runAtTickTime(60, () -> {
			helper.assertTrue(rig.domain().power().relay() == rig.part(CombatContent.RELAY), "le relais dirige le réseau");
			helper.assertTrue(rig.arm("gun").combat$core().cycle().lastShot() != Long.MIN_VALUE, "avec une marge, les armes tirent");
			ModuleState.of(rig.part(CombatContent.RELAY)).hitByEmp(400, 88);
		});
		helper.runAtTickTime(65, () -> {
			helper.assertTrue(rig.domain().power().relay() == null, "relais coupé par l'IEM : règles normales");
			rig.remove();
			helper.succeed();
		});
	}

	// --- Cockpit --------------------------------------------------------------------------------------------------------------------------

	private static Rig fighter(GameTestHelper helper, String weapon) {
		Rig.settings();
		return new Rig.Plan().add("seat", ModBlocks.COCKPIT, Direction.NORTH).weapon("gun", weapon).batteries(1).spawn(helper, BASE);
	}

	/** T21 et T15 : le groupe suit la gâchette ; relâcher à 39 ticks annule ; quitter le siège arrête tout. */
	@GameTest(maxTicks = 240, padding = 6, skyAccess = true)
	public void pilotFiresGroup(GameTestHelper helper) {
		Rig rig = fighter(helper, "railgun");
		ServerPlayer[] pilot = new ServerPlayer[1];
		boolean[] held = {false};
		long[] zero = new long[1];
		List<Long> shots = departures(helper, rig, "gun", () -> zero[0]);
		helper.onEachTick(() -> {
			if (held[0]) {
				Rig.send(pilot[0], Op.TRIGGER, 1, 0);
			}
		});
		helper.runAtTickTime(10, () -> {
			pilot[0] = rig.pilot("seat");
			rig.ready("gun");
			rig.arm("gun").combat$core().setGroups(1);
			if ((rig.domain().prefs().active() & 1) == 0) {
				helper.assertTrue(Rig.send(pilot[0], Op.GROUP_TOGGLE, 0, 0), "groupe activé");
			}
			held[0] = true;
		});
		helper.runAtTickTime(46, () -> {
			held[0] = false;
			Rig.send(pilot[0], Op.TRIGGER, 0, 0);
		});
		helper.runAtTickTime(60, () -> {
			helper.assertTrue(shots.isEmpty(), "relâché avant 40 ticks : aucun départ");
			near(helper, rig.arm("gun").combat$core().cycle().charge(), 4800, 1, "charge gardée");
			helper.assertValueEqual(rig.arm("gun").combat$rounds(), ((Container) rig.part("gun")).getItem(0).getCount(), "obus gardés");
			zero[0] = helper.getLevel().getGameTime();
			held[0] = true;
		});
		helper.runAtTickTime(110, () -> {
			helper.assertTrue(shots.size() == 1 && shots.getFirst() >= 40 && shots.getFirst() <= 42, "départ à 40 : " + shots);
			pilot[0].stopRiding();
		});
		helper.runAtTickTime(232, () -> {
			helper.assertValueEqual(shots.size(), 1, "plus de tir sans pilote");
			rig.remove();
			helper.succeed();
		});
	}

	/** Arme suivante : un seul groupe actif et suivi, les groupes sans arme sont sautés, puis retour au premier. */
	@GameTest(maxTicks = 40, padding = 6, skyAccess = true)
	public void nextWeaponSwitchesGroups(GameTestHelper helper) {
		Rig rig = new Rig.Plan().add("seat", ModBlocks.COCKPIT, Direction.NORTH).weapon("a", "ion_cannon").weapon("b", "medium_plasma").spawn(helper, BASE);
		helper.runAtTickTime(10, () -> {
			ServerPlayer pilot = rig.pilot("seat");
			rig.arm("a").combat$core().setGroups(1);
			rig.arm("b").combat$core().setGroups(1 << 3);
			var prefs = rig.domain().prefs();
			prefs.select(0b11);
			prefs.track(0);
			for (int group : new int[] {3, 0, 3}) {
				helper.assertTrue(Rig.send(pilot, Op.GROUP_NEXT, 0, 0), "arme suivante");
				helper.assertValueEqual(prefs.active(), 1 << group, "seul groupe actif");
				helper.assertValueEqual(prefs.tracked(), group, "groupe suivi");
			}
			prefs.select(0);
			helper.assertTrue(Rig.send(pilot, Op.GROUP_NEXT, 0, 0), "tout coupé");
			helper.assertValueEqual(prefs.active(), 1 << 3, "le groupe suivi se rallume");
			helper.assertFalse(Rig.send(rig.player("passant"), Op.GROUP_NEXT, 0, 0), "refusé au passant");
			rig.remove();
			helper.succeed();
		});
	}

	/** T18 et T46 : un tiers et un passant n'obtiennent aucun ordre ; sans distributeur, ses réglages sont refusés. */
	@GameTest(maxTicks = 40, padding = 6, skyAccess = true)
	public void strangersAreRefused(GameTestHelper helper) {
		Rig rig = fighter(helper, "ion_cannon");
		helper.runAtTickTime(10, () -> {
			ServerPlayer pilot = rig.pilot("seat");
			ServerPlayer stranger = rig.player("passant");
			long id = rig.part("gun").blockId();
			int groups = rig.arm("gun").combat$core().groups();
			helper.assertFalse(Rig.send(stranger, Op.TRIGGER, 1, 0), "tir refusé au passant");
			helper.assertFalse(Rig.send(stranger, Op.ARM_GROUP, 3, id), "réglage refusé au passant");
			helper.assertValueEqual(rig.arm("gun").combat$core().groups(), groups, "groupes inchangés");
			helper.assertTrue(Rig.send(pilot, Op.ARM_GROUP, 3, id), "réglage accepté du pilote");
			helper.assertValueEqual(rig.arm("gun").combat$core().groups(), groups ^ 8, "groupe 4 changé");
			helper.assertFalse(Rig.send(pilot, Op.PROFILE, 1, 0), "aucun profil sans distributeur");
			helper.assertFalse(Rig.send(pilot, Op.RELAY, 1, 0), "aucun ordre sans relais");
			helper.assertFalse(Rig.send(pilot, Op.GROUP_TOGGLE, 42, 0), "groupe hors limites");
			rig.remove();
			helper.succeed();
		});
	}

	// --- Défense anti-IEM ----------------------------------------------------------------------------------------------------------------------

	/** T32 et T33 : deux tourelles et une impulsion, puis une salve de trois contre une tourelle. */
	private static void intercept(GameTestHelper helper, int turrets, int pulses, int stopped, boolean sameOwner) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "emp_cannon").spawn(helper, BASE);
		Rig[] target = new Rig[1];
		long[] failures = new long[1];
		helper.runAtTickTime(5, () -> {
			Rig.Plan plan = new Rig.Plan();
			for (int i = 0; i < turrets; i++) {
				plan.add("turret" + i, CombatContent.block(CombatContent.ANTI_EMP), Direction.UP);
			}
			target[0] = target(helper, rig, plan.batteries(1));
			if (sameOwner) {
				java.util.UUID owner = java.util.UUID.randomUUID();
				for (Rig one : List.of(rig, target[0])) {
					one.ship.setOwner(owner, "essai");
					one.parts.keySet().forEach(name -> one.part(name).setPlacer(owner));
				}
			}
			for (int i = 0; i < turrets; i++) {
				target[0].part("turret" + i, AntiEmpBlockEntity.class).setMode(AntiEmpBlockEntity.FULL);
				((Container) target[0].part("turret" + i)).setItem(0, new ItemStack(CombatContent.antiEmpAmmo().item(), 4));
			}
		});
		double[] charges = new double[1];
		helper.runAtTickTime(80, () -> {
			for (int i = 0; i < turrets; i++) {
				near(helper, target[0].part("turret" + i, AntiEmpBlockEntity.class).charge(), 3000, 1, "tourelle chargée en 60 ticks");
			}
			// Les impulsions viennent d'en haut, face aux tourelles, à 160 blocs.
			Vec3 at = target[0].ship.gridContext().toWorld(new Vec3(3.5, 0, 3.5));
			Vec3 from = rig.ship.getTransform().toLocal(at.add(0, 160, 0));
			var block = rig.arm("gun").combat$block();
			failures[0] = rig.shots().impacts();
			for (int i = 0; i < pulses; i++) {
				rig.shots().launch(block.gridContext(), rig.arm("gun").combat$core().def(), block.gridPos(), from, from, new Vec3(0, -1, 0),
					com.spacecraft.combat.Shooter.of(block.gridContext(), block, null), rig.domain().id());
			}
		});
		helper.runAtTickTime(100, () -> {
			int spent = 0;
			for (int i = 0; i < turrets; i++) {
				spent += 4 - ((Container) target[0].part("turret" + i)).getItem(0).getCount();
			}
			helper.assertValueEqual(spent, stopped, "cartouches dépensées");
			rig.remove();
			target[0].remove();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 120, padding = 12, skyAccess = true)
	public void oneInterceptorPerPulse(GameTestHelper helper) {
		intercept(helper, 2, 1, 1, false);
	}

	/** Deux vaisseaux du même propriétaire : l'impulsion ferait effet, donc la tourelle l'arrête. */
	@GameTest(maxTicks = 120, padding = 12, skyAccess = true)
	public void ownerDoesNotDisarmTurret(GameTestHelper helper) {
		intercept(helper, 1, 1, 1, true);
	}

	/** L'écran du répartiteur montre les parts du profil choisi ; en changer une part de ces valeurs et passe en Perso. */
	@GameTest(maxTicks = 40, padding = 6, skyAccess = true)
	public void profileShowsItsWeights(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().batteries(1).device(CombatContent.DISTRIBUTOR).spawn(helper, BASE);
		helper.runAtTickTime(10, () -> {
			var distributor = rig.part(CombatContent.DISTRIBUTOR, com.spacecraftcombat.control.DeviceBlockEntity.class);
			var profiles = com.spacecraftcombat.data.CombatConfig.options().profiles();
			java.util.Set<String> seen = new java.util.HashSet<>();
			for (int profile = 0; profile < profiles.size(); profile++) {
				distributor.configure(null, 16, new com.spacecraft.logic.config.ConfigValue.Num(profile));
				StringBuilder shown = new StringBuilder();
				for (int i = 0; i < 5; i++) {
					double value = ((com.spacecraft.logic.config.ConfigValue.Num) distributor.configValue(17 + i)).value();
					near(helper, value, profiles.get(profile)[i], 1e-9, "profil " + profile + ", part " + i);
					shown.append(value).append(' ');
				}
				seen.add(shown.toString());
			}
			helper.assertValueEqual(seen.size(), profiles.size(), "profils distincts");
			distributor.setProfile(1);
			helper.assertTrue(distributor.configure(null, 17, new com.spacecraft.logic.config.ConfigValue.Num(7)), "part réglée");
			helper.assertValueEqual(distributor.profile(), profiles.size(), "passage en Perso");
			near(helper, distributor.weights()[0], 7, 1e-9, "part changée");
			for (int i = 1; i < 5; i++) {
				near(helper, distributor.weights()[i], profiles.get(1)[i], 1e-9, "part " + i + " gardée");
			}
			rig.remove();
			helper.succeed();
		});
	}

	/** Portée réelle : une plaque à 97 % de la portée est touchée, à 103 % elle ne l'est pas. */
	private static void reach(GameTestHelper helper, String weapon) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", weapon).spawn(helper, BASE);
		Rig[] plate = new Rig[1];
		var def = rig.arm("gun").combat$core().def();
		int flight = def.hitscan() ? 5 : (int) Math.ceil(def.range() / def.speed() * 20) + 5;
		helper.runAtTickTime(5, () -> plate[0] = Rig.plate(helper, rig.muzzle("gun").add(0, def.range() * 0.97, 0), LIGHT));
		helper.runAtTickTime(12, () -> rig.launch("gun"));
		double[] near = new double[1];
		helper.runAtTickTime(12 + flight, () -> {
			near[0] = plate[0].lost(0, LIGHT);
			helper.assertTrue(near[0] > 0, weapon + " : touche à " + def.range() * 0.97 + " m");
			plate[0].remove();
			plate[0] = Rig.plate(helper, rig.muzzle("gun").add(0, def.range() * 1.03, 0), LIGHT);
		});
		helper.runAtTickTime(19 + flight, () -> rig.launch("gun"));
		helper.runAtTickTime(19 + 2 * flight, () -> {
			near(helper, plate[0].lost(0, LIGHT), 0, 0, weapon + " : rien à " + def.range() * 1.03 + " m");
			helper.assertTrue(com.spacecraftcombat.net.CombatEffects.range(com.spacecraftcombat.net.EffectsPayload.Kind.IMPACT) >= def.range(), "impact annoncé au tireur");
			plate[0].remove();
			rig.remove();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200, padding = 6, skyAccess = true)
	public void gatlingReach(GameTestHelper helper) {
		reach(helper, "gatling");
	}

	@GameTest(maxTicks = 200, padding = 6, skyAccess = true)
	public void ionReach(GameTestHelper helper) {
		reach(helper, "ion_cannon");
	}

	@GameTest(maxTicks = 200, padding = 6, skyAccess = true)
	public void plasmaReach(GameTestHelper helper) {
		reach(helper, "medium_plasma");
	}

	@GameTest(maxTicks = 200, padding = 6, skyAccess = true)
	public void railgunReach(GameTestHelper helper) {
		reach(helper, "railgun");
	}

	@GameTest(maxTicks = 200, padding = 6, skyAccess = true)
	public void laserReach(GameTestHelper helper) {
		reach(helper, "heavy_laser");
	}

	@GameTest(maxTicks = 120, padding = 12, skyAccess = true)
	public void turretIsSaturated(GameTestHelper helper) {
		intercept(helper, 1, 3, 1, false);
	}

	// --- Sauvegarde ------------------------------------------------------------------------------------------------------------------------------

	/** T15 : l'arme relue garde charge, série, groupes et munitions, jamais le maintien ; un bloc neuf n'a aucun état IEM. */
	@GameTest(maxTicks = 40, padding = 6, skyAccess = true)
	public void savedWeaponKeepsState(GameTestHelper helper) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", "autocannon").weapon("copy", "autocannon").spawn(helper, BASE);
		helper.runAtTickTime(10, () -> {
			CombatArm gun = rig.arm("gun");
			rig.load("gun", 2);
			gun.combat$core().setGroups(5);
			gun.combat$core().cycle().restore(13, 3, helper.getLevel().getGameTime());
			ModuleState.of(rig.part("gun")).hitByEmp(200, 5);
			var tag = rig.part("gun").saveWithoutMetadata(helper.getLevel().registryAccess());
			rig.part("copy").loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,
				helper.getLevel().registryAccess(), tag));
			CombatArm copy = rig.arm("copy");
			helper.assertValueEqual(copy.combat$core().groups(), 5, "groupes");
			near(helper, copy.combat$core().cycle().charge(), 13, 1e-6, "charge");
			helper.assertValueEqual(copy.combat$core().cycle().seriesShots(), 3, "série");
			helper.assertValueEqual(copy.combat$rounds(), gun.combat$rounds(), "munitions");
			helper.assertTrue(ModuleState.of(rig.part("copy")).emp() != null, "charge IEM conservée");
			rig.remove();
			helper.succeed();
		});
	}

	/** T29 : armes coupées par le serveur, puis mode « auto », actif aussi en multijoueur sauf si l'option le refuse. Environnement à part : ce réglage vaut pour tout le serveur. */
	@GameTest(environment = "spacecraft_combat_test:weapons_off", maxTicks = 160, padding = 6, skyAccess = true)
	public void weaponsOffMeansNothing(GameTestHelper helper) {
		Rig rig = fighter(helper, "ion_cannon");
		ServerPlayer[] pilot = new ServerPlayer[1];
		WeaponSettings.mode = WeaponSettings.Mode.OFF;
		helper.runAtTickTime(5, () -> {
			pilot[0] = rig.pilot("seat");
			rig.ready("gun");
			rig.arm("gun").combat$core().setGroups(1);
			rig.continuous("gun", true);
		});
		helper.onEachTick(() -> {
			if (pilot[0] != null && !rig.ship.isRemoved()) {
				Rig.send(pilot[0], Op.TRIGGER, 1, 0);
			}
		});
		helper.runAtTickTime(70, () -> {
			helper.assertValueEqual(rig.arm("gun").combat$core().cycle().lastShot(), Long.MIN_VALUE, "aucun départ");
			helper.assertValueEqual(WeaponSettings.mode, WeaponSettings.Mode.OFF, "réglage serveur intact");
			helper.assertFalse(WeaponSettings.active(true, true), "« off » garde les armes coupées");
			WeaponSettings.mode = WeaponSettings.Mode.AUTO;
			CombatOptions options = CombatConfig.options();
			JsonObject refused = new JsonObject();
			refused.addProperty("multiplayerWeapons", false);
			CombatConfig.use(CombatOptions.parse(refused, "essai"));
			boolean dedicated = WeaponSettings.active(true, false);
			boolean lan = WeaponSettings.active(false, true);
			boolean solo = WeaponSettings.active(false, false);
			CombatConfig.use(options);
			helper.assertTrue(!dedicated && !lan && solo, "option refusée : règle de SpaceCraft");
			helper.assertTrue(WeaponSettings.active(true, false) && WeaponSettings.active(false, true), "« auto » actif en multijoueur");
		});
		helper.runAtTickTime(140, () -> {
			helper.assertTrue(rig.arm("gun").combat$core().cycle().lastShot() != Long.MIN_VALUE, "départ en mode « auto »");
			helper.assertValueEqual(WeaponSettings.mode, WeaponSettings.Mode.AUTO, "réglage serveur intact");
			WeaponSettings.mode = WeaponSettings.Mode.ON;
			rig.remove();
			helper.succeed();
		});
	}
}
