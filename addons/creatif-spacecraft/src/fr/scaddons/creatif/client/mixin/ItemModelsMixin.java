package fr.scaddons.creatif.client.mixin;

import com.mojang.serialization.MapCodec;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.client.BatonModele;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sorte de modèle d'objet « sc_creatif:baton ». */
@Mixin(ItemModels.class)
public abstract class ItemModelsMixin {
    @Shadow @Final private static ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends ItemModel.Unbaked>> ID_MAPPER;

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void sca$baton(CallbackInfo ci) {
        ID_MAPPER.put(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "baton"), BatonModele.Unbaked.CODEC);
    }
}
