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
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/**
 * Générateur d'un niveau du serveur. L'espace est rempli par {@link SectionEspace} ; ailleurs, le générateur de Distant
 * Horizons fait le travail (SpaceCraft n'ajoute à la Terre que des minerais). Les deux passent par {@link Frein}.
 */
final class GenerateurLointain implements IDhApiWorldGenerator {
    private final ServerLevelWrapper niveau;
    private final boolean espace;
    /** Créés à la demande : le niveau de Distant Horizons n'est pas prêt quand ce générateur est enregistré. */
    private DhWorldGenerator deDh;
    private SectionEspace sectionEspace;

    GenerateurLointain(ServerLevelWrapper niveau) {
        this.niveau = niveau;
        this.espace = niveau.getLevel().getChunkSource().getGenerator() instanceof AsteroidChunkGenerator;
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
        return Frein.demander(this, () -> {
            long debut = System.nanoTime();
            CompletableFuture<Void> f = espace
                ? CompletableFuture.runAsync(() -> sectionEspace().remplir(section, chunkX, chunkZ), fils)
                : deDh().generateLod(chunkX, chunkZ, sectionX, sectionZ, detail, donnees, EDhApiDistantGeneratorMode.FEATURES, fils, suite);
            return f.handle((rien, erreur) -> {
                (espace ? Lointain.NANOS_ESPACE : Lointain.NANOS_TERRE).add(System.nanoTime() - debut);
                (espace ? Lointain.CHUNKS_ESPACE : Lointain.CHUNKS_TERRE).add(SectionEspace.COTE * SectionEspace.COTE);
                if (erreur != null) {
                    toutOublier(section);
                    if (!SectionEspace.fermeture(erreur)) {
                        Lointain.erreur(niveau.getDhIdentifier() + ", chunk " + chunkX + " " + chunkZ, erreur);
                    }
                } else {
                    try {
                        garderExistant(section);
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
