package fr.scaddons.utilities.mixin;
import fr.scaddons.utilities.Lumieres;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.*;
@Mixin(Level.class)
public class AspectsMonde implements Lumieres.Monde {
    @Unique private final Map<Long, Byte> ju$aspects = new ConcurrentHashMap<>();
    @Override public Map<Long, Byte> ju$aspects() { return ju$aspects; }
}
