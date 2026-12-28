package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.TextureTarget;

/**
 * L'image du monde, dessinée à la place de celle du jeu. Iris reconnaît une image à son seul numéro de version : le nôtre part de très haut,
 * jamais égal à celui du jeu. Iris voit ainsi chaque passage de l'une à l'autre, même quand les deux ont la même taille.
 * Les deux méthodes remplacent celles qu'Iris ajoute à RenderTarget ; sans Iris, personne ne les appelle.
 */
final class CibleScene extends TextureTarget {
   private static int dernier = 1 << 24;
   /** Sans valeur de départ ici : elle effacerait celle que le constructeur parent vient de donner par {@link #destroyBuffers}. */
   private int version;

   CibleScene(int largeur, int hauteur) {
      super("purescale_scene", largeur, hauteur, true, GpuFormat.RGBA8_UNORM);
   }

   /** Appelée aussi par chaque changement de taille. */
   @Override
   public void destroyBuffers() {
      super.destroyBuffers();
      version = ++dernier;
   }

   int version() {
      return version;
   }

   public int iris$getDepthBufferVersion() {
      return version();
   }

   public int iris$getColorBufferVersion() {
      return version();
   }
}
