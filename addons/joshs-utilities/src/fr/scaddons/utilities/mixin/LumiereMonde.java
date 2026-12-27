package fr.scaddons.utilities.mixin;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import fr.scaddons.utilities.Lumieres;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
/** Le moteur de lumière connaît la case : nos machines y donnent leur lumière du moment, sans état de bloc en plus. */
@SuppressWarnings({"rawtypes", "unchecked"}) @Mixin(BlockLightEngine.class)
public abstract class LumiereMonde extends LightEngine {
    private LumiereMonde() { super(null, null); }
    @ModifyExpressionValue(method = "getEmission", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission()I"))
    private int ju$aspect(int n, @Local(argsOnly = true) long p, @Local(argsOnly = true) BlockState s) { return s.getBlock() instanceof Lumieres.Lumineux ? Lumieres.duMonde(chunkSource.getLevel(), s, p) : n; }
}
