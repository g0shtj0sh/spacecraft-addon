package fr.scaddons.utilities.mixin;
import com.spacecraft.pressure.AirtightProfile;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(value = AirtightProfile.class, remap = false)
public interface Profil { @Accessor("partialFaces") VoxelShape[] ju$faces(); }
