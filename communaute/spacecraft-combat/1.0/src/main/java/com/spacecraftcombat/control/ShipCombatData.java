package com.spacecraftcombat.control;

import com.mojang.serialization.Codec;
import com.spacecraftcombat.content.CombatContent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Réglages de tous les vaisseaux, par UUID de la partie racine. Une entrée n'est créée qu'au premier réglage changé. */
public final class ShipCombatData extends SavedData {
	private static final Codec<ShipCombatData> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, ShipPrefs.CODEC).xmap(ShipCombatData::new,
		data -> data.ships);
	public static final SavedDataType<ShipCombatData> TYPE = new SavedDataType<>(CombatContent.id("ships"), ShipCombatData::new, CODEC, null);

	private final Map<UUID, ShipPrefs> ships;

	private ShipCombatData() {
		this(Map.of());
	}

	private ShipCombatData(Map<UUID, ShipPrefs> ships) {
		this.ships = new HashMap<>(ships);
	}

	public static ShipCombatData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	ShipPrefs read(UUID ship) {
		ShipPrefs prefs = ships.get(ship);
		return prefs == null ? new ShipPrefs() : prefs;
	}

	void write(UUID ship, ShipPrefs prefs) {
		ships.put(ship, prefs);
		setDirty();
	}
}
