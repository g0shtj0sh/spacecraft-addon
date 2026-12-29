package com.spacecraftcombat.content;

import com.mojang.serialization.MapCodec;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import com.spacecraftcombat.control.DeviceBlockEntity;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.power.CreativeGeneratorBlockEntity;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Bloc de l'addon : arme fixe, tourelle anti-IEM ou électronique. Son identifiant local choisit sa block entity. */
public final class CombatBlock extends FootprintEntityBlock implements ConveyorConnectable {
	public enum Role {
		WEAPON, ANTI_EMP, DEVICE, GENERATOR
	}

	private final String id;
	private final Role role;
	private final MapCodec<CombatBlock> codec;

	public CombatBlock(Properties properties, String id, Role role, MultiCellSpec spec) {
		super(properties, spec);
		this.id = id;
		this.role = role;
		this.codec = simpleCodec(other -> new CombatBlock(other, id, role, spec));
	}

	public String id() {
		return id;
	}

	public Role role() {
		return role;
	}

	@Override
	protected MapCodec<CombatBlock> codec() {
		return codec;
	}

	@Override
	protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
		return switch (role) {
			case WEAPON -> new CombatWeaponBlockEntity(pos, state);
			case ANTI_EMP -> new AntiEmpBlockEntity(pos, state);
			case DEVICE -> new DeviceBlockEntity(pos, state);
			case GENERATOR -> new CreativeGeneratorBlockEntity(pos, state);
		};
	}
}
