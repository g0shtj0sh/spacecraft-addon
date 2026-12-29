package com.spacecraftcombat;

import static org.junit.jupiter.api.Assertions.*;

import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.sim.*;
import org.junit.jupiter.api.Test;

import java.util.*;

class SimTest {
	private static final Catalog C = Catalog.parse(Catalog.defaults(), "test");

	/** Départs d'une arme commandée en continu à puissance constante, tick de fin exclu. */
	private static List<Long> run(String id, double power, boolean charged, long end) {
		WeaponCycle.Spec spec = C.weapon(id).spec();
		WeaponCycle cycle = new WeaponCycle();
		if (charged) {
			cycle.restore(spec.energyPerShotKj(), 0, Long.MIN_VALUE);
		}
		List<Long> shots = new ArrayList<>();
		for (long now = 0; now < end; now++) {
			if (now > 0) {
				cycle.deliver(Math.min(cycle.demandKw(spec, 1), spec.powerKw() * power));
			}
			if (cycle.hold(spec, now)) {
				cycle.shoot(spec, now);
				shots.add(now);
			} else {
				cycle.settle(spec);
			}
		}
		return shots;
	}

	@Test
	void t03_absorption() {
		DamageMath.Absorption a = DamageMath.absorb(100, 50, 2, 1);
		assertEquals(50, a.shieldCost(), 1e-9);
		assertEquals(18.75, a.rawLeft() * 0.25, 1e-9);
	}

	@Test
	void t05_railgun() {
		assertArrayEquals(new double[] {200, 100}, Arrays.copyOf(DamageMath.penetrate(300, new double[] {200, 660}, 3), 2), 1e-9);
		assertEquals(300, DamageMath.penetrate(300, new double[] {660, 200}, 3)[0], 1e-9);
	}

	/** Un module chargé mais jamais coupé, ou un vaisseau jamais disrupté, n'affiche aucun délai restant. */
	@Test
	void neverMeansNoRemainingTime() {
		EmpState emp = new EmpState();
		emp.hit(C.emp(), 200, 5000, 1);
		assertTrue(emp.disabledUntil() - 5000 < 0 && emp.immuneUntil() - 5000 < 0);
		DisruptionState disruption = new DisruptionState();
		assertTrue(disruption.nextAllowed() - 5000 < 0 && disruption.resumeAt() - 5000 < 0);
	}

	@Test
	void t07_t24_t27_emp() {
		EmpState.Rules r = C.emp();
		EmpState s = new EmpState();
		assertEquals(EmpState.Result.CHARGED, s.hit(r, 200, 0, 1));
		assertEquals(EmpState.Result.IGNORED, s.hit(r, 200, 0, 1));
		assertEquals(EmpState.Result.DISABLED, s.hit(r, 200, 99, 2));
		assertTrue(s.disabled(158) && !s.disabled(159) && s.immune(159) && s.immune(318) && !s.immune(319));
		EmpState late = new EmpState();
		late.hit(r, 200, 0, 1);
		assertEquals(EmpState.Result.CHARGED, late.hit(r, 200, 100, 2));
		assertEquals(200, late.points(r, 100));
		EmpState two = new EmpState();
		two.hit(r, 200, 0, 1);
		assertEquals(EmpState.Result.DISABLED, two.hit(r, 200, 0, 2));
		assertEquals(EmpState.Result.IGNORED, two.hit(r, 200, 59, 3));
		assertEquals(EmpState.Result.IGNORED, two.hit(r, 200, 60, 4));
		assertEquals(EmpState.Result.IGNORED, two.hit(r, 200, 219, 5));
		assertEquals(EmpState.Result.CHARGED, two.hit(r, 200, 220, 6));
	}

	@Test
	void t09_courbe() {
		assertEquals(0.70, C.curve().efficiency(0.5), 1e-9);
		assertEquals(0, C.curve().efficiency(0.1), 1e-9);
	}

	@Test
	void t10_plasmasLourds() {
		WeaponCycle.Spec spec = C.weapon("heavy_plasma").spec();
		for (GroupSequencer.Mode mode : GroupSequencer.Mode.values()) {
			GroupSequencer sequencer = new GroupSequencer();
			List<WeaponCycle> guns = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				WeaponCycle cycle = new WeaponCycle();
				cycle.restore(spec.energyPerShotKj(), 0, Long.MIN_VALUE);
				guns.add(cycle);
			}
			int shots = 0;
			for (long now = 0; now < 500; now++) {
				List<WeaponCycle> ready = new ArrayList<>();
				List<Long> last = new ArrayList<>();
				for (WeaponCycle gun : guns) {
					if (now > 0) {
						gun.deliver(gun.demandKw(spec, 1));
					}
					if (gun.hold(spec, now)) {
						ready.add(gun);
						last.add(gun.lastShot());
					}
				}
				List<WeaponCycle> chosen = sequencer.pick(mode, ready, last, 4, spec.intervalTicks(spec.powerKw()), now);
				for (WeaponCycle gun : guns) {
					if (chosen.contains(gun)) {
						gun.shoot(spec, now);
						shots++;
					} else {
						gun.settle(spec);
					}
				}
			}
			assertEquals(80, shots, mode.name());
		}
	}

	@Test
	void t11_t23_puissance() {
		assertEquals(3, run("medium_plasma", 0.5, false, 81).size());
		assertEquals(0, run("medium_plasma", 0, false, 400).size());
		assertEquals(List.of(0L, 20L, 40L), run("emp_cannon", 1, true, 60));
		assertEquals(List.of(0L, 40L), run("emp_cannon", 0.5, true, 60));
	}

	@Test
	void t19_t20_series() {
		List<Long> gatling = run("gatling", 1, true, 301);
		assertEquals(List.of(0L, 2L, 4L), gatling.subList(0, 3));
		assertEquals(38, gatling.get(19));
		assertEquals(60, gatling.get(20));
		assertEquals(278, gatling.get(99));
		assertEquals(300, gatling.get(100));
		Map<String, Integer> pass = Map.of("gatling", 20, "flak", 5, "standard_missile", 2, "torpedo", 1, "ion_cannon", 8, "light_laser", 23,
			"emp_cannon", 3, "railgun", 1);
		pass.forEach((id, n) -> assertEquals(n, run(id, 1, true, 60).size(), id));
	}

	@Test
	void t21_t22_railgun() {
		assertEquals(List.of(40L, 160L, 280L), run("railgun", 1, true, 281));
		assertEquals(List.of(40L, 240L, 440L), run("railgun", 0.5, true, 441));
		assertEquals(120, run("railgun", 1, false, 121).getFirst());
		WeaponCycle.Spec spec = C.weapon("railgun").spec();
		WeaponCycle c = new WeaponCycle();
		c.restore(4800, 0, Long.MIN_VALUE);
		for (long t = 0; t < 39; t++) {
			assertFalse(c.hold(spec, t));
		}
		c.cancelHold();
		assertEquals(4800, c.charge());
		assertFalse(c.hold(spec, 39));
		assertFalse(c.hold(spec, 40));
	}

	@Test
	void t25_seriePartielle() {
		for (String id : List.of("gatling", "heavy_machinegun", "autocannon", "ion_cannon", "light_laser", "light_plasma", "light_missile")) {
			WeaponCycle.Spec spec = C.weapon(id).spec();
			WeaponCycle c = new WeaponCycle();
			c.restore(spec.energyPerShotKj(), 0, Long.MIN_VALUE);
			c.shoot(spec, 100);
			c.refreshSeries(spec, 100 + spec.seriesReloadTicks() - 1);
			assertEquals(1, c.seriesShots(), id);
			c.refreshSeries(spec, 100 + spec.seriesReloadTicks());
			assertEquals(0, c.seriesShots(), id);
		}
	}

	@Test
	void t34_antiIem() {
		InterceptorCycle c = new InterceptorCycle();
		List<Long> shots = new ArrayList<>();
		for (long t = 0; t <= 340; t++) {
			if (c.ready(t, 60, 4, 160)) {
				c.shoot(t, 4);
				shots.add(t);
			}
		}
		assertEquals(List.of(0L, 60L, 120L, 180L, 340L), shots);
	}

	@Test
	void t37_reserve() {
		ReserveLatch latch = new ReserveLatch();
		assertFalse(latch.update(0.2501, 0.25, 0.02, 100));
		assertTrue(latch.update(0.25, 0.25, 0.02, 100));
		assertTrue(latch.update(0.2699, 0.25, 0.02, 100));
		assertFalse(latch.update(0.27, 0.25, 0.02, 100));
		assertFalse(latch.update(0, 0, 0.02, 100));
		assertFalse(latch.update(0, 0.25, 0.02, 0));
	}

	@Test
	void t40_disruption() {
		DisruptionState d = new DisruptionState();
		assertTrue(d.apply(0, 120, 240));
		assertEquals(120, d.resumeAt());
		assertFalse(d.apply(1, 120, 240));
		assertFalse(d.apply(239, 120, 240));
		assertTrue(d.apply(240, 120, 240));
		assertEquals(360, d.resumeAt());
	}

	@Test
	void t48_t50_relais() {
		LoadShedder relay = new LoadShedder();
		double[] demands = {1000, 1500, 3000};
		boolean[] binary = {true, false, false};
		relay.update(5000, 3500, demands, binary, 1, 40);
		assertEquals(5000, served(relay, demands), 1e-6);
		assertEquals(1500, relay.cap(2), 1e-6);
		Map<Integer, Double> at = new TreeMap<>();
		for (int t = 1; t <= 120; t++) {
			relay.update(10_000, 3500, demands, binary, 1, 40);
			at.put(t, served(relay, demands));
		}
		assertEquals(5000, at.get(39), 1e-6);
		assertEquals(6500, at.get(40), 1e-6);
		assertEquals(8000, at.get(80), 1e-6);
		assertEquals(9000, at.get(120), 1e-6);
		assertEquals(58, LoadShedder.delay(C.curve().efficiency(0.5), 40));
	}

	private static double served(LoadShedder relay, double[] demands) {
		double total = 3500;
		for (int i = 0; i < demands.length; i++) {
			total += Math.min(demands[i], relay.cap(i));
		}
		return total;
	}

	@Test
	void t56_t59_avance() {
		double ion = LeadSolver.time(0, 0, 200, 40, 0, 0, 400);
		double plasma = LeadSolver.time(0, 0, 200, 40, 0, 0, 150);
		assertEquals(0.503, ion, 5e-4);
		assertEquals(20.10, 40 * ion, 5e-3);
		assertEquals(1.383, plasma, 1e-3);
		assertEquals(55.34, 40 * plasma, 1e-2);
		double far = LeadSolver.time(0, 0, 245, 40, 0, 0, 150);
		assertEquals(254.2, 150 * far, 0.1);
		assertTrue(Double.isNaN(LeadSolver.time(0, 0, 245, 0, 0, 160, 150)));
		assertEquals(0.667, LeadSolver.time(0, 0, 200, 0, 0, -150, 150), 1e-3);
		double heading = Math.toRadians(5.7);
		assertEquals(-0.14, 200 * Math.tan(heading) - 40 * 200 / (400 * Math.cos(heading)), 0.02);
		assertEquals(-33.64, 200 * Math.tan(heading) - 40 * 200 / (150 * Math.cos(heading)), 0.02);
	}
}
