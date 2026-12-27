package fr.scaddons.utilities.mixin;
import com.spacecraft.pressure.*;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(value = Airtightness.class, remap = false)
public interface Etancheite {
    @Invoker("intern") static AirtightProfile ju$intern(int masque, VoxelShape[] faces) { throw new AssertionError(); }
}
