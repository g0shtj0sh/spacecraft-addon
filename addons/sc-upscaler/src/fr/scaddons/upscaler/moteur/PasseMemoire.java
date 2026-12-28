package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.util.Optional;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Mode Intégré : une seule passe agrandit la petite image et l'ajoute à la mémoire des images d'avant. Deux textures à la taille de l'écran
 * jouent tour à tour la mémoire et le résultat, donc aucune copie. La netteté vient après et n'entre jamais dans la mémoire.
 */
final class PasseMemoire {
   static final int TAILLE = 192;
   private static final Optional<org.joml.Vector4fc> SANS_VIDER = Optional.empty();
   private static final Matrix4f INVERSE = new Matrix4f(), INVERSE_DECALEE = new Matrix4f(), AVANT_DECALEE = new Matrix4f();
   private static final float[] DEPLACEMENT = new float[3];

   private static TextureTarget memoire, sortie;
   private static GpuBuffer reglages;
   private static ByteBuffer octets;
   private static boolean essayee, prete, pleine;

   private PasseMemoire() {
   }

   /** Faux si la carte graphique refuse le programme : FSR 1 prend alors le relais, sans décalage de l'image. */
   static boolean prete(GpuDevice device) {
      if (!essayee) {
         essayee = true;
         prete = device.precompilePipeline(PurescaleShaders.MEMOIRE).isValid() && device.precompilePipeline(PurescaleShaders.OBJETS).isValid();
         if (!prete) {
            Purescale.LOGGER.error("[SC Upscaler] mode Intégré refusé par la carte graphique : FSR 1 à la place");
         }
      }

      return prete;
   }

   static boolean prete() {
      return prete;
   }

   /** L'image d'avant ne servira pas. */
   static void oublier() {
      pleine = false;
   }

   /** Rend l'image agrandie, à lire avant la netteté, ou null en cas d'échec. */
   static GpuTextureView dessiner(GpuDevice device, CommandEncoder enc, RenderTarget scene, int largeur, int hauteur, GpuSampler proche, GpuSampler lisse, boolean zeroUn) {
      try {
         if (memoire == null) {
            memoire = new TextureTarget("sc_upscaler_memoire_a", largeur, hauteur, false, GpuFormat.RGBA8_UNORM);
            sortie = new TextureTarget("sc_upscaler_memoire_b", largeur, hauteur, false, GpuFormat.RGBA8_UNORM);
            pleine = false;
         } else if (memoire.width != largeur || memoire.height != hauteur) {
            memoire.resize(largeur, hauteur);
            sortie.resize(largeur, hauteur);
            pleine = false;
         }

         if (reglages == null) {
            reglages = device.createBuffer(() -> "sc_upscaler/memoire", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, TAILLE);
            octets = MemoryUtil.memCalloc(TAILLE);
         }

         Matrix4f vue = PurescaleFrameHistory.currentViewProj(), avant = PurescaleFrameHistory.previousViewProj();
         vue.invert(INVERSE);
         boolean suite = pleine && PurescaleFrameHistory.hasHistory() && INVERSE.isFinite();
         boolean decalee = PurescaleRenderer.jitterActive();
         float dx = decalee ? PurescaleJitter.pixelX() : 0.0F;
         float dy = decalee ? PurescaleJitter.pixelY() : 0.0F;
         INVERSE_DECALEE.translation(2.0F * dx / scene.width, 2.0F * dy / scene.height, 0.0F).mul(vue).invert();
         AVANT_DECALEE.translation(2.0F * dx / scene.width, 2.0F * dy / scene.height, 0.0F).mul(avant);
         if (!PasseMouvement.dessiner(device, enc, scene, proche, suite ? INVERSE_DECALEE : null, AVANT_DECALEE, zeroUn)) {
            throw new IllegalStateException("passe de mouvement indisponible");
         }

         if (!INVERSE.isFinite()) {
            INVERSE.identity();
         }

         PurescaleFrameHistory.cameraDelta(DEPLACEMENT);
         octets.clear();
         ecrire(Std140Builder.intoBuffer(octets), INVERSE, avant, DEPLACEMENT, PasseMouvement.seuilMain(), scene.width, scene.height, largeur, hauteur, dx, dy, suite, zeroUn, PasseMouvement.endroit());
         octets.position(0).limit(TAILLE);
         enc.writeToBuffer(reglages.slice(), octets);

         try (RenderPass pass = enc.createRenderPass(() -> "sc_upscaler/memoire", sortie.getColorTextureView(), SANS_VIDER)) {
            pass.setPipeline(PurescaleShaders.MEMOIRE);
            pass.bindTexture("Image", scene.getColorTextureView(), proche);
            pass.bindTexture("Profondeur", scene.getDepthTextureView(), proche);
            pass.bindTexture("ObjMotion", PasseMouvement.vue(), proche);
            pass.bindTexture("Memoire", memoire.getColorTextureView(), lisse);
            pass.setUniform("MemoireConfig", reglages);
            pass.draw(3, 1, 0, 0);
         }

         TextureTarget resultat = sortie;
         sortie = memoire;
         memoire = resultat;
         pleine = true;
         return resultat.getColorTextureView();
      } catch (RuntimeException | LinkageError e) {
         prete = false;
         pleine = false;
         Purescale.LOGGER.error("[SC Upscaler] mode Intégré en panne : FSR 1 à la place", e);
         return null;
      }
   }

   static void ecrire(
      Std140Builder b, Matrix4f inverse, Matrix4f avant, float[] deplacement, float seuilMain, int petiteL, int petiteH, int largeur, int hauteur,
      float dx, float dy, boolean suite, boolean zeroUn, boolean endroit
   ) {
      b.putMat4f(inverse).putMat4f(avant).putVec4(deplacement[0], deplacement[1], deplacement[2], seuilMain).putVec4(petiteL, petiteH, largeur, hauteur)
         .putVec4(dx, dy, suite ? 1.0F : 0.0F, zeroUn ? 1.0F : 0.0F)
         .putVec4(endroit ? 1.0F : 0.0F, 0.0F, 0.0F, 0.0F);
   }

   /** Rend la mémoire de la carte : FSR 1, DLSS et FSR 4.1 n'en ont pas besoin. */
   static void fermer() {
      if (memoire != null) {
         memoire.destroyBuffers();
         sortie.destroyBuffers();
         memoire = sortie = null;
      }

      if (reglages != null) {
         reglages.close();
         reglages = null;
         MemoryUtil.memFree(octets);
         octets = null;
      }

      pleine = false;
   }
}
