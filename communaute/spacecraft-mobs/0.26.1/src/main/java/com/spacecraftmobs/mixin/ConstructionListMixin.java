package com.spacecraftmobs.mixin;

import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import com.spacecraftmobs.Olivine;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ajoute l'établi d'arme et l'inhibiteur à l'outil de construction. Le premier composant pose le cadre, le dernier rend le bloc utilisable. */
@Mixin(ConstructionDefinitions.class)
abstract class ConstructionListMixin {
	@Shadow
	private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float seconds) {
		throw new AssertionError();
	}

	@Inject(method = "declare", at = @At("TAIL"), require = 1)
	private static void spacecraftMobs$blocks(CallbackInfo info) {
		define(Olivine.WEAPON_BENCH, ConstructionDefinitions.Category.WEAPONS, 12)
				.with(ModItems.STEEL_PLATE, 4).with(ModItems.CONSTRUCTION_COMPONENT, 2).with(ModItems.MOTOR, 1)
				.with(Olivine.RAW, 1).with(ModItems.COMPUTER, 1).with(ModItems.DISPLAY, 1).facings(ConstructionDefinition.HORIZONTAL_FACINGS);
		define(Olivine.INHIBITOR, ConstructionDefinitions.Category.UTILITY, 20)
				.with(ModItems.STEEL_PLATE, 8).with(BuiltInRegistries.ITEM.getValue(Identifier.parse("spacecraft:platinum_ingot")), 2).with(ModItems.SUPERCONDUCTOR, 4)
				.with(ModItems.COMPUTER, 2).with(Olivine.RAW, 12).with(Olivine.LENS, 1);
	}
}
