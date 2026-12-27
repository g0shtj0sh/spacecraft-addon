package fr.scaddons.resizer.client.mixin;

import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Durée restante du nom de l'objet tenu et du message au centre. */
@Mixin(value = Hud.class, remap = false)
public interface HudAcces {
    @Accessor("toolHighlightTimer")
    int scresizer$nomVisible();

    @Accessor("overlayMessageTime")
    int scresizer$messageVisible();

    @Accessor("overlayMessageString")
    Component scresizer$message();
}
