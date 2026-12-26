package com.spacecraftmobs.client;

import com.spacecraftmobs.compat.Hulls;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** Goutte qui tombe et rétrécit, ou bulle qui monte puis éclate. Toutes deux brillent dans le noir. */
public final class ToxicParticle extends SingleQuadParticle {
	private final SpriteSet sprites;
	private final boolean bubble;

	private ToxicParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, boolean bubble) {
		super(level, x, y, z, sprites.first());
		this.sprites = sprites;
		this.bubble = bubble;
		setParticleSpeed(dx, dy, dz);
		this.lifetime = bubble ? 18 + this.random.nextInt(12) : 10 + this.random.nextInt(8);
		this.quadSize = bubble ? 0.09f + this.random.nextFloat() * 0.07f : 0.08f + this.random.nextFloat() * 0.07f;
		this.gravity = bubble || Hulls.inSpace(level) ? 0 : 0.7f;
		this.friction = bubble ? 0.96f : 0.94f;
		this.hasPhysics = !bubble;
		animate();
	}

	/** La bulle garde sa forme presque toute sa vie, puis éclate en deux images. */
	private void animate() {
		float life = (float)this.age / this.lifetime;
		setSprite(this.bubble ? this.sprites.get(life < 0.25f ? 0 : life < 0.8f ? 1 : life < 0.9f ? 2 : 3, 3) : this.sprites.get(life < 0.6f ? 0 : 1, 1));
	}

	@Override
	public void tick() {
		super.tick();
		animate();
	}

	@Override
	public float getQuadSize(float partialTick) {
		float life = Math.min(1, (this.age + partialTick) / this.lifetime);
		return this.quadSize * (this.bubble ? Math.min(1, 0.4f + life * 2) : 1 - 0.6f * life * life);
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return 0xF000F0;
	}

	@Override
	protected Layer getLayer() {
		return Layer.OPAQUE;
	}

	public record Provider(SpriteSet sprites, boolean bubble) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz, RandomSource random) {
			return new ToxicParticle(level, x, y, z, dx, dy, dz, this.sprites, this.bubble);
		}
	}
}
