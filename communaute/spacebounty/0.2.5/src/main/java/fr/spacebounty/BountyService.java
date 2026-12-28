package fr.spacebounty;

import com.spacecraft.group.Group;
import com.spacecraft.group.GroupRegistry;
import com.spacecraft.registry.ModDamageTypes;
import fr.spacebounty.Bounty.State;
import fr.spacebounty.Bounty.Who;
import fr.spacebounty.BountyPayloads.Board;
import fr.spacebounty.BountyPayloads.Do;
import fr.spacebounty.BountyPayloads.Row;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.gamerules.GameRules;
import org.jspecify.annotations.Nullable;

/** Les règles : tout est décidé ici, sur le serveur. */
public final class BountyService {
	private static final long HOUR = 3_600_000L, DAY = 24 * HOUR;
	private static final Map<UUID, Zone> ZONES = new HashMap<>();
	private static final Map<UUID, Long> NEXT_ALERT = new HashMap<>(), LAST_ACT = new HashMap<>();

	private BountyService() {
	}

	static void forget() {
		ZONES.clear();
		NEXT_ALERT.clear();
		LAST_ACT.clear();
	}

	// ---------- Menu ----------

	static void handle(ServerPlayer player, Do request) {
		long now = System.currentTimeMillis();
		Long last = LAST_ACT.put(player.getUUID(), now);
		if (last != null && now - last < 200) {
			return;
		}
		BountyBook book = BountyBook.get(player.level().getServer());
		Bounty bounty = book.find(b -> b.id().equals(request.subject()));
		String error = switch (request.act()) {
			case REFRESH -> "";
			case POST -> post(player, book, request.subject(), request.amount());
			case ACCEPT -> bounty == null ? "gone" : accept(player, book, bounty);
			case ABANDON -> bounty == null || !bounty.huntedBy(player.getUUID()) ? "gone" : abandon(player, book, bounty);
			case REDEEM -> bounty == null ? "gone" : redeem(player, book, bounty);
			case CANCEL -> bounty == null || !bounty.poster().id().equals(player.getUUID()) ? "gone" : cancel(player, book, bounty);
			case TRACKER -> bounty == null || !bounty.huntedBy(player.getUUID()) ? "gone" : tracker(player, bounty);
		};
		boolean good = error.startsWith("+");
		show(player, false, good ? error.substring(1) : error, good);
	}

	static void show(ServerPlayer player, boolean open, String message, boolean good) {
		MinecraftServer server = player.level().getServer();
		BountyConfig config = BountyConfig.get();
		long now = System.currentTimeMillis();
		List<Row> rows = new ArrayList<>();
		for (Bounty b : BountyBook.get(server).bounties) {
			int mine = (b.huntedBy(player.getUUID()) ? 1 : 0) | (tagSlot(player, b) >= 0 ? 2 : 0) | (b.poster().id().equals(player.getUUID()) ? 4 : 0);
			long left = Math.max(0, end(b) - now);
			rows.add(new Row(b.id(), b.target().id(), b.target().name(), b.reward(), (int) (left / HOUR), b.state() != State.OPEN, b.state() == State.KILLED,
				server.getPlayerList().getPlayer(b.target().id()) != null, mine));
		}
		rows.sort((a, b) -> Long.compare(b.reward(), a.reward()));
		ServerPlayNetworking.send(player, new Board(open, rows.subList(0, Math.min(512, rows.size())), Money.balance(player).orElse(-1), config.minimum, config.taxPercent, config.currency, message, good));
	}

	private static String post(ServerPlayer poster, BountyBook book, UUID targetId, long amount) {
		BountyConfig config = BountyConfig.get();
		ServerPlayer target = poster.level().getServer().getPlayerList().getPlayer(targetId);
		if (target == null) {
			return "offline";
		}
		if (target == poster) {
			return "self";
		}
		if (amount < config.minimum || amount > 1_000_000_000_000L) {
			return "minimum";
		}
		if (book.resting.getOrDefault(targetId, 0L) > System.currentTimeMillis()) {
			return "resting";
		}
		if (book.find(b -> b.target().id().equals(targetId)) != null) {
			return "already";
		}
		var balance = Money.balance(poster);
		if (balance.isEmpty()) {
			return "money";
		}
		if (balance.getAsLong() < amount) {
			return "poor";
		}
		if (!Money.take(poster, amount)) {
			return "money";
		}
		long tax = amount * config.taxPercent / 100, now = System.currentTimeMillis();
		book.bounties.add(new Bounty(UUID.randomUUID(), who(target), who(poster), amount - tax, tax, now, now, State.OPEN, Optional.empty()));
		book.setDirty();
		return "+posted";
	}

	private static String accept(ServerPlayer hunter, BountyBook book, Bounty b) {
		if (b.state() != State.OPEN) {
			return "taken";
		}
		if (b.target().id().equals(hunter.getUUID()) || b.poster().id().equals(hunter.getUUID())) {
			return "yours";
		}
		if (allied(hunter, b)) {
			return "group";
		}
		if (book.find(o -> o.huntedBy(hunter.getUUID())) != null) {
			return "busy";
		}
		Bounty next = b.to(State.HUNTED, Optional.of(who(hunter)));
		book.replace(b, next);
		giveItem(hunter, trackerFor(next));
		ServerPlayer target = hunter.level().getServer().getPlayerList().getPlayer(b.target().id());
		if (target != null) {
			notice(target, "hunted", "");
			sound(target, 0.6F);
		}
		return "+accepted";
	}

	private static String abandon(ServerPlayer hunter, BountyBook book, Bounty b) {
		book.replace(b, b.to(State.OPEN, Optional.empty()));
		clean(hunter, book);
		return "+abandoned";
	}

	private static String tracker(ServerPlayer hunter, Bounty b) {
		for (int i = 0; i < hunter.getInventory().getContainerSize(); i++) {
			if (is(hunter.getInventory().getItem(i), SpaceBounty.TRACKER, b.id())) {
				return "have";
			}
		}
		giveItem(hunter, trackerFor(b));
		return "+tracker";
	}

	private static String redeem(ServerPlayer player, BountyBook book, Bounty b) {
		int slot = tagSlot(player, b);
		if (slot < 0 || b.state() != State.KILLED) {
			return "notag";
		}
		if (allied(player, b) || b.target().id().equals(player.getUUID())) {
			return "group";
		}
		if (!Money.give(player, b.reward())) {
			return "money";
		}
		player.getInventory().setItem(slot, ItemStack.EMPTY);
		book.replace(b, null);
		sound(player, 1.4F);
		return "+paid";
	}

	private static String cancel(ServerPlayer poster, BountyBook book, Bounty b) {
		if (b.state() != State.OPEN) {
			return "taken";
		}
		book.replace(b, null);
		owe(poster.level().getServer(), book, b);
		return "+cancelled";
	}

	// ---------- Mort de la cible ----------

	static void died(ServerPlayer target, DamageSource source) {
		BountyBook book = BountyBook.get(target.level().getServer());
		Bounty b = book.find(o -> o.state() == State.HUNTED && o.target().id().equals(target.getUUID()));
		if (b == null || !b.huntedBy(killer(target, source))) {
			return;
		}
		ItemStack tag = tagFor(b);
		// La plaque tombe au sol, sauf si le serveur garde les inventaires : elle va alors au chasseur.
		ServerPlayer hunter = target.level().getServer().getPlayerList().getPlayer(b.hunter().orElseThrow().id());
		boolean keep = target.level().getGameRules().get(GameRules.KEEP_INVENTORY);
		if (keep && hunter != null) {
			giveItem(hunter, tag);
		} else {
			var dropped = target.drop(tag, true, false);
			if (dropped != null) {
				dropped.setUnlimitedLifetime();
				dropped.setInvulnerable(true);
				// On doit pouvoir la retrouver : contour lumineux et nom affiché.
				dropped.setGlowingTag(true);
				dropped.setCustomName(tag.getHoverName());
				dropped.setCustomNameVisible(true);
			}
		}
		book.replace(b, b.to(State.KILLED, b.hunter()));
		book.resting.put(target.getUUID(), System.currentTimeMillis() + (long) (BountyConfig.get().restDays * DAY));
		book.setDirty();
		if (hunter != null) {
			notice(hunter, "killed", target.getScoreboardName());
			sound(hunter, 1.2F);
			clean(hunter, book);
		}
	}

	/** Le joueur responsable, à la main ou aux commandes d'un vaisseau. Un vieux coup suivi d'une chute ne compte pas. */
	private static UUID killer(ServerPlayer target, DamageSource source) {
		if (source.getEntity() instanceof ServerPlayer player) {
			return player.getUUID();
		}
		// SpaceCraft note le pilote à part pour les flammes de propulseur.
		if (source.is(ModDamageTypes.THRUSTER_FLAME) && target.getLastHurtByPlayer() != null) {
			return target.getLastHurtByPlayer().getUUID();
		}
		return new UUID(0, 0);
	}

	// ---------- Chaque seconde ----------

	static void tick(MinecraftServer server) {
		BountyBook book = BountyBook.get(server);
		long now = System.currentTimeMillis();
		for (Bounty b : List.copyOf(book.bounties)) {
			ServerPlayer hunter = b.hunter().map(w -> server.getPlayerList().getPlayer(w.id())).orElse(null);
			if (now >= end(b)) {
				book.replace(b, null);
				owe(server, book, b);
				if (hunter != null) {
					clean(hunter, book);
				}
			} else if (b.state() == State.HUNTED) {
				if (now >= b.since() + (long) (BountyConfig.get().huntHours * HOUR)) {
					book.replace(b, b.to(State.OPEN, Optional.empty()));
					if (hunter != null) {
						notice(hunter, "toolate", "");
						clean(hunter, book);
					}
				} else if (hunter != null) {
					track(hunter, server.getPlayerList().getPlayer(b.target().id()), b, now);
				}
			}
		}
		server.getPlayerList().getPlayers().forEach(p -> clean(p, book));
		ZONES.keySet().removeIf(id -> book.find(b -> b.id().equals(id)) == null);
		if (book.resting.values().removeIf(end -> end <= now)) {
			book.setDirty();
		}
	}

	private static void track(ServerPlayer hunter, @Nullable ServerPlayer target, Bounty b, long now) {
		BountyConfig config = BountyConfig.get();
		boolean lost = target == null || !target.isAlive();
		String world = lost ? "" : Worlds.of(target.level());
		double height = lost ? 0 : Worlds.height(target.level(), target.getY());
		// Dans un autre monde, la zone est la plus grande possible : il faut y aller pour la réduire.
		double distance = lost || !world.equals(Worlds.of(hunter.level())) ? Double.MAX_VALUE
			: Math.hypot(Math.hypot(target.getX() - hunter.getX(), target.getZ() - hunter.getZ()), height - Worlds.height(hunter.level(), hunter.getY()));
		if (!lost && distance < config.alertDistance && now >= NEXT_ALERT.getOrDefault(b.id(), 0L)) {
			NEXT_ALERT.put(b.id(), now + 60_000);
			notice(target, "near", "");
			sound(target, 0.5F);
		}
		Zone zone = ZONES.computeIfAbsent(b.id(), id -> new Zone());
		zone.hidden |= lost;
		for (int i = 0; i < hunter.getInventory().getContainerSize(); i++) {
			ItemStack stack = hunter.getInventory().getItem(i);
			if (!is(stack, SpaceBounty.TRACKER, b.id())) {
				continue;
			}
			if (!lost && zone.due(hunter.getUUID(), world, target.getX(), target.getZ(), now, config)) {
				Zone.Circle c = zone.scan(hunter.getUUID(), world, target.getX(), target.getZ(), distance, now, config, ThreadLocalRandom.current());
				zone.signal = new Signal((int) Math.round(c.x()), (int) Math.round(c.z()), (int) Math.round(c.r()), hunter.level().getGameTime() + config.updateSeconds * 20L,
					world, world.equals(Worlds.SPACE) ? (int) Math.round(height / Worlds.STEP) * Worlds.STEP : 0);
			}
			// Un palet redemandé montre le dernier relevé, pas un nouveau. Une cible qui revient attend le prochain.
			Signal seen = zone.hidden ? Signal.LOST : zone.signal;
			if (!seen.equals(stack.getOrDefault(SpaceBounty.SIGNAL, Signal.LOST))) {
				stack.set(SpaceBounty.SIGNAL, seen);
			}
		}
	}

	static void joined(ServerPlayer player) {
		BountyBook book = BountyBook.get(player.level().getServer());
		clean(player, book);
		payOwed(player, book);
		Bounty b = book.find(o -> o.state() == State.HUNTED && o.target().id().equals(player.getUUID()));
		if (b != null) {
			notice(player, "hunted", "");
		}
	}

	// ---------- Outils ----------

	private static long end(Bounty b) {
		// Après la mort, le porteur de la plaque a lui aussi tout le délai pour la rendre.
		return (b.state() == State.KILLED ? b.since() : b.created()) + (long) (BountyConfig.get().expireDays * DAY);
	}

	private static void owe(MinecraftServer server, BountyBook book, Bounty b) {
		book.owed.merge(b.poster().id(), b.reward() + b.tax(), Long::sum);
		book.setDirty();
		ServerPlayer poster = server.getPlayerList().getPlayer(b.poster().id());
		if (poster != null) {
			payOwed(poster, book);
		}
	}

	private static void payOwed(ServerPlayer player, BountyBook book) {
		Long due = book.owed.get(player.getUUID());
		if (due != null && Money.give(player, due)) {
			book.owed.remove(player.getUUID());
			book.setDirty();
			player.sendSystemMessage(Component.translatable("spacebounty.refund", due + " " + BountyConfig.get().currency).withStyle(ChatFormatting.GOLD));
			notice(player, "refund", due + " " + BountyConfig.get().currency);
		}
	}

	/** Un chasseur qui revient à la vie retrouve son palet. */
	static void respawned(ServerPlayer player) {
		Bounty b = BountyBook.get(player.level().getServer()).find(o -> o.state() == State.HUNTED && o.huntedBy(player.getUUID()));
		if (b != null) {
			tracker(player, b);
		}
	}

	/** Enlève les palets qui ne servent plus, ceux des autres et les doubles. */
	private static void clean(ServerPlayer player, BountyBook book) {
		boolean kept = false;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			UUID id = stack.is(SpaceBounty.TRACKER) ? stack.get(SpaceBounty.BOUNTY) : null;
			if (id == null) {
				continue;
			}
			// Une seule traque par chasseur, donc un seul palet valable.
			if (kept || book.find(b -> b.id().equals(id) && b.state() == State.HUNTED && b.huntedBy(player.getUUID())) == null) {
				player.getInventory().setItem(i, ItemStack.EMPTY);
			} else {
				kept = true;
			}
		}
	}

	private static boolean allied(ServerPlayer player, Bounty b) {
		Group group = GroupRegistry.get(player.level().getServer()).book().groupOf(b.target().id());
		return group != null && group.isMember(player.getUUID());
	}

	private static int tagSlot(ServerPlayer player, Bounty b) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (is(player.getInventory().getItem(i), SpaceBounty.TAG, b.id())) {
				return i;
			}
		}
		return -1;
	}

	private static boolean is(ItemStack stack, Item item, UUID bounty) {
		return stack.is(item) && bounty.equals(stack.get(SpaceBounty.BOUNTY));
	}

	private static ItemStack trackerFor(Bounty b) {
		return stack(SpaceBounty.TRACKER, b);
	}

	private static ItemStack tagFor(Bounty b) {
		return stack(SpaceBounty.TAG, b);
	}

	private static ItemStack stack(Item item, Bounty b) {
		ItemStack stack = new ItemStack(item);
		stack.set(SpaceBounty.BOUNTY, b.id());
		stack.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(b.target().id()));
		stack.set(DataComponents.ITEM_NAME, Component.translatable(item.getDescriptionId() + ".of", b.target().name()));
		return stack;
	}

	private static void giveItem(ServerPlayer player, ItemStack stack) {
		if (!player.getInventory().add(stack)) {
			player.drop(stack, false);
		}
	}

	private static Who who(ServerPlayer player) {
		return new Who(player.getUUID(), player.getScoreboardName());
	}

	private static void notice(ServerPlayer player, String kind, String detail) {
		ServerPlayNetworking.send(player, new BountyPayloads.Notice(kind, detail));
	}

	private static void sound(ServerPlayer player, float pitch) {
		player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.6F, pitch);
	}
}
