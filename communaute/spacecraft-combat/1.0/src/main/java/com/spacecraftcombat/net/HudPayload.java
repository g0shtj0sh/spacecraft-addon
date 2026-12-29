package com.spacecraftcombat.net;

import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.weapon.WeaponCore;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** État de combat du vaisseau commandé, envoyé seulement au joueur assis à un poste autorisé. */
public record HudPayload(boolean seated, Groups groups, List<Arm> arms, Power power, Shield shield, Defense defense, int computer, @Nullable Target target,
	List<Marker> markers) implements CustomPacketPayload {
	public static final int MAX_ARMS = 64;
	public static final int MAX_MARKERS = 16;
	public static final Type<HudPayload> TYPE = new Type<>(CombatContent.id("hud"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC = CustomPacketPayload.codec(HudPayload::write, HudPayload::read);
	public static final HudPayload EMPTY = new HudPayload(false, Groups.EMPTY, List.of(), Power.EMPTY, new Shield(0, 0, 0, 0, false),
		new Defense(0, 0, 0, 0, 0, 0), -1, null, List.of());

	public record Groups(List<String> names, int[] modes, int[] order, int[] weights, int active, int tracked, int flags) {
		static final Groups EMPTY = new Groups(List.of("", "", "", "", "", ""), new int[6], new int[] {0, 1, 2, 3, 4, 5}, new int[6], 0, 0, 0);
	}

	/** Bouche et axe en coordonnées de la grille {@code ship}. {@code obstacle} en mètres, −1 sans obstacle connu, −2 − d si le terrain est inconnu au-delà de d mètres ; {@code hit} : cet obstacle est un autre vaisseau. */
	public record Arm(long id, int ship, BlockPos pos, int weapon, int groups, int state, int charge, int rounds, int seriesLeft, int waitTicks, int hold,
		int efficiency, Vec3 muzzle, Vec3 axis, float obstacle, boolean hit, boolean reference) {
	}

	public record Power(float generation, float demand, float supplied, float stored, float capacity, int profile, float[] weights, int reserve,
		boolean suspended, boolean forced, int relay, int order, float[] shedDemand, float[] shedCap, float[] shedSupplied, int shedWait) {
		static final Power EMPTY = new Power(0, 0, 0, 0, 0, -1, new float[5], 0, false, false, 0, 0, new float[3], new float[3], new float[3], -1);
	}

	public record Shield(float charge, float capacity, int pause, int lock, boolean up) {
	}

	/** Tourelles anti-IEM (total, prêtes, cartouches, mode de la première) et modules en panne électronique. */
	public record Defense(int turrets, int ready, int rounds, int mode, int empModules, int empTicks) {
	}

	/** {@code shield} : −1 inconnu, 0 rompu, 1 actif sans estimation, 2 à 12 le palier de 0 à 100 %. */
	public record Target(int ship, Vec3 center, Vec3 velocity, float distance, int shield) {
	}

	/** Repère d'avance : le client recalcule le temps de vol avec ces données observables. {@code inherited} est relatif à la vitesse du poste. */
	public record Marker(int group, int weapon, int ship, Vec3 muzzle, Vec3 inherited, int state, int holdTicks, boolean obstructed) {
	}

	private static void vec(RegistryFriendlyByteBuf buf, Vec3 value) {
		buf.writeDouble(value.x);
		buf.writeDouble(value.y);
		buf.writeDouble(value.z);
	}

	private static Vec3 vec(RegistryFriendlyByteBuf buf) {
		return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
	}

	private static void bytes(RegistryFriendlyByteBuf buf, int[] values) {
		for (int value : values) {
			buf.writeByte(value);
		}
	}

	private static int[] bytes(RegistryFriendlyByteBuf buf, int count) {
		int[] values = new int[count];
		for (int i = 0; i < count; i++) {
			values[i] = buf.readByte();
		}
		return values;
	}

	private static void floats(RegistryFriendlyByteBuf buf, float[] values) {
		for (float value : values) {
			buf.writeFloat(value);
		}
	}

	private static float[] floats(RegistryFriendlyByteBuf buf, int count) {
		float[] values = new float[count];
		for (int i = 0; i < count; i++) {
			values[i] = buf.readFloat();
		}
		return values;
	}

	private static int count(RegistryFriendlyByteBuf buf, int max) {
		int count = buf.readVarInt();
		if (count < 0 || count > max) {
			throw new DecoderException("liste trop longue : " + count);
		}
		return count;
	}

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeBoolean(seated);
		if (!seated) {
			return;
		}
		groups.names().forEach(name -> buf.writeUtf(name, 24));
		bytes(buf, groups.modes());
		bytes(buf, groups.order());
		bytes(buf, groups.weights());
		buf.writeByte(groups.active());
		buf.writeByte(groups.tracked());
		buf.writeByte(groups.flags());
		buf.writeVarInt(arms.size());
		for (Arm arm : arms) {
			buf.writeLong(arm.id());
			buf.writeVarInt(arm.ship());
			buf.writeBlockPos(arm.pos());
			buf.writeByte(arm.weapon());
			buf.writeByte(arm.groups());
			buf.writeByte(arm.state());
			buf.writeByte(arm.charge());
			buf.writeVarInt(arm.rounds() + 1);
			buf.writeByte(arm.seriesLeft());
			buf.writeVarInt(arm.waitTicks());
			buf.writeByte(arm.hold());
			buf.writeByte(arm.efficiency());
			vec(buf, arm.muzzle());
			vec(buf, arm.axis());
			buf.writeFloat(arm.obstacle());
			buf.writeBoolean(arm.hit());
			buf.writeBoolean(arm.reference());
		}
		floats(buf, new float[] {power.generation(), power.demand(), power.supplied(), power.stored(), power.capacity()});
		buf.writeByte(power.profile());
		floats(buf, power.weights());
		buf.writeByte(power.reserve());
		buf.writeBoolean(power.suspended());
		buf.writeBoolean(power.forced());
		buf.writeByte(power.relay());
		buf.writeByte(power.order());
		floats(buf, power.shedDemand());
		floats(buf, power.shedCap());
		floats(buf, power.shedSupplied());
		buf.writeVarInt(power.shedWait() + 1);
		buf.writeFloat(shield.charge());
		buf.writeFloat(shield.capacity());
		buf.writeVarInt(shield.pause());
		buf.writeVarInt(shield.lock());
		buf.writeBoolean(shield.up());
		for (int value : new int[] {defense.turrets(), defense.ready(), defense.rounds(), defense.mode(), defense.empModules(), defense.empTicks()}) {
			buf.writeVarInt(value);
		}
		buf.writeByte(computer);
		buf.writeBoolean(target != null);
		if (target != null) {
			buf.writeVarInt(target.ship() + 1);
			vec(buf, target.center());
			vec(buf, target.velocity());
			buf.writeFloat(target.distance());
			buf.writeByte(target.shield());
		}
		buf.writeVarInt(markers.size());
		for (Marker marker : markers) {
			buf.writeByte(marker.group());
			buf.writeByte(marker.weapon());
			buf.writeVarInt(marker.ship());
			vec(buf, marker.muzzle());
			vec(buf, marker.inherited());
			buf.writeByte(marker.state());
			buf.writeVarInt(marker.holdTicks());
			buf.writeBoolean(marker.obstructed());
		}
	}

	private static HudPayload read(RegistryFriendlyByteBuf buf) {
		if (!buf.readBoolean()) {
			return EMPTY;
		}
		List<String> names = new ArrayList<>();
		for (int i = 0; i < WeaponCore.GROUPS; i++) {
			names.add(buf.readUtf(24));
		}
		Groups groups = new Groups(names, bytes(buf, 6), bytes(buf, 6), bytes(buf, 6), buf.readByte(), buf.readByte(), buf.readByte());
		List<Arm> arms = new ArrayList<>();
		for (int i = count(buf, MAX_ARMS); i > 0; i--) {
			arms.add(new Arm(buf.readLong(), buf.readVarInt(), buf.readBlockPos(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(),
				buf.readVarInt() - 1, buf.readByte(), buf.readVarInt(), buf.readByte(), buf.readByte(), vec(buf), vec(buf), buf.readFloat(), buf.readBoolean(),
				buf.readBoolean()));
		}
		float[] base = floats(buf, 5);
		Power power = new Power(base[0], base[1], base[2], base[3], base[4], buf.readByte(), floats(buf, 5), buf.readByte(), buf.readBoolean(),
			buf.readBoolean(), buf.readByte(), buf.readByte(), floats(buf, 3), floats(buf, 3), floats(buf, 3), buf.readVarInt() - 1);
		Shield shield = new Shield(buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
		Defense defense = new Defense(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
		int computer = buf.readByte();
		Target target = buf.readBoolean() ? new Target(buf.readVarInt() - 1, vec(buf), vec(buf), buf.readFloat(), buf.readByte()) : null;
		List<Marker> markers = new ArrayList<>();
		for (int i = count(buf, MAX_MARKERS); i > 0; i--) {
			markers.add(new Marker(buf.readByte(), buf.readByte(), buf.readVarInt(), vec(buf), vec(buf), buf.readByte(), buf.readVarInt(), buf.readBoolean()));
		}
		return new HudPayload(true, groups, arms, power, shield, defense, computer, target, markers);
	}

	@Override
	public Type<HudPayload> type() {
		return TYPE;
	}
}
