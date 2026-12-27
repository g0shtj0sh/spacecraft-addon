package fr.scaddons.resizer.client.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lignes affichées et taille du chat. */
@Mixin(value = ChatComponent.class, remap = false)
public interface ChatAcces {
    @Accessor("trimmedMessages")
    List<GuiMessage.Line> scresizer$lignes();

    @Invoker("getWidth")
    int scresizer$large();

    @Invoker("getScale")
    double scresizer$echelle();

    @Invoker("getLineHeight")
    int scresizer$ligne();
}
