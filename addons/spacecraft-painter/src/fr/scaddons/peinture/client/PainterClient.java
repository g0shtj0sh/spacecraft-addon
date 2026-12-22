package fr.scaddons.peinture.client;

import fr.scaddons.socle.verre.PaintColor;
import fr.scaddons.peinture.PaintOps;
import fr.scaddons.peinture.Peinture;
import fr.scaddons.socle.client.SocleClient;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Côté client (0.4.0) :
 * - ARMURE de SpaceCraft : la couleur vient de la marque du socle à cette position (monde ou vaisseau) ;
 *   tous ses modèles sont emballés pour porter l'index de teinte 0 (blanc = inchangé quand le bloc n'est pas peint).
 * - NOS VITRES : couleur lue dans leur état ou, pour une couleur libre, dans leur marque ; la vitre pleine peinte a son modèle à verre neutre
 *   (blockstates/glass.json -> block/window_tinted).
 */
public final class PainterClient implements ClientModInitializer {
    private static final Identifier APRES_TOUS = Identifier.fromNamespaceAndPath("sc_painter", "apres_tous");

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
                return Peinture.argb(SocleClient.marques(getter, pos));
            }
        };
        BlockColorRegistry.register(List.of(armure), armures.toArray(new Block[0]));

        BlockTintSource vitre = new BlockTintSource() {
            @Override
            public int color(BlockState state) {
                return state.hasProperty(PaintColor.PROPERTY) ? state.getValue(PaintColor.PROPERTY).argb() : -1;
            }

            @Override
            public int colorInWorld(BlockState state, BlockAndTintGetter getter, BlockPos pos) {
                int c = Peinture.argb(SocleClient.marques(getter, pos)); // couleur exacte, si ce n'est pas une des 16
                return c != -1 ? c : color(state);
            }

            @Override
            public Set<Property<?>> relevantProperties() {
                return Set.of(PaintColor.PROPERTY);
            }
        };
        BlockColorRegistry.register(List.of(vitre), vitres.toArray(new Block[0]));

        // hologramme du projecteur : blocs peints (marques) et vitres peintes (état) dans leur couleur
        fr.scaddons.socle.client.Hologramme.ajouter((state, m) -> {
            int c = Peinture.argb(m);
            if (c != -1) return c;
            if (state.hasProperty(PaintColor.PROPERTY) && state.getValue(PaintColor.PROPERTY) != PaintColor.NONE)
                return state.getValue(PaintColor.PROPERTY).argb();
            return -1;
        });

        Palette.charger();
        ToucheInterface.init();

        ModelLoadingPlugin.register(ctx -> {
            Map<BlockState, PeintModel> peints = new ConcurrentHashMap<>(); // le temps d'un chargement
            var apres = ctx.modifyBlockModelAfterBake();
            apres.register((model, c) -> {
                BlockState state = c.state();
                boolean fini = com.spacecraft.grid.construction.BuildStage.isComplete(state);
                if (PaintOps.armure(state)
                    || (state.hasProperty(PaintColor.PROPERTY) && state.getValue(PaintColor.PROPERTY) != PaintColor.NONE)) {
                    PeintModel p = model instanceof PeintModel deja ? deja
                        : new PeintModel(model, PaintOps.armure(state) && fini, !PaintOps.armure(state) && fini);
                    peints.put(state, p);
                    return p;
                }
                return model;
            });
            // tout à la fin : si un autre mod (Continuity) a emballé notre modèle, le laisser retrouver
            apres.addPhaseOrdering(ModelModifier.WRAP_LAST_PHASE, APRES_TOUS);
            apres.register(APRES_TOUS, (model, c) -> {
                PeintModel p = peints.get(c.state());
                return p == null || model == p ? model : new PeintEnveloppe(model, p);
            });
        });
    }
}
