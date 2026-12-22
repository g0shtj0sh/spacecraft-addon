package fr.scaddons.horizon.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.scaddons.horizon.client.HorsChunks;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * « Ne pas masquer » tant que la section manque : suivi par le tri de Sodium (dans shouldRender) et par Entity Culling.
 * Le cône de vue est revérifié dans LevelExtractorMixin.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @ModifyReturnValue(method = "affectedByCulling", at = @At("RETURN"))
    private boolean sc_horizon$horsChunks(boolean original, Entity entity) {
        return original && !HorsChunks.sansSection(entity);
    }
}
