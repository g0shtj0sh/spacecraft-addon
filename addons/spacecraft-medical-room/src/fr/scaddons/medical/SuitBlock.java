package fr.scaddons.medical;

import com.mojang.serialization.MapCodec;
import com.spacecraft.access.AccessRules;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.grid.GridContext;
import com.spacecraft.survival.SuitStation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** SUIT, le vestiaire : on y compose sa tenue. Il marche seul, ne consomme rien et demande seulement une grille sous tension. */
public class SuitBlock extends ModuleBlock {
    public static final MapCodec<SuitBlock> CODEC = simpleCodec(SuitBlock::new);
    /** Pas de « soin » : l'image serait la même qu'au repos. */
    public static final EnumProperty<Etat> ETAT = EnumProperty.create("active", Etat.class, Etat.ARRET, Etat.REPOS, Etat.RECHARGE);

    public SuitBlock(Properties properties) {
        super(properties, Plan.SUIT);
    }

    @Override
    protected MapCodec<SuitBlock> codec() {
        return CODEC;
    }

    @Override
    EnumProperty<Etat> etat() {
        return ETAT;
    }

    @Override
    Block partenaire() {
        return MedicalMod.MEDICAL;
    }

    @Override
    int versPartenaire() {
        return -Plan.VERS_SUIT;
    }

    @Override
    protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
        return new SuitBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useMain(GridContext context, BlockState mainState, BlockPos mainPos, BlockPos clickedPos, Player player, BlockHitResult hit) {
        if (openConfigOnSneak(context, mainPos, player)) return InteractionResult.SUCCESS;
        if (!context.isFunctional(mainPos)) {
            ConstructibleBehaviour.notFunctionalMessage(context, mainState, mainPos, player);
            return InteractionResult.SUCCESS;
        }
        if (!AccessRules.checkAccess(player, context, mainPos)) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer joueur && context.getBlockEntity(mainPos) instanceof SuitBlockEntity suit) {
            if (SuitStation.powered(context, mainPos)) Vestiaire.ouvrir(joueur, suit);
            else player.sendOverlayMessage(Component.translatable("gui.spacecraft.medical.unpowered"));
        }
        return InteractionResult.SUCCESS;
    }
}
