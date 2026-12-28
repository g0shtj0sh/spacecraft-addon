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
import fr.scaddons.upscaler.mouvement.CartePleine;
import fr.scaddons.upscaler.mouvement.Mobiles;
import fr.scaddons.upscaler.mouvement.Objet;
import fr.scaddons.upscaler.mouvement.Suivi;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

/**
 * Dessine le mouvement des vaisseaux et des entités dans une texture lue par tous les agrandissements. Un rectangle d'écran par boîte :
 * un vaisseau lointain ne coûte que ses pixels, et rien n'est dessiné quand rien ne bouge.
 */
final class PasseMouvement {
   static final int OBJETS_MAX = Suivi.VAISSEAUX_MAX + Suivi.ENTITES_MAX;
   static final int ENTETE = 144;
   static final int OBJET = 144;
   static final int TAILLE = ENTETE + OBJETS_MAX * OBJET;
   /** Iris dessine la main avec le monde, dans une tranche de profondeur à elle (0,4375 à 0,5625) où rien d'autre ne tombe : 0,1 bloc. */
   private static final float MAIN_IRIS = 0.43F;
   private static final int TROP_GRANDE = -2;
   private static final Optional<org.joml.Vector4fc> VIDE = Optional.of(new Vector4f(0.0F));

   private static final Matrix4f VP = new Matrix4f();
   private static final Matrix4f VERS_ECRAN = new Matrix4f();
   private static final Vector4f COIN = new Vector4f();
   private static final float[] RECTANGLE = new float[4];
   private static final List<CartePleine> POSEES = new ArrayList<>();

   private static TextureTarget cible;
   private static GpuBuffer objets, cases;
   private static ByteBuffer octets;
   private static boolean essayee, prete, vide;
   private static int motsMax;

   private PasseMouvement() {
   }

   static GpuTextureView vue() {
      return cible.getColorTextureView();
   }

   /** Avec un shader, Iris remet la profondeur à l'endroit : proche = 0, ciel = 1. Sans shader, le jeu fait l'inverse. */
   static boolean endroit() {
      return PurescaleRenderer.nativeProjection().m22() < 0.0F;
   }

   /** Proximité au-delà de laquelle un pixel est la main ; 0 quand elle n'est pas dans l'image : sans shader, elle est dessinée après. */
   static float seuilMain() {
      return endroit() && Mobiles.mainVisible() ? MAIN_IRIS : 0.0F;
   }

   /** {@code invCur} null : pas d'image d'avant, la texture est seulement vidée. Faux si la carte graphique refuse le programme. */
   static boolean dessiner(GpuDevice device, CommandEncoder enc, RenderTarget scene, GpuSampler proche, Matrix4f invCur, Matrix4f prevVp, boolean zeroUn) {
      if (!essayee) {
         essayee = true;
         prete = device.precompilePipeline(PurescaleShaders.OBJETS).isValid();
         motsMax = Accord.vulkan() ? 0 : GL11.glGetInteger(GL31.GL_MAX_TEXTURE_BUFFER_SIZE);
      }

      if (!prete) {
         return false;
      }

      if (cible == null) {
         cible = new TextureTarget("sc_upscaler_mouvement", scene.width, scene.height, false, GpuFormat.RGBA16_FLOAT);
         vide = false;
      } else if (cible.width != scene.width || cible.height != scene.height) {
         cible.resize(scene.width, scene.height);
         vide = false;
      }

      List<Objet> mouvements = invCur == null ? List.of() : Mobiles.mouvements();
      if (mouvements.isEmpty() && vide) {
         return true;
      }

      if (objets == null) {
         objets = device.createBuffer(() -> "sc_upscaler/objets", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, TAILLE);
         octets = MemoryUtil.memCalloc(TAILLE);
      }

      int nombre = 0;
      if (!mouvements.isEmpty()) {
         int mots = placer(mouvements, motsMax, POSEES);
         if (mots >= 0 || cases == null) {
            poserCases(device, Math.max(0, mots));
         }

         octets.clear();
         nombre = ecrire(Std140Builder.intoBuffer(octets), mouvements, invCur, prevVp, zeroUn, endroit(), scene.width, scene.height);
         if (nombre > 0) {
            octets.position(0).limit(ENTETE + nombre * OBJET);
            enc.writeToBuffer(objets.slice(0, ENTETE + nombre * OBJET), octets);
         }
      }

      if (nombre == 0 && vide) {
         return true;
      }

      try (RenderPass pass = enc.createRenderPass(() -> "sc_upscaler/mouvement", cible.getColorTextureView(), VIDE)) {
         if (nombre > 0) {
            pass.setPipeline(PurescaleShaders.OBJETS);
            pass.bindTexture("InDepth", scene.getDepthTextureView(), proche);
            pass.setUniform("Mouvement", objets);
            pass.setUniform("Cases", cases);
            pass.draw(6 * nombre, 1, 0, 0);
         }
      }

      vide = nombre == 0;
      return true;
   }

   /** Remplit le tampon et rend le nombre de rectangles. Un objet hors de l'écran n'y est pas ; le dernier écrit l'emporte. */
   static int ecrire(Std140Builder b, List<Objet> mouvements, Matrix4f invCur, Matrix4f prevVp, boolean zeroUn, boolean endroit, int largeur, int hauteur) {
      b.putMat4f(invCur).putMat4f(prevVp).putVec4(zeroUn ? 1.0F : 0.0F, endroit ? 1.0F : 0.0F, 0.0F, 0.0F);
      invCur.invert(VP);
      int nombre = 0;
      int libres = OBJETS_MAX - mouvements.size();

      for (int i = 0; i < mouvements.size(); i++) {
         Objet o = mouvements.get(i);
         o.versLocal.invertAffine(VERS_ECRAN).mulLocal(VP);
         CartePleine c = o.carte;
         boolean carte = c != null && c.place >= 0;
         double[] t = o.boite;
         float x0 = carte ? c.minX : (float)t[0], y0 = carte ? c.minY : (float)t[1], z0 = carte ? c.minZ : (float)t[2];
         float x1 = carte ? c.minX + c.nx : (float)t[3], y1 = carte ? c.minY + c.ny : (float)t[4], z1 = carte ? c.minZ + c.nz : (float)t[5];
         if (rectangle(x0, y0, z0, x1, y1, z1, carte ? 0.2F : 0.0F, largeur, hauteur)) {
            objet(b, o, x0, y0, z0, x1, y1, z1, carte ? c.place : -1);
            nombre++;
         }

         for (int k = 0; k < o.nombreParties && libres > 0; k++) {
            double[] p = o.parties;
            int j = k * 6;
            if (rectangle((float)p[j], (float)p[j + 1], (float)p[j + 2], (float)p[j + 3], (float)p[j + 4], (float)p[j + 5], 0.0F, largeur, hauteur)) {
               objet(b, o, (float)p[j], (float)p[j + 1], (float)p[j + 2], (float)p[j + 3], (float)p[j + 4], (float)p[j + 5], -1);
               nombre++;
               libres--;
            }
         }
      }

      return nombre;
   }

   private static void objet(Std140Builder b, Objet o, float x0, float y0, float z0, float x1, float y1, float z1, int debut) {
      lignes(b, o.versAvant);
      lignes(b, o.versLocal);
      b.putVec4(x0, y0, z0, debut).putVec4(x1, y1, z1, 0.0F).putVec4(RECTANGLE[0], RECTANGLE[1], RECTANGLE[2], RECTANGLE[3]);
   }

   /** Place à l'écran de la boîte, un pixel de marge ; tout l'écran si elle passe derrière la caméra. Faux si elle n'est pas visible. */
   private static boolean rectangle(float x0, float y0, float z0, float x1, float y1, float z1, float marge, int largeur, int hauteur) {
      float gauche = Float.POSITIVE_INFINITY, bas = gauche, droite = -gauche, haut = droite;
      int derriere = 0;
      for (int i = 0; i < 8; i++) {
         COIN.set((i & 1) == 0 ? x0 - marge : x1 + marge, (i & 2) == 0 ? y0 - marge : y1 + marge, (i & 4) == 0 ? z0 - marge : z1 + marge, 1.0F).mul(VERS_ECRAN);
         if (!(COIN.w > 0.01F)) {
            derriere++;
            continue;
         }

         float x = COIN.x / COIN.w;
         float y = COIN.y / COIN.w;
         gauche = Math.min(gauche, x);
         droite = Math.max(droite, x);
         bas = Math.min(bas, y);
         haut = Math.max(haut, y);
      }

      if (derriere == 8) {
         return false;
      }

      boolean tout = derriere > 0;
      RECTANGLE[0] = tout ? -1.0F : Math.max(-1.0F, gauche - 2.0F / largeur);
      RECTANGLE[1] = tout ? -1.0F : Math.max(-1.0F, bas - 2.0F / hauteur);
      RECTANGLE[2] = tout ? 1.0F : Math.min(1.0F, droite + 2.0F / largeur);
      RECTANGLE[3] = tout ? 1.0F : Math.min(1.0F, haut + 2.0F / hauteur);
      return RECTANGLE[0] < RECTANGLE[2] && RECTANGLE[1] < RECTANGLE[3];
   }

   private static void lignes(Std140Builder b, Matrix4f m) {
      b.putVec4(m.m00(), m.m10(), m.m20(), m.m30()).putVec4(m.m01(), m.m11(), m.m21(), m.m31()).putVec4(m.m02(), m.m12(), m.m22(), m.m32());
   }

   /**
    * Donne une place à chaque carte dans la mémoire de la carte graphique. Rend le nombre de mots à envoyer, ou -1 si tout y est déjà :
    * un vaisseau qui s'éloigne ou s'arrête n'oblige à rien renvoyer.
    */
   static int placer(List<Objet> mouvements, int motsMax, List<CartePleine> posees) {
      boolean manque = false;
      for (int i = 0; i < mouvements.size() && !manque; i++) {
         CartePleine c = mouvements.get(i).carte;
         manque = c != null && c.place == -1;
      }

      if (!manque) {
         return -1;
      }

      for (int i = 0; i < posees.size(); i++) {
         posees.get(i).place = -1;
      }

      posees.clear();
      int mots = 0;
      for (int i = 0; i < mouvements.size(); i++) {
         CartePleine c = mouvements.get(i).carte;
         if (c != null) {
            boolean tient = (long)mots + c.bits.length <= motsMax;
            c.place = tient ? mots : TROP_GRANDE;
            mots += tient ? c.bits.length : 0;
            posees.add(c);
         }
      }

      return mots;
   }

   private static void poserCases(GpuDevice device, int mots) {
      ByteBuffer tampon = MemoryUtil.memCalloc(Math.max(4, mots) * 4);

      try {
         for (int i = 0; i < POSEES.size(); i++) {
            CartePleine c = POSEES.get(i);
            if (c.place >= 0) {
               tampon.position(c.place * 4).slice().order(tampon.order()).asIntBuffer().put(c.bits);
            }
         }

         tampon.position(0);
         if (cases != null) {
            cases.close();
         }

         cases = device.createBuffer(() -> "sc_upscaler/cases", GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER, tampon);
      } finally {
         MemoryUtil.memFree(tampon);
      }
   }

   static void fermer() {
      if (cible != null) {
         cible.destroyBuffers();
         cible = null;
      }

      if (objets != null) {
         objets.close();
         objets = null;
         MemoryUtil.memFree(octets);
         octets = null;
      }

      if (cases != null) {
         cases.close();
         cases = null;
      }

      for (int i = 0; i < POSEES.size(); i++) {
         POSEES.get(i).place = -1;
      }

      POSEES.clear();
   }
}
