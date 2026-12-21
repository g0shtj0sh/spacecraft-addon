package fr.scaddons.socle.mixin;

import fr.scaddons.socle.Marques;
import fr.scaddons.socle.Migration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ancien chunk : reprise des anciennes propriétés d'état en marques, AVANT que le jeu ne décode les blocs. */
@Mixin(SerializableChunkData.class)
public abstract class SerializableChunkDataMixin {
    @Inject(method = "parse", at = @At("HEAD"))
    private static void socle$reprise(LevelHeightAccessor level, PalettedContainerFactory factory, CompoundTag tag,
                                        CallbackInfoReturnable<SerializableChunkData> cir) {
        if (!Migration.actif()) return;
        try {
            Marques m = Migration.chunk(tag);
            if (m != null && !m.isEmpty()) Migration.ecrireDansChunk(tag, m);
        } catch (RuntimeException e) {
            fr.scaddons.socle.Socle.log("reprise d'un chunk impossible (chunk chargé sans reprise) : " + e);
        }
    }
}
