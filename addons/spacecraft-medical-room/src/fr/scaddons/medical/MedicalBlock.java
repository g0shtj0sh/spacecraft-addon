package fr.scaddons.medical;

import com.mojang.serialization.MapCodec;
import com.spacecraft.access.AccessRules;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.content.item.GasBottleItem;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.core.GasFormat;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import com.spacecraft.grid.conveyor.ConveyorNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** MEDICAL, la salle de soin : pose, casse, soudure et vaisseaux viennent des blocs multi-cases de SpaceCraft, comme sa raffinerie. */
public class MedicalBlock extends ModuleBlock implements ConveyorConnectable {
    public static final MapCodec<MedicalBlock> CODEC = simpleCodec(MedicalBlock::new);
    public static final EnumProperty<Etat> ETAT = EnumProperty.create("active", Etat.class);

    public MedicalBlock(Properties properties) {
        super(properties, Plan.MEDICAL);
    }

    /** L'alcôve éclaire quand la salle est sous tension (seules ses cases du haut portent l'état ET la lampe). */
    static int lumiere(BlockState state) {
        return state.getValue(ETAT) != Etat.ARRET && BuildStage.isOperational(state) && state.getBlock() instanceof MedicalBlock b
            && Plan.MEDICAL.footprint().y(b.part(state)) == 2 ? 12 : 0;
    }

    @Override
    protected MapCodec<MedicalBlock> codec() {
        return CODEC;
    }

    @Override
    EnumProperty<Etat> etat() {
        return ETAT;
    }

    @Override
    Block partenaire() {
        return MedicalMod.SUIT;
    }

    @Override
    int versPartenaire() {
        return Plan.VERS_SUIT;
    }

    @Override
    protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
        return new MedicalBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useMain(GridContext context, BlockState mainState, BlockPos mainPos, BlockPos clickedPos, Player player, BlockHitResult hit) {
        if (openConfigOnSneak(context, mainPos, player)) return InteractionResult.SUCCESS;
        if (!context.isFunctional(mainPos)) {
            ConstructibleBehaviour.notFunctionalMessage(context, mainState, mainPos, player);
            return InteractionResult.SUCCESS;
        }
        if (!AccessRules.checkAccess(player, context, mainPos)) return InteractionResult.SUCCESS;
        ItemStack tenu = player.getMainHandItem();
        if (tenu.getItem() instanceof GasBottleItem bouteille) {
            ConveyorNetwork reseau = context.grid().conveyorNetwork(mainPos);
            if (reseau != null) GasBottleItem.fillFrom(tenu, reseau.gas(), player);
            player.sendOverlayMessage(Component.translatable("message.spacecraft.gas_bottle.filled", Component.translatable("gas.spacecraft." + bouteille.gas().id()),
                GasFormat.litresOf(GasBottleItem.litres(tenu), GasBottleItem.capacity())));
            return InteractionResult.SUCCESS;
        }
        return super.useMain(context, mainState, mainPos, clickedPos, player, hit);
    }
}
