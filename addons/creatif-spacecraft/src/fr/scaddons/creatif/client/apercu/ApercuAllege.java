package fr.scaddons.creatif.client.apercu;

import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.PlanGrid;
import net.minecraft.core.BlockPos;
import com.spacecraft.client.preview.PreviewMesh;
import com.spacecraft.paint.Paint;
import fr.scaddons.creatif.client.mixin.PreviewMeshAccess;
import fr.scaddons.creatif.client.mixin.TextureAtlasAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Aperçu simplifié d'un plan que SpaceCraft juge trop détaillé ({@link PreviewMesh#MAX_QUADS} facettes ; ce plafond reste celui de ce
 * qui est dessiné). SpaceCraft fait lui-même le maillage complet, avec un plafond plus haut ; {@link Allegement} le réduit.
 *
 * <p>Un calcul par plan, sur un fil à part de basse priorité : {@link #get} rend null tant qu'il dure. Un autre plan choisi ou l'écran
 * fermé l'abandonne ; les derniers finis sont gardés. Méthodes publiques : fil du client.
 */
public final class ApercuAllege {
    private static final Logger LOG = LoggerFactory.getLogger("sc_creatif");
    private static final int GARDES = 4;
    /** Facettes demandées au plus à SpaceCraft (environ 100 octets chacune) ; au-delà, le plan est dessiné en cubes. Réglable pour les essais. */
    private static final int COMPLET_MAX = Integer.getInteger("sc_creatif.apercu.facettes", 800_000);
    private static final Executor FIL = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().name("Creatif SpaceCraft preview").daemon().priority(Thread.MIN_PRIORITY).factory());

    /** Aperçu prêt ; {@code mesh} null : calcul impossible. */
    public record Pret(@Nullable PreviewMesh mesh, int palier) {
    }

    /** Calculs finis ou en cours, dans l'ordre où ils ont été demandés. */
    private static final List<ApercuAllege> CALCULS = new ArrayList<>();

    private final BlueprintData plan;
    private final BlockStateModelSet modeles;
    private final CompletableFuture<Pret> resultat = new CompletableFuture<>();
    private volatile boolean arret;

    private ApercuAllege(BlueprintData plan, BlockStateModelSet modeles) {
        this.plan = plan;
        this.modeles = modeles;
    }

    /** Aperçu simplifié du plan, ou null tant qu'il se prépare. */
    public static @Nullable Pret get(BlueprintData plan) {
        BlockStateModelSet modeles = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        for (ApercuAllege c : CALCULS) if (c.modeles == modeles && c.plan.id().equals(plan.id())) return c.resultat.getNow(null);
        retirer(c -> !c.resultat.isDone() || c.modeles != modeles); // un seul calcul à la fois ; ressources rechargées : tout est à refaire
        if (CALCULS.size() == GARDES) CALCULS.removeFirst();
        ApercuAllege calcul = new ApercuAllege(plan, modeles);
        CALCULS.add(calcul);
        FIL.execute(calcul::lancer);
        return null;
    }

    /** Abandonne le calcul en cours (autre plan choisi, écran fermé). */
    public static void abandonner() {
        retirer(c -> !c.resultat.isDone());
    }

    /** Oublie un plan dont le fichier est relu. */
    public static void oublier(UUID id) {
        retirer(c -> c.plan.id().equals(id));
    }

    /** Rend toute la mémoire (déconnexion). */
    public static void vider() {
        retirer(c -> true);
    }

    private static void retirer(Predicate<ApercuAllege> lesquels) {
        CALCULS.removeIf(c -> {
            if (!lesquels.test(c)) return false;
            c.arret = true;
            return true;
        });
    }

    // ---------- fil à part ----------

    private void lancer() {
        try {
            resultat.complete(calculer());
        } catch (CancellationException e) {
            // abandonné : plus personne n'attend
        } catch (RuntimeException | OutOfMemoryError e) {
            LOG.warn("Aperçu simplifié du plan {} impossible", plan.id(), e);
            resultat.complete(new Pret(null, 0));
        }
    }

    private void verifier() {
        if (arret) throw new CancellationException();
    }

    /** Lit des textures sur le fil du client, qui n'attend jamais celui-ci. */
    private <T> T client(Supplier<T> lecture) {
        T r = Minecraft.getInstance().submit(() -> arret ? null : lecture.get()).join();
        verifier();
        return r;
    }

    private Pret calculer() {
        verifier();
        long debut = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        PreviewMesh complet = PreviewMesh.build(plan, modeles, mc.getBlockColors(), COMPLET_MAX);
        verifier();
        TextureAtlas planche = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        Textures textures = new Textures(client(() -> List.copyOf(((TextureAtlasAccessor) planche).sca$textures().values())));
        TextureAtlasSprite blanc = modeles.getParticleMaterial(Blocks.SNOW_BLOCK.defaultBlockState()).sprite();
        Allegement allegement = new Allegement(PreviewMesh.MAX_QUADS, blanc.getU(0.5F), blanc.getV(0.5F), () -> arret);
        Allegement.Resultat r = complet.tooDetailed() ? allegement.grouper(enCubes(allegement, textures)) : allegement.alleger(relever(complet, textures));
        PreviewMesh mesh = maillage(r.facettes());
        LOG.info("Aperçu simplifié du plan {} ({} blocs) : palier {}, {}, {} facettes, {} ms", plan.name(), plan.totalBlockCount(), r.palier(), r.detail(),
            r.facettes().n, (System.nanoTime() - debut) / 1_000_000);
        return new Pret(mesh, r.palier());
    }

    /** Facettes du maillage de SpaceCraft, avec la couleur et l'opacité de ce que chacune montre. */
    private Facettes relever(PreviewMesh complet, Textures textures) {
        PreviewMeshAccess m = (PreviewMeshAccess) (Object) complet;
        Facettes f = new Facettes(m.sca$positions(), m.sca$uvs(), m.sca$normales(), m.sca$teintes());
        TextureAtlasSprite[] siennes = textures.trouver(f);
        client(() -> {
            for (TextureAtlasSprite s : siennes) textures.lire(s);
            return null;
        });
        textures.colorer(f, siennes, m.sca$opaques());
        return f;
    }

    /** Plan démesuré : un cube par bloc, de sa peinture ou de la couleur de ses débris. */
    private Allegement.Cubes enCubes(Allegement allegement, Textures textures) {
        client(() -> {
            for (int i = 0; i <= plan.parts().size(); i++) plan.grid(i).forEachBlock((x, y, z, etat) -> textures.lire(modeles.getParticleMaterial(etat).sprite()));
            return null;
        });
        Allegement.Cubes cubes = allegement.new Cubes(1);
        for (int i = 0; i <= plan.parts().size(); i++) { // coque, puis parties mobiles au repos, comme SpaceCraft les montre
            PlanGrid grille = plan.grid(i);
            BlockPos d = plan.restOffset(i);
            grille.forEachBlock((x, y, z, etat) -> {
                if (etat.isAir()) return;
                int peinture = grille.getPaint(x, y, z);
                cubes.ajouter(x + d.getX(), y + d.getY(), z + d.getZ(), 1,
                    Paint.isPainted(peinture) ? Paint.rgb(peinture) : textures.moyenne(modeles.getParticleMaterial(etat).sprite(), -1));
            });
        }
        return cubes;
    }

    /** Range les facettes comme les attend le moteur de SpaceCraft : les translucides à la fin. */
    private PreviewMesh maillage(Facettes f) {
        int opaques = 0;
        for (int i = 0; i < f.n; i++) if (f.sorte[i] != Facettes.TRANSLUCIDE) opaques++;
        float[] pos = new float[f.n * 12], uv = new float[f.n * 8], normales = new float[f.n * 3];
        int[] teintes = new int[f.n];
        for (int i = 0, o = 0, t = opaques; i < f.n; i++) {
            int k = f.sorte[i] == Facettes.TRANSLUCIDE ? t++ : o++;
            System.arraycopy(f.pos, i * 12, pos, k * 12, 12);
            System.arraycopy(f.uv, i * 8, uv, k * 8, 8);
            System.arraycopy(f.normale, i * 3, normales, k * 3, 3);
            teintes[k] = f.teinte[i];
        }
        return PreviewMeshAccess.sca$creer(pos, uv, teintes, normales, opaques, plan.restBounds(), false);
    }
}
