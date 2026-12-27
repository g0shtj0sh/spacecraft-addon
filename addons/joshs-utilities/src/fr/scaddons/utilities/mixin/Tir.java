package fr.scaddons.utilities.mixin;
import com.spacecraft.combat.*;
import com.spacecraft.grid.GridContext;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.utilities.CamouflageEntite;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value = WeaponService.class, remap = false)
public class Tir {
    @Inject(method = "fire(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/grid/GridContext;Lcom/spacecraft/combat/AbstractWeaponBlockEntity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lcom/spacecraft/combat/Shooter;Lcom/spacecraft/combat/TurretTargeting$Target;)Lcom/spacecraft/combat/MissileEntity;", at = @At("HEAD"))
    private static void ju$tir(ServerLevel l, GridContext c, AbstractWeaponBlockEntity a, Vec3 d, Vec3 b, Vec3 s, Shooter t, TurretTargeting.Target g, CallbackInfoReturnable<MissileEntity> ci) { if (c.ship().orElse(null) instanceof ShipEntity v) CamouflageEntite.tir(v); }
}
