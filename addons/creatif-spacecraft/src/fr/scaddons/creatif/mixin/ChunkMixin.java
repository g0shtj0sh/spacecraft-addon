package fr.scaddons.creatif.mixin;

import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.marque.Anciennes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ancien violet d'un chunk. Au premier appel du jeu et pas à HEAD : toujours après « sc_reprise_030 », qui passe à HEAD. */
@Mixin(SerializableChunkData.class)
public abstract class ChunkMixin {
    @Inject(method = "parse", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/nbt/CompoundTag;getString(Ljava/lang/String;)Ljava/util/Optional;"))
    private static void creatif$reprise(LevelHeightAccessor level, PalettedContainerFactory factory, CompoundTag tag,
                                        CallbackInfoReturnable<SerializableChunkData> cir) {
        try {
            Anciennes.chunk(tag);
        } catch (RuntimeException e) {
            Creatif.log("violet d'un ancien chunk illisible : " + e);
        }
    }
}
