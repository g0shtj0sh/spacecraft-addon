package com.spacecraftcombat.power;

import com.spacecraft.combat.AbstractWeaponBlockEntity;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraft.grid.power.PowerProducer;
import com.spacecraft.grid.power.PowerStorage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.control.DeviceBlockEntity;
import com.spacecraftcombat.control.Domain;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.sim.PowerShare;
import com.spacecraftcombat.sim.ReserveLatch;
import com.spacecraftcombat.weapon.CombatArm;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Limites de demande posées avant le calcul natif du réseau (§ 8), dans l'ordre : fuite, réserve, relais, parts du distributeur. Le réseau
 * de SpaceCraft reste seul à servir l'énergie ; ici, chaque consommateur ne fait que demander moins. Puissances en kW.
 */
public final class PowerDirector {
	private static final double EPSILON = 1e-9;
	private static final int WEAPONS = 0;
	private static final int DEFENSE = 1;
	private static final int PROPULSION = 2;
	private static final int SPECIAL = 3;
	private static final int LIFE = 4;
	private static final int INDUSTRY = 5;

	private final Map<PowerConsumer, Entry> entries = new IdentityHashMap<>();
	private final Set<Domain> domains = new LinkedHashSet<>();
	private final PowerNetwork network;
	private final long now;
	private double generation;
	private double battery;
	private double stored;
	private double capacity;
	private @Nullable DeviceBlockEntity distributor;
	private final Map<Domain, Shedding> relays = new LinkedHashMap<>();

	private record Shedding(DeviceBlockEntity relay, double[] demand, double[] cap) {
	}

	private static final class Entry {
		private final PowerConsumer consumer;
		private final int category;
		private final @Nullable Domain domain;
		private final double raw;
		private double allowed;

		private Entry(PowerConsumer consumer, int category, @Nullable Domain domain, double raw) {
			this.consumer = consumer;
			this.category = category;
			this.domain = domain;
			this.raw = raw;
			this.allowed = raw;
		}
	}

	private PowerDirector(PowerNetwork network, long now) {
		this.network = network;
		this.now = now;
	}

	/** Plan du tick, ou null si aucun bloc de commande n'est en service : le réseau reste alors entièrement natif. */
	public static @Nullable PowerDirector plan(PowerNetwork network, double dtHours) {
		ServerLevel level = null;
		boolean concerned = false;
		for (PowerConsumer consumer : network.consumers()) {
			if (consumer instanceof DeviceBlockEntity || consumer instanceof CombatArm || consumer instanceof AntiEmpBlockEntity) {
				concerned = true;
				if (((SEBlockEntity) consumer).getLevel() instanceof ServerLevel found) {
					level = found;
				}
			}
		}
		if (!concerned || level == null) {
			return null;
		}
		PowerDirector plan = new PowerDirector(network, level.getGameTime());
		plan.read(level, dtHours);
		plan.control();
		return plan;
	}

	public double demand(PowerConsumer consumer) {
		Entry entry = entries.get(consumer);
		return entry == null ? consumer.demand() : entry.allowed / 1000;
	}

	/** Part de la demande réelle du bloc effectivement servie. */
	public double satisfaction(PowerConsumer consumer, double served) {
		Entry entry = entries.get(consumer);
		return entry == null || entry.raw <= EPSILON ? served : served * entry.allowed / entry.raw;
	}

	private void read(ServerLevel level, double dtHours) {
		for (PowerProducer producer : network.producers()) {
			generation += 1000 * Math.max(0, producer.availableOutput());
		}
		for (PowerStorage storage : network.storages()) {
			double max = 1000 * Math.max(0, storage.capacity());
			double current = Math.clamp(1000 * storage.stored(), 0, max);
			double out = 1000 * Math.max(0, storage.maxOutput());
			battery += Math.min(out, current / dtHours);
			if (out > 0) {
				stored += current;
				capacity += max;
			}
		}
		for (PowerConsumer consumer : network.consumers()) {
			Domain domain = consumer instanceof SEBlockEntity block && block.gridContext() != null
				&& block.gridContext().ship().orElse(null) instanceof ShipEntity ship ? FireControl.domain(level, ship) : null;
			if (domain != null) {
				domains.add(domain);
			}
			entries.put(consumer, new Entry(consumer, category(consumer), domain, 1000 * Math.max(0, consumer.demand())));
			if (consumer instanceof DeviceBlockEntity device && device.isPowered()) {
				if (device.isDistributor() && (distributor == null || device.blockId() < distributor.blockId())) {
					distributor = device;
				} else if (device.isRelay() && device.shedding() && domain != null && CombatConfig.catalog().features().relay()) {
					Shedding other = relays.get(domain);
					if (other == null || device.blockId() < other.relay().blockId()) {
						relays.put(domain, new Shedding(device, new double[3], new double[3]));
					}
				}
			}
		}
		// Un secours suit les consignes de l'exemplaire en service, sans ordre ni bonus.
		for (PowerConsumer consumer : network.consumers()) {
			if (consumer instanceof DeviceBlockEntity device) {
				Entry entry = entries.get(consumer);
				if (device.isDistributor() && distributor != null && device != distributor) {
					device.follow(distributor);
				} else if (device.isRelay() && entry.domain != null) {
					Shedding shedding = relays.get(entry.domain);
					if (shedding == null || shedding.relay() != device) {
						device.shedder.clear();
					}
				}
			}
		}
	}

	private static int category(PowerConsumer consumer) {
		if (consumer instanceof CombatArm || consumer instanceof AbstractWeaponBlockEntity) {
			return WEAPONS;
		}
		return switch (consumer.priority()) {
			case DEFENSE -> DEFENSE;
			case THRUSTERS -> PROPULSION;
			case LIFE_SUPPORT -> LIFE;
			case FACTORY, CHARGING -> INDUSTRY;
			default -> SPECIAL;
		};
	}

	private void control() {
		boolean flee = distributor != null && distributor.profile() == DeviceBlockEntity.FLEE;
		for (Entry entry : entries.values()) {
			if (flee && entry.category == WEAPONS) {
				entry.allowed = 0;
				if (entry.consumer instanceof CombatArm arm) {
					arm.combat$core().forbid(now);
				}
			}
		}
		double usable = generation + battery;
		if (distributor != null) {
			usable = reserve();
		}
		for (Map.Entry<Domain, Shedding> relay : relays.entrySet()) {
			shed(relay.getKey(), relay.getValue(), usable);
		}
		if (distributor != null) {
			share(usable);
		}
	}

	// --- Réserve ------------------------------------------------------------------------------------------------------------------------

	private double sum(int category) {
		double total = 0;
		for (Entry entry : entries.values()) {
			total += entry.category == category ? entry.allowed : 0;
		}
		return total;
	}

	private double total() {
		double total = 0;
		for (Entry entry : entries.values()) {
			total += entry.allowed;
		}
		return total;
	}

	/** Suspend ou plafonne la recharge des armes du catalogue. Rend la puissance mobilisable. */
	private double reserve() {
		Catalog.Reserve rules = CombatConfig.catalog().reserve();
		double threshold = CombatConfig.catalog().features().reserve() ? distributor.reserve() / 100.0 : 0;
		boolean suspended = distributor.latch.update(capacity <= 0 ? 0 : stored / capacity, threshold, rules.restartMarginPercent() / 100, capacity);
		double weapons = 0;
		for (Entry entry : entries.values()) {
			weapons += entry.consumer instanceof CombatArm ? entry.allowed : 0;
		}
		// Un générateur créatif ne laisse rien à économiser.
		if (generation >= 1000 * CreativeGeneratorBlockEntity.OUTPUT_MW || threshold <= 0 || capacity <= 0 || weapons <= EPSILON) {
			return generation + battery;
		}
		for (Domain domain : domains) {
			if (domain.forced()) {
				return generation + battery;
			}
		}
		double others = total() - weapons;
		double left = Math.max(0, battery - Math.max(0, others - generation));
		double budget = suspended ? 0 : Math.max(0, generation - others) + Math.min(left, ReserveLatch.marginKw(stored, capacity, threshold));
		if (budget + EPSILON < weapons) {
			for (Entry entry : entries.values()) {
				if (entry.consumer instanceof CombatArm arm) {
					entry.allowed *= budget / weapons;
					if (suspended) {
						arm.combat$core().reserve(now);
					}
				}
			}
		}
		return generation + battery;
	}

	// --- Relais ----------------------------------------------------------------------------------------------------------------------------

	private static int family(Entry entry) {
		if (entry.category == INDUSTRY) {
			return 0;
		}
		return entry.consumer instanceof CombatArm arm ? arm.combat$core().secondary() ? 1 : 2 : -1;
	}

	private void shed(Domain domain, Shedding shedding, double usable) {
		DeviceBlockEntity relay = shedding.relay();
		int[] order = relay.order();
		double[] demands = new double[order.length];
		double controlled = 0;
		for (Entry entry : entries.values()) {
			int family = entry.domain == domain ? family(entry) : -1;
			if (family >= 0) {
				shedding.demand()[family] += entry.allowed;
				controlled += entry.allowed;
			}
		}
		for (int i = 0; i < order.length; i++) {
			demands[i] = shedding.demand()[order[i]];
		}
		relay.shedder.update(usable, total() - controlled, demands, new boolean[order.length], relay.efficiency(),
			CombatConfig.catalog().relay().stableTicks());
		for (int i = 0; i < order.length; i++) {
			shedding.cap()[order[i]] = relay.shedder.cap(i);
		}
		for (Entry entry : entries.values()) {
			int family = entry.domain == domain ? family(entry) : -1;
			if (family >= 0 && shedding.demand()[family] > EPSILON) {
				entry.allowed *= Math.min(1, shedding.cap()[family] / shedding.demand()[family]);
			}
		}
	}

	// --- Profils ------------------------------------------------------------------------------------------------------------------------------

	private void share(double usable) {
		if (total() <= usable + EPSILON) {
			// Réseau suffisant : toutes les demandes admissibles sont servies.
			return;
		}
		// La commande du distributeur et du relais passe avec la part vitale.
		double control = 0;
		for (Entry entry : entries.values()) {
			if (entry.consumer instanceof DeviceBlockEntity device && device.computer() == null) {
				control += entry.allowed;
			}
		}
		double life = sum(LIFE) - control;
		double floor = Math.min(life * distributor.vital(), Math.max(0, usable - control));
		double budget = Math.max(0, usable - control - floor);
		double[] demands = {sum(WEAPONS), sum(DEFENSE), sum(PROPULSION), sum(SPECIAL), life - floor};
		double[] given = PowerShare.allocate(budget, demands, distributor.weights());
		weapons(given[WEAPONS]);
		defense(given[DEFENSE]);
		scale(PROPULSION, given[PROPULSION], demands[PROPULSION]);
		scale(SPECIAL, given[SPECIAL], demands[SPECIAL]);
		for (Entry entry : entries.values()) {
			if (entry.category == LIFE && life > EPSILON && !(entry.consumer instanceof DeviceBlockEntity)) {
				entry.allowed *= (floor + given[LIFE]) / life;
			}
		}
		// Usines et chargeurs prennent le reste.
		scale(INDUSTRY, budget - Arrays.stream(given).sum(), sum(INDUSTRY));
	}

	private void scale(int category, double given, double demand) {
		if (demand <= EPSILON) {
			return;
		}
		for (Entry entry : entries.values()) {
			if (entry.category == category) {
				entry.allowed *= Math.clamp(given / demand, 0, 1);
			}
		}
	}

	/** Le champ avant le rechargement des intercepteurs. */
	private void defense(double given) {
		double shields = 0;
		double rest = 0;
		for (Entry entry : entries.values()) {
			if (entry.category == DEFENSE) {
				if (entry.consumer instanceof AntiEmpBlockEntity) {
					rest += entry.allowed;
				} else {
					shields += entry.allowed;
				}
			}
		}
		double first = Math.min(given, shields);
		double second = Math.min(given - first, rest);
		for (Entry entry : entries.values()) {
			if (entry.category == DEFENSE) {
				double demand = entry.consumer instanceof AntiEmpBlockEntity ? rest : shields;
				entry.allowed *= demand <= EPSILON ? 1 : (entry.consumer instanceof AntiEmpBlockEntity ? second : first) / demand;
			}
		}
	}

	/** Une arme de plusieurs groupes compte une seule fois, dans son premier groupe actif ou, à défaut, son premier groupe. */
	private void weapons(double given) {
		int n = WeaponCore.GROUPS + 1;
		double[] demands = new double[n];
		double[] weights = new double[n];
		weights[n - 1] = 100;
		for (Domain domain : domains) {
			for (int i = 0; i < WeaponCore.GROUPS; i++) {
				weights[i] = Math.max(weights[i], domain.prefs().weight(i));
			}
		}
		for (Entry entry : entries.values()) {
			if (entry.category == WEAPONS) {
				demands[group(entry)] += entry.allowed;
			}
		}
		double[] shares = PowerShare.allocate(given, demands, weights);
		for (Entry entry : entries.values()) {
			if (entry.category == WEAPONS) {
				int group = group(entry);
				entry.allowed *= demands[group] <= EPSILON ? 1 : shares[group] / demands[group];
			}
		}
	}

	private static int group(Entry entry) {
		if (!(entry.consumer instanceof CombatArm arm) || arm.combat$core().groups() == 0) {
			return WeaponCore.GROUPS;
		}
		int groups = arm.combat$core().groups();
		int leading = entry.domain == null ? -1 : entry.domain.prefs().leading(groups);
		return leading >= 0 ? leading : Integer.numberOfTrailingZeros(groups);
	}

	// --- Relevé ---------------------------------------------------------------------------------------------------------------------------------

	/** Après le calcul natif : mesures pour les cockpits de ce réseau. */
	public void finish() {
		double demand = 0;
		double supplied = 0;
		Map<Domain, double[]> families = new LinkedHashMap<>();
		for (Entry entry : entries.values()) {
			double served = entry.allowed * network.lastReport().satisfaction(entry.consumer.priority());
			demand += entry.raw;
			supplied += served;
			int family = family(entry);
			if (family >= 0 && entry.domain != null) {
				families.computeIfAbsent(entry.domain, key -> new double[3])[family] += served;
			}
		}
		for (Domain domain : domains) {
			Shedding shedding = relays.get(domain);
			domain.power(new PowerView(generation, demand, supplied, stored, capacity, distributor, shedding == null ? null : shedding.relay(),
				shedding == null ? new double[3] : shedding.demand(), shedding == null ? new double[3] : shedding.cap(),
				families.getOrDefault(domain, new double[3])));
		}
	}
}
