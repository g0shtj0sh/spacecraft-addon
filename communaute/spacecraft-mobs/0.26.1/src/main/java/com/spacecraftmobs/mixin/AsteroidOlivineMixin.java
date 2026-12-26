package com.spacecraftmobs.mixin;

import com.spacecraft.space.AsteroidChunkGenerator;
import com.spacecraftmobs.compat.Nests;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SpaceCraft ne décore pas ses astéroïdes : l'étape, vide chez lui, sert à poser l'olivine et ses gardiens. */
@Mixin(AsteroidChunkGenerator.class)
abstract class AsteroidOlivineMixin {
	@Inject(method = "applyBiomeDecoration", at = @At("HEAD"), require = 0)
	private void spacecraftMobs$olivine(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo info) {
		Nests.decorate((AsteroidChunkGenerator)(Object)this, level, chunk);
	}
}
