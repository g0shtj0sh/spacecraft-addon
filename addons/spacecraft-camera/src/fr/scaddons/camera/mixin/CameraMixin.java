package fr.scaddons.camera.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.scaddons.camera.VueLibre;
import fr.scaddons.camera.Zoom;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Le jeu et SpaceCraft calculent leur caméra normalement ; la vue libre remplace seulement le résultat. */
@Mixin(value = Camera.class, priority = 1500)
abstract class CameraMixin {
    @Shadow private @Nullable Level level;
    @Shadow private @Nullable Entity entity;
    @Shadow private Vec3 position;
    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow private int matrixPropertiesDirty;
    @Shadow private boolean detached;

    @Unique private Vec3 sc_camera$oeil = Vec3.ZERO;
    @Unique private final Quaternionf sc_camera$vue = new Quaternionf();
    @Unique private long sc_camera$image;

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    public abstract float getCameraEntityPartialTicks(DeltaTracker temps);

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V"))
    private void sc_camera$avant(DeltaTracker temps, CallbackInfo ci) {
        VueLibre.avantImage(getCameraEntityPartialTicks(temps));
    }

    @ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
    private float sc_camera$longueVue(float champ) {
        return Zoom.champ(champ);
    }

    /** Vue de la 1re personne, une fois le siège ou le pont du vaisseau pris en compte. */
    @Inject(method = "alignWithEntity", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Camera;detached:Z", opcode = 181))
    private void sc_camera$retenir(float partiel, CallbackInfo ci) {
        sc_camera$oeil = position;
        sc_camera$vue.set(rotation);
    }

    @Inject(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V", shift = At.Shift.AFTER))
    private void sc_camera$apres(DeltaTracker temps, CallbackInfo ci) {
        long t = System.nanoTime();
        double dt = Math.clamp((t - sc_camera$image) * 1e-9, 0.0, 0.1);
        sc_camera$image = t;
        if (level == null || entity == null) return;
        VueLibre.placer(level, sc_camera$oeil, sc_camera$vue, getCameraEntityPartialTicks(temps), dt, (q, lacet, tangage, ou) -> {
            rotation.set(q);
            forwards.set(0.0F, 0.0F, -1.0F).rotate(rotation);
            up.set(0.0F, 1.0F, 0.0F).rotate(rotation);
            left.set(-1.0F, 0.0F, 0.0F).rotate(rotation);
            yRot = lacet;
            xRot = tangage;
            matrixPropertiesDirty |= 3;
            setPosition(ou);
            detached = !entity.getBoundingBox().inflate(0.15).contains(ou); // collée au personnage : on ne montre pas l'intérieur du corps
        });
    }
}
