package fr.spaceaddition.cloak;

import fr.spaceaddition.SpaceAddition;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * L'état d'un générateur. {@code charge} : pour mille ; {@code rate} : ce qu'elle gagne ou perd, en pour mille par minute ;
 * {@code age} : ticks depuis que le vaisseau a disparu ou reparu ; {@code others} : les autres vaisseaux cachés avec lui, ce qui
 * tient par une charnière ou un connecteur.
 */
public record CloakPayload(int ship, BlockPos pos, int phase, int charge, int rate, int age, List<Integer> others) implements CustomPacketPayload {
	public static final Type<CloakPayload> TYPE = new Type<>(SpaceAddition.id("cloak_state"));
	static final StreamCodec<RegistryFriendlyByteBuf, CloakPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, CloakPayload::ship, BlockPos.STREAM_CODEC, CloakPayload::pos, ByteBufCodecs.VAR_INT, CloakPayload::phase,
		ByteBufCodecs.VAR_INT, CloakPayload::charge, ByteBufCodecs.VAR_INT, CloakPayload::rate, ByteBufCodecs.VAR_INT, CloakPayload::age,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), CloakPayload::others, CloakPayload::new);

	@Override
	public Type<CloakPayload> type() {
		return TYPE;
	}

	static void initialize() {
		PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
	}
}
