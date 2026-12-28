package fr.programmev1.mixin;
import fr.programmev1.NativeParameters;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
/** Extension of the actual SpaceCraft editor, not a replacement screen. */
@Mixin(targets="com.spacecraft.client.logic.ProgramEditorScreen",remap=false)
public abstract class NativeEditorMixin {
    @Inject(method="extractPanelContents",at=@At("TAIL"),require=0,remap=false)
    private void programme_v1$panel(GuiGraphicsExtractor graphics,int mouseX,int mouseY,CallbackInfo ci){
        NativeParameters.render(this,graphics);
    }
    @Inject(method="save",at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private void programme_v1$save(CallbackInfo ci){
        if(NativeParameters.save(this))ci.cancel();
    }
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private void programme_v1$mouse(MouseButtonEvent event,boolean doubled,CallbackInfoReturnable<Boolean> cir){
        if(NativeParameters.mouse(this,event))cir.setReturnValue(true);
    }
    @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private void programme_v1$key(KeyEvent event,CallbackInfoReturnable<Boolean> cir){
        if(NativeParameters.key(this,event))cir.setReturnValue(true);
    }
    @Inject(method="beforeCopy",at=@At("HEAD"),cancellable=true,require=0,remap=false)
    private void programme_v1$copyGuard(CallbackInfoReturnable<Component> cir){
        Component notice=NativeParameters.copyGuard(this);
        if(notice!=null)cir.setReturnValue(notice);
    }
    @Inject(method="removed",at=@At("HEAD"),require=0,remap=false)
    private void programme_v1$removed(CallbackInfo ci){NativeParameters.detach(this);}
}
