package fr.scaddons.upscaler.moteur;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Racine du moteur repris de PureScale 1.4.0 (XsoraS, CC0 1.0). */
public final class Purescale {
   public static final String MOD_ID = "sc_upscaler";
   public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

   private Purescale() {
   }

   public static Identifier id(String path) {
      return Identifier.fromNamespaceAndPath(MOD_ID, path);
   }
}
