// SpaceCraft Transfert - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecrafttransfert;

import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.ShipRegistry;
import com.spacecraft.ship.attach.ServerShipAttachments;
import com.spacecraft.ship.dock.DockLink;
import com.spacecraft.ship.dock.Endpoint;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ce que l'addon demande à SpaceCraft : trouver un vaisseau, savoir s'il peut être cédé, changer son propriétaire. */
public final class Ships {
	private static final double REACH = 48.0;

	private Ships() {
	}

	/**
	 * Un vaisseau et ses parties articulées (rotor, charnière, piston), qui changent de main ensemble. {@code refusal} : pourquoi il ne peut
	 * pas être cédé, ou {@code null}.
	 */
	public record Whole(ShipEntity root, List<ShipEntity> parts, @Nullable Component refusal) {
		public int blocks() {
			return parts.stream().mapToInt(part -> part.getStorage().blockCount()).sum();
		}
	}

	/** Le vaisseau chargé qui porte cet identifiant, quel que soit son monde. */
	public static @Nullable ShipEntity find(MinecraftServer server, UUID id) {
		for (ServerLevel level : server.getAllLevels()) {
			for (ShipEntity ship : ShipManager.get(level).ships()) {
				if (ship.getUUID().equals(id) && !ship.isRemoved() && !ship.isStaleCopy()) {
					return ship;
				}
			}
		}
		return null;
	}

	/** Le vaisseau dont le joueur parle : celui où il est assis, sinon celui qu'il regarde, sinon celui qui le porte. */
	public static @Nullable ShipEntity pointed(ServerPlayer player) {
		if (player.getVehicle() instanceof ShipEntity ship) {
			return ship;
		}
		Vec3 eye = player.getEyePosition();
		ShipRaycast.Hit hit = ShipManager.get(player.level()).raycast(eye, eye.add(player.getLookAngle().scale(REACH))).orElse(null);
		return hit != null ? hit.ship() : ServerShipAttachments.shipOf(player);
	}

	/** Réunit les parties d'un vaisseau et vérifie que {@code owner} peut les céder. */
	public static Whole whole(MinecraftServer server, ShipEntity start, UUID owner) {
		List<ShipEntity> parts = new ArrayList<>(List.of(start));
		Component refusal = null;
		// La liste s'allonge pendant le parcours : chaque partie trouvée est visitée à son tour.
		for (int i = 0; i < parts.size(); i++) {
			for (DockLink link : parts.get(i).dock().links()) {
				UUID other = link.other().shipOrNull();
				if (link.kind() == DockLink.Kind.JOINT) {
					if (other == null) {
						refusal = Texts.of("refused.base_part");
						continue;
					}
					if (parts.stream().anyMatch(part -> part.getUUID().equals(other))) {
						continue;
					}
					ShipEntity next = find(server, other);
					if (next == null) {
						refusal = Texts.of("refused.part_unloaded");
					} else {
						parts.add(next);
					}
				} else if (link.kind() == DockLink.Kind.CONNECTOR || link.other() instanceof Endpoint.ShipEndpoint) {
					// Un train d'atterrissage verrouillé au sol ne gêne pas ; un amarrage laisserait deux propriétaires liés.
					refusal = Texts.of("refused.docked");
				}
			}
		}
		ShipEntity root = parts.stream().filter(part -> !part.dock().isSubgrid()).findFirst().orElse(start);
		if (!owner.equals(root.owner())) {
			refusal = Texts.of("refused.not_owner");
		} else if (parts.stream().anyMatch(part -> part.owner() != null && !owner.equals(part.owner()))) {
			refusal = Texts.of("refused.mixed");
		}
		return new Whole(root, List.copyOf(parts), refusal);
	}

	/** Le nom donné par les joueurs, sinon la taille. */
	public static Component name(@Nullable String name, int blocks) {
		return name == null || name.isBlank() ? blocks < 0 ? Texts.of("ship.unnamed") : Texts.of("ship.sized", blocks) : Component.literal(name);
	}

	public static @Nullable String customName(ShipEntity ship) {
		Component name = ship.getCustomName();
		return name == null ? null : name.getString();
	}

	/**
	 * Donne toutes les parties au nouveau propriétaire. SpaceCraft relit le propriétaire à chaque vérification : droits, sièges, tourelles,
	 * caméras et pilotage à distance suivent d'eux-mêmes. Son registre, qui sert aux limites, est mis à jour ici.
	 */
	static void give(MinecraftServer server, Whole whole, UUID owner, String ownerName) {
		ShipRegistry registry = ShipRegistry.get(server);
		for (ShipEntity part : whole.parts()) {
			part.setOwner(owner, ownerName);
			registry.update(part);
		}
	}
}
