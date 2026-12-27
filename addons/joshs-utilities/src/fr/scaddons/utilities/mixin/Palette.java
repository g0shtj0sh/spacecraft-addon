package fr.scaddons.utilities.mixin;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.scaddons.utilities.Utilities;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Nos fiches après celles de SpaceCraft, par le même chemin et avec les mêmes contrôles. */
@Mixin(value = ConstructionDefinitions.class, remap = false)
public abstract class Palette {
    @Shadow static ConstructionDefinitions.Builder define(Block b, ConstructionDefinitions.Category c, float s) { throw new AssertionError(); }
    @Inject(method = "declare", at = @At("TAIL"))
    private static void ju$fiches(CallbackInfo ci) {
        for (Utilities.Fiche f : Utilities.FICHES.values()) { var b = define(f.bloc(), f.categorie(), f.secondes()); if (Utilities.ANCIENS.contains(f.bloc())) b.legacy(); f.composants().entrySet().stream().filter(e -> e.getValue() > 0).sorted(java.util.Map.Entry.comparingByKey(java.util.Comparator.comparing((String k) -> !k.contains("plate")).thenComparing(k -> k)))
            .forEach(e -> b.with(BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath("spacecraft", e.getKey())).orElseThrow(), e.getValue())); }
    }
}
