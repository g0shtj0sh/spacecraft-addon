package fr.sctoolui.test.mixin;

import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.sctoolui.test.FakeAddon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ConstructionDefinitions.class)
abstract class FakeAddonMixin {
	@Inject(method = "declared", at = @At("RETURN"), cancellable = true)
	private static void sctoolui_test$more(CallbackInfoReturnable<List<ConstructionDefinitions.Entry>> info) {
		if (!FakeAddon.on) {
			return;
		}
		List<ConstructionDefinitions.Entry> all = new ArrayList<>(info.getReturnValue());
		ConstructionDefinition any = all.getFirst().definition();
		BuiltInRegistries.BLOCK.stream().filter(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals("minecraft") && block.asItem() != Items.AIR).limit(70)
			.forEach(block -> all.add(new ConstructionDefinitions.Entry(block, ConstructionDefinitions.Category.WEAPONS, any, false, null, false, false)));
		info.setReturnValue(all);
	}
}
