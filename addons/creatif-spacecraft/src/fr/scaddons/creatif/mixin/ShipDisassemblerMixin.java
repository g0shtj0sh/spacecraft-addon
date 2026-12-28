package fr.scaddons.creatif.mixin;

import com.spacecraft.pressure.ship.RoomOxygenList;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.assembly.LocalMapping;
import com.spacecraft.ship.assembly.ShipDisassembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import com.spacecraft.ship.joint.JointConversion;
import com.spacecraft.ship.math.AxisRotation;
import com.spacecraft.ship.math.ShipTransform;
import com.spacecraft.ship.storage.ShipBlockStorage;
import fr.scaddons.creatif.marque.Marques;
import fr.scaddons.creatif.marque.MarquesMonde;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Désassemblage : on calcule où chaque bloc marqué du vaisseau tombe dans le monde (même ancre et même rotation
 * que SpaceCraft), puis, une fois les blocs posés, on écrit leurs marques dans le monde.
 */
@Mixin(ShipDisassembler.class)
public abstract class ShipDisassemblerMixin {
    @Unique private static List<?> sca$plan;
    @Unique private static Long2IntOpenHashMap sca$cibles;

    @Inject(method = "planPlacements", at = @At("RETURN"))
    private static void creatif$plan(ShipEntity ship, ShipBlockStorage storage, ShipTransform transform, AxisRotation rotation, boolean raised,
                                     BlockState[] unrotatable, BlockPos[] anchors, CallbackInfoReturnable<List<?>> cir) {
        sca$plan = null;
        sca$cibles = null;
        List<?> placements = cir.getReturnValue();
        Marques m = MarquesVaisseau.de(storage);
        if (placements == null || m.isEmpty() || anchors[0] == null || anchors[1] == null) return;
        Long2IntOpenHashMap cibles = new Long2IntOpenHashMap(m.size());
        BlockPos aL = anchors[0], aW = anchors[1];
        m.forEach((pos, v) -> {
            BlockPos local = BlockPos.of(pos);
            BlockPos off = rotation.apply(local.getX() - aL.getX(), local.getY() - aL.getY(), local.getZ() - aL.getZ());
            cibles.put(aW.offset(off).asLong(), v);
        });
        sca$plan = placements;
        sca$cibles = cibles;
    }

    @Inject(method = "finishDisassembly", at = @At("RETURN"))
    private static void creatif$poser(ServerLevel level, ShipEntity ship, List<?> placements, List<BlockState> previous,
                                      Map<ServerPlayer, Vec3> landings, RoomOxygenList oxygen, JointConversion.Disassembly joints,
                                      LocalMapping toWorld, List<BlockPos> contents, UUID heir, String heirName, boolean operator,
                                      CallbackInfoReturnable<ShipOperationResult> cir) {
        if (sca$plan != placements || sca$cibles == null) return;
        Long2IntOpenHashMap cibles = sca$cibles;
        sca$plan = null;
        sca$cibles = null;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Long2IntOpenHashMap.Entry e : cibles.long2IntEntrySet()) {
            p.set(e.getLongKey());
            if (!level.getBlockState(p).isAir()) MarquesMonde.setBrut(level, p.immutable(), e.getIntValue());
        }
    }
}
