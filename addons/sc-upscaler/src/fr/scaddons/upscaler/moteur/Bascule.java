package fr.scaddons.upscaler.moteur;

/** Compte les fois où le monde change d'image (mod allumé, éteint, autre taille). Fil de rendu seulement. */
public final class Bascule {
   private static int derniere, numero;

   private Bascule() {
   }

   /** Avant le monde. {@code version} : 0 pour l'image du jeu, sinon le numéro de la nôtre. */
   static void image(int version) {
      if (version != derniere) {
         derniere = version;
         numero++;
      }
   }

   public static int numero() {
      return numero;
   }
}
