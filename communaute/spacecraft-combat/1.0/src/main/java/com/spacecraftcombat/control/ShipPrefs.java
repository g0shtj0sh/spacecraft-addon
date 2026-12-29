package com.spacecraftcombat.control;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraftcombat.sim.DisruptionState;
import com.spacecraftcombat.sim.GroupSequencer;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.ArrayList;
import java.util.List;

/** Réglages de combat d'un vaisseau et échéances du disrupteur. La cible désignée et la gâchette n'y entrent jamais. */
public final class ShipPrefs {
	public static final int AXES = 1;
	public static final int MARKERS = 2;
	public static final int AUTO = 4;
	private static final int N = WeaponCore.GROUPS;
	private static final int NAME_LENGTH = 24;
	private static final int INTS = N * 3 + 3;

	private record Saved(List<String> names, List<Integer> ints, List<Long> longs) {
	}

	public static final Codec<ShipPrefs> CODEC = RecordCodecBuilder.<Saved>create(instance -> instance.group(
		Codec.STRING.listOf().fieldOf("names").forGetter(Saved::names), Codec.INT.listOf().fieldOf("settings").forGetter(Saved::ints),
		Codec.LONG.listOf().fieldOf("ids").forGetter(Saved::longs)).apply(instance, Saved::new)).xmap(ShipPrefs::load, ShipPrefs::save);

	private final String[] names = new String[N];
	private final int[] modes = new int[N];
	private final int[] order = new int[N];
	private final int[] weights = new int[N];
	private final long[] references = new long[N];
	private int active = 1;
	private int tracked;
	private int flags = MARKERS;
	private long computer;
	private final DisruptionState disruption = new DisruptionState();

	public ShipPrefs() {
		for (int i = 0; i < N; i++) {
			names[i] = "";
			order[i] = i;
			weights[i] = 100;
		}
	}

	private static ShipPrefs load(Saved saved) {
		ShipPrefs prefs = new ShipPrefs();
		for (int i = 0; i < Math.min(N, saved.names().size()); i++) {
			prefs.rename(i, saved.names().get(i));
		}
		List<Integer> ints = saved.ints();
		if (ints.size() == INTS) {
			for (int i = 0; i < N; i++) {
				prefs.mode(i, ints.get(i));
				prefs.weight(i, ints.get(2 * N + i));
			}
			List<Integer> order = ints.subList(N, 2 * N);
			if (order.stream().distinct().filter(i -> i >= 0 && i < N).count() == N) {
				for (int i = 0; i < N; i++) {
					prefs.order[i] = order.get(i);
				}
			}
			prefs.active = ints.get(3 * N) & (1 << N) - 1;
			prefs.track(ints.get(3 * N + 1));
			prefs.flags = ints.get(3 * N + 2);
		}
		List<Long> longs = saved.longs();
		if (longs.size() == N + 3) {
			for (int i = 0; i < N; i++) {
				prefs.references[i] = longs.get(i);
			}
			prefs.computer = longs.get(N);
			prefs.disruption.restore(longs.get(N + 1), longs.get(N + 2));
		}
		return prefs;
	}

	private Saved save() {
		List<Integer> ints = new ArrayList<>();
		for (int[] array : new int[][] {modes, order, weights}) {
			for (int value : array) {
				ints.add(value);
			}
		}
		ints.add(active);
		ints.add(tracked);
		ints.add(flags);
		List<Long> longs = new ArrayList<>();
		for (long reference : references) {
			longs.add(reference);
		}
		longs.add(computer);
		longs.add(disruption.resumeAt());
		longs.add(disruption.nextAllowed());
		return new Saved(List.of(names), ints, longs);
	}

	/** Nom choisi, vide pour le nom traduit par défaut. */
	public String name(int group) {
		return names[group];
	}

	public void rename(int group, String name) {
		String clean = name.strip().replaceAll("[\\p{Cntrl}§]", "");
		names[group] = clean.length() > NAME_LENGTH ? clean.substring(0, NAME_LENGTH) : clean;
	}

	public int mode(int group) {
		return modes[group];
	}

	public void mode(int group, int mode) {
		modes[group] = GroupSequencer.Mode.of(mode).ordinal();
	}

	/** Groupes actifs, un bit par groupe. */
	public int active() {
		return active;
	}

	public void toggle(int group) {
		active ^= 1 << group;
	}

	public void select(int mask) {
		active = mask & (1 << N) - 1;
	}

	/**
	 * Garde seul actif le groupe suivant, dans l'ordre du joueur, parmi ceux de {@code armed} (un bit par groupe), et le suit. Le départ est le
	 * groupe suivi, ou le premier actif s'il est coupé ; tout coupé, le groupe suivi se rallume. Faux sans aucun groupe armé.
	 */
	public boolean next(int armed) {
		int from = (active & 1 << tracked) != 0 ? tracked : leading(active);
		int start = -1;
		for (int i = 0; i < N; i++) {
			if (order[i] == (from < 0 ? tracked : from)) {
				start = i;
			}
		}
		for (int step = from < 0 ? 0 : 1; step <= N; step++) {
			int group = order[(start + step) % N];
			if ((armed & 1 << group) != 0) {
				select(1 << group);
				track(group);
				return true;
			}
		}
		return false;
	}

	public int[] order() {
		return order.clone();
	}

	/** Échange un groupe avec son voisin dans l'ordre du joueur. */
	public void move(int group, int step) {
		for (int i = 0; i < N; i++) {
			int j = i + step;
			if (order[i] == group && j >= 0 && j < N) {
				order[i] = order[j];
				order[j] = group;
				return;
			}
		}
	}

	/** Premier groupe actif d'une arme dans l'ordre du joueur, −1 sans groupe actif. */
	public int leading(int groups) {
		for (int group : order) {
			if ((groups & active & 1 << group) != 0) {
				return group;
			}
		}
		return -1;
	}

	public int weight(int group) {
		return weights[group];
	}

	public void weight(int group, int weight) {
		weights[group] = Math.clamp(weight, 0, 100);
	}

	public long reference(int group) {
		return references[group];
	}

	public void reference(int group, long block) {
		references[group] = block;
	}

	public int tracked() {
		return tracked;
	}

	public void track(int group) {
		tracked = Math.floorMod(group, N);
	}

	public int flags() {
		return flags;
	}

	public boolean has(int flag) {
		return (flags & flag) != 0;
	}

	public void flip(int flag) {
		flags ^= flag & (AXES | MARKERS | AUTO);
	}

	public long computer() {
		return computer;
	}

	public void computer(long block) {
		computer = block;
	}

	public DisruptionState disruption() {
		return disruption;
	}
}
