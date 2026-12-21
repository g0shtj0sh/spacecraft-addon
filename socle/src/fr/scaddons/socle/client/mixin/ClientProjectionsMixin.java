package fr.scaddons.socle.client.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.client.projection.ClientProjections;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.client.Hologramme;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Avant chaque maillage d'hologramme : marques du plan passées en coordonnées de grille (même origine que le maillage). */
@Mixin(ClientProjections.class)
public abstract class ClientProjectionsMixin {
    @Inject(method = "schedule", at = @At("HEAD"))
    private static void socle$grille(ClientProjections.Projection projection, ShipEntity ship, ClientLevel level, BlockStateModelSet models, CallbackInfo ci) {
        BlueprintData plan = projection.plan();
        if (plan == null) return;
        BlueprintTransform tr = projection.transform();
        Marques m = Hologramme.duPlan(plan.id());
        Long2IntOpenHashMap g = null;
        if (m != null && !m.isEmpty()) {
            g = new Long2IntOpenHashMap(m.size());
            Long2IntOpenHashMap f = g;
            m.forEach((pos, v) -> f.put(tr.toGrid(BlockPos.of(pos)).asLong(), v));
        }
        Hologramme.grille(tr.origin(), g);
    }
}
