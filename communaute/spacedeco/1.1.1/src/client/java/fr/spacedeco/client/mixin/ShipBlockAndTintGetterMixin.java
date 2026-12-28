package fr.spacedeco.client.mixin;

import com.spacecraft.client.render.ship.ShipBlockAndTintGetter;
import com.spacecraft.ship.math.ShipTransform;
import fr.spacedeco.client.neon.ShipSigns;
import fr.spacedeco.client.neon.SnapshotSigns;
import fr.spacedeco.neon.SignWords;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pendant le dessin d'un vaisseau, une enseigne retrouve son texte. */
@Mixin(ShipBlockAndTintGetter.class)
abstract class ShipBlockAndTintGetterMixin implements ShipSigns {
	@Shadow
	@Final
	private BlockPos seedOrigin;
	@Unique
	private @Nullable Long2ObjectMap<SignWords> spacedeco$signs;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void spacedeco$takeSigns(@Coerce Object blocks, @Coerce Object light, BlockPos seedOrigin, ClientLevel level, ShipTransform transform, CallbackInfo ci) {
		spacedeco$signs = ((SnapshotSigns) blocks).spacedeco$signs();
	}

	@Override
	public SignWords spacedeco$sign(BlockPos main) {
		SignWords words = spacedeco$signs == null ? null
			: spacedeco$signs.get(BlockPos.asLong(main.getX() - seedOrigin.getX(), main.getY() - seedOrigin.getY(), main.getZ() - seedOrigin.getZ()));
		return words == null ? SignWords.NEW : words;
	}
}
