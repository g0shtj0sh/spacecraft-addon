package fr.scaddons.resizer.mixin;

import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.registry.ModItems;
import fr.scaddons.resizer.Catalogue;
import fr.scaddons.resizer.ResizerMod;
import fr.scaddons.resizer.TrancheBlock;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coût de nos blocs, après les fiches de SpaceCraft et avec ses contrôles. Tranches hors palette (legacy, pas hidden : hidden les ôterait des plans). */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public abstract class FicheMixin {
    @Shadow
    private static ConstructionDefinitions.Builder define(Block block, ConstructionDefinitions.Category category, float buildSeconds) {
        throw new AssertionError();
    }

    @Inject(method = "declare", at = @At("TAIL"))
    private static void scresizer$fiches(CallbackInfo ci) {
        for (TrancheBlock b : ResizerMod.tranches()) {
            double part = Catalogue.part(b.classe);
            boolean lourde = b.materiau == ArmorMaterial.HEAVY;
            // Même barème que les formes de SpaceCraft : la part du cube, une unité au moins, la moitié du temps au moins.
            float secondes = (float) (Math.round((lourde ? 6 : 2) * Math.max(.5, part) * 2) / 2.0);
            ConstructionDefinitions.Builder f = define(b, ConstructionDefinitions.Category.ARMOR, secondes).variantOf(ModBlocks.armorBlock(b.materiau)).legacy();
            f.with(ModItems.STEEL_PLATE, Math.max(1, (int) Math.round((lourde ? 4 : 2) * part)));
            if (!lourde) continue;
            f.with(ModItems.METAL_GRID, Math.max(1, (int) Math.round(2 * part)));
            if (Math.round(2 * part) > 0) f.with(ModItems.STEEL_PLATE, (int) Math.round(2 * part));
        }
        define(ResizerMod.ESCALIER, ConstructionDefinitions.Category.ARMOR, 1.5F).with(ModItems.STEEL_PLATE, 1);
    }
}
