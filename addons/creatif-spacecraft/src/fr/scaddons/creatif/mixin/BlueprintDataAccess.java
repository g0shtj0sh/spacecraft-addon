package fr.scaddons.creatif.mixin;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintPart;
import com.spacecraft.blueprint.PlanGrid;
import com.spacecraft.ship.storage.ShipBlockStorage;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Plan fait d'une seule grille d'un autre plan (mêmes blocs, pas de copie), et boîte des blocs qu'une capture garde. */
@Mixin(BlueprintData.class)
public interface BlueprintDataAccess {
    @Invoker("<init>")
    static BlueprintData sca$creer(UUID id, String nom, UUID auteur, String nomAuteur, long date, BlockPos ancre, Direction faceAncre,
                                   PlanGrid grille, List<BlueprintPart> parties, int version) {
        throw new AssertionError();
    }

    @Invoker("keptBounds")
    static BoundingBox sca$bornes(ShipBlockStorage source) {
        throw new AssertionError();
    }
}
