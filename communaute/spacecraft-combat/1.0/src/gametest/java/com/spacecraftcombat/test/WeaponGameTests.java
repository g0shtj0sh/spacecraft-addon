package com.spacecraftcombat.test;

import com.spacecraft.registry.ModBlocks;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.weapon.CombatArm;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** Chaque arme du catalogue, posée sur un vaisseau alimenté : départs en 3 s (T20) puis PV perdus au premier impact. */
public class WeaponGameTests {
	/** @param expected PV retirés à une plaque lourde par le premier départ ; case la plus touchée pour une explosion */
	private static void fire(GameTestHelper helper, String id, int departures, double expected) {
		Rig.settings();
		Rig rig = new Rig.Plan().weapon("gun", id).batteries(2).spawn(helper, BlockPos.ZERO.above());
		long[] start = {Long.MIN_VALUE};
		List<Long> shots = new ArrayList<>();
		double[] first = {0};
		Rig[] target = new Rig[1];
		helper.runAtTickTime(5, () -> {
			target[0] = Rig.plate(helper, rig.muzzle("gun").add(0, 10, 0), ModBlocks.HEAVY_ARMOR_BLOCK, ModBlocks.HEAVY_ARMOR_BLOCK);
		});
		helper.runAtTickTime(10, () -> {
			helper.assertTrue(rig.arm("gun").combat$axis().y > 0.99, "arme pointée vers le haut");
			rig.ready("gun");
			rig.continuous("gun", true);
			start[0] = helper.getLevel().getGameTime();
		});
		helper.onEachTick(() -> {
			if (start[0] == Long.MIN_VALUE) {
				return;
			}
			CombatArm arm = rig.arm("gun");
			long last = arm.combat$core().cycle().lastShot();
			if (last != Long.MIN_VALUE && (shots.isEmpty() || shots.getLast() != last)) {
				shots.add(last);
			}
			if (first[0] == 0) {
				first[0] = arm.combat$core().def().explosive() ? target[0].worst(0, ModBlocks.HEAVY_ARMOR_BLOCK)
					: target[0].lost(0, ModBlocks.HEAVY_ARMOR_BLOCK);
			}
		});
		helper.runAtTickTime(110, () -> {
			WeaponDef def = rig.arm("gun").combat$core().def();
			helper.assertFalse(shots.isEmpty(), id + " : aucun départ, état " + rig.arm("gun").combat$core().state() + ", coups " + rig.arm("gun").combat$rounds()
				+ ", charge " + rig.arm("gun").combat$core().cycle().charge());
			long zero = shots.getFirst() - def.spec().holdTicks();
			helper.assertValueEqual((int) shots.stream().filter(tick -> tick - zero < 60).count(), departures,
				id + " : départs en 60 ticks " + shots.stream().map(tick -> tick - zero).toList());
			helper.assertTrue(Math.abs(first[0] - expected) < 0.01, id + " : PV au premier impact " + first[0] + " au lieu de " + expected);
			rig.remove();
			target[0].remove();
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void gatling(GameTestHelper helper) {
		fire(helper, "gatling", 20, 10);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void heavyMachinegun(GameTestHelper helper) {
		fire(helper, "heavy_machinegun", 13, 20);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void autocannon(GameTestHelper helper) {
		fire(helper, "autocannon", 7, 40);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void heavyCannon(GameTestHelper helper) {
		fire(helper, "heavy_cannon", 5, 100);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void flak(GameTestHelper helper) {
		fire(helper, "flak", 5, 108);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void ionCannon(GameTestHelper helper) {
		fire(helper, "ion_cannon", 8, 6.25);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void heavyIon(GameTestHelper helper) {
		fire(helper, "heavy_ion", 5, 80*0.25);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void lightPlasma(GameTestHelper helper) {
		fire(helper, "light_plasma", 7, 70);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void mediumPlasma(GameTestHelper helper) {
		fire(helper, "medium_plasma", 5, 157.5);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void heavyPlasma(GameTestHelper helper) {
		fire(helper, "heavy_plasma", 3, 315);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void lightMissile(GameTestHelper helper) {
		fire(helper, "light_missile", 2, 150);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void standardMissile(GameTestHelper helper) {
		fire(helper, "standard_missile", 2, 300);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void heavyMissile(GameTestHelper helper) {
		fire(helper, "heavy_missile", 1, 600);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void torpedo(GameTestHelper helper) {
		fire(helper, "torpedo", 1, 660);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void artillery(GameTestHelper helper) {
		fire(helper, "artillery", 2, 225);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void railgun(GameTestHelper helper) {
		fire(helper, "railgun", 1, 300);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void lightLaser(GameTestHelper helper) {
		fire(helper, "light_laser", 23, 8);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void heavyLaser(GameTestHelper helper) {
		fire(helper, "heavy_laser", 8, 40);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void empCannon(GameTestHelper helper) {
		fire(helper, "emp_cannon", 3, 0);
	}

	@GameTest(maxTicks = 130, padding = 6, skyAccess = true)
	public void disruptor(GameTestHelper helper) {
		fire(helper, "disruptor", 6, 4);
	}
}
