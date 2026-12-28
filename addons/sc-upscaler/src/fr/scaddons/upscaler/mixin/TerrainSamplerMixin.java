package fr.scaddons.upscaler.mixin;

import com.mojang.blaze3d.textures.GpuSampler;
import fr.scaddons.upscaler.moteur.PurescaleTerrainLod;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ChunkSectionsToRender.class, priority = 900)
public abstract class TerrainSamplerMixin {
   @ModifyVariable(method = "renderGroup", at = @At("HEAD"), argsOnly = true)
   private GpuSampler sc_upscaler$terrainLod(GpuSampler sampler) {
      return PurescaleTerrainLod.forTerrain(sampler);
   }
}
