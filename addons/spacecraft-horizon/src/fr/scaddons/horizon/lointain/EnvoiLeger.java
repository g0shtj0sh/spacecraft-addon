package fr.scaddons.horizon.lointain;

import com.seibel.distanthorizons.core.dataObjects.fullData.FullDataPointIdMap;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataSourceProviderV2;
import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import com.seibel.distanthorizons.core.wrapperInterfaces.block.IBlockStateWrapper;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import com.spacecraft.space.AsteroidChunkGenerator;
import java.util.Arrays;
import java.util.regex.Pattern;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Copie sans sous-sol d'une case, faite juste avant l'envoi au joueur : la base du serveur garde tout. */
public final class EnvoiLeger {
    private static final Pattern PRECIEUX = Pattern.compile("_ore|chest|barrel|spawner|ancient_debris|shulker_box");

    private EnvoiLeger() { }

    /** Sur Terre et dans l'espace : le Nether a un plafond. {@code null} = envoyer la case telle quelle. */
    public static FullDataSourceV2 copie(FullDataSourceV2 source, Object niveau) {
        return copie(source, null, niveau);
    }

    static boolean surTerre(Object niveau) {
        return niveau instanceof ServerLevel n && n.dimension() == Level.OVERWORLD;
    }

    /**
     * Un changement diffusé ne contient que ses chunks, le reste de la case est vide : un tunnel n'y a plus de sortie et serait
     * rebouché. On juge donc sur la case entière, puis on n'envoie que les colonnes changées et celles des tunnels : une percée
     * rend visible tout ce qui était parti fermé.
     */
    public static FullDataSourceV2 changement(FullDataSourceV2 source, FullDataSourceProviderV2 base, Object niveau) {
        if (!surTerre(niveau)) return copie(source, niveau);
        try (FullDataSourceV2 entiere = base.get(source.getPos())) {
            return copie(source, entiere, niveau);
        }
    }

    private static FullDataSourceV2 copie(FullDataSourceV2 change, FullDataSourceV2 entiere, Object niveau) {
        if (!(niveau instanceof ServerLevel n)) return null;
        boolean espace = n.getChunkSource().getGenerator() instanceof AsteroidChunkGenerator;
        if (!espace && n.dimension() != Level.OVERWORLD) return null;
        return alleger(change, entiere, n.getSeaLevel() - n.getMinY(), espace);
    }

    /** @param entiere la case enregistrée, changement compris ; {@code null} = juger sur le changement seul */
    static FullDataSourceV2 alleger(FullDataSourceV2 change, FullDataSourceV2 entiere, int mer, boolean espace) {
        if (entiere != null) for (int c = 0; c < entiere.dataPoints.length; c++)
            if (change.columnGenerationSteps.getByte(c) != 0 && entiere.columnGenerationSteps.getByte(c) == 0) { entiere = null; break; }
        FullDataSourceV2 source = entiere == null ? change : entiere, copie = null;
        try {
            byte[] genres = new byte[source.mapping.size()];
            for (int i = 0; i < genres.length; i++) {
                IBlockStateWrapper b = source.mapping.getBlockStateWrapper(i);
                genres[i] = b.isAir() || b.isLiquid() || b.getOpacity() < 15 ? SousSol.TRANSPARENT : PRECIEUX.matcher(b.getSerialString()).find() ? SousSol.PRECIEUX : SousSol.OPAQUE;
            }
            // Une table neuve : sinon les noms des minerais retirés partiraient quand même.
            FullDataPointIdMap table = new FullDataPointIdMap(source.getPos());
            copie = FullDataSourceV2.createWithData(source.getPos(), table, source.dataPoints, source.columnGenerationSteps.toByteArray(), source.columnWorldCompressionMode.toByteArray());
            boolean[] tunnels = SousSol.retirer(copie.dataPoints, genres, mer, espace);
            if (entiere != null) for (int c = 0; c < copie.dataPoints.length; c++) {
                if (change.columnGenerationSteps.getByte(c) != 0 || tunnels != null && tunnels[c]) continue;
                copie.dataPoints[c].clear();
                copie.columnGenerationSteps.set(c, (byte) 0);
            }
            int[] nouveaux = new int[genres.length]; Arrays.fill(nouveaux, -1);
            for (LongArrayList col : copie.dataPoints) for (int i = 0; i < col.size(); i++) {
                long p = col.getLong(i); int id = FullDataPointUtil.getId(p);
                if (nouveaux[id] < 0) nouveaux[id] = table.addIfNotPresentAndGetId(source.mapping.getBiomeWrapper(id), source.mapping.getBlockStateWrapper(id));
                col.set(i, FullDataPointUtil.setId(p, nouveaux[id]));
            }
            copie.lastModifiedUnixDateTime = change.lastModifiedUnixDateTime; copie.createdUnixDateTime = change.createdUnixDateTime;
            copie.applyToParent = change.applyToParent; copie.applyToChildren = change.applyToChildren; copie.regenerateLeaf = change.regenerateLeaf;
            return copie;
        } catch (Exception e) {
            if (copie != null) copie.close();
            Lointain.erreur("envoi sans sous-sol", e);
            return null;
        }
    }
}
