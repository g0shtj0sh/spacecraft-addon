package fr.scaddons.horizon.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import fr.scaddons.horizon.client.HorsChunks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lève la condition « section compilée » pour les vaisseaux et leur équipage ; le cône de vue reste vérifié. */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    @WrapOperation(method = "isEntityVisible", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiledAndVisible(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean sc_horizon$horsChunks(LevelRenderer r, BlockPos pos, Operation<Boolean> original,
                                          @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) Frustum frustum) {
        if (!HorsChunks.sansSection(entity)) return original.call(r, pos);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !entity.hasIndirectPassenger(mc.player)) {
            var rendu = mc.getEntityRenderDispatcher().getRenderer(entity);
            var boite = ((BoiteAccessor) rendu).sc_horizon$boite(entity).inflate(0.5);
            if (!frustum.isVisible(boite)) return false;
        }
        HorsChunks.gardees++;
        return true;
    }
}
