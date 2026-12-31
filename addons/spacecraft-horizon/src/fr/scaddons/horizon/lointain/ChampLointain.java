package fr.scaddons.horizon.lointain;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.common.wrappers.block.BiomeWrapper;
import com.seibel.distanthorizons.common.wrappers.block.BlockStateWrapper;
import com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.spacecraft.space.Asteroid;
import com.spacecraft.space.AsteroidChunkGenerator;
import com.spacecraft.space.AsteroidField;
import com.spacecraft.space.AsteroidMaterial;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * L'espace vu de loin, sans créer de chunk. SpaceCraft donne la liste des astéroïdes d'une zone et dit s'il y a de la matière en
 * un point : on ne lit donc que le contour des astéroïdes, jamais le vide ni l'intérieur. Aucun minerai n'y figure.
 */
final class ChampLointain {
    private static final int COTE = 64;

    private final ServerLevelWrapper niveau;
    private final AsteroidField champ;
    private final Holder<Biome> biomeUnique;
    private final int bas, hauteur;

    ChampLointain(ServerLevelWrapper niveau) {
        this.niveau = niveau;
        ServerLevel monde = niveau.getLevel();
        this.champ = ((AsteroidChunkGenerator) monde.getChunkSource().getGenerator()).field(monde.getChunkSource().randomState());
        var alea = monde.getChunkSource().randomState();
        this.biomeUnique = monde.getChunkSource().getGenerator().getBiomeSource().getNoiseBiome(0, 0, 0, alea.sampler());
        this.bas = monde.getMinY();
        this.hauteur = monde.getHeight();
    }

    private List<Asteroid> dans(int x, int z, int cote) {
        return champ.intersecting(x, bas, z, x + cote - 1, bas + hauteur - 1, z + cote - 1);
    }

    /** Comme Distant Horizons convertit un vrai chunk : le vide du haut est en pleine lumière et dépasse d'un bloc, les autres sont noirs. */
    private long air(int air, int fond, int haut) {
        return haut == hauteur ? SousSol.point(air, fond, haut + 1 - fond) | 15L << 56 : SousSol.point(air, fond, haut - fond);
    }

    boolean vide(int x, int z, int cote) {
        return dans(x, z, cote).isEmpty();
    }

    /** Case de 64 x 64 colonnes, chacune large de {@code 1 << detail} blocs. */
    void remplir(FullDataSourceV2 section, int x0, int z0, byte detail, EDhApiWorldGenerationStep etape) {
        int pas = 1 << detail;
        // Plusieurs astéroïdes l'un au-dessus de l'autre dans une même colonne : une liste seulement quand il y en a besoin.
        LongArrayList[] tranches = new LongArrayList[COTE * COTE];
        for (Asteroid a : dans(x0, z0, COTE * pas)) dessiner(a, x0, z0, pas, tranches);
        var biome = BiomeWrapper.getBiomeWrapper(biomeUnique, niveau);
        int air = section.mapping.addIfNotPresentAndGetId(biome, BlockStateWrapper.AIR);
        for (int c = 0; c < tranches.length; c++) {
            LongArrayList col = section.dataPoints[c];
            col.clear();
            int plafond = hauteur;
            if (tranches[c] != null) {
                long[] t = tranches[c].toLongArray();
                Arrays.sort(t);
                for (int i = t.length - 1; i >= 0; i--) {
                    int haut = Math.min((int) (t[i] >> 32), plafond), fond = (int) (t[i] >> 16 & 0xFFFF);
                    if (haut <= fond) continue;
                    if (haut < plafond) col.add(air(air, haut, plafond));
                    int roche = section.mapping.addIfNotPresentAndGetId(biome, BlockStateWrapper.fromBlockState(bloc((int) (t[i] & 0xFFFF)).defaultBlockState(), niveau));
                    col.add(SousSol.point(roche, fond, haut - fond));
                    plafond = fond;
                }
            }
            if (plafond > 0) col.add(air(air, 0, plafond));
            section.columnGenerationSteps.set(c, etape.value);
        }
    }

    private void dessiner(Asteroid a, int x0, int z0, int pas, LongArrayList[] tranches) {
        // Plus petit qu'un tiers de colonne : il paraîtrait bien plus gros qu'il n'est.
        if (a.radius() * 6 < pas) return;
        int cx = Math.floorDiv((int) Math.floor(a.centerX()) - x0, pas), cz = Math.floorDiv((int) Math.floor(a.centerZ()) - z0, pas);
        int saut = Math.max(1, pas / 4);
        for (int i = Math.max(0, Math.floorDiv(a.minX() - x0, pas)); i <= Math.min(COTE - 1, Math.floorDiv(a.maxX() - x0, pas)); i++) {
            for (int j = Math.max(0, Math.floorDiv(a.minZ() - z0, pas)); j <= Math.min(COTE - 1, Math.floorDiv(a.maxZ() - z0, pas)); j++) {
                // La colonne du centre lit le centre : un petit astéroïde ne disparaît pas entre deux colonnes.
                boolean centre = i == cx && j == cz && pas > 1;
                int x = centre ? (int) Math.floor(a.centerX()) : x0 + i * pas + pas / 2, z = centre ? (int) Math.floor(a.centerZ()) : z0 + j * pas + pas / 2;
                int haut = Math.min(a.maxY(), bas + hauteur - 1), plancher = Math.max(a.minY(), bas);
                int matiere = 0;
                while (haut >= plancher && (matiere = a.material(x, haut, z)) == 0) haut -= saut;
                if (haut < plancher) continue;
                int fond = plancher;
                while (fond < haut && a.material(x, fond, z) == 0) fond += saut;
                fond = Math.min(fond, haut);
                // Un minerai affleure : prendre la roche juste dessous.
                for (int y = haut; AsteroidMaterial.isOre(matiere) && y >= plancher; y--) matiere = a.material(x, y, z);
                int roche = matiere == 0 || AsteroidMaterial.isOre(matiere) ? 0 : AsteroidMaterial.rock(matiere).ordinal();
                int c = i * COTE + j;
                if (tranches[c] == null) tranches[c] = new LongArrayList(2);
                tranches[c].add((long) (haut + 1 - bas) << 32 | (long) (fond - bas) << 16 | roche);
            }
        }
    }

    /** Mêmes blocs que ceux posés par SpaceCraft. */
    private static Block bloc(int roche) {
        return switch (AsteroidMaterial.Rock.values()[roche]) {
            case STONE -> Blocks.STONE;
            case ANDESITE -> Blocks.ANDESITE;
            case CALCITE -> Blocks.CALCITE;
            case DEEPSLATE -> Blocks.DEEPSLATE;
            case TUFF -> Blocks.TUFF;
            case BASALT -> Blocks.BASALT;
            case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT;
            case BLACKSTONE -> Blocks.BLACKSTONE;
            case PACKED_ICE -> Blocks.PACKED_ICE;
            case BLUE_ICE -> Blocks.BLUE_ICE;
        };
    }
}
