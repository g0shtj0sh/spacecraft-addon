package com.spacecraftcombat.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.combat.Shooter;
import com.spacecraft.grid.construction.ComponentSource;
import com.spacecraft.grid.construction.ConstructionRules;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.ItemSink;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.module.ModuleState;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un module embarqué déjà achevé reste « endommagé », donc raccordé et utilisable, au-dessus de 10 % de ses PV. */
@Mixin(ConstructionService.class)
abstract class ConstructionServiceMixin {
	@WrapOperation(method = "write", at = @At(value = "INVOKE",
		target = "Lcom/spacecraft/grid/construction/ConstructionRules;stage(Lcom/spacecraft/core/definition/ConstructionDefinition;Lcom/spacecraft/grid/construction/ConstructionState;Z)Lcom/spacecraft/grid/construction/BuildStage;"))
	private static BuildStage combat$keepDamaged(ConstructionDefinition def, ConstructionState next, boolean damaged, Operation<BuildStage> original,
		@Local(argsOnly = true) GridContext context, @Local(argsOnly = true) BlockPos pos) {
		BuildStage stage = original.call(def, next, damaged);
		if (stage == BuildStage.COMPLETE || !(context.getBlockEntity(pos) instanceof SEBlockEntity block)) {
			return stage;
		}
		ModuleState module = ModuleState.of(block);
		if (ModuleState.isGrinding() || !module.damageRules()
			|| next.integrity() <= def.maxIntegrity() * CombatConfig.catalog().offlineFraction()) {
			return stage;
		}
		return BuildStage.DAMAGED;
	}

	/** Un démontage volontaire n'ouvre jamais le régime des avaries : il efface l'historique d'achèvement. */
	@WrapMethod(method = "grind(Lcom/spacecraft/grid/GridContext;Lnet/minecraft/core/BlockPos;Lcom/spacecraft/grid/construction/ComponentSource;FLcom/spacecraft/grid/construction/ItemSink;Lcom/spacecraft/combat/Shooter;)Lcom/spacecraft/grid/construction/ConstructionRules$GrindResult;")
	private static ConstructionRules.GrindResult combat$grind(GridContext context, BlockPos pos, ComponentSource source, float amount, ItemSink contents,
		Shooter responsible, Operation<ConstructionRules.GrindResult> original) {
		BlockPos owner = MultiCellBlock.owner(context, pos);
		ModuleState.beginGrind();
		try {
			return original.call(context, pos, source, amount, contents, responsible);
		} finally {
			ModuleState.endGrind();
			if (context.getBlockEntity(owner) instanceof SEBlockEntity block && !BuildStage.isComplete(block.getBlockState())) {
				ModuleState.of(block).forgetCompletion();
			}
		}
	}
}
