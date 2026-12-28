package fr.scaddons.etats.mixin;

import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Strategy.class)
public interface StrategieAcces {
    @Accessor("globalPaletteBitsInMemory")
    int scetats$largeur();
}
