package com.spacecraftcombat.mixin;

import com.spacecraft.combat.AbstractWeaponBlockEntity;
import com.spacecraft.combat.Shooter;
import com.spacecraft.combat.WeaponBlockEntity;
import com.spacecraft.combat.WeaponKind;
import com.spacecraft.combat.WeaponStatus;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.logic.config.ConfigField;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.control.FireControl;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.weapon.ArmState;
import com.spacecraftcombat.weapon.CombatArm;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gatling et lance-missiles fixes sous leur profil rééquilibré : même bloc, même stock, même recette, mais tir conduit par l'addon. Réglage
 * coupé, le bloc redevient celui de SpaceCraft.
 */
@Mixin(WeaponBlockEntity.class)
abstract class WeaponMixin extends AbstractWeaponBlockEntity implements CombatArm, PowerConsumer {
	@Unique
	private static final double combat$MUZZLE = 0.6;
	@Unique
	private static final ConfigSchema combat$SCHEMA = combat$schemaOf();
	@Unique
	private @Nullable WeaponCore combat$core;
	@Shadow
	private boolean continuous;
	@Shadow
	private boolean pendingOnce;

	private WeaponMixin(BlockEntityType<?> type, BlockPos pos, BlockState state, WeaponKind kind) {
		super(type, pos, state, kind);
	}

	@Shadow
	public abstract boolean triggerHeld();

	@Unique
	private static ConfigSchema combat$schemaOf() {
		List<ConfigField> fields = new ArrayList<>();
		fields.add(ConfigField.bool(WeaponBlockEntity.FIELD_CONTINUOUS, "gui.spacecraft.weapon.continuous"));
		fields.addAll(WeaponCore.fields());
		return new ConfigSchema(fields);
	}

	@Override
	public WeaponCore combat$core() {
		if (combat$core == null) {
			combat$core = new WeaponCore(this, kind() == WeaponKind.MISSILE ? "standard_missile" : "gatling");
		}
		return combat$core;
	}

	@Override
	public boolean combat$active() {
		return CombatConfig.options().rebalanceNativeWeapons();
	}

	@Override
	public int combat$rounds() {
		return availableRounds();
	}

	@Override
	public boolean combat$takeRound() {
		return consumeRound();
	}

	@Override
	public boolean combat$wants() {
		return continuous || pendingOnce || triggerHeld();
	}

	@Override
	public @Nullable ServerPlayer combat$pilot(GridContext context) {
		return triggerHeld() && context.ship().orElse(null) instanceof ShipEntity ship && ship.commander() instanceof ServerPlayer player ? player : null;
	}

	@Override
	public void combat$answered(boolean fired) {
		pendingOnce = false;
	}

	@Override
	public Shooter combat$shooter(GridContext context, @Nullable ServerPlayer player) {
		return shooter(context, player);
	}

	@Override
	public Vec3 combat$breech() {
		return center().add(combat$axis().scale(0.5));
	}

	@Override
	public Vec3 combat$muzzle() {
		return center().add(combat$axis().scale(combat$MUZZLE));
	}

	@Override
	public Vec3 combat$axis() {
		return facing().getUnitVec3();
	}

	/** Un seul conducteur de tir : le tir natif s'efface tant que le profil de l'addon est actif. */
	@Inject(method = "fireTick", at = @At("HEAD"), cancellable = true)
	private void combat$fireTick(ServerLevel level, GridContext context, boolean active, CallbackInfoReturnable<Boolean> info) {
		if (combat$active()) {
			info.setReturnValue(false);
		}
	}

	@Inject(method = "serverTick", at = @At("TAIL"))
	private void combat$tick(GridContext context, CallbackInfo info) {
		if (combat$active() && isWorking()) {
			ArmState state = combat$core().state();
			status = state == ArmState.DISABLED ? WeaponStatus.DISABLED : availableRounds() <= 0 ? WeaponStatus.NO_AMMO
				: combat$wants() ? WeaponStatus.FIRING : WeaponStatus.READY;
			FireControl.report(this);
		}
	}

	// --- Énergie ---------------------------------------------------------------------------------------------------------------

	@Override
	public PowerPriority priority() {
		return PowerPriority.UTILITY;
	}

	@Override
	public double demand() {
		return combat$active() ? combat$core().demandKw() / 1000 : 0;
	}

	@Override
	public double maxDemand() {
		return combat$active() ? combat$core().def().spec().powerKw() / 1000 : 0;
	}

	@Override
	public void onPowerSupplied(double satisfaction) {
		if (combat$active()) {
			combat$core().supplied(satisfaction);
		}
	}

	// --- Terminal ----------------------------------------------------------------------------------------------------------------

	@Override
	public Status statusDetail() {
		if (!combat$active()) {
			return super.statusDetail();
		}
		ArmState state = isWorking() ? combat$core().state() : ArmState.OFFLINE;
		return new Status(state.key(), Integer.toString(availableRounds()), state.bad());
	}

	@Inject(method = "schema", at = @At("HEAD"), cancellable = true)
	private void combat$schema(CallbackInfoReturnable<ConfigSchema> info) {
		if (combat$active()) {
			info.setReturnValue(combat$SCHEMA);
		}
	}

	@Inject(method = "configure", at = @At("HEAD"), cancellable = true)
	private void combat$configure(ServerPlayer player, int field, ConfigValue value, CallbackInfoReturnable<Boolean> info) {
		if (combat$active() && field >= WeaponCore.FIELD_GROUPS) {
			info.setReturnValue(combat$core().configure(field, value));
		}
	}

	@Inject(method = "configValue", at = @At("HEAD"), cancellable = true)
	private void combat$configValue(int field, CallbackInfoReturnable<ConfigValue> info) {
		if (combat$active() && field >= WeaponCore.FIELD_GROUPS) {
			info.setReturnValue(combat$core().value(field));
		}
	}

	// --- Sauvegarde ----------------------------------------------------------------------------------------------------------------

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void combat$load(ValueInput input, CallbackInfo info) {
		combat$core().load(input);
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void combat$save(ValueOutput output, CallbackInfo info) {
		combat$core().save(output);
	}

	@Override
	public void removeComponentsFromTag(ValueOutput output) {
		super.removeComponentsFromTag(output);
		WeaponCore.discard(output);
	}
}
