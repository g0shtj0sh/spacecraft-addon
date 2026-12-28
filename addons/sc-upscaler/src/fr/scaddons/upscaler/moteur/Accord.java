package fr.scaddons.upscaler.moteur;

import com.mojang.blaze3d.systems.RenderSystem;
import com.purescale.client.dlss.PurescaleDLSS;
import com.purescale.client.dlss.PurescaleFSR41;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/** Dit si DLSS, FSR 4.1 et la génération DLSS peuvent servir. Rien n'est chargé avant le contrôle des empreintes. */
public final class Accord {
   public static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")
      && System.getProperty("os.arch", "").contains("64");
   private static final SystemToast.SystemToastId BULLE = new SystemToast.SystemToastId(8000L);

   public enum Etat {
      INCONNU,
      CONTROLE,
      ABSENT,
      PRET
   }

   private static final Map<Paquet, Etat> ETATS = new EnumMap<>(Paquet.class);
   private static Boolean vulkan;
   private static boolean panne;

   private Accord() {
   }

   public static Path dossier() {
      return FabricLoader.getInstance().getGameDir().resolve("sc_upscaler_natifs");
   }

   public static boolean vulkan() {
      if (vulkan == null) {
         vulkan = RenderSystem.getBackendDescription().toLowerCase(Locale.ROOT).contains("vulkan");
      }

      return vulkan;
   }

   /** Lance le contrôle hors du fil du jeu au premier appel. */
   public static synchronized Etat etat(Paquet p) {
      Etat e = ETATS.getOrDefault(p, Etat.INCONNU);
      if (e == Etat.INCONNU) {
         if (!WINDOWS || !Files.isDirectory(dossier())) {
            e = Etat.ABSENT;
            ETATS.put(p, e);
         } else {
            e = Etat.CONTROLE;
            ETATS.put(p, e);
            CompletableFuture.runAsync(() -> poser(p, Natifs.controler(dossier(), p.fichiers) ? Etat.PRET : Etat.ABSENT));
         }
      }

      return e;
   }

   public static synchronized void poser(Paquet p, Etat e) {
      ETATS.put(p, e);
   }

   public static boolean fichiersSurs(Paquet p) {
      return etat(p) == Etat.PRET;
   }

   /** Le pont DLSS + génération sait aussi agrandir : on attend de savoir s'il est là avant d'en charger un. */
   public static boolean vendeurPret(PurescaleConfig.UpscaleMode mode) {
      if (panne || !WINDOWS || vulkan()) {
         return false;
      }

      if (mode == PurescaleConfig.UpscaleMode.FSR41) {
         return fichiersSurs(Paquet.FSR41) && PurescaleFSR41.ensureAvailable();
      }

      Etat simple = etat(Paquet.DLSS), complet = etat(Paquet.DLSS_FG);
      return simple != Etat.CONTROLE
         && complet != Etat.CONTROLE
         && (simple == Etat.PRET || complet == Etat.PRET)
         && PurescaleDLSS.ensureAvailable();
   }

   public static boolean generationPrete() {
      return WINDOWS && !vulkan() && fichiersSurs(Paquet.DLSS_FG) && etat(Paquet.DLSS) != Etat.CONTROLE && PurescaleDLSSG.ensureAvailable();
   }

   public static boolean enPanne() {
      return panne;
   }

   public static void oublierPanne() {
      panne = false;
   }

   /** DLSS ou FSR a échoué trop de fois de suite : rendu normal jusqu'à ce que le joueur change un réglage. */
   public static void panne(String raison) {
      if (!panne) {
         panne = true;
         Purescale.LOGGER.warn("[SC Upscaler] DLSS/FSR arrêté, retour au rendu normal : {}", raison);
         message("sc_upscaler.message.panne");
      }
   }

   public static void message(String cle) {
      Minecraft mc = Minecraft.getInstance();
      SystemToast.addOrUpdate(mc.gui.toastManager(), BULLE, Component.literal("SC Upscaler"), Component.translatable(cle));
   }
}
