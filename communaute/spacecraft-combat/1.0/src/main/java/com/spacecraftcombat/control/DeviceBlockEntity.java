package com.spacecraftcombat.control;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraftcombat.content.CombatBlock;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.CombatOptions;
import com.spacecraftcombat.module.ModuleState;
import com.spacecraftcombat.sim.LoadShedder;
import com.spacecraftcombat.sim.ReserveLatch;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Distributeur, relais de délestage ou ordinateur de ciblage. Les consignes sont sauvegardées sur le bloc. */
public final class DeviceBlockEntity extends SEBlockEntity implements PowerConsumer, Configurable, StatusDetail {
	public static final int CUSTOM = CombatOptions.PROFILES.size();
	public static final int FLEE = CombatOptions.PROFILES.indexOf("flee");
	/** Ordres possibles des trois familles délestables : industrie 0, armes secondaires 1, armes principales 2. */
	public static final int[][] ORDERS = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}};
	private static final int FIELD_PROFILE = 16;
	private static final int FIELD_WEIGHT = 17;
	private static final int FIELD_RESERVE = 22;
	private static final int FIELD_VITAL = 23;
	private static final int FIELD_ORDER = 24;
	private static final int FIELD_SHED = 25;
	private static final double DISTRIBUTOR_KW = 10;
	private static final double POWERED = 0.99;

	private final String id;
	private int profile;
	private final double[] weights = {30, 25, 30, 10, 5};
	private int reserve = CombatConfig.catalog().reserve().defaultPercent();
	private double vital = 100;
	private int order;
	private boolean shedding = true;
	private boolean selected;
	private double satisfaction;
	private long suppliedTick = Long.MIN_VALUE / 4;
	/** Verrou de la réserve et plafonds du relais ; les plafonds ne sont jamais sauvegardés. */
	public final ReserveLatch latch = new ReserveLatch();
	public final LoadShedder shedder = new LoadShedder();

	public DeviceBlockEntity(BlockPos pos, BlockState state) {
		super(CombatContent.deviceType, pos, state);
		this.id = ((CombatBlock) state.getBlock()).id();
	}

	@Override
	public void serverTick(GridContext context) {
		FireControl.report(this);
	}

	public boolean isDistributor() {
		return id.equals(CombatContent.DISTRIBUTOR);
	}

	public boolean isRelay() {
		return id.equals(CombatContent.RELAY);
	}

	public Catalog.@Nullable Computer computer() {
		return CombatConfig.catalog().targeting().byId(id);
	}

	void select(boolean selected) {
		this.selected = selected;
	}

	/** En état, allumé et servi au dernier calcul du réseau : seule condition pour commander quoi que ce soit. */
	public boolean isPowered() {
		return level != null && isWorking() && satisfaction >= POWERED && level.getGameTime() - suppliedTick <= 1 && level.getGameTime() >= suppliedTick;
	}

	public double efficiency() {
		return ModuleState.efficiency(this);
	}

	// --- Énergie ------------------------------------------------------------------------------------------------------------------

	@Override
	public PowerPriority priority() {
		return computer() == null ? PowerPriority.LIFE_SUPPORT : PowerPriority.UTILITY;
	}

	@Override
	public double demand() {
		if (!isWorking()) {
			return 0;
		}
		Catalog.Computer model = computer();
		if (model != null) {
			return selected ? model.activeKw() / 1000 : 0;
		}
		return isRelay() && !shedding ? 0 : maxDemand();
	}

	@Override
	public double maxDemand() {
		Catalog.Computer model = computer();
		return (model != null ? model.activeKw() : isRelay() ? CombatConfig.catalog().relay().activeKw() : DISTRIBUTOR_KW) / 1000;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		this.satisfaction = satisfaction;
		suppliedTick = level == null ? Long.MIN_VALUE / 4 : level.getGameTime();
	}

	// --- Consignes ------------------------------------------------------------------------------------------------------------------

	public int profile() {
		return profile;
	}

	public void setProfile(int profile) {
		if (profile >= 0 && profile <= CUSTOM) {
			this.profile = profile;
			setChanged();
		}
	}

	/** Poids des cinq catégories du profil en service. */
	public double[] weights() {
		return profile == CUSTOM ? weights.clone() : CombatConfig.options().profiles().get(profile).clone();
	}

	/** Refuse une valeur négative, non finie, ou un profil entièrement nul. Depuis un profil fixe, part de ses valeurs et passe en Perso. */
	public boolean setWeight(int category, double weight) {
		if (category < 0 || category >= weights.length || !Double.isFinite(weight) || weight < 0 || weight > 100) {
			return false;
		}
		double[] base = weights();
		double sum = weight;
		for (int i = 0; i < base.length; i++) {
			sum += i == category ? 0 : base[i];
		}
		if (sum <= 0) {
			return false;
		}
		System.arraycopy(base, 0, weights, 0, weights.length);
		weights[category] = weight;
		profile = CUSTOM;
		setChanged();
		return true;
	}

	/** Seuil en pourcentage ; un changement explicite recalcule le verrou au prochain tick, sans mémoire. */
	public int reserve() {
		return reserve;
	}

	public void setReserve(int percent) {
		if (CombatConfig.catalog().reserve().presets().contains(percent) && percent != reserve) {
			reserve = percent;
			latch.restore(false);
			setChanged();
		}
	}

	public double vital() {
		return vital / 100;
	}

	public boolean shedding() {
		return shedding;
	}

	public void setShedding(boolean shedding) {
		this.shedding = shedding;
		if (!shedding) {
			shedder.clear();
		}
		setChanged();
	}

	/** Familles, de la première sacrifiée à la dernière. */
	public int[] order() {
		return ORDERS[order].clone();
	}

	public int orderIndex() {
		return order;
	}

	public void setOrder(int order) {
		if (order >= 0 && order < ORDERS.length && order != this.order) {
			this.order = order;
			shedder.clear();
			setChanged();
		}
	}

	/** Copie les consignes de l'exemplaire en service, pour qu'un secours reprenne la même réserve et le même profil. */
	public void follow(DeviceBlockEntity leader) {
		if (profile != leader.profile || reserve != leader.reserve || order != leader.order || shedding != leader.shedding || vital != leader.vital
			|| !java.util.Arrays.equals(weights, leader.weights) || latch.suspended() != leader.latch.suspended()) {
			profile = leader.profile;
			reserve = leader.reserve;
			order = leader.order;
			shedding = leader.shedding;
			vital = leader.vital;
			System.arraycopy(leader.weights, 0, weights, 0, weights.length);
			latch.restore(leader.latch.suspended());
			setChanged();
		}
	}

	// --- Terminal ----------------------------------------------------------------------------------------------------------------------

	@Override
	public ConfigSchema schema() {
		List<ConfigField> fields = new ArrayList<>();
		if (isDistributor()) {
			List<String> profiles = new ArrayList<>();
			for (String name : CombatOptions.PROFILES) {
				profiles.add("gui.spacecraft_combat.profile." + name);
			}
			profiles.add("gui.spacecraft_combat.profile.custom");
			fields.add(ConfigField.choice(FIELD_PROFILE, "gui.spacecraft_combat.profile", profiles));
			for (int i = 0; i < weights.length; i++) {
				fields.add(ConfigField.number(FIELD_WEIGHT + i, "gui.spacecraft_combat.category." + CombatOptions.CATEGORIES.get(i), 0, 100, 1, 5));
			}
			fields.add(ConfigField.choice(FIELD_RESERVE, "gui.spacecraft_combat.reserve",
				CombatConfig.catalog().reserve().presets().stream().map(percent -> "gui.spacecraft_combat.reserve." + percent).toList()));
			fields.add(ConfigField.number(FIELD_VITAL, "gui.spacecraft_combat.vital", 0, 100, 5, 10));
		} else if (isRelay()) {
			fields.add(ConfigField.bool(FIELD_SHED, "gui.spacecraft_combat.shedding"));
			List<String> orders = new ArrayList<>();
			for (int i = 0; i < ORDERS.length; i++) {
				orders.add("gui.spacecraft_combat.shed_order.short." + i);
			}
			fields.add(ConfigField.choice(FIELD_ORDER, "gui.spacecraft_combat.shed_order", orders));
		}
		return new ConfigSchema(fields);
	}

	@Override
	public boolean configure(ServerPlayer player, int field, ConfigValue value) {
		if (value instanceof ConfigValue.Bool bool && field == FIELD_SHED && isRelay()) {
			setShedding(bool.value());
			return true;
		}
		if (!(value instanceof ConfigValue.Num num)) {
			return false;
		}
		int integer = (int) Math.round(num.value());
		if (isRelay() && field == FIELD_ORDER) {
			setOrder(integer);
			return true;
		}
		if (!isDistributor()) {
			return false;
		}
		if (field == FIELD_PROFILE) {
			setProfile(integer);
			return true;
		}
		if (field == FIELD_RESERVE) {
			List<Integer> presets = CombatConfig.catalog().reserve().presets();
			if (integer < 0 || integer >= presets.size()) {
				return false;
			}
			setReserve(presets.get(integer));
			return true;
		}
		if (field == FIELD_VITAL) {
			vital = Math.clamp(num.value(), 0, 100);
			setChanged();
			return true;
		}
		return setWeight(field - FIELD_WEIGHT, num.value());
	}

	@Override
	public @Nullable ConfigValue configValue(int field) {
		return switch (field) {
			case FIELD_PROFILE -> new ConfigValue.Num(profile);
			case FIELD_RESERVE -> new ConfigValue.Num(Math.max(0, CombatConfig.catalog().reserve().presets().indexOf(reserve)));
			case FIELD_VITAL -> new ConfigValue.Num(vital);
			case FIELD_ORDER -> new ConfigValue.Num(order);
			case FIELD_SHED -> new ConfigValue.Bool(shedding);
			default -> field >= FIELD_WEIGHT && field < FIELD_WEIGHT + weights.length ? new ConfigValue.Num(weights()[field - FIELD_WEIGHT]) : null;
		};
	}

	@Override
	public Status statusDetail() {
		String key = ModuleState.of(this).empDisabled() ? "emp" : !isWorking() ? "offline" : isPowered() ? "active"
			: computer() != null && !selected ? "standby" : isRelay() && !shedding ? "standby" : "unpowered";
		return new Status("gui.spacecraft_combat.device." + key, "", key.equals("emp") || key.equals("offline") || key.equals("unpowered"));
	}

	@Override
	public CompoundTag screenState() {
		return CombatWeaponBlockEntity.screen(statusDetail());
	}

	// --- Sauvegarde ----------------------------------------------------------------------------------------------------------------------

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		profile = Math.clamp(input.getIntOr("profile", 0), 0, CUSTOM);
		reserve = input.getIntOr("reserve", CombatConfig.catalog().reserve().defaultPercent());
		vital = Math.clamp(input.getDoubleOr("vital", 100), 0, 100);
		order = Math.clamp(input.getIntOr("order", 0), 0, ORDERS.length - 1);
		shedding = input.getBooleanOr("shedding", true);
		latch.restore(input.getBooleanOr("suspended", false));
		double sum = 0;
		double[] read = new double[weights.length];
		for (int i = 0; i < read.length; i++) {
			read[i] = Math.clamp(input.getDoubleOr("weight" + i, weights[i]), 0, 100);
			sum += read[i];
		}
		if (sum > 0) {
			System.arraycopy(read, 0, weights, 0, read.length);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (isDistributor()) {
			output.putInt("profile", profile);
			output.putInt("reserve", reserve);
			output.putDouble("vital", vital);
			output.putBoolean("suspended", latch.suspended());
			for (int i = 0; i < weights.length; i++) {
				output.putDouble("weight" + i, weights[i]);
			}
		} else if (isRelay()) {
			output.putInt("order", order);
			output.putBoolean("shedding", shedding);
		}
	}
}
