package fr.scaddons.socle.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Assemblage : les marques du monde passent dans le vaisseau (avant que SpaceCraft ne retire les blocs du monde). */
@Mixin(ShipAssembler.class)
public abstract class ShipAssemblerMixin {
    @WrapOperation(
        method = "assemble(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/entity/player/Player;)Lcom/spacecraft/ship/assembly/ShipOperationResult;",
        at = @At(value = "INVOKE", target = "Lcom/spacecraft/ship/ShipEntity;create(Lnet/minecraft/server/level/ServerLevel;Lcom/spacecraft/ship/storage/ShipBlockStorage;Lnet/minecraft/core/BlockPos;)Lcom/spacecraft/ship/ShipEntity;"))
    private static ShipEntity socle$versVaisseau(ServerLevel level, ShipBlockStorage storage, BlockPos origin, Operation<ShipEntity> op) {
        Marques m = new Marques();
        BlockPos.MutableBlockPos w = new BlockPos.MutableBlockPos();
        storage.forEachBlock((x, y, z, state) -> {
            int v = SocleMonde.get(level, w.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z));
            if (v != 0) m.set(BlockPos.asLong(x, y, z), v);
        });
        if (!m.isEmpty()) SocleVaisseau.poser(storage, m);
        return op.call(level, storage, origin);
    }

    /** Assemblage annulé : les blocs sont remis dans le monde, leurs marques aussi. */
    @Inject(method = "restore", at = @At("RETURN"))
    private static void socle$annule(ServerLevel level, List<BlockPos> positions, List<BlockState> previous, ShipBlockStorage storage,
                                       BlockPos origin, int count, CallbackInfoReturnable<Integer> cir) {
        Marques m = SocleVaisseau.de(storage);
        if (m.isEmpty()) return;
        for (int i = 0; i < count && i < positions.size(); i++) {
            BlockPos p = positions.get(i);
            int v = m.get(p.subtract(origin).asLong());
            if (v != 0) SocleMonde.setBrut(level, p, v);
        }
    }
}
