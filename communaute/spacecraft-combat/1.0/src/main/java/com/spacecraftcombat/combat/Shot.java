package com.spacecraftcombat.combat;

import com.spacecraft.combat.Shooter;
import com.spacecraftcombat.data.WeaponDef;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Contexte d'un projectile. La définition est figée au départ et survit au temps de vol. */
public final class Shot {
	public final long id;
	public final int shard;
	public final WeaponDef def;
	public final Shooter shooter;
	/** Racine du vaisseau tireur, null depuis une station. */
	public final @Nullable UUID domain;
	/** Vitesse monde en blocs par seconde, héritage compris. */
	public final Vec3 velocity;
	/** Direction relative au départ. */
	public final Vec3 axis;
	public final long bornTick;
	/** Position au début du tick courant. */
	public Vec3 position;
	/** Distance relative déjà parcourue. */
	public double travelled;
	/** Intercepté ou terminé. */
	public boolean done;

	Shot(long id, int shard, WeaponDef def, Shooter shooter, @Nullable UUID domain, Vec3 position, Vec3 axis, Vec3 inherited, long bornTick) {
		this.id = id;
		this.shard = shard;
		this.def = def;
		this.shooter = shooter;
		this.domain = domain;
		this.position = position;
		this.axis = axis;
		this.velocity = inherited.add(axis.scale(def.speed()));
		this.bornTick = bornTick;
	}
}
