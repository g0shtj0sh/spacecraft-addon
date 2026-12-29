package com.spacecraftcombat.net;

import com.spacecraftcombat.content.CombatContent;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Demande d'un poste de pilotage. Le serveur revalide tout : poste, droits, bloc visé et bornes. */
public record CommandPayload(Op op, int a, int b, long id, Vec3 origin, Vec3 direction, String text) implements CustomPacketPayload {
	public static final Type<CommandPayload> TYPE = new Type<>(CombatContent.id("command"));
	public static final StreamCodec<RegistryFriendlyByteBuf, CommandPayload> CODEC = CustomPacketPayload.codec(CommandPayload::write, CommandPayload::read);

	public enum Op {
		/** a = 1 tenu, 0 relâché. */
		TRIGGER, FORCE,
		/** a = groupe ; b selon l'ordre : mode, pas de déplacement ou poids. */
		GROUP_TOGGLE, GROUP_MODE, GROUP_MOVE, GROUP_WEIGHT, GROUP_NAME, TRACK, REFERENCE,
		/** a = drapeau de {@code ShipPrefs}. */
		FLAG,
		/** id = arme, a = groupe. */
		ARM_GROUP, ARM_SECONDARY,
		PROFILE, WEIGHT, RESERVE, RELAY, RELAY_ORDER, COMPUTER, ANTI_EMP,
		/** origin et direction de la vue, en monde. */
		DESIGNATE, RELEASE, DAMAGE,
		/** Arme suivante : le groupe armé suivant reste seul actif et devient le groupe suivi. */
		GROUP_NEXT
	}

	public static CommandPayload of(Op op, int a, int b) {
		return new CommandPayload(op, a, b, 0, Vec3.ZERO, Vec3.ZERO, "");
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeByte(op.ordinal());
		buf.writeVarInt(a);
		buf.writeVarInt(b);
		buf.writeLong(id);
		buf.writeUtf(text, 64);
		if (op == Op.DESIGNATE) {
			for (Vec3 value : new Vec3[] {origin, direction}) {
				buf.writeDouble(value.x);
				buf.writeDouble(value.y);
				buf.writeDouble(value.z);
			}
		}
	}

	private static CommandPayload read(RegistryFriendlyByteBuf buf) {
		int op = buf.readUnsignedByte();
		if (op >= Op.values().length) {
			throw new DecoderException("commande inconnue : " + op);
		}
		int a = buf.readVarInt();
		int b = buf.readVarInt();
		long id = buf.readLong();
		String text = buf.readUtf(64);
		Vec3 origin = Vec3.ZERO;
		Vec3 direction = Vec3.ZERO;
		if (Op.values()[op] == Op.DESIGNATE) {
			origin = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
			direction = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
		}
		return new CommandPayload(Op.values()[op], a, b, id, origin, direction, text);
	}

	@Override
	public Type<CommandPayload> type() {
		return TYPE;
	}
}
