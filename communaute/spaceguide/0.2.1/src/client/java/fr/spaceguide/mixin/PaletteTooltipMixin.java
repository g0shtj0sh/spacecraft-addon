package fr.spaceguide.mixin;

import fr.spaceguide.SpaceGuideClient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La palette de l'outil de construction rappelle, elle aussi, la touche du guide. Si SpaceCraft change cet écran, la ligne disparaît sans rien casser. */
@Mixin(targets = "com.spacecraft.client.construction.ConstructionPaletteScreen")
abstract class PaletteTooltipMixin {
	@Inject(method = "tooltip", at = @At("RETURN"), cancellable = true, require = 0)
	private void spaceguide$hint(CallbackInfoReturnable<List<Component>> info) {
		List<Component> lines = new ArrayList<>(info.getReturnValue());
		lines.add(SpaceGuideClient.hint());
		info.setReturnValue(lines);
	}
}
