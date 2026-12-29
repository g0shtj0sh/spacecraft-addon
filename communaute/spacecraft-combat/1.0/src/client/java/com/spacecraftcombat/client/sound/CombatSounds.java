package com.spacecraftcombat.client.sound;

import com.spacecraftcombat.client.render.ShotRenderer;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.data.Catalog;
import com.spacecraftcombat.net.EffectsPayload.Effect;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Sons des armes, joués par le client à l'arrivée des effets : le son d'un tir reste à la bouche de l'arme quand le vaisseau avance.
 * Les murs entre l'arme et l'oreille le baissent ({@link Walls}) et, dès un bloc plein, sa version étouffée le remplace.
 * Fichiers, portées et sounds.json générés par tools/sons.py.
 */
public final class CombatSounds {
	/** Départs de la même arme au même tick : au-delà, une salve ne fait que saturer. */
	private static final int PER_TICK = 3;
	/** Voix simultanées : Minecraft en partage environ 250 entre tous les sons. */
	private static final int VOICES = 80;
	/** Part du son qui passe chaque bloc plein, et ce qui reste toujours. */
	private static final double PER_WALL = 0.7;
	private static final double FLOOR = 0.03;
	/** Épaisseur à partir de laquelle la version étouffée est jouée. */
	private static final double MUFFLE = 0.9;
	/** Les murs sont recomptés à ce rythme, en ticks. */
	private static final int REFRESH = 4;
	private static final Map<Source, Double> WALLS = new HashMap<>();
	private static long wallsAt;
	private static final List<Voice> ACTIVE = new ArrayList<>();
	private static final Map<String, Integer> THIS_TICK = new HashMap<>();
	/** Sons réellement lancés, par nom (essais). */
	public static final Map<String, Integer> PLAYED = new HashMap<>();
	/** Dont versions étouffées (essais). */
	public static final Map<String, Integer> MUFFLED = new HashMap<>();
	private static long tick;

	private record Source(int ship, BlockPos at) {
	}


	private CombatSounds() {
	}

	/** À appeler pour chaque effet reçu ; ceux qui ne s'entendent pas sont ignorés. */
	public static void accept(ClientLevel level, Effect effect) {
		String weapon = effect.weapon() < 0 ? "interceptor" : Catalog.WEAPON_IDS.get(effect.weapon());
		switch (effect.kind()) {
			case SHOT -> {
				// Un canon à fragmentation annonce ses huit éclats : un seul coup.
				if (effect.id() % 32 == 0) {
					play(level, weapon, effect.ship(), effect.a());
				}
			}
			case BEAM, INTERCEPTOR -> play(level, weapon, effect.ship(), effect.a());
			case INTERCEPTED -> play(level, "intercepted", -1, effect.a());
			case HOLD -> {
				if (effect.weapon() >= 0) {
					play(level, "railgun_charge_" + (Math.clamp(effect.detail(), 0, 3) + 1), effect.ship(), effect.a());
				}
			}
			case IMPACT -> {
				if (effect.range() > 0) {
					// b : position dans la grille du vaisseau touché.
					play(level, "blast_" + weapon, effect.ship(), effect.ship() < 0 ? effect.a() : effect.b());
				}
			}
			default -> {
			}
		}
	}

	private static void play(ClientLevel level, String name, int ship, Vec3 at) {
		Vec3 world = ShotRenderer.world(level, ship, at, 1);
		SoundManager manager = Minecraft.getInstance().getSoundManager();
		WeighedSoundEvents known = manager.getSoundEvent(CombatContent.id("weapon." + name));
		if (world == null || known == null || world.distanceTo(manager.getListenerTransform().position()) > known.getSound(RandomSource.create()).getAttenuationDistance()) {
			return;
		}
		if (tick != level.getGameTime()) {
			tick = level.getGameTime();
			THIS_TICK.clear();
		}
		if (THIS_TICK.merge(name, 1, Integer::sum) > PER_TICK) {
			return;
		}
		if (ACTIVE.size() >= VOICES) {
			ACTIVE.removeIf(voice -> !manager.isActive(voice));
			if (ACTIVE.size() >= VOICES) {
				manager.stop(ACTIVE.removeFirst());
			}
		}
		Voice voice = new Voice(level, name, walls(level, ship, at, world), ship, at, world);
		if (manager.play(voice) != SoundEngine.PlayResult.NOT_STARTED) {
			ACTIVE.add(voice);
			PLAYED.merge(name, 1, Integer::sum);
			if (voice.muffled) {
				MUFFLED.merge(name, 1, Integer::sum);
			}
		}
	}

	/** Blocs pleins entre l'oreille et la source ; partagé entre les armes voisines et gardé quelques ticks. */
	private static double walls(ClientLevel level, int ship, Vec3 at, Vec3 world) {
		if (Math.abs(level.getGameTime() - wallsAt) >= REFRESH) {
			wallsAt = level.getGameTime();
			WALLS.clear();
		}
		Source key = new Source(ship, BlockPos.containing(at));
		Double known = WALLS.get(key);
		if (known == null) {
			known = Walls.between(level, Minecraft.getInstance().getSoundManager().getListenerTransform().position(), world);
			WALLS.put(key, known);
		}
		return known;
	}

	/** Volume de la dernière voix, et si elle est étouffée (essais). */
	public static float lastVolume() {
		return ACTIVE.getLast().getVolume();
	}

	public static boolean lastMuffled() {
		return ACTIVE.getLast().muffled;
	}

	/** Dernière voix lancée (essais). */
	public static @Nullable Vec3 lastPosition() {
		return ACTIVE.isEmpty() ? null : new Vec3(ACTIVE.getLast().getX(), ACTIVE.getLast().getY(), ACTIVE.getLast().getZ());
	}

	public static int voices() {
		return ACTIVE.size();
	}

	public static void clear() {
		ACTIVE.clear();
		THIS_TICK.clear();
		WALLS.clear();
	}

	private static final class Voice extends AbstractTickableSoundInstance {
		private final ClientLevel level;
		private final int ship;
		private final Vec3 at;
		private final boolean muffled;
		private int age;
		private float target;

		Voice(ClientLevel level, String name, double walls, int ship, Vec3 at, Vec3 world) {
			super(SoundEvent.createVariableRangeEvent(CombatContent.id("weapon." + name + (walls >= MUFFLE ? ".muffled" : ""))), SoundSource.BLOCKS, RandomSource.create());
			this.level = level;
			this.ship = ship;
			this.at = at;
			this.muffled = walls >= MUFFLE;
			this.target = gain(walls);
			this.volume = target;
			this.pitch = name.startsWith("railgun_charge") ? 1 : 0.96F + random.nextFloat() * 0.08F;
			move(world);
		}

		/** Le fichier étouffé est déjà baissé d'un mur. */
		private float gain(double walls) {
			return (float) Math.min(1, Math.max(FLOOR, Math.pow(PER_WALL, muffled ? walls - 1 : walls)));
		}

		private void move(Vec3 world) {
			x = world.x;
			y = world.y;
			z = world.z;
		}

		@Override
		public void tick() {
			Vec3 world = ship < 0 ? null : ShotRenderer.world(level, ship, at, 1);
			if (world != null) {
				move(world);
			}
			if (++age % REFRESH == 0) {
				target = gain(walls(level, ship, at, new Vec3(x, y, z)));
			}
			volume += (target - volume) * 0.3F;
		}
	}
}
