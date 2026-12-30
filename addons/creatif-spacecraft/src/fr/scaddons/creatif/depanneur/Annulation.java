package fr.scaddons.creatif.depanneur;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Remet comme avant. Refuse, avec la raison, si quelqu'un a changé la chose entre-temps ou si le droit a été perdu. */
public interface Annulation {
	/** null : c'est fait. */
	@Nullable Component annuler(ServerPlayer joueur);
}
