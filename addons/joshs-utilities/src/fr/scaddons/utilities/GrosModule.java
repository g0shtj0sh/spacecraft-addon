package fr.scaddons.utilities;
import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.multicell.*;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import java.util.function.BiFunction;
import net.minecraft.core.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Une machine de plusieurs cases, façade au nord. Pose, soudure, meulage et plans viennent des blocs multi-cases de SpaceCraft. */
public class GrosModule extends FootprintEntityBlock implements Lumieres.Lumineux {
    private final BiFunction<BlockPos, BlockState, BlockEntity> entite; private final MapCodec<GrosModule> codec;
    public GrosModule(Properties p, MultiCellSpec plan, BiFunction<BlockPos, BlockState, BlockEntity> entite) { super(p, plan); this.entite = entite; codec = simpleCodec(q -> new GrosModule(q, plan, entite)); }
    @Override protected MapCodec<? extends GrosModule> codec() { return codec; }
    @Override protected BlockEntity newMainBlockEntity(BlockPos p, BlockState s) { return entite.apply(p, s); }

    /** Le cube de deux cases de côté du bouclier et du camouflage. */
    /** boites : la hitbox, en seizièmes, façade au nord ; le socle garde toute la surface. */
    private static MultiCellSpec cube(double... boites) { return MultiCellSpec.box(2, 2, 2).upright().main(0, 0, 0).allLightPassing().collision(boites).build(); }
    /** Socle, tour du réacteur, couronne d'émetteurs. */
    static MultiCellSpec bouclier() { return cube(0, 0, 0, 32, 9, 32, 4, 9, 4, 28, 22, 28, 8, 22, 8, 24, 32, 24); }
    /** Socle, tête à projecteurs, relevés du sommet ; rien au-dessus. */
    static MultiCellSpec camouflage() { return cube(0, 0, 0, 32, 6, 32, 2, 6, 2, 30, 20, 30, 6, 20, 6, 26, 28, 26); }
    /** L'armoire du stockage : deux cases de haut, un port de convoyeur dessiné de chaque côté, en bas. */
    static MultiCellSpec armoire() { return MultiCellSpec.box(1, 2, 1).upright().main(0, 0, 0).conveyorPort(0, 0, 0, Direction.WEST).conveyorPort(0, 0, 0, Direction.EAST).allLightPassing().build(); }

    public static class Raccorde extends GrosModule implements ConveyorConnectable {
        private final MapCodec<Raccorde> codec;
        public Raccorde(Properties p, MultiCellSpec plan, BiFunction<BlockPos, BlockState, BlockEntity> entite) { super(p, plan, entite); codec = simpleCodec(q -> new Raccorde(q, plan, entite)); }
        @Override protected MapCodec<Raccorde> codec() { return codec; }
    }
}
