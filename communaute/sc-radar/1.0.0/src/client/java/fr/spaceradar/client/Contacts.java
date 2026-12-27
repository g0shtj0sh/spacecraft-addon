package fr.spaceradar.client;

import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarBlocks;
import fr.spaceradar.RadarPayloads.Contact;
import fr.spaceradar.RadarPayloads.Sweep;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ce que nos radars ont trouvé au dernier tour. */
final class Contacts {
	/** Un tour manqué de plus, et on oublie : le radar est éteint ou trop loin. */
	private static final int FORGET = RadarBlockEntity.TURN * 2 + 10;
	/** Une grille perdue de vue refait sonner l'écho après ce temps, en ticks. */
	private static final int QUIET = 600;

	record Heard(Sweep sweep, long at) {
	}

	/** Une grille, et le moment où elle a été vue. */
	record Seen(Contact contact, long at) {
		/** Sa place à cet instant : elle continue sur sa lancée entre deux tours. */
		Vec3 place(double now) {
			double seconds = Math.clamp((now - at) / 20.0, 0, FORGET / 20.0);
			return contact.place().add(contact.speed().scale(seconds));
		}
	}

	private static final Map<Long, Heard> RADARS = new HashMap<>();
	private static final Map<Long, Long> LAST = new HashMap<>();
	private static @Nullable ClientLevel known;

	private Contacts() {
	}

	private static void follow(@Nullable ClientLevel level) {
		if (known != level) {
			known = level;
			RADARS.clear();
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
			RADARS.remove(sweep.radar());
			return;
		}
		long now = known.getGameTime();
		RADARS.put(sweep.radar(), new Heard(sweep, now));
		boolean fresh = false;
		for (Contact contact : sweep.contacts()) {
			Long last = LAST.put(contact.id(), now);
			fresh |= !contact.ally() && (last == null || now - last > QUIET);
		}
		if (fresh) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(RadarBlocks.ECHO, 1.0F, 0.55F));
		}
	}

	static void tick(ClientLevel level) {
		follow(level);
		long now = level.getGameTime();
		RADARS.values().removeIf(heard -> now - heard.at > FORGET || now < heard.at);
		if (now % 1200 == 0) {
			LAST.values().removeIf(last -> now - last > QUIET);
		}
	}

	static @Nullable Heard of(long radar) {
		return RADARS.get(radar);
	}

	// ---------------------------------------------------------------- textes

	static Component name(Contact contact) {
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

	/** Rouge pour un vaisseau inconnu, orange pour une base inconnue, vert pour un allié. */
	static int color(Contact contact) {
		return contact.ally() ? 0xFF7BCB6A : contact.ship().isPresent() ? 0xFFFF5F42 : 0xFFFFA23A;
	}
}
