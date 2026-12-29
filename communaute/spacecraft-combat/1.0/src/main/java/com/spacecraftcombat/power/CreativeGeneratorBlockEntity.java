package com.spacecraftcombat.power;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.power.PowerProducer;
import com.spacecraft.logic.StatusDetail;
import com.spacecraft.logic.config.ConfigSchema;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.logic.config.Configurable;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Générateur créatif : énergie sans limite ni carburant, pour les essais. Seule sa marche/arrêt le coupe ; l'IEM ne l'atteint pas. */
public final class CreativeGeneratorBlockEntity extends SEBlockEntity implements PowerProducer, Configurable, StatusDetail {
	/** Très au-dessus de toute demande, mais fini : le réseau natif calcule des rapports avec cette valeur. */
	public static final double OUTPUT_MW = 1_000_000;

	public CreativeGeneratorBlockEntity(BlockPos pos, BlockState state) {
		super(CombatContent.generatorType, pos, state);
	}

	@Override
	public PowerSource source() {
		return PowerSource.RENEWABLE;
	}

	@Override
	public double availableOutput() {
		return isWorking() ? OUTPUT_MW : 0;
	}

	@Override
	public ConfigSchema schema() {
		return new ConfigSchema(List.of());
	}

	@Override
	public boolean configure(ServerPlayer player, int field, ConfigValue value) {
		return false;
	}

	@Override
	public @Nullable ConfigValue configValue(int field) {
		return null;
	}

	@Override
	public Status statusDetail() {
		return new Status("gui.spacecraft_combat.device." + (isWorking() ? "infinite" : "offline"), "", !isWorking());
	}

	@Override
	public CompoundTag screenState() {
		return CombatWeaponBlockEntity.screen(statusDetail());
	}
}
