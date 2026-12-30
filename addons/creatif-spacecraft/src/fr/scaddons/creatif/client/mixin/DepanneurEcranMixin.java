package fr.scaddons.creatif.client.mixin;

import com.mojang.serialization.MapCodec;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.client.depanneur.DepanneurEcran;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dessin « sc_creatif:depanneur_ecran » : l'écran de l'outil. */
@Mixin(SpecialModelRenderers.class)
public abstract class DepanneurEcranMixin {
	@Shadow @Final private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends SpecialModelRenderer.Unbaked<?>>> ID_MAPPER;

	@Inject(method = "bootstrap", at = @At("TAIL"))
	private static void sca$depanneur(CallbackInfo ci) {
		ID_MAPPER.put(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "depanneur_ecran"), DepanneurEcran.Unbaked.CODEC);
	}
}
