package fr.scaddons.utilities.mixin;
import com.spacecraft.pressure.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(value = Airtightness.class, remap = false)
public interface Etancheite {
    @Invoker("intern") static AirtightProfile ju$intern(int masque, AirtightFace[] faces) { throw new AssertionError(); }
}
