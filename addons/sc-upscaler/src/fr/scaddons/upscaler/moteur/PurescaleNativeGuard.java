package fr.scaddons.upscaler.moteur;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public final class PurescaleNativeGuard {
   private PurescaleNativeGuard() {
   }

   private static Path marker(String library) {
      return Paths.get(library + ".crashguard");
   }

   public static boolean blocked(String library) {
      Path m = marker(library);
      if (!Files.exists(m)) {
         return false;
      }

      try {
         Files.deleteIfExists(m);
      } catch (Exception var3) {
      }

      System.out
         .println("[PureScale] " + Paths.get(library).getFileName() + " was active when the game last terminated abnormally; it is disabled for this launch.");
      return true;
   }

   public static void arm(String library) {
      Path m = marker(library);

      try {
         Files.write(m, new byte[0]);
      } catch (Exception e) {
         return;
      }

      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
         try {
            Files.deleteIfExists(m);
         } catch (Exception var2) {
         }
      }, "PureScale native guard"));
   }
}
