package fr.scaddons.creatif.reglages;

import com.spacecraft.blueprint.BlueprintData;
import fr.scaddons.creatif.Creatif;
import fr.scaddons.creatif.marque.MarquesVaisseau;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * PREUVE qu'un plan a été capturé ici par ce joueur, sur son vaisseau (0.9.0) : le nom d'auteur d'un fichier se falsifie, pas
 * un sceau HMAC-SHA256 fait avec une clé qui ne quitte pas ce serveur (ou ce PC en solo). Il couvre les blocs, la peinture, le
 * violet, les réglages, les contenus et les parties mobiles : un fichier retouché n'est plus prouvé. Le nom du plan, sa date et son
 * identifiant n'y sont pas : on peut renommer un plan.
 */
public final class Signature {
    private static final int TAILLE = 32;
    private static byte @Nullable [] cle;

    private final UUID joueur;
    private final byte[] sceau;
    /** Vérifié une fois : un plan ne change jamais après sa lecture. */
    private volatile @Nullable Boolean bonne;

    private Signature(UUID joueur, byte[] sceau) {
        this.joueur = joueur;
        this.sceau = sceau;
    }

    // ---- fichier ----

    static @Nullable Signature lire(@Nullable Tag t) {
        if (!(t instanceof CompoundTag c)) return null;
        byte[] s = c.getByteArray("h").orElse(null);
        long a = c.getLongOr("a", 0L), b = c.getLongOr("b", 0L);
        return s == null || s.length != TAILLE ? null : new Signature(new UUID(a, b), s);
    }

    CompoundTag versNbt() {
        CompoundTag c = new CompoundTag();
        c.putLong("a", joueur.getMostSignificantBits());
        c.putLong("b", joueur.getLeastSignificantBits());
        c.putByteArray("h", sceau);
        return c;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Signature s && s.joueur.equals(joueur) && Arrays.equals(s.sceau, sceau);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(sceau);
    }

    // ---- serveur ----

    public static @Nullable Signature de(BlueprintData plan) {
        return ((StockageReglages) (Object) Plans.stockage(plan)).sca$signature();
    }

    public static void ranger(BlueprintData plan, @Nullable Signature s) {
        ((StockageReglages) (Object) Plans.stockage(plan)).sca$setSignature(s);
    }

    /** À la capture, une fois le plan complet. */
    public static void signer(BlueprintData plan, UUID joueur) {
        try {
            ranger(plan, null);
            // ce que SpaceCraft écarte à la relecture (peinture invalide...) ne doit pas casser le sceau : on scelle le plan relu
            BlueprintData relu = com.spacecraft.blueprint.BlueprintFiles.decodeTransfer(com.spacecraft.blueprint.BlueprintFiles.encodeTransfer(plan)).data();
            ranger(plan, new Signature(joueur, sceller(relu, joueur)));
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            ranger(plan, null);
            Creatif.log("plan : pas signé (" + e + ")");
        }
    }

    /** Ce plan a-t-il été capturé ici par « joueur », sans retouche depuis ? */
    static boolean prouve(BlueprintData plan, UUID joueur) {
        Signature s = de(plan);
        if (s == null || !s.joueur.equals(joueur)) return false;
        Boolean b = s.bonne;
        if (b == null) {
            try {
                b = MessageDigest.isEqual(s.sceau, sceller(plan, joueur));
            } catch (IOException | GeneralSecurityException | RuntimeException e) {
                Creatif.log("plan : signature non vérifiée (" + e + ")");
                b = false;
            }
            s.bonne = b;
        }
        return b;
    }

    private static byte[] sceller(BlueprintData plan, UUID joueur) throws IOException, GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(cle(), "HmacSHA256"));
        mac.update(joueur.toString().getBytes(StandardCharsets.US_ASCII));
        mac.update(empreinte(plan));
        return mac.doFinal();
    }

    private static synchronized byte[] cle() throws IOException {
        if (cle != null) return cle;
        Path f = FabricLoader.getInstance().getConfigDir().resolve("sc_creatif-signature.key");
        if (Files.isRegularFile(f) && Files.size(f) == TAILLE) return cle = Files.readAllBytes(f);
        byte[] neuve = new byte[TAILLE];
        new SecureRandom().nextBytes(neuve);
        Files.createDirectories(f.getParent());
        Files.write(f, neuve, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        try {
            Files.setPosixFilePermissions(f, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignore) {
            // Windows : droits du dossier du joueur
        }
        return cle = neuve;
    }

    // ---- empreinte : même plan, même résultat, quel que soit l'ordre d'écriture ----

    static byte[] empreinte(BlueprintData plan) throws GeneralSecurityException {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        grille(d, plan);
        Tetes tetes = Tetes.de(plan);
        if (tetes != null) {
            ecrire(d, "refus=" + tetes.refus());
            for (Tetes.Tete t : tetes.liste()) {
                nbt(d, t.lien());
                grille(d, t.plan());
            }
        }
        for (int i = 1; i <= plan.parts().size(); i++) {
            var p = plan.parts().get(i - 1);
            ecrire(d, "partie=" + p.parent() + " " + p.base().asLong() + " " + p.head().asLong() + " " + p.value());
            BlueprintData vue = Plans.vue(plan, i);
            nbt(d, Bras.de(vue).versNbt());
            grille(d, vue);
        }
        return d.digest();
    }

    private static final Map<Object, String> TEXTES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Gardée en mémoire : demandée à chaque bloc d'une projection. */
    static String empreinteTexte(BlueprintData plan) {
        return TEXTES.computeIfAbsent(Plans.stockage(plan), k -> calculer(plan));
    }

    private static String calculer(BlueprintData plan) {
        try {
            return HexFormat.of().formatHex(empreinte(plan));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void grille(MessageDigest d, BlueprintData plan) {
        record Case(long pos, BlockState etat, int peinture) {}
        List<Case> cases = new ArrayList<>(plan.blockCount());
        plan.forEachBlock((x, y, z, s) -> cases.add(new Case(BlockPos.asLong(x, y, z), s, plan.getPaint(x, y, z))));
        cases.sort(java.util.Comparator.comparingLong(Case::pos));
        Map<BlockState, String> noms = new IdentityHashMap<>();
        ecrire(d, "blocs=" + cases.size());
        for (Case c : cases) ecrire(d, c.pos() + " " + noms.computeIfAbsent(c.etat(), BlockState::toString) + " " + c.peinture());
        List<String> marques = new ArrayList<>();
        MarquesVaisseau.de(Plans.stockage(plan)).forEach((p, v) -> marques.add(Long.toString(p)));
        java.util.Collections.sort(marques);
        ecrire(d, "violet=" + marques);
        Reglages r = Reglages.de(plan);
        if (r != null) nbt(d, r.versNbt());
    }

    private static void nbt(MessageDigest d, Tag t) {
        switch (t) {
            case CompoundTag c -> {
                ecrire(d, "{" + c.size());
                c.keySet().stream().sorted().forEach(k -> {
                    ecrire(d, k);
                    nbt(d, c.get(k));
                });
            }
            case ListTag l -> {
                ecrire(d, "[" + l.size());
                for (Tag x : l) nbt(d, x);
            }
            default -> ecrire(d, t.getId() + ":" + t);
        }
    }

    /** Longueur d'abord : deux suites différentes ne donnent jamais les mêmes octets. */
    private static void ecrire(MessageDigest d, String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        d.update(new byte[] {(byte) (b.length >>> 24), (byte) (b.length >>> 16), (byte) (b.length >>> 8), (byte) b.length});
        d.update(b);
    }
}
