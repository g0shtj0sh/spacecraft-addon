package fr.spacedeco.client.neon;

import fr.spacedeco.neon.SignWords;
import net.minecraft.core.BlockPos;

/** Ajouté à la vue qu'un vaisseau donne de ses blocs pendant qu'on le dessine : le texte de ses enseignes. */
public interface ShipSigns {
	SignWords spacedeco$sign(BlockPos main);
}
