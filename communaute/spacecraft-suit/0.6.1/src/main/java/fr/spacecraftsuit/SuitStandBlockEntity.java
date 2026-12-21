package fr.spacecraftsuit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class SuitStandBlockEntity extends BlockEntity {
	private @Nullable SuitLook look;

	public SuitStandBlockEntity(BlockPos pos, BlockState state) {
		super(SuitStands.BLOCK_ENTITY, pos, state);
	}

	public @Nullable SuitLook look() {
		return look;
	}

	void setLook(SuitLook value) {
		look = value;
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.storeNullable("look", SuitLook.CODEC, look);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		look = input.read("look", SuitLook.CODEC).orElse(null);
	}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}
}
