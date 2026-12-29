package com.spacecraftcombat.defense;

import com.spacecraft.combat.Shooter;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraftcombat.content.AmmoSlot;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.content.WeaponBody;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.module.ModuleState;
import com.spacecraftcombat.net.CombatEffects;
import com.spacecraftcombat.sim.InterceptorCycle;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Tourelle anti-IEM : elle ne vise que les impulsions du canon EMP et ne blesse rien. */
public final class AntiEmpBlockEntity extends AmmoSlot implements PowerConsumer, Configurable, StatusDetail {
	public static final int OFF = 0;
	public static final int ECONOMY = 1;
	public static final int FULL = 2;
	private static final int FIELD_MODE = 16;
	private static final double PIVOT_Y = 17.6;
	private static final double MUZZLE = 15.9 / 16;
	private static final double POWERED = 0.99;
	private static final ConfigSchema SCHEMA = ConfigSchema.of(ConfigField.choice(FIELD_MODE, "gui.spacecraft_combat.anti_emp.mode",
		List.of("gui.spacecraft_combat.anti_emp.off", "gui.spacecraft_combat.anti_emp.economy", "gui.spacecraft_combat.anti_emp.full")));

	private int mode = CombatConfig.catalog().antiEmp().defaultMode();
	private double charge;
	private final InterceptorCycle cycle = new InterceptorCycle();
	private double asked;
	private double satisfaction;
	private long suppliedTick = Long.MIN_VALUE / 4;
	private Vec3 aim;
	private Vec3 sent;
	private @Nullable Shooter shooter;
	private long shooterTick;

	public AntiEmpBlockEntity(BlockPos pos, BlockState state) {
		super(CombatContent.antiEmpType, pos, state, CombatContent.antiEmpAmmo());
		aim = WeaponBody.axis(state);
		sent = aim;
	}

	private static Catalog.AntiEmp rules() {
		return CombatConfig.catalog().antiEmp();
	}

	@Override
	public void serverTick(GridContext context) {
		refill(context);
		FireControl.report(this);
	}

	// --- État -----------------------------------------------------------------------------------------------------------------------------

	public int mode() {
		return mode;
	}

	public void setMode(int mode) {
		if (mode >= OFF && mode <= FULL) {
			this.mode = mode;
			setChanged();
		}
	}

	public double charge() {
		return charge;
	}

	public InterceptorCycle cycle() {
		return cycle;
	}

	private boolean powered() {
		return level != null && satisfaction >= POWERED && level.getGameTime() - suppliedTick <= 1;
	}

	private boolean charged() {
		return charge + 1e-6 >= rules().shotKj();
	}

	/** Peut lancer à ce tick. */
	boolean ready(long now) {
		return mode != OFF && isWorking() && CombatConfig.catalog().features().pointDefense() && charged() && rounds() > 0 && powered()
			&& cycle.ready(now, rules().minIntervalTicks(), rules().magazine(), rules().reloadTicks());
	}

	Vec3 pivot() {
		return WeaponBody.grid(WeaponBody.Shape.SMALL, getBlockState(), gridPos(), 0, PIVOT_Y, 0);
	}

	/** Départ de l'intercepteur pour cette direction de grille. */
	Vec3 muzzle(Vec3 direction) {
		return pivot().add(direction.scale(MUZZLE));
	}

	Vec3 axis() {
		return WeaponBody.axis(getBlockState());
	}

	boolean inCone(Vec3 direction) {
		return direction.dot(axis()) >= Math.cos(Math.toRadians(rules().coneHalfDegrees())) - 1e-6;
	}

	/** Tourne vers cette direction à vitesse bornée. Vrai si la tête y est arrivée. */
	boolean turn(Vec3 direction) {
		double angle = Math.acos(Math.clamp(aim.dot(direction), -1, 1));
		double step = Math.toRadians(rules().degreesPerSecond() / 20) * ModuleState.efficiency(this);
		if (angle <= step + 1e-6) {
			aim = direction;
			return true;
		}
		Vec3 side = direction.subtract(aim.scale(aim.dot(direction)));
		side = side.lengthSqr() < 1e-12 ? Math.abs(aim.y) < 0.9 ? new Vec3(0, 1, 0).cross(aim).normalize() : new Vec3(1, 0, 0) : side.normalize();
		aim = aim.scale(Math.cos(step)).add(side.scale(Math.sin(step))).normalize();
		return false;
	}

	/** Débite un départ : une cartouche et l'énergie d'un tir. */
	boolean spend(long now) {
		if (!takeRound()) {
			return false;
		}
		charge = Math.max(0, charge - rules().shotKj());
		cycle.shoot(now, rules().magazine());
		setChanged();
		return true;
	}

	/** Envoie l'orientation de la tête quand elle a changé. */
	void syncAim(ServerLevel level) {
		if (aim.distanceToSqr(sent) > 1e-6) {
			sent = aim;
			CombatEffects.aim(level, this, aim);
		}
	}

	Shooter shooter(GridContext context) {
		long now = context.level().getGameTime();
		if (shooter == null || now - shooterTick >= Shooter.CLAIM_CACHE_TICKS || now < shooterTick) {
			shooter = Shooter.of(context, this, null);
			shooterTick = now;
		}
		return shooter;
	}

	// --- Énergie : veille ou recharge, jamais les deux ---------------------------------------------------------------------------------------

	@Override
	public PowerPriority priority() {
		return PowerPriority.DEFENSE;
	}

	@Override
	public double demand() {
		asked = !isWorking() || mode == OFF ? 0 : charged() ? rules().idleKw() : rules().rechargeKw() * ModuleState.efficiency(this);
		return asked / 1000;
	}

	@Override
	public double maxDemand() {
		return rules().rechargeKw() / 1000;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		long now = level == null ? 0 : level.getGameTime();
		if (now == suppliedTick) {
			return;
		}
		suppliedTick = now;
		this.satisfaction = charged() ? satisfaction : satisfaction > 0 ? 1 : 0;
		if (!charged() && asked > 0) {
			charge = Math.min(rules().shotKj(), charge + asked * Math.clamp(satisfaction, 0, 1) / 20);
			markChangedWithoutTicket();
		}
	}

	// --- Terminal ------------------------------------------------------------------------------------------------------------------------------

	@Override
	public Status statusDetail() {
		long now = level == null ? 0 : level.getGameTime();
		String key = ModuleState.of(this).empDisabled() ? "emp" : !isWorking() ? "offline" : mode == OFF ? "standby" : rounds() == 0 ? "no_ammo"
			: !charged() ? "charging" : !powered() ? "unpowered" : ready(now) ? "active" : "reload";
		return new Status("gui.spacecraft_combat.device." + key, "", List.of("emp", "offline", "no_ammo", "unpowered").contains(key));
	}

	@Override
	public CompoundTag screenState() {
		return CombatWeaponBlockEntity.screen(statusDetail());
	}

	@Override
	public ConfigSchema schema() {
		return SCHEMA;
	}

	@Override
	public boolean configure(ServerPlayer player, int field, ConfigValue value) {
		if (field != FIELD_MODE || !(value instanceof ConfigValue.Num num)) {
			return false;
		}
		setMode((int) Math.round(num.value()));
		return true;
	}

	@Override
	public @Nullable ConfigValue configValue(int field) {
		return field == FIELD_MODE ? new ConfigValue.Num(mode) : null;
	}

	// --- Sauvegarde ------------------------------------------------------------------------------------------------------------------------------

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		mode = Math.clamp(input.getIntOr("mode", rules().defaultMode()), OFF, FULL);
		charge = Math.clamp(input.getDoubleOr("combat_charge", 0), 0, rules().shotKj());
		cycle.restore(input.getLongOr("combat_last_shot", Long.MIN_VALUE), input.getIntOr("combat_series", 0));
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("mode", mode);
		output.putDouble("combat_charge", charge);
		if (cycle.lastShot() != Long.MIN_VALUE) {
			output.putLong("combat_last_shot", cycle.lastShot());
			output.putInt("combat_series", cycle.fired());
		}
	}

	@Override
	public void removeComponentsFromTag(ValueOutput output) {
		super.removeComponentsFromTag(output);
		for (String key : List.of("combat_charge", "combat_last_shot", "combat_series")) {
			output.discard(key);
		}
	}
}
