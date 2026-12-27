package fr.scaddons.resizer;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.content.block.OrientedBlock;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.pressure.AirtightBlock;
import com.spacecraft.ship.math.AxisRotation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Une case d'une pièce d'armure redimensionnée. Bloc ordinaire de SpaceCraft pour tout le reste : palier, soudure, grille, vaisseau. */
public class TrancheBlock extends SEBlock implements AirtightBlock, OrientedBlock {
    /** Le constructeur de Block demande déjà la propriété, avant que nos champs existent. */
    private static Property<Tranche> enCours;
    private final Property<Tranche> tranches;
    public final ArmorMaterial materiau;
    public final int classe;
    private final MapCodec<TrancheBlock> codec;

    private TrancheBlock(Properties p, ArmorMaterial materiau, int classe) {
        super(p);
        this.materiau = materiau;
        this.classe = classe;
        tranches = enCours;
        codec = simpleCodec(q -> creer(q, materiau, classe));
    }

    static synchronized TrancheBlock creer(Properties p, ArmorMaterial materiau, int classe) {
        enCours = Catalogue.propriete(classe);
        return new TrancheBlock(p, materiau, classe);
    }

    @Override
    protected MapCodec<? extends SEBlock> codec() {
        return codec;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(enCours);
    }

    public static Tranche tranche(BlockState s) {
        return s.getValue(((TrancheBlock) s.getBlock()).tranches);
    }

    public BlockState etat(Tranche t) {
        return defaultBlockState().setValue(tranches, t);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return tranche(s).collision();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return tranche(s).collision();
    }

    @Override
    protected VoxelShape getInteractionShape(BlockState s, BlockGetter l, BlockPos p) {
        return Shapes.block();
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState s) {
        return ConstructibleBehaviour.occlusionShape(s, () -> tranche(s).occlusion());
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState s) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState s, PathComputationType t) {
        return false;
    }

    @Override
    public int airtightFaces(BlockState s) {
        return tranche(s).facesPleines;
    }

    // --- Rotation : la tranche tournée est toujours dans le catalogue, qui contient les 24 orientations ---

    @Override
    public BlockState rotated(BlockState s, AxisRotation r) {
        return s.setValue(tranches, Catalogue.de(Tranche.tourner(tranche(s).plan(), r)));
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return rotated(s, ShapeOrientation.yaw(r));
    }

    /** Miroir d'un plan (structures) : le plan réfléchi est aussi dans le catalogue, une pente ou un coin étant son propre reflet tourné. */
    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        int[] p = tranche(s).plan();
        int axe = switch (m) {
            case NONE -> -1;
            case FRONT_BACK -> 0;
            case LEFT_RIGHT -> 2;
        };
        if (axe < 0) return s;
        p[3] -= p[axe];
        p[axe] = -p[axe];
        return s.setValue(tranches, Catalogue.de(p));
    }

    /** Modèle de la classe : la tranche tournée dont le nom vient en premier. */
    private static Tranche modele(Tranche t) {
        Tranche m = t;
        for (ShapeOrientation o : ShapeOrientation.values()) {
            Tranche x = Catalogue.de(Tranche.tourner(t.plan(), o.rotation()));
            if (x.compareTo(m) < 0) m = x;
        }
        return m;
    }

    private static ShapeOrientation premiere(Tranche modele, Tranche voulue) {
        for (ShapeOrientation o : ShapeOrientation.values()) if (Catalogue.de(Tranche.tourner(modele.plan(), o.rotation())) == voulue) return o;
        throw new IllegalStateException(modele + " → " + voulue);
    }

    @Override
    public ShapeOrientation orientationOf(BlockState s) {
        return premiere(modele(tranche(s)), tranche(s));
    }

    /** Propre à l'état, pas au bloc : l'outil passe toujours ensuite par {@link #oriented}. */
    @Override
    public ShapeOrientation canonicalOrientation(ShapeOrientation o) {
        return o;
    }

    @Override
    public BlockState oriented(BlockState s, ShapeOrientation o) {
        return s.setValue(tranches, Catalogue.de(Tranche.tourner(modele(tranche(s)).plan(), o.rotation())));
    }
}
