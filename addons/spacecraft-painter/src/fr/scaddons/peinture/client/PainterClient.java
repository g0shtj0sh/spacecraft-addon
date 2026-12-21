package fr.scaddons.peinture.client;

import fr.scaddons.peinture.PaintColor;
import fr.scaddons.peinture.PaintOps;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.client.SocleClient;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Côté client (0.4.0) :
 * - ARMURE de SpaceCraft : la couleur vient de la marque du socle à cette position (monde ou vaisseau) ;
 *   tous ses modèles sont emballés pour porter l'index de teinte 0 (blanc = inchangé quand le bloc n'est pas peint).
 * - NOS VITRES : couleur lue dans leur état (propriété sc_painter) ; la vitre pleine peinte a son modèle à verre neutre
 *   (blockstates/glass.json -> block/window_tinted).
 */
public final class PainterClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        List<Block> armures = BuiltInRegistries.BLOCK.stream().filter(b -> PaintOps.armure(b.defaultBlockState())).toList();
        List<Block> vitres = BuiltInRegistries.BLOCK.stream().filter(b -> b.getStateDefinition().getProperties().contains(PaintColor.PROPERTY)).toList();
        System.out.println("[SpaceCraft Painter] " + armures.size() + " blocs d'armure peignables (marques du socle), " + vitres.size() + " vitres à nous");

        BlockTintSource armure = new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return -1; // aperçus (plans, projecteur) : sans peinture
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter getter, BlockPos pos) {
                int c = Canal.PEINTURE.lire(SocleClient.marques(getter, pos));
                return c == 0 ? -1 : PaintColor.byOrdinal(c).argb();
            }
        };
        BlockColorRegistry.register(List.of(armure), armures.toArray(new Block[0]));

        BlockTintSource vitre = new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return state.hasProperty(PaintColor.PROPERTY) ? state.getValue(PaintColor.PROPERTY).argb() : -1;
            }

            @Override
            public Set<Property<?>> relevantProperties() {
                return Set.of(PaintColor.PROPERTY);
            }
        };
        BlockColorRegistry.register(List.of(vitre), vitres.toArray(new Block[0]));

        // hologramme du projecteur : blocs peints (marques) et vitres peintes (état) dans leur couleur
        fr.scaddons.socle.client.Hologramme.ajouter((state, m) -> {
            int c = Canal.PEINTURE.lire(m);
            if (c != 0) return PaintColor.byOrdinal(c).argb();
            if (state.hasProperty(PaintColor.PROPERTY) && state.getValue(PaintColor.PROPERTY) != PaintColor.NONE)
                return state.getValue(PaintColor.PROPERTY).argb();
            return -1;
        });

        PaintWheelKey.init();

        ModelLoadingPlugin.register(ctx -> ctx.modifyBlockModelAfterBake().register((model, c) -> {
            BlockState state = c.state();
            if (PaintOps.armure(state)
                || (state.hasProperty(PaintColor.PROPERTY) && state.getValue(PaintColor.PROPERTY) != PaintColor.NONE)) {
                return model instanceof TintedModel ? model : new TintedModel(model);
            }
            return model;
        }));
    }
}
