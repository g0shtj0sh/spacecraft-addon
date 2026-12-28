package fr.spacedeco.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.spacecraft.paint.Paint;
import com.spacecraft.paint.PaintFinish;
import com.spacecraft.paint.Paintable;
import fr.spacedeco.neon.Neon;
import fr.spacedeco.trap.TrapBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Les trappes prennent la peinture, la couleur comme la finition ; les néons, la couleur de leur lumière. */
@Mixin(Paintable.class)
abstract class PaintableMixin {
	@ModifyReturnValue(method = "accepts", at = @At("RETURN"))
	private static boolean spacedeco$acceptsTraps(boolean accepted, BlockState state) {
		return accepted || state.getBlock() instanceof TrapBlock || state.getBlock() instanceof Neon;
	}

	/** Une finition ne changerait rien à un tube de lumière : on ne garde que la couleur, comme sur le verre. */
	@ModifyReturnValue(method = "fit", at = @At("RETURN"))
	private static int spacedeco$colorsNeons(int paint, BlockState state) {
		return Paint.isPainted(paint) && state.getBlock() instanceof Neon ? Paint.of(Paint.rgb(paint), PaintFinish.STANDARD) : paint;
	}
}
