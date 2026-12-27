package fr.scaddons.utilities.mixin;
import com.spacecraft.pressure.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value = AirtightProfile.class, remap = false)
public interface Profil { @Accessor("partialFaces") AirtightFace[] ju$faces(); }
