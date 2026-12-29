package com.spacecraftcombat.net;

import com.spacecraftcombat.content.CombatContent;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Vue d'avaries, envoyée à la demande d'un poste autorisé : efficacité par fonction puis exemplaires abîmés ou en panne. */
public record DamagePayload(List<Function> functions, List<Unit> units) implements CustomPacketPayload {
	public static final int MAX = 128;
	public static final Type<DamagePayload> TYPE = new Type<>(CombatContent.id("damage"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DamagePayload> CODEC = CustomPacketPayload.codec(DamagePayload::write, DamagePayload::read);

	/** Efficacité en % pondérée par la puissance ou la poussée nominale. */
	public record Function(String key, int count, int efficiency) {
	}

	public record Unit(Component name, BlockPos pos, int integrity, int efficiency, int empTicks, int immunityTicks, int empPoints) {
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(functions.size());
		for (Function function : functions) {
			buf.writeUtf(function.key(), 32);
			buf.writeVarInt(function.count());
			buf.writeVarInt(function.efficiency());
		}
		buf.writeVarInt(units.size());
		for (Unit unit : units) {
			ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, unit.name());
			buf.writeBlockPos(unit.pos());
			buf.writeVarInt(unit.integrity());
			buf.writeVarInt(unit.efficiency());
			buf.writeVarInt(unit.empTicks());
			buf.writeVarInt(unit.immunityTicks());
			buf.writeVarInt(unit.empPoints());
		}
	}

	private static int count(RegistryFriendlyByteBuf buf) {
		int count = buf.readVarInt();
		if (count < 0 || count > MAX) {
			throw new DecoderException("liste trop longue : " + count);
		}
		return count;
	}

	private static DamagePayload read(RegistryFriendlyByteBuf buf) {
		List<Function> functions = new ArrayList<>();
		for (int i = count(buf); i > 0; i--) {
			functions.add(new Function(buf.readUtf(32), buf.readVarInt(), buf.readVarInt()));
		}
		List<Unit> units = new ArrayList<>();
		for (int i = count(buf); i > 0; i--) {
			units.add(new Unit(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(),
				buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
		}
		return new DamagePayload(functions, units);
	}

	@Override
	public Type<DamagePayload> type() {
		return TYPE;
	}
}
