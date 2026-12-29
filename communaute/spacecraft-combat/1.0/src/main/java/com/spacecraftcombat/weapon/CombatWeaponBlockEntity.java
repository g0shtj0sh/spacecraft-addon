package com.spacecraftcombat.weapon;

import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.WeaponSettings;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.logic.ActionGate;
import com.spacecraft.logic.Equippable;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.content.AmmoSlot;
import com.spacecraftcombat.content.CombatBlock;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.content.WeaponBody;
import com.spacecraftcombat.control.FireControl;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Arme fixe de l'addon. */
public final class CombatWeaponBlockEntity extends AmmoSlot implements CombatArm, PowerConsumer, Configurable, StatusDetail, Equippable, ActionGate {
	private static final int FIELD_CONTINUOUS = ConfigSchema.FIRST_BLOCK_FIELD;
	private static final String CONTINUOUS = "continuous";
	private static final int TRIGGER_TICKS = 2;
	private static final ConfigSchema SCHEMA = schemaOf();

	private final WeaponBody body;
	private final WeaponCore core;
	private boolean continuous;
	private boolean once;
	private long trigger = Long.MIN_VALUE;
	private @Nullable Shooter shooter;
	private long shooterTick;
	private @Nullable UUID shooterPlayer;

	public CombatWeaponBlockEntity(BlockPos pos, BlockState state) {
		this(pos, state, ((CombatBlock) state.getBlock()).id());
	}

	private CombatWeaponBlockEntity(BlockPos pos, BlockState state, String id) {
		super(CombatContent.weaponType, pos, state, CombatContent.ammo(id));
		this.body = WeaponBody.of(id);
		this.core = new WeaponCore(this, id);
	}

	private static ConfigSchema schemaOf() {
		List<ConfigField> fields = new ArrayList<>();
		fields.add(ConfigField.bool(FIELD_CONTINUOUS, "gui.spacecraft.weapon.continuous"));
		fields.addAll(WeaponCore.fields());
		return new ConfigSchema(fields);
	}

	@Override
	public void serverTick(GridContext context) {
		refill(context);
		FireControl.report(this);
	}

	// --- Commandes ------------------------------------------------------------------------------------------------------

	public boolean isContinuous() {
		return continuous;
	}

	public boolean setContinuous(boolean continuous) {
		if (this.continuous == continuous) {
			return false;
		}
		this.continuous = continuous;
		setChanged();
		return true;
	}

	public boolean shootOnce() {
		if (!isWorking()) {
			return false;
		}
		once = true;
		return true;
	}

	@Override
	public void setTriggerHeld(boolean held) {
		trigger = held && level != null ? level.getGameTime() : Long.MIN_VALUE;
	}

	private boolean triggerHeld() {
		return level != null && trigger != Long.MIN_VALUE && level.getGameTime() >= trigger && level.getGameTime() - trigger <= TRIGGER_TICKS;
	}

	@Override
	public boolean refuses(String action) {
		boolean fires = action.equals("shoot_on") || action.equals("shoot_once") || action.equals("shoot_toggle") && !continuous;
		return fires && level != null && level.getServer() != null && !WeaponSettings.active(level.getServer());
	}

	// --- Arme --------------------------------------------------------------------------------------------------------------

	@Override
	public WeaponCore combat$core() {
		return core;
	}

	@Override
	public boolean combat$active() {
		return true;
	}

	@Override
	public int combat$rounds() {
		return rounds();
	}

	@Override
	public boolean combat$takeRound() {
		return takeRound();
	}

	@Override
	public boolean combat$wants() {
		return continuous || once || triggerHeld();
	}

	@Override
	public @Nullable ServerPlayer combat$pilot(GridContext context) {
		return triggerHeld() && context.ship().orElse(null) instanceof ShipEntity ship && ship.commander() instanceof ServerPlayer player ? player : null;
	}

	@Override
	public void combat$answered(boolean fired) {
		once = false;
	}

	@Override
	public Shooter combat$shooter(GridContext context, @Nullable ServerPlayer player) {
		long now = context.level().getGameTime();
		UUID id = player == null ? null : player.getUUID();
		if (shooter == null || now - shooterTick >= Shooter.CLAIM_CACHE_TICKS || now < shooterTick || !Objects.equals(id, shooterPlayer)) {
			shooter = Shooter.of(context, this, player);
			shooterTick = now;
			shooterPlayer = id;
		}
		return shooter;
	}

	@Override
	public Vec3 combat$breech() {
		return body.breech(getBlockState(), gridPos());
	}

	@Override
	public Vec3 combat$muzzle() {
		return body.muzzle(getBlockState(), gridPos());
	}

	@Override
	public Vec3 combat$axis() {
		return WeaponBody.axis(getBlockState());
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		shooter = null;
	}

	// --- Énergie ------------------------------------------------------------------------------------------------------------

	@Override
	public PowerPriority priority() {
		return PowerPriority.UTILITY;
	}

	@Override
	public double demand() {
		return core.demandKw() / 1000;
	}

	@Override
	public double maxDemand() {
		return core.def().spec().powerKw() / 1000;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		core.supplied(satisfaction);
	}

	// --- Terminal ------------------------------------------------------------------------------------------------------------

	@Override
	public Status statusDetail() {
		ArmState state = core.state();
		return new Status(state.key(), rounds() < 0 ? Math.round(100 * Math.min(1, core.cycle().charge() / core.def().spec().energyPerShotKj())) + " %"
			: Integer.toString(rounds()), state.bad());
	}

	@Override
	public CompoundTag screenState() {
		return screen(statusDetail());
	}

	public static CompoundTag screen(Status status) {
		CompoundTag tag = new CompoundTag();
		tag.putString(BlockConfigService.STATUS, status.key());
		tag.putString(BlockConfigService.STATUS_ARG, status.argument());
		tag.putBoolean(BlockConfigService.STATUS_BAD, status.bad());
		return tag;
	}

	@Override
	public ConfigSchema schema() {
		return SCHEMA;
	}

	@Override
	public boolean configure(ServerPlayer player, int field, ConfigValue value) {
		if (field == FIELD_CONTINUOUS && value instanceof ConfigValue.Bool bool) {
			setContinuous(bool.value());
			return true;
		}
		return core.configure(field, value);
	}

	@Override
	public @Nullable ConfigValue configValue(int field) {
		return field == FIELD_CONTINUOUS ? new ConfigValue.Bool(continuous) : core.value(field);
	}

	// --- Sauvegarde ------------------------------------------------------------------------------------------------------------

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		continuous = input.getBooleanOr(CONTINUOUS, false);
		core.load(input);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (continuous) {
			output.putBoolean(CONTINUOUS, true);
		}
		core.save(output);
	}

	@Override
	public void removeComponentsFromTag(ValueOutput output) {
		super.removeComponentsFromTag(output);
		WeaponCore.discard(output);
	}
}
