package fr.scaddons.horizon.lointain;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGeneratorReturnType;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.generation.DhWorldGenerator;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.spacecraft.space.AsteroidChunkGenerator;
import com.seibel.distanthorizons.core.config.Config;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/**
 * Générateur d'un niveau du serveur. L'espace est rempli par {@link SectionEspace} ; ailleurs, le générateur de Distant
 * Horizons fait le travail (SpaceCraft n'ajoute à la Terre que des minerais). Les deux passent par {@link Frein}.
 */
final class GenerateurLointain implements IDhApiWorldGenerator {
    /** Celui du générateur de Distant Horizons. */
    private static final byte DETAIL_MAX = 26;
    /** Au-delà, une colonne est plus large que le plus gros des astéroïdes. */
    private static final byte DETAIL_MAX_ESPACE = 8;

    private final ServerLevelWrapper niveau;
    private final boolean espace;
    /** Le relief grossier de Distant Horizons est fidèle ici : voir {@link #getLargestDataDetailLevel()}. */
    private final boolean grossierFidele;
    /** Créés à la demande : le niveau de Distant Horizons n'est pas prêt quand ce générateur est enregistré. */
    private DhWorldGenerator deDh;
    private SectionEspace sectionEspace;

    GenerateurLointain(ServerLevelWrapper niveau) {
        this.niveau = niveau;
        var monde = niveau.getLevel();
        var generateur = monde.getChunkSource().getGenerator();
        this.espace = generateur instanceof AsteroidChunkGenerator;
        this.grossierFidele = generateur instanceof NoiseBasedChunkGenerator && !monde.dimensionType().hasCeiling()
            && monde.dimension() != Level.END;
    }

    private IDhServerLevel niveauDh() {
        if (niveau.getDhLevel() instanceof IDhServerLevel n) return n;
        throw new IllegalStateException("Niveau de Distant Horizons absent : " + niveau.getDhIdentifier());
    }

    private synchronized DhWorldGenerator deDh() {
        if (deDh == null) deDh = new DhWorldGenerator(niveauDh());
        return deDh;
    }

    private synchronized SectionEspace sectionEspace() {
        if (sectionEspace == null) sectionEspace = new SectionEspace(niveau, niveauDh());
        return sectionEspace;
    }

    /**
     * Au-dessus de 0, Distant Horizons demande d'abord de grandes cases de relief grossier, puis les chunks complets. Ce relief
     * remplit chaque colonne du bas du monde à la surface : bon sur Terre, mais il ferait des piliers sous les îles de l'End et
     * un sol plat dans le Nether. L'espace a ses propres grandes cases : {@link ChampLointain}.
     */
    @Override
    public byte getLargestDataDetailLevel() {
        if (!Config.Common.WorldGenerator.generatorPlan.get().surfaceGenEnabled) return 0;
        if (espace) return Lointain.actif() ? DETAIL_MAX_ESPACE : 0;
        return grossierFidele ? DETAIL_MAX : 0;
    }

    @Override
    public EDhApiWorldGeneratorReturnType getReturnType() {
        return EDhApiWorldGeneratorReturnType.API_DATA_SOURCES;
    }

    @Override
    public boolean runApiValidation() {
        return false;
    }

    @Override
    public void preGeneratorTaskStart() {
        DhWorldGenerator g;
        synchronized (this) {
            g = deDh;
        }
        if (g != null) g.preGeneratorTaskStart();
    }

    /**
     * Ne lève jamais rien et ne rend un échec qu'à la fermeture du monde : sur un échec, Distant Horizons ne répond pas au
     * client, qui garde la demande ouverte. Une section ratée revient sans données ; elle sera redemandée.
     */
    @Override
    public CompletableFuture<Void> generateLod(int chunkX, int chunkZ, int sectionX, int sectionZ, byte detail, IDhApiFullDataSource donnees,
        EDhApiDistantGeneratorMode mode, ExecutorService fils, Consumer<IDhApiFullDataSource> suite) {
        FullDataSourceV2 section = (FullDataSourceV2) donnees;
        if (!Lointain.actif()) {
            try {
                return deDh().generateLod(chunkX, chunkZ, sectionX, sectionZ, detail, donnees, mode, fils, suite);
            } catch (Throwable e) {
                return CompletableFuture.failedFuture(e);
            }
        }
        boolean grossier = detail > 0;
        return Frein.demander(this, grossier, () -> {
            long debut = System.nanoTime();
            CompletableFuture<Void> f = espace
                ? CompletableFuture.runAsync(() -> sectionEspace().remplir(section, chunkX, chunkZ, detail), fils)
                : deDh().generateLod(chunkX, chunkZ, sectionX, sectionZ, detail, donnees, EDhApiDistantGeneratorMode.FEATURES, fils, suite);
            return f.handle((rien, erreur) -> {
                Lointain.compter(espace, detail, System.nanoTime() - debut);
                if (erreur != null) {
                    toutOublier(section);
                    if (!SectionEspace.fermeture(erreur)) {
                        Lointain.erreur(niveau.getDhIdentifier() + ", chunk " + chunkX + " " + chunkZ, erreur);
                    }
                } else {
                    // Distant Horizons recopierait chaque grande case dans ses petites, plus de 1 000 écritures sur le seul fil du
                    // serveur : tout le reste attendrait. Le joueur fait déjà ces copies chez lui ; en solo, l'écran lit cette base.
                    if (grossier && niveau.getLevel().getServer().isDedicatedServer()) section.applyToChildren = false;
                    try {
                        garderExistant(section);
                        sousLesVraisChunks(section);
                    } catch (Throwable e) {
                        toutOublier(section);
                        Lointain.erreur(niveau.getDhIdentifier() + ", relecture de la base", e);
                    }
                }
                return null;
            });
        });
    }

    /**
     * Les colonnes déjà complètes dans la base (chunks visités, constructions des joueurs) l'emportent toujours : lues après la
     * fabrication, elles sont retirées de notre résultat, que la fusion ignore alors.
     */
    private void garderExistant(FullDataSourceV2 section) {
        ByteArrayList enBase = new ByteArrayList();
        niveauDh().getFullDataProvider().repo.getColumnGenerationStepForPos(section.getPos(), enBase);
        for (int i = 0; i < enBase.size(); i++) {
            if (enBase.getByte(i) >= EDhApiWorldGenerationStep.LIGHT.value) oublier(section, i);
        }
    }

    /**
     * Distant Horizons laisse la dernière écriture gagner à étape égale. Une construction posée pendant la fabrication, pas encore
     * en base quand {@link #garderExistant} la lit, serait effacée par notre case. Un cran sous un vrai chunk, elle gagne dans
     * tous les ordres, et FEATURES reste une case finie pour Distant Horizons.
     */
    private static void sousLesVraisChunks(FullDataSourceV2 section) {
        for (int i = 0; i < section.columnGenerationSteps.size(); i++) {
            if (section.columnGenerationSteps.getByte(i) > EDhApiWorldGenerationStep.FEATURES.value) {
                section.columnGenerationSteps.set(i, EDhApiWorldGenerationStep.FEATURES.value);
            }
        }
    }

    private static void toutOublier(FullDataSourceV2 section) {
        for (int i = 0; i < section.columnGenerationSteps.size(); i++) oublier(section, i);
    }

    private static void oublier(FullDataSourceV2 section, int colonne) {
        section.columnGenerationSteps.set(colonne, EDhApiWorldGenerationStep.EMPTY.value);
    }

    /** Peut resservir ensuite : Distant Horizons garde le générateur quand il arrête puis relance sa file. */
    @Override
    public void close() {
        Frein.annuler(this);
        DhWorldGenerator g;
        synchronized (this) {
            g = deDh;
            deDh = null;
            sectionEspace = null;
        }
        if (g != null) g.close();
    }
}
