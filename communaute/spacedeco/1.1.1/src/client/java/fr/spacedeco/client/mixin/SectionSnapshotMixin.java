package fr.spacedeco.client.mixin;

import com.spacecraft.ship.storage.ShipBlockStorage;
import com.spacecraft.ship.storage.ShipSection;
import fr.spacedeco.client.neon.ClientSigns;
import fr.spacedeco.client.neon.SnapshotSigns;
import fr.spacedeco.neon.SignWords;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un vaisseau est dessiné à côté, à partir d'une copie : les textes de ses enseignes partent avec elle. */
@Mixin(targets = "com.spacecraft.client.render.ship.SectionSnapshot")
abstract class SectionSnapshotMixin implements SnapshotSigns {
	@Unique
	private @Nullable Long2ObjectMap<SignWords> spacedeco$signs;

	@Inject(method = "capture", at = @At("RETURN"))
	private static void spacedeco$takeSigns(long key, ShipBlockStorage storage, Long2ObjectOpenHashMap<ShipSection> copies, CallbackInfoReturnable<Object> made) {
		((SnapshotSigns) made.getReturnValue()).spacedeco$signs(ClientSigns.of(storage));
	}

	@Override
	public void spacedeco$signs(@Nullable Long2ObjectMap<SignWords> signs) {
		spacedeco$signs = signs;
	}

	@Override
	public @Nullable Long2ObjectMap<SignWords> spacedeco$signs() {
		return spacedeco$signs;
	}
}
