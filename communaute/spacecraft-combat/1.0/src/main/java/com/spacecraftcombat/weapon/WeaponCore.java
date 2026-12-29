package com.spacecraftcombat.weapon;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.module.ModuleState;
import com.spacecraftcombat.sim.WeaponCycle;
import java.util.List;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** État d'un exemplaire d'arme : charge, série, groupes et raison affichée. Une arme de plusieurs groupes garde un seul état. */
public final class WeaponCore {
	public static final int GROUPS = 6;
	public static final int FIELD_GROUPS = 40;
	public static final int FIELD_SECONDARY = 50;
	private static final String CHARGE = "combat_charge";
	private static final String SERIES = "combat_series";
	private static final String LAST = "combat_last_shot";
	private static final String MASK = "combat_groups";
	private static final String SECONDARY = "combat_secondary";
	private static final double SECONDARY_KW = 400;

	private final SEBlockEntity block;
	private final String weaponId;
	private final WeaponCycle cycle = new WeaponCycle();
	private int groups;
	private boolean secondary;
	private double asked;
	private double received;
	private long suppliedTick = Long.MIN_VALUE;
	private ArmState state = ArmState.CHARGING;
	private long forbidden = Long.MIN_VALUE;
	private long reserved = Long.MIN_VALUE;

	public WeaponCore(SEBlockEntity block, String weaponId) {
		this.block = block;
		this.weaponId = weaponId;
		this.groups = 1 << defaultGroup(weaponId);
		this.secondary = def().spec().powerKw() < SECONDARY_KW;
	}

	/** Départ proposé : ioniques et lasers, balistiques, plasmas, explosifs, railguns, guerre électronique. */
	public static int defaultGroup(String weaponId) {
		return switch (CombatConfig.catalog().weapon(weaponId).type().id()) {
			case "ion", "energy" -> 0;
			case "kinetic", "fragmentation" -> 1;
			case "plasma" -> 2;
			case "explosive" -> 3;
			case "piercing" -> 4;
			default -> 5;
		};
	}

	public String weaponId() {
		return weaponId;
	}

	public WeaponDef def() {
		return CombatConfig.catalog().weapon(weaponId);
	}

	public WeaponCycle cycle() {
		return cycle;
	}

	public int groups() {
		return groups;
	}

	public void setGroups(int mask) {
		int next = mask & (1 << GROUPS) - 1;
		if (next != groups) {
			groups = next;
			block.setChanged();
		}
	}

	public boolean secondary() {
		return secondary;
	}

	public void setSecondary(boolean secondary) {
		if (this.secondary != secondary) {
			this.secondary = secondary;
			block.setChanged();
		}
	}

	public ArmState state() {
		return state;
	}

	public void state(ArmState state) {
		this.state = state;
	}

	// --- Énergie ---------------------------------------------------------------------------------------------------------

	/** Recharge demandée en kW après les avaries. */
	public double demandKw() {
		asked = block.isWorking() ? cycle.demandKw(def().spec(), ModuleState.efficiency(block)) : 0;
		return asked;
	}

	/** Puissance réellement servie ce tick. Un second appel du même tick ne crédite rien. */
	public void supplied(double satisfaction) {
		long now = block.getLevel() == null ? 0 : block.getLevel().getGameTime();
		if (now == suppliedTick) {
			return;
		}
		suppliedTick = now;
		received = asked * Math.clamp(satisfaction, 0, 1);
		if (received > 0) {
			cycle.deliver(received);
			block.markChangedWithoutTicket();
		}
	}

	public double receivedKw() {
		return received;
	}

	/** Le profil Fuite interdit le départ pendant ce tick et le suivant. */
	public void forbid(long now) {
		forbidden = now;
	}

	public boolean forbidden(long now) {
		return forbidden != Long.MIN_VALUE && now - forbidden <= 1 && now >= forbidden;
	}

	public void reserve(long now) {
		reserved = now;
	}

	public boolean reserved(long now) {
		return reserved != Long.MIN_VALUE && now - reserved <= 1 && now >= reserved;
	}

	// --- Réglages au terminal --------------------------------------------------------------------------------------------

	public static List<ConfigField> fields() {
		java.util.ArrayList<ConfigField> fields = new java.util.ArrayList<>();
		for (int i = 0; i < GROUPS; i++) {
			fields.add(ConfigField.bool(FIELD_GROUPS + i, "gui.spacecraft_combat.group." + (i + 1)));
		}
		fields.add(ConfigField.bool(FIELD_SECONDARY, "gui.spacecraft_combat.secondary"));
		return fields;
	}

	public boolean configure(int field, ConfigValue value) {
		if (!(value instanceof ConfigValue.Bool bool)) {
			return false;
		}
		if (field == FIELD_SECONDARY) {
			setSecondary(bool.value());
			return true;
		}
		int group = field - FIELD_GROUPS;
		if (group < 0 || group >= GROUPS) {
			return false;
		}
		setGroups(bool.value() ? groups | 1 << group : groups & ~(1 << group));
		return true;
	}

	public @Nullable ConfigValue value(int field) {
		if (field == FIELD_SECONDARY) {
			return new ConfigValue.Bool(secondary);
		}
		int group = field - FIELD_GROUPS;
		return group < 0 || group >= GROUPS ? null : new ConfigValue.Bool((groups & 1 << group) != 0);
	}

	// --- Sauvegarde -------------------------------------------------------------------------------------------------------

	public void load(ValueInput input) {
		cycle.restore(Math.min(input.getDoubleOr(CHARGE, 0), def().spec().energyPerShotKj()), input.getIntOr(SERIES, 0),
			input.getLongOr(LAST, Long.MIN_VALUE));
		groups = input.getIntOr(MASK, 1 << defaultGroup(weaponId)) & (1 << GROUPS) - 1;
		secondary = input.getBooleanOr(SECONDARY, def().spec().powerKw() < SECONDARY_KW);
	}

	public void save(ValueOutput output) {
		output.putDouble(CHARGE, cycle.charge());
		if (cycle.lastShot() != Long.MIN_VALUE) {
			output.putInt(SERIES, cycle.seriesShots());
			output.putLong(LAST, cycle.lastShot());
		}
		output.putInt(MASK, groups);
		output.putBoolean(SECONDARY, secondary);
	}

	/** Un bloc démonté ne garde pas sa charge dans son objet. */
	public static void discard(ValueOutput output) {
		for (String key : List.of(CHARGE, SERIES, LAST, MASK, SECONDARY)) {
			output.discard(key);
		}
	}
}
