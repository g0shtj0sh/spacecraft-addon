package com.spacecraftmobs;

import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraftmobs.compat.BenchPower;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Fabrication à l'établi d'arme. Les ingrédients sont pris dans l'inventaire du joueur, à la fin de chaque pièce :
 * rien n'est retenu dans l'établi, donc rien à perdre si on ferme l'écran ou si le bloc est cassé.
 * Le travail avance avec le courant reçu ({@link BenchPower}) : plus lent s'il en manque, en pause s'il n'y en a pas.
 */
public final class BenchMenu extends AbstractContainerMenu {
	public record Cost(String id, int count) {
		public Item item() {
			return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
		}
	}

	/** Onglets de l'écran, dans l'ordre d'affichage. Les pièces servent à fabriquer les armes. */
	public enum Tab {
		WEAPONS, AMMO, PARTS
	}

	/** Le nom court sert à l'écran : bench.spacecraft_mobs.(name). */
	public record Craft(Tab tab, String name, String result, int ticks, List<Cost> costs) {
		public ItemStack stack() {
			return new ItemStack(new Cost(result, 1).item());
		}
	}

	/** Les munitions reprennent les recettes de l'assembleur de SpaceCraft, qui les garde aussi. */
	public static final List<Craft> CRAFTS = List.of(
			new Craft(Tab.WEAPONS, "rifle", "spacecraft_mobs:olivine_laser", 160, List.of(new Cost("spacecraft_mobs:olivine_lens", 1), new Cost("spacecraft:power_cell", 4),
					new Cost("spacecraft:superconductor", 2), new Cost("spacecraft:platinum_ingot", 1), new Cost("spacecraft:computer", 1), new Cost("spacecraft:steel_plate", 6))),
			new Craft(Tab.PARTS, "lens", "spacecraft_mobs:olivine_lens", 100, List.of(new Cost("spacecraft_mobs:raw_olivine", 8), new Cost("spacecraft:silver_ingot", 2), new Cost("spacecraft:bulletproof_glass", 1))),
			new Craft(Tab.AMMO, "gatling", "spacecraft:gatling_ammo", 60, List.of(new Cost("minecraft:iron_ingot", 4), new Cost("spacecraft:nickel_ingot", 1), new Cost("spacecraft:magnesium_powder", 2))),
			new Craft(Tab.AMMO, "missile", "spacecraft:missile", 120, List.of(new Cost("minecraft:iron_ingot", 6), new Cost("spacecraft:nickel_ingot", 2), new Cost("spacecraft:silicon_wafer", 1),
					new Cost("spacecraft:magnesium_powder", 4), new Cost("spacecraft:platinum_ingot", 1))));
	/** Boutons : numéro de la fabrication, + FIVE pour en demander cinq ; STOP arrête tout. */
	public static final int FIVE = 100, STOP = 200, MAX_QUEUE = 64;
	public static final int INVENTORY_X = 50, INVENTORY_Y = 131;
	public static final MenuType<BenchMenu> TYPE = Registry.register(BuiltInRegistries.MENU, SpaceCraftMobs.id("weapon_bench"),
			new MenuType<>((id, inventory) -> new BenchMenu(id, inventory, player -> true, () -> null), FeatureFlags.VANILLA_SET));

	/** Alimentation, telle que l'écran la montre. */
	public static final int NO_POWER = 0, LOW_POWER = 1, POWERED = 2;
	/** Le réseau répond au tick suivant : on n'annonce rien avant. */
	private static final int WARM_UP = 3;

	private final Player player;
	private final Predicate<Player> valid;
	private final DataSlot current = addDataSlot(DataSlot.standalone());
	private final DataSlot progress = addDataSlot(DataSlot.standalone());
	private final DataSlot left = addDataSlot(DataSlot.standalone());
	private final DataSlot power = addDataSlot(DataSlot.standalone());
	private final BenchPower supply;
	/** Un bruit de travail par seconde environ : c'est la durée des enregistrements. */
	private static final int WORK_SOUND = 22;

	private int opened;
	private int working;
	private boolean lit;
	private double worked;

	public BenchMenu(int id, Inventory inventory, Predicate<Player> valid, Supplier<PowerNetwork> network) {
		super(TYPE, id);
		this.player = inventory.player;
		this.valid = valid;
		this.supply = new BenchPower(player.level(), network);
		current.set(-1);
		power.set(POWERED);
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
	}

	static void initialize() {
	}

	/** Fabrication en cours, ou -1. */
	public int current() {
		return current.get();
	}

	public int left() {
		return left.get();
	}

	public int power() {
		return power.get();
	}

	public float progress() {
		return current() < 0 ? 0 : (float)progress.get() / CRAFTS.get(current()).ticks();
	}

	public static int count(Player player, Item item) {
		int count = 0;

		for (ItemStack stack : player.getInventory().getNonEquipmentItems())
			if (stack.is(item))
				count += stack.getCount();

		return count;
	}

	public static boolean affordable(Player player, Craft craft) {
		return craft.costs().stream().allMatch(cost -> count(player, cost.item()) >= cost.count());
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (button == STOP) {
			stop();
			return true;
		}

		int index = button % FIVE;
		int wanted = button >= FIVE ? 5 : 1;

		if (button < 0 || button >= STOP || index >= CRAFTS.size() || current() >= 0 && current() != index || power() == NO_POWER || !affordable(player, CRAFTS.get(index)))
			return false;

		if (current() < 0)
			restart();

		current.set(index);
		left.set(Math.min(MAX_QUEUE, left() + wanted));
		return true;
	}

	private void stop() {
		current.set(-1);
		restart();
		left.set(0);
	}

	private void restart() {
		worked = 0;
		progress.set(0);
	}

	/** Appelé à chaque tick côté serveur tant que l'écran est ouvert. */
	@Override
	public void broadcastChanges() {
		if (!player.level().isClientSide()) {
			double satisfaction = supply.satisfaction();

			if (++opened > WARM_UP)
				power(satisfaction <= 0.01 ? NO_POWER : satisfaction < 0.99 ? LOW_POWER : POWERED);

			if (current() >= 0)
				work(CRAFTS.get(current()), satisfaction);

			supply.tick(current() >= 0);
		}

		super.broadcastChanges();
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		supply.disconnect();
	}

	/** L'écran s'allume quand le courant arrive, et s'éteint avec un bruit de panne. */
	private void power(int now) {
		boolean first = opened == WARM_UP + 1;

		if (now != NO_POWER && !lit)
			play(MobSounds.ETABLI_ALLUME, 0.6f);
		else if (now == NO_POWER && (lit || first))
			play(MobSounds.ETABLI_PANNE, 0.6f);

		lit = now != NO_POWER;
		power.set(now);
	}

	private void play(SoundEvent sound, float volume) {
		player.level().playSound(null, player.blockPosition(), sound, SoundSource.BLOCKS, volume, 1f);
	}

	private void work(Craft craft, double satisfaction) {
		if (!affordable(player, craft)) {
			stop();
			return;
		}

		if (satisfaction > 0.01 && working++ % WORK_SOUND == 0)
			play(MobSounds.ETABLI_TRAVAIL, 0.5f);

		worked += satisfaction;
		progress.set((int)(worked + 1e-6));

		if (progress.get() < craft.ticks())
			return;

		for (Cost cost : craft.costs()) {
			int remaining = cost.count();

			for (ItemStack stack : player.getInventory().getNonEquipmentItems())
				if (remaining > 0 && stack.is(cost.item())) {
					int taken = Math.min(remaining, stack.getCount());
					stack.shrink(taken);
					remaining -= taken;
				}
		}

		player.getInventory().setChanged();
		player.getInventory().placeItemBackInInventory(craft.stack());
		play(MobSounds.ETABLI_FINI, 0.7f);
		working = 0;
		restart();
		left.set(left() - 1);

		if (left() <= 0)
			stop();
	}

	/** Maj + clic : passe de l'inventaire à la barre, et inversement. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);

		if (!slot.hasItem())
			return ItemStack.EMPTY;

		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();

		if (!(index < 27 ? moveItemStackTo(stack, 27, 36, false) : moveItemStackTo(stack, 0, 27, false)))
			return ItemStack.EMPTY;

		if (stack.isEmpty())
			slot.setByPlayer(ItemStack.EMPTY);
		else
			slot.setChanged();

		return before;
	}

	@Override
	public boolean stillValid(Player player) {
		return valid.test(player);
	}
}
