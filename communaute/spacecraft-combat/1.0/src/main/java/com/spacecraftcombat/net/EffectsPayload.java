package com.spacecraftcombat.net;

import com.spacecraftcombat.content.CombatContent;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Effets visibles d'un tick : départs, rayons, impacts. Aucune information interne d'un vaisseau. */
public record EffectsPayload(List<Effect> effects) implements CustomPacketPayload {
	public static final int MAX = 256;
	public static final Type<EffectsPayload> TYPE = new Type<>(CombatContent.id("effects"));
	public static final StreamCodec<RegistryFriendlyByteBuf, EffectsPayload> CODEC = CustomPacketPayload.codec(EffectsPayload::write, EffectsPayload::read);

	public enum Kind {
		/** a = bouche (grille du vaisseau, ou monde), b = vitesse monde, other = case de l'arme. */
		SHOT,
		/** a = bouche, b = point d'arrivée relatif à la position monde de la bouche, other = case de l'arme. */
		BEAM,
		/** a = point monde ; detail = résultat. */
		IMPACT,
		/** Fin de portée. */
		GONE, INTERCEPTOR,
		/** a = point monde ; tir et intercepteur disparaissent. */
		INTERCEPTED,
		/** a = case de la tourelle, b = direction en grille. */
		AIM,
		/** Maintien, annoncé à chaque quart (detail, 0 à 3) : a = bouche, other = case de l'arme. */
		HOLD,
		/** Arme en panne électronique, répété tant qu'elle dure : other = case de l'arme. */
		DOWN
	}

	/** {@code ship} vaut −1 dans le monde ; {@code other} est la case de l'arme, ou l'intercepteur d'une interception. */
	public record Effect(Kind kind, int weapon, int ship, long id, long other, int detail, Vec3 a, Vec3 b, float range) {
	}

	public EffectsPayload {
		effects = List.copyOf(effects.size() > MAX ? effects.subList(0, MAX) : effects);
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(effects.size());
		for (Effect effect : effects) {
			buf.writeByte(effect.kind().ordinal());
			buf.writeByte(effect.weapon());
			buf.writeVarInt(effect.ship() + 1);
			buf.writeVarLong(effect.id());
			buf.writeVarLong(effect.other());
			buf.writeByte(effect.detail());
			buf.writeDouble(effect.a().x);
			buf.writeDouble(effect.a().y);
			buf.writeDouble(effect.a().z);
			buf.writeFloat((float) effect.b().x);
			buf.writeFloat((float) effect.b().y);
			buf.writeFloat((float) effect.b().z);
			buf.writeFloat(effect.range());
		}
	}

	private static EffectsPayload read(RegistryFriendlyByteBuf buf) {
		int count = buf.readVarInt();
		if (count < 0 || count > MAX) {
			throw new DecoderException("nombre d'effets invalide : " + count);
		}
		List<Effect> effects = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			int kind = buf.readUnsignedByte();
			if (kind >= Kind.values().length) {
				throw new DecoderException("effet inconnu : " + kind);
			}
			Effect effect = new Effect(Kind.values()[kind], buf.readByte(), buf.readVarInt() - 1, buf.readVarLong(), buf.readVarLong(), buf.readByte(),
				new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()),
				buf.readFloat());
			if (Double.isFinite(effect.a().lengthSqr()) && Double.isFinite(effect.b().lengthSqr()) && Float.isFinite(effect.range())) {
				effects.add(effect);
			}
		}
		return new EffectsPayload(effects);
	}

	@Override
	public Type<EffectsPayload> type() {
		return TYPE;
	}
}
