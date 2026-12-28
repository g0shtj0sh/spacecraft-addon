package fr.spaceradar.client;

import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarBlocks;
import fr.spaceradar.RadarPayloads.Contact;
import fr.spaceradar.RadarPayloads.Sweep;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ce que nos radars ont trouvé au dernier tour. */
final class Contacts {
	/** Une grille perdue de vue refait sonner l'écho après ce temps, en ticks. */
	private static final int QUIET = 600;

	/** Une grille perdue continue tout droit au plus ce temps, en secondes. */
	private static final double LONGEST = 1200.0 / RadarBlockEntity.MIN_SPEED * 2 / 20;

	record Heard(Sweep sweep, long at) {
		/** Un tour manqué de plus, et on oublie : le radar est éteint ou trop loin. En ticks. */
		private int forget() {
			return 1200 / Math.max(1, sweep.speed()) * 2 + 10;
		}
	}

	/** Une grille, et le moment où elle a été vue. */
	record Seen(Contact contact, long at) {
		/** Sa place à cet instant : elle continue sur sa lancée entre deux tours. */
		Vec3 place(double now) {
			double seconds = Math.clamp((now - at) / 20.0, 0, LONGEST);
			return contact.place().add(contact.speed().scale(seconds));
		}
	}

	private static final Map<Long, Heard> RADARS = new HashMap<>();
	/** Les grilles nouvelles que le rayon n'a pas encore touchées : l'écho sonne quand il passe dessus. */
	private static final Set<Long> FRESH = new HashSet<>();
	private static final Map<Long, Long> LAST = new HashMap<>();
	private static @Nullable ClientLevel known;

	private Contacts() {
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			RADARS.clear();
			FRESH.clear();
			Scope.clear();
			LAST.clear();
			RadarHead.clear();
		}
	}

	static void receive(Sweep sweep) {
		Minecraft minecraft = Minecraft.getInstance();
		follow(minecraft.level);
		if (known == null) {
			return;
		}
		if (!sweep.on()) {
			forget(sweep.radar());
			return;
		}
		RadarHead.pace(sweep.radar(), sweep.speed());
		long now = known.getGameTime();
		Heard before = RADARS.put(sweep.radar(), new Heard(sweep, now));
		// Les filons arrivent par dizaines : un seul écho, au premier trouvé.
		boolean first = !sweep.contacts().isEmpty() && sweep.contacts().getFirst().vein()
			&& (before == null || before.sweep.contacts().isEmpty() || !before.sweep.contacts().getFirst().vein());
		for (Contact contact : sweep.contacts()) {
			if (contact.vein()) {
				break;
			}
			Long last = LAST.put(contact.id(), now);
			if (!contact.ally() && (last == null || now - last > QUIET)) {
				FRESH.add(contact.id());
			}
		}
		if (first) {
			FRESH.add(sweep.contacts().getFirst().id());
		}
	}

	/** Le rayon passe sur cette grille. */
	static void touched(long id) {
		if (FRESH.remove(id)) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(RadarBlocks.ECHO, 1.0F, 0.55F));
		}
	}

	static void tick(ClientLevel level) {
		follow(level);
		long now = level.getGameTime();
		RADARS.values().removeIf(heard -> now - heard.at > heard.forget() || now < heard.at);
		if (now % 1200 == 0) {
			FRESH.clear();
			LAST.values().removeIf(last -> now - last > QUIET);
		}
	}

	/** Le radar change de mode : ce qu'il montrait ne compte plus. */
	static void forget(long radar) {
		RADARS.remove(radar);
		Scope.forget(radar);
	}

	static @Nullable Heard of(long radar) {
		return RADARS.get(radar);
	}

	// ---------------------------------------------------------------- textes

	static Component name(Contact contact) {
		if (contact.vein()) {
			// « Minerai de cobalt » : cobalt suffit.
			String name = BuiltInRegistries.BLOCK.byId(contact.ore()).getName().getString().replaceFirst("^Minerai (de |du |d'|d’)", "").replaceFirst(" Ore$", "");
			return Component.literal(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + name.substring(1));
		}
		if (!contact.name().isEmpty()) {
			return Component.literal(contact.name());
		}
		Component plain = Component.translatable("gui.spaceradar." + (contact.ship().isPresent() ? "ship." : "base.") + contact.size());
		return contact.ally() ? Component.translatable("gui.spaceradar.ally", plain) : plain;
	}

	static Component distance(double metres) {
		return metres < 1000 ? Component.translatable("gui.spaceradar.metres", Math.round(metres))
			: Component.translatable("gui.spaceradar.kilometres", String.format(java.util.Locale.ROOT, metres % 1000 == 0 ? "%.0f" : "%.1f", metres / 1000));
	}

	/** Rouge pour un vaisseau inconnu, orange pour une base inconnue, vert pour un allié ; chaque minerai a la sienne. */
	static int color(Contact contact) {
		return contact.vein() ? OreColors.of(contact.ore()) : contact.ally() ? 0xFF7BCB6A : contact.ship().isPresent() ? 0xFFFF5F42 : 0xFFFFA23A;
	}
}
