package fr.scaddons.socle.mixin;

import fr.scaddons.socle.Alias;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.MappedRegistry;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Voir Alias.traduire. « remap » est ajoutée par Fabric (fabric-registry-sync) : passer après lui, et s'en passer si elle change. */
@Mixin(value = MappedRegistry.class, priority = 1500)
public abstract class MappedRegistryMixin {
    @Dynamic
    @ModifyVariable(method = "remap", at = @At("HEAD"), argsOnly = true, remap = false, require = 0)
    private Object2IntMap<Identifier> socle$alias(Object2IntMap<Identifier> recus) {
        return Alias.traduire(recus);
    }
}
