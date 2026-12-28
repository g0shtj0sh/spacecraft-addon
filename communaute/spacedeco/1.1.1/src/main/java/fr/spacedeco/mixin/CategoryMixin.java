package fr.spacedeco.mixin;

import com.spacecraft.core.definition.ConstructionDefinitions.Category;
import java.util.Arrays;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Une catégorie de plus dans la palette de l'outil de construction : la décoration. */
@Mixin(Category.class)
abstract class CategoryMixin {
	@Shadow
	@Final
	@Mutable
	private static Category[] $VALUES;

	@Invoker("<init>")
	private static Category spacedeco$create(String name, int ordinal) {
		throw new AssertionError();
	}

	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void spacedeco$decoration(CallbackInfo ci) {
		Category[] all = Arrays.copyOf($VALUES, $VALUES.length + 1);
		all[$VALUES.length] = spacedeco$create("DECORATION", $VALUES.length);
		$VALUES = all;
	}
}
