package fr.scaddons.peinture.client.mixin;

import com.spacecraft.client.render.ship.ShipLayerMesh;
import fr.scaddons.peinture.client.Fusion;
import fr.scaddons.peinture.client.OmbresFines;
import fr.scaddons.peinture.client.PorteTextures;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Une couche (pleine, découpée…) d'une section de vaisseau : regroupée juste avant d'être rangée. */
@Mixin(targets = "com.spacecraft.client.render.ship.ShipLayerMesh$Builder")
public abstract class CoucheVaisseauMixin implements PorteTextures {
    @Shadow @Final private FloatArrayList positions;
    @Shadow @Final private FloatArrayList uvs;
    @Shadow @Final private IntArrayList colors;
    @Shadow @Final private IntArrayList lights;
    @Shadow @Final private ByteArrayList quadShades;
    @Unique private final List<TextureAtlasSprite> painter$textures = new ArrayList<>();
    @Unique private boolean painter$utile;
    @Unique private Fusion.Faces painter$ombres;

    @Override
    public void painter$noter(TextureAtlasSprite texture) {
        painter$textures.add(texture);
        painter$utile |= texture != null;
    }

    @Inject(method = "build", at = @At("HEAD"))
    private void painter$regrouper(CallbackInfoReturnable<ShipLayerMesh> ci) {
        if (painter$utile) {
            painter$ombres = Fusion.pourOmbres(positions, uvs, colors, lights, quadShades, painter$textures);
            Fusion.regrouper(positions, uvs, colors, lights, quadShades, painter$textures);
        }
        painter$vider();
    }

    @Inject(method = "build", at = @At("RETURN"))
    private void painter$joindre(CallbackInfoReturnable<ShipLayerMesh> ci) {
        Fusion.Faces f = painter$ombres;
        painter$ombres = null;
        if (f != null) ((OmbresFines) (Object) ci.getReturnValue()).painter$ombres(
            CreerMaillage.painter$creer(f.positions(), f.uvs(), f.couleurs(), f.lumieres(), f.ombres()));
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void painter$effacer(CallbackInfo ci) {
        painter$vider();
    }

    @Unique
    private void painter$vider() {
        painter$textures.clear();
        painter$utile = false;
    }
}
