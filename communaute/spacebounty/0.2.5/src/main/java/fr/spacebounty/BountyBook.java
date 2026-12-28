package fr.spacebounty;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** Tout ce qui survit à un redémarrage : primes, jours de repos et argent dû aux absents. */
final class BountyBook extends SavedData {
	private static final Codec<Map<UUID, Long>> LONGS = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG);
	private static final Codec<BountyBook> CODEC = RecordCodecBuilder.create(i -> i.group(
		Bounty.CODEC.listOf().fieldOf("bounties").forGetter(b -> b.bounties),
		LONGS.fieldOf("resting").forGetter(b -> b.resting),
		LONGS.fieldOf("owed").forGetter(b -> b.owed)).apply(i, BountyBook::new));
	private static final SavedDataType<BountyBook> TYPE = new SavedDataType<>(SpaceBounty.id("bounties"), () -> new BountyBook(List.of(), Map.of(), Map.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	final List<Bounty> bounties;
	/** Joueur vers la fin de son repos. */
	final Map<UUID, Long> resting;
	final Map<UUID, Long> owed;

	private BountyBook(List<Bounty> bounties, Map<UUID, Long> resting, Map<UUID, Long> owed) {
		this.bounties = new ArrayList<>(bounties);
		this.resting = new HashMap<>(resting);
		this.owed = new HashMap<>(owed);
	}

	static BountyBook get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	@Nullable Bounty find(Predicate<Bounty> test) {
		return bounties.stream().filter(test).findFirst().orElse(null);
	}

	void replace(Bounty old, @Nullable Bounty next) {
		int at = bounties.indexOf(old);
		if (at >= 0) {
			if (next == null) {
				bounties.remove(at);
			} else {
				bounties.set(at, next);
			}
			setDirty();
		}
	}
}
