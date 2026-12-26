package com.spacecraftmobs.client.fast;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.util.Optional;

/** Transparence d'une texture, pour savoir quelles faces sont vides, pleines ou lumineuses. */
public record AlphaMap(int width, int height, boolean[] visible) {
	/** @return null si la texture est absente ou illisible */
	public static @Nullable AlphaMap load(Identifier texture) {
		Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);

		if (resource.isEmpty())
			return null;

		try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
			int width = image.getWidth(), height = image.getHeight();
			int[] pixels = image.getPixels();
			boolean[] visible = new boolean[pixels.length];

			for (int i = 0; i < pixels.length; i++)
				visible[i] = (pixels[i] >>> 24) != 0;

			return new AlphaMap(width, height, visible);
		}
		catch (Exception e) {
			return null;
		}
	}

	/** Nombre de texels visibles dans la zone UV (0 à 1), en pour-mille arrondi : 0 = vide, 1000 = pleine. */
	int coverage(float u0, float v0, float u1, float v1) {
		int x0 = Math.clamp(Math.round(Math.min(u0, u1) * this.width), 0, this.width), x1 = Math.clamp(Math.round(Math.max(u0, u1) * this.width), 0, this.width);
		int y0 = Math.clamp(Math.round(Math.min(v0, v1) * this.height), 0, this.height), y1 = Math.clamp(Math.round(Math.max(v0, v1) * this.height), 0, this.height);
		int total = (x1 - x0) * (y1 - y0), count = 0;

		if (total == 0)
			return 0;

		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				if (this.visible[y * this.width + x])
					count++;
			}
		}

		return count == 0 ? 0 : count == total ? 1000 : Math.clamp(count * 1000L / total, 1, 999);
	}
}
