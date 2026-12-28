package fr.spaceradar.mixin;

import com.spacecraft.space.Asteroid;
import com.spacecraft.space.AsteroidField;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** L'astéroïde de départ et son compagnon, qui ne sont dans aucun groupe. */
@Mixin(value = AsteroidField.class, remap = false)
public interface AsteroidFieldAccessor {
	@Accessor("fixed") List<Asteroid> spaceradar$fixed();
}
