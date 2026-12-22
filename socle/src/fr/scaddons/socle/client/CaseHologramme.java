package fr.scaddons.socle.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Ajouté par mixin aux cases de l'hologramme (HologramMesh.Cell, invisible hors de son paquet). */
public interface CaseHologramme {
    BlockPos sca$pos();

    BlockState sca$etat();

    int sca$statut();
}
