package com.spacecraftmobs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Un seul Mangeur maxi par monde, toutes dimensions confondues, même quand il est dans un chunk déchargé. Gardé avec l'Overworld. */
final class MaxiCensus {
	record Entry(UUID uuid, ResourceKey<Level> dimension, BlockPos pos) {
		private static final Codec<Entry> CODEC = RecordCodecBuilder.create(entry -> entry.group(
				UUIDUtil.CODEC.fieldOf("uuid").forGetter(Entry::uuid),
				ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(Entry::dimension),
				BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos)).apply(entry, Entry::new));
	}

	private static final AttachmentType<Entry> LIVING = AttachmentRegistry.createPersistent(SpaceCraftMobs.id("maxi_vivant"), Entry.CODEC);

	private MaxiCensus() {}

	static void initialize() {}

	/** Réserve la place pour {@code maxi} et note où il est ; rend celui qui la tient déjà, ou null si tout va bien. */
	static @Nullable Entry claim(ServerLevel level, Maxi maxi) {
		ServerLevel home = level.getServer().overworld();
		Entry known = home.getAttached(LIVING);

		if (known != null && !known.uuid().equals(maxi.getUUID()) && exists(level, known))
			return known;

		home.setAttached(LIVING, new Entry(maxi.getUUID(), level.dimension(), maxi.blockPosition()));
		return null;
	}

	static void release(ServerLevel level, Maxi maxi) {
		ServerLevel home = level.getServer().overworld();
		Entry known = home.getAttached(LIVING);

		if (known != null && known.uuid().equals(maxi.getUUID()))
			home.removeAttached(LIVING);
	}

	/** Introuvable alors que sa zone est chargée : il a disparu sans prévenir (chunk effacé, monde restauré), la place est libre. */
	private static boolean exists(ServerLevel level, Entry entry) {
		ServerLevel there = level.getServer().getLevel(entry.dimension());

		if (there == null)
			return false;

		for (ServerLevel any : level.getServer().getAllLevels())
			if (any.getEntity(entry.uuid()) instanceof Maxi other && other.isAlive())
				return true;

		return !there.areEntitiesLoaded(ChunkPos.pack(entry.pos()));
	}
}
