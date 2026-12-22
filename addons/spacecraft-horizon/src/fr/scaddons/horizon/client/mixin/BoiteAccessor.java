package fr.scaddons.horizon.client.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntityRenderer.class)
public interface BoiteAccessor {
    @Invoker("getBoundingBoxForCulling")
    AABB sc_horizon$boite(Entity entity);
}
