package fr.scaddons.upscaler.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import fr.scaddons.upscaler.moteur.PurescaleFrameHistory;
import fr.scaddons.upscaler.moteur.PurescaleJitter;
import fr.scaddons.upscaler.moteur.PurescaleRenderer;
import fr.scaddons.upscaler.Mesure;
import fr.scaddons.upscaler.moteur.Accord;
import fr.scaddons.upscaler.moteur.Purescale;
import fr.scaddons.upscaler.moteur.PurescaleConfig;
import fr.scaddons.upscaler.mouvement.Mobiles;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
   @Unique
   private static boolean sc_upscaler$historique;
   @Unique
   private static boolean sc_upscaler$projection, sc_upscaler$agrandie;
   @Unique
   private static final Matrix4f sc_upscaler$decalage = new Matrix4f(), sc_upscaler$vp = new Matrix4f();

   @Unique
   private static RenderTarget sc_upscaler$mainTarget(GameRenderer self) {
      return self.mainRenderTarget();
   }

   @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true)
   private void sc_upscaler$beginLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
      PurescaleRenderer.markOutsideLevel();
      GameRenderer self = (GameRenderer)(Object)this;
      RenderTarget main = sc_upscaler$mainTarget(self);
      PurescaleRenderer.framePaceTick();
      PurescaleConfig cfg = PurescaleConfig.get();
      if (main != null) Mesure.taille(main.height);
      if (!PurescaleRenderer.shouldEngage()) {
         PurescaleRenderer.sansNous();
         sc_upscaler$oublier();
         return;
      }

      if (cfg.isFrameGenActive() && main != null && PurescaleRenderer.frameGenBegin(main)) {
         ci.cancel();
         return;
      }

      Mesure.imageReelle();
      PurescaleRenderer.baseFpsLimitTick();

      try {
         PurescaleRenderer.beginLevel(main);
      } catch (RuntimeException | LinkageError e) {
         sc_upscaler$arreter(e);
      }

      if (!PurescaleRenderer.isInsideLevel()) PurescaleRenderer.sansNous();
   }

   @Unique
   private static void sc_upscaler$oublier() {
      if (sc_upscaler$historique) {
         sc_upscaler$historique = false;
         PurescaleFrameHistory.reset();
         PurescaleRenderer.requestReset();
         Mobiles.oublier();
      }
   }

   /** Une erreur du moteur ne doit jamais arrêter le jeu : le mod se coupe jusqu'au prochain changement de réglage. */
   @Unique
   private static void sc_upscaler$arreter(Throwable e) {
      PurescaleRenderer.markOutsideLevel();
      PurescaleConfig.get().enabled = false;
      Purescale.LOGGER.error("[SC Upscaler] erreur : retour au rendu normal", e);
      Accord.message("sc_upscaler.message.erreur");
      sc_upscaler$oublier();
   }

   @ModifyArg(
      method = "renderLevel",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
      ),
      index = 0
   )
   private Matrix4f sc_upscaler$jitterProjection(Matrix4f projectionMatrix) {
      if (!PurescaleRenderer.isInsideLevel()) {
         return projectionMatrix;
      }

      PurescaleRenderer.setNativeProjection(projectionMatrix);
      sc_upscaler$projection = true;
      // Modifiée sur place : Sodium, Iris et Distant Horizons relisent cette même matrice et doivent trembler avec le reste.
      return PurescaleRenderer.jitterActive()
         ? projectionMatrix.mulLocal(sc_upscaler$decalage.translation(PurescaleJitter.clipX(), PurescaleJitter.clipY(), 0.0F))
         : projectionMatrix;
   }

   /**
    * Juste après le monde, avant que le jeu efface la profondeur et dessine la main : celle-ci est donc dessinée ensuite à la taille réelle,
    * nette, et n'est jamais prise pour le décor. Avec un shader, Iris l'a déjà dessinée avec le monde.
    */
   @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"))
   private void sc_upscaler$endLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
      sc_upscaler$agrandie = false;
      if (PurescaleRenderer.isInsideLevel()) {
         PurescaleRenderer.markOutsideLevel();

         try {
            RenderTarget main = sc_upscaler$mainTarget((GameRenderer)(Object)this);
            this.sc_upscaler$releverImage(main, deltaTracker);
            PurescaleRenderer.upscaleTo(main);
            sc_upscaler$agrandie = true;
         } catch (RuntimeException | LinkageError e) {
            sc_upscaler$arreter(e);
         }
      }
   }

   @Inject(method = "renderLevel", at = @At("RETURN"))
   private void sc_upscaler$apresMain(DeltaTracker deltaTracker, CallbackInfo ci) {
      if (sc_upscaler$agrandie) {
         sc_upscaler$agrandie = false;

         try {
            PurescaleRenderer.terminer(sc_upscaler$mainTarget((GameRenderer)(Object)this));
         } catch (RuntimeException | LinkageError e) {
            sc_upscaler$arreter(e);
         }
      }
   }

   /** Après le rendu du monde, car Iris avec un shader ne pose le balancement de la marche dans la matrice de vue que pendant celui-ci. */
   @Unique
   private void sc_upscaler$releverImage(RenderTarget main, DeltaTracker temps) {
      if (!sc_upscaler$projection) {
         sc_upscaler$oublier();
         return;
      }

      sc_upscaler$projection = false;
      CameraRenderState vue = ((GameRenderer)(Object)this).gameRenderState().levelRenderState.cameraRenderState;
      Matrix4f projection = PurescaleRenderer.nativeProjection();
      Matrix4f vp = projection.mul(vue.viewRotationMatrix, sc_upscaler$vp);
      Vec3 pos = vue.pos;
      if (Mobiles.relever(pos, temps.getGameTimeDeltaPartialTick(false), temps.getGameTimeDeltaPartialTick(true))) {
         PurescaleFrameHistory.reset();
         PurescaleRenderer.requestReset();
      }

      sc_upscaler$historique = true;
      PurescaleFrameHistory.capture(vp, pos.x, pos.y, pos.z, main.width, main.height);
      if (PurescaleConfig.get().isFrameGenActive()) {
         PurescaleRenderer.frameGenStashCamera(vp, pos.x, pos.y, pos.z, vue.yRot, vue.xRot);
         PurescaleRenderer.frameGenDepthConvention(projection.m22() >= 0.0F);
      }
   }

   @Inject(method = "render", at = @At("HEAD"))
   private void sc_upscaler$nativeBegin(CallbackInfo ci) {
      PurescaleRenderer.dlssgBeginRender();
   }

   @Inject(method = "render", at = @At("TAIL"))
   private void sc_upscaler$nativeFinish(CallbackInfo ci) {
      PurescaleRenderer.dlssgFinishFrame(sc_upscaler$mainTarget((GameRenderer)(Object)this));
   }

   @Inject(method = "mainRenderTarget", at = @At("RETURN"), cancellable = true)
   private void sc_upscaler$redirectTarget(CallbackInfoReturnable<RenderTarget> cir) {
      if (PurescaleRenderer.isInsideLevel()) {
         RenderTarget scene = PurescaleRenderer.sceneTarget();
         if (scene != null) {
            cir.setReturnValue(scene);
         }
      }
   }
}
