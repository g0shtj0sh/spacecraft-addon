package fr.scaddons.upscaler.moteur;

import java.net.URI;
import java.util.List;

/**
 * Fichiers DLSS et FSR 4.1, pris chez leur éditeur : NVIDIA (Streamline 2.14.1) et AMD (FidelityFX 2.3.0). Seules les DLL de liaison viennent
 * de l'auteur de PureScale, qui les donne en CC0. Adresse, taille et empreinte de chaque fichier sont figées ici : tout écart est refusé.
 */
public enum Paquet {
   DLSS(
      nvidia("NvLowLatencyVk.dll", 57840, "2a77dc3e1c724b7eea5755be0ae7423752e79a2459fae72181a9f00e3507e5d6", 691861, 28693),
      nvidia("nvngx_dlss.dll", 58956912, "3975567b8943c53acce397f2b72380092f84f162d00b0d2c7d08a1025c563983", 2277817, 31123319),
      nvidia("sl.common.dll", 843392, "82924a8954dd671e09351c5de0eb87ad0eb25b944cc9f9ab955ca1d9950de15d", 58701008, 390298),
      nvidia("sl.dlss.dll", 422016, "73bf52c0cfaa5900a8f3f4a91306e4625e7cca696dfb305aae44c9f97b582e1f", 59926646, 194964),
      nvidia("sl.interposer.dll", 652928, "8c87c9499461da561edd529aa9bf7831d67d7b94ebb1c1a5ed54ef4934e1ea4c", 60121665, 284550),
      nvidia("sl.pcl.dll", 360064, "f13d51cfa05f4cd514df2026049e2db8adf359221713170ad386fd499915b582", 61095541, 167265),
      nvidia("sl.reflex.dll", 388736, "0ce9725e3e03ea9e7f81d008b57f33ee365973d2e349131c8b1c3e3378fe2db0", 61262857, 180983),
      new Fichier("purescale_dlss.dll", 164352, "58ce12a74a41a0c49c20d08695d93f2d3ad50557f26f4bbcf52734cf620da737", Paquet.LIAISON + "dlss-win64.zip", 33181387, 88667)
   ),
   DLSS_FG(
      nvidia("dlssgl/NvLowLatencyVk.dll", 57840, "2a77dc3e1c724b7eea5755be0ae7423752e79a2459fae72181a9f00e3507e5d6", 691861, 28693),
      nvidia("dlssgl/nvngx_dlss.dll", 58956912, "3975567b8943c53acce397f2b72380092f84f162d00b0d2c7d08a1025c563983", 2277817, 31123319),
      nvidia("dlssgl/sl.common.dll", 843392, "82924a8954dd671e09351c5de0eb87ad0eb25b944cc9f9ab955ca1d9950de15d", 58701008, 390298),
      nvidia("dlssgl/sl.dlss.dll", 422016, "73bf52c0cfaa5900a8f3f4a91306e4625e7cca696dfb305aae44c9f97b582e1f", 59926646, 194964),
      nvidia("dlssgl/sl.interposer.dll", 652928, "8c87c9499461da561edd529aa9bf7831d67d7b94ebb1c1a5ed54ef4934e1ea4c", 60121665, 284550),
      nvidia("dlssgl/sl.pcl.dll", 360064, "f13d51cfa05f4cd514df2026049e2db8adf359221713170ad386fd499915b582", 61095541, 167265),
      nvidia("dlssgl/sl.reflex.dll", 388736, "0ce9725e3e03ea9e7f81d008b57f33ee365973d2e349131c8b1c3e3378fe2db0", 61262857, 180983),
      nvidia("dlssgl/nvngx_dlssg.dll", 7460976, "ff6e90eb78b827927dff5b4ecc6b1c870c2e9bca29ed9f48c7d348cc9e170b82", 54975836, 3717448),
      nvidia("dlssgl/sl.dlss_g.dll", 636032, "f4a6b2b14dcc0b1485989e430d3b4e3a44ac1800b92ba1ad74f476e64fb2b09c", 59635717, 290880),
      new Fichier("purescale_opengl_fg.dll", 45568, "037e95d98bb01b88a258ecc259b26ef06f0c31159ecd5d6d4d31436a1622d7f6", Paquet.LIAISON + "dlss-fg-win64.zip", 43735138, 22576)
   ),
   FSR41(
      new Fichier("amd_fidelityfx_loader_dx12.dll", 26376, "e2d85aa05a9bd9ed8b38935fdf5199372cca6f74c12015143bb6f945ee1608aa", Paquet.AMD + "amd_fidelityfx_loader_dx12.dll", 0, 0),
      new Fichier("amd_fidelityfx_upscaler_dx12.dll", 28761864, "d0dcccc74a43c44ba435b7a369b456e0970d8a4464e4bd683119b374f2c9fb46", Paquet.AMD + "amd_fidelityfx_upscaler_dx12.dll", 0, 0),
      new Fichier("purescale_fsr41.dll", 142848, "5304fe7532ea0eb560b841e93dff5fd3dd1b624b160cf4d5817eb4e1d20a4932", Paquet.LIAISON + "fsr41-win64.zip", 17210882, 71177)
   );

   private static final String NVIDIA = "https://github.com/NVIDIA-RTX/Streamline/releases/download/v2.14.1/streamline-sdk-v2.14.1.zip";
   private static final String AMD = "https://raw.githubusercontent.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK/v2.3.0/Kits/FidelityFX/signedbin/";
   private static final String LIAISON = "https://github.com/XsoraS/purescale/releases/download/dlss_fsr_fg_neural_rendering/purescale-modern-";

   public final List<Fichier> fichiers;
   /** Octets à télécharger. */
   public final long taille;

   Paquet(Fichier... fichiers) {
      this.fichiers = List.of(fichiers);
      this.taille = this.fichiers.stream().mapToLong(Fichier::aTelecharger).sum();
   }

   private static Fichier nvidia(String chemin, long taille, String sha256, long debut, long compresse) {
      return new Fichier(chemin, taille, sha256, NVIDIA, debut, compresse);
   }

   /**
    * @param debut place du fichier dans l'archive zip à cette adresse, pour ne demander que ce morceau (l'archive de NVIDIA fait 276 Mo)
    * @param compresse taille de ce morceau, 0 si l'adresse est celle du fichier lui-même
    */
   public record Fichier(String chemin, long taille, String sha256, String source, long debut, long compresse) {
      public URI adresse() {
         return URI.create(this.source);
      }

      public long aTelecharger() {
         return this.compresse > 0 ? this.compresse : this.taille;
      }
   }
}
