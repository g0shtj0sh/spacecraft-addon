package com.spacecraftcombat.mixin;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraftcombat.module.CombatModule;
import com.spacecraftcombat.module.ModuleState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Avaries et IEM : un module arrêté ne « travaille » plus, sans perdre son raccordement ni son contenu. */
@Mixin(SEBlockEntity.class)
abstract class SEBlockEntityMixin implements CombatModule {
	@Unique
	private final ModuleState combat$module = new ModuleState((SEBlockEntity) (Object) this);

	@Override
	public ModuleState combat$module() {
		return combat$module;
	}

	@Inject(method = "isWorking", at = @At("RETURN"), cancellable = true)
	private void combat$stopped(CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValueZ() && combat$module.stopped()) {
			info.setReturnValue(false);
		}
	}

	/** L'état d'avant est encore lisible : un bloc complet qui s'abîme garde son historique. */
	@Inject(method = "setBlockState", at = @At("HEAD"))
	private void combat$remember(BlockState state, CallbackInfo info) {
		combat$module.completed();
	}

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void combat$load(ValueInput input, CallbackInfo info) {
		combat$module.load(input);
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void combat$save(ValueOutput output, CallbackInfo info) {
		combat$module.save(output);
	}

	@Inject(method = "removeComponentsFromTag", at = @At("TAIL"))
	private void combat$discard(ValueOutput output, CallbackInfo info) {
		ModuleState.discard(output);
	}
}
