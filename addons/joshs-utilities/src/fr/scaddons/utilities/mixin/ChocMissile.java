package fr.scaddons.utilities.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.spacecraft.combat.*;
import com.spacecraft.core.definition.BlockDefinitions;
import fr.scaddons.utilities.ChocEnCours;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
/** Un missile = un choc, quel que soit le nombre de blocs touchés. */
@Mixin(value = WeaponExplosions.class, remap = false)
public class ChocMissile {
    @WrapMethod(method = "explode")
    private static void ju$choc(ServerLevel l, Entity source, Vec3 centre, BlockDefinitions.WeaponDefinition d, Shooter t, Operation<Void> suite) {
        ChocEnCours.entrer(new Object()); try { suite.call(l, source, centre, d, t); } finally { ChocEnCours.sortir(); }
    }
}
