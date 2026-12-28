package fr.spacedeco.client.neon;

import fr.spacedeco.neon.SignWords;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.jspecify.annotations.Nullable;

/** Ajouté à la copie d'un morceau de vaisseau : les textes de ses enseignes au moment de la copie. */
public interface SnapshotSigns {
	void spacedeco$signs(@Nullable Long2ObjectMap<SignWords> signs);

	@Nullable Long2ObjectMap<SignWords> spacedeco$signs();
}
