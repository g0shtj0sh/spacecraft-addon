package fr.scaddons.creatif.client.mixin;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import fr.scaddons.creatif.Violet;
import fr.scaddons.creatif.client.ChoixViolet;
import fr.scaddons.creatif.client.VioletModel;

/**
 * Table état → modèle des blocs : chaque état d'un bloc qui a une version créative reçoit ChoixViolet (modèle
 * d'origine ou violet selon la marque CREATIF du socle à cette position). Fait ici et pas dans
 * modifyBlockModelAfterBake : les blocs multicases de SpaceCraft partagent UN modèle cuit entre plusieurs états.
 */
@Mixin(BlockStateModelSet.class)
public abstract class BlockStateModelSetMixin {
    @Shadow @Final @Mutable private Map<BlockState, BlockStateModel> modelByState;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void creatif$violet(CallbackInfo ci) {
        VioletModel.clear();
        Map<BlockStateModel, BlockStateModel> wrappers = new IdentityHashMap<>();
        Map<BlockState, BlockStateModel> out = null;
        for (Map.Entry<BlockState, BlockStateModel> e : modelByState.entrySet()) {
            if (!Violet.cible(e.getKey()) || e.getValue() instanceof ChoixViolet) continue;
            if (out == null) out = new HashMap<>(modelByState);
            out.put(e.getKey(), wrappers.computeIfAbsent(e.getValue(), ChoixViolet::new));
        }
        if (out != null) modelByState = out;
    }
}
