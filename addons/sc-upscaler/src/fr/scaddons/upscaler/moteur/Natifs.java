package fr.scaddons.upscaler.moteur;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Téléchargement et contrôle des fichiers natifs. Aucune dépendance à Minecraft : testé seul. */
public final class Natifs {
   private Natifs() {
   }

   public static final class Refus extends IOException {
      public Refus(String message) {
         super(message);
      }
   }

   /** Vrai si chaque fichier est présent, à la bonne taille et avec la bonne empreinte. */
   public static boolean controler(Path dossier, List<Paquet.Fichier> fichiers) {
      try {
         for (Paquet.Fichier f : fichiers) {
            Path p = dossier.resolve(f.chemin());
            if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) || Files.size(p) != f.taille()) {
               return false;
            }
         }

         for (Paquet.Fichier f : fichiers) {
            if (!empreinte(dossier.resolve(f.chemin())).equals(f.sha256())) {
               return false;
            }
         }

         return !fichiers.isEmpty();
      } catch (IOException e) {
         return false;
      }
   }

   public static String empreinte(Path fichier) throws IOException {
      MessageDigest d = sha256();
      byte[] tampon = new byte[1 << 16];

      try (InputStream in = Files.newInputStream(fichier)) {
         for (int n = in.read(tampon); n >= 0; n = in.read(tampon)) {
            d.update(tampon, 0, n);
         }
      }

      return HexFormat.of().formatHex(d.digest());
   }

   /** Télécharge chaque fichier et le contrôle dans un dépôt à part. Rien n'est posé tant que tout n'est pas vérifié. */
   public static void installer(List<Paquet.Fichier> fichiers, Path dossier, LongConsumer avance, BooleanSupplier annule) throws IOException, InterruptedException {
      Files.createDirectories(dossier);
      Path depot = Files.createTempDirectory(dossier, "depot-");

      try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build()) {
         try {
            long fait = 0L;

            for (Paquet.Fichier f : fichiers) {
               Path cible = depot.resolve(f.chemin());
               Files.createDirectories(cible.getParent());
               long avant = fait;
               telecharger(client, f, cible, n -> avance.accept(avant + n), annule);
               fait += f.aTelecharger();
            }
         } finally {
            client.shutdownNow();
         }

         for (Paquet.Fichier f : fichiers) {
            Path cible = dossier.resolve(f.chemin());
            Files.createDirectories(cible.getParent());
            Files.move(depot.resolve(f.chemin()), cible, StandardCopyOption.REPLACE_EXISTING);
         }
      } finally {
         vider(depot);
      }
   }

   /** Un fichier seul, ou son morceau dans une archive zip. L'empreinte porte sur le fichier obtenu, d'où qu'il vienne. */
   private static void telecharger(HttpClient client, Paquet.Fichier f, Path cible, LongConsumer avance, BooleanSupplier annule)
      throws IOException, InterruptedException {
      boolean morceau = f.compresse() > 0;
      HttpRequest.Builder demande = HttpRequest.newBuilder(f.adresse()).timeout(Duration.ofSeconds(60));
      if (morceau) {
         demande.header("Range", "bytes=" + f.debut() + "-" + (f.debut() + f.compresse() - 1));
      }

      HttpResponse<InputStream> reponse = client.send(demande.build(), HttpResponse.BodyHandlers.ofInputStream());
      MessageDigest d = sha256();
      Inflater inflater = new Inflater(true);
      long recu = 0L, total = 0L;

      try (InputStream in = reponse.body(); OutputStream out = Files.newOutputStream(cible)) {
         if (reponse.statusCode() != (morceau ? 206 : 200)) {
            throw new IOException("HTTP " + reponse.statusCode());
         }

         byte[] tampon = new byte[1 << 16], clair = new byte[1 << 16];

         for (int n = in.read(tampon); n >= 0; n = in.read(tampon)) {
            if (annule.getAsBoolean()) {
               throw new InterruptedException("annulé");
            }

            recu += n;
            if (recu > f.aTelecharger()) {
               throw new Refus(f.chemin() + " : plus grand que prévu");
            }

            avance.accept(recu);
            if (!morceau) {
               total += n;
               d.update(tampon, 0, n);
               out.write(tampon, 0, n);
               continue;
            }

            inflater.setInput(tampon, 0, n);
            for (int c = inflater.inflate(clair); c > 0; c = inflater.inflate(clair)) {
               total += c;
               if (total > f.taille()) {
                  throw new Refus(f.chemin() + " : plus grand que prévu");
               }

               d.update(clair, 0, c);
               out.write(clair, 0, c);
            }
         }
      } catch (DataFormatException e) {
         throw new Refus(f.chemin() + " : morceau illisible");
      } finally {
         inflater.end();
      }

      if (total != f.taille() || !HexFormat.of().formatHex(d.digest()).equals(f.sha256())) {
         throw new Refus(f.chemin() + " : empreinte différente");
      }
   }

   private static void vider(Path dossier) throws IOException {
      try (var chemins = Files.walk(dossier)) {
         for (Path p : chemins.sorted(java.util.Comparator.reverseOrder()).toList()) {
            Files.deleteIfExists(p);
         }
      }
   }

   private static MessageDigest sha256() {
      try {
         return MessageDigest.getInstance("SHA-256");
      } catch (NoSuchAlgorithmException e) {
         throw new IllegalStateException(e);
      }
   }
}
