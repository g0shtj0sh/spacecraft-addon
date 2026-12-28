package fr.programmev1;

import net.fabricmc.api.ClientModInitializer;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.io.File;
import java.util.*;
import static fr.programmev1.Reflect.*;

public final class MarketClient implements ClientModInitializer {
    static final String MC="net.minecraft.";
    private static final String EDITOR="com.spacecraft.client.logic.ProgramEditorScreen";
    private static final String SCREEN_API="net.fabricmc.fabric.api.client.screen.v1.";
    private static boolean opening;
    @Override public void onInitializeClient(){
        try{
            Object category=stat(MC+"client.KeyMapping$Category","register",
                stat(MC+"resources.Identifier","fromNamespaceAndPath","programme_v1","market"));
            Object mapping=construct(MC+"client.KeyMapping","key.programme_v1.market",
                field("com.mojang.blaze3d.platform.InputConstants$Type","KEYSYM"),77,category);
            stat("net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper","registerKeyMapping",mapping);
            ProgrammeV1.subscribe("net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents","END_CLIENT_TICK",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents$EndTick",args->{tick(args[0],mapping);return null;});
            System.out.println("[programme_v1] Touche Market M enregistree.");
        }catch(RuntimeException e){report("Touche Market",e);}
        try{
            ProgrammeV1.subscribe(SCREEN_API+"ScreenEvents","AFTER_INIT",SCREEN_API+"ScreenEvents$AfterInit",a->{
                try{addScriptButton(a[0],a[1],(int)a[2],(int)a[3]);}
                catch(RuntimeException|LinkageError failure){report("Bouton Scripts",failure);}
                return null;
            });
            System.out.println("[programme_v1] Integration bouton Scripts native active.");
        }catch(RuntimeException e){report("Evenement ScreenEvents",e);}
    }
    static Object instanceField(Object obj,String name){
        try{return obj.getClass().getField(name).get(obj);}
        catch(ReflectiveOperationException e){throw new IllegalStateException(name,e);}
    }
    /** Minecraft 26.2 moved the screen API from Minecraft to its Gui object. */
    static void show(Object client,Object screen){call(instanceField(client,"gui"),"setScreen",screen);}
    static Object current(Object client){return call(instanceField(client,"gui"),"screen");}
    static void report(String what,Throwable failure){
        System.err.println("[programme_v1] "+what+" : "+failure);
        failure.printStackTrace(System.err);
    }
    static void fail(Object client,Throwable failure){
        report("Ecran graphique",failure);
        try{show(client,new ErrorScreen(client,"Interface indisponible : "+failure.getClass().getSimpleName(),
            "Consulte latest.log (ligne [programme_v1]). /programmarket permet de reessayer."));}
        catch(RuntimeException|LinkageError nested){report("Ecran erreur",nested);}
    }
    static void openFromServer(Object server,UUID uuid){
        Object client=stat(MC+"client.Minecraft","getInstance");
        call(client,"execute",(Runnable)()->{
            try{if(call(client,"getSingleplayerServer")==server)open(client,server,uuid,null,null);}
            catch(RuntimeException|LinkageError failure){fail(client,failure);}
        });
    }
    private static void tick(Object client,Object mapping){
        try{
            if(!yes(mapping,"consumeClick")||!yes(client,"hasSingleplayerServer"))return;
            Object old=current(client);
            if(old instanceof PanelScreen)return;
            if(old!=null&&old.getClass().getName().equals(EDITOR)){openScripts(client,old);return;}
            if(old!=null)return;
            Object server=call(client,"getSingleplayerServer"),player=instanceField(client,"player");
            if(server!=null&&player!=null){
                open(client,server,(UUID)call(player,"getUUID"),null,null);
            }
        }catch(RuntimeException|LinkageError e){fail(client,e);}
    }
    private static void open(Object client,Object server,UUID uuid,Object pos,String draft){
        show(client,new MarketScreen(client,server,uuid,pos,draft));
    }
    static boolean openDevice(Object pos){
        Object client=stat(MC+"client.Minecraft","getInstance");
        if(!yes(client,"hasSingleplayerServer"))return false;
        if(current(client) instanceof PanelScreen)return true;
        Object server=call(client,"getSingleplayerServer"),player=instanceField(client,"player");
        if(server==null||player==null)return false;
        try{show(client,new DeviceScreen(client,server,(UUID)call(player,"getUUID"),pos));}
        catch(RuntimeException|LinkageError failure){fail(client,failure);}
        return true;
    }
    static Object button(String text,int x,int y,int w,int h,Runnable action){
        Class<?> onPress=type(MC+"client.gui.components.Button$OnPress");
        Object listener=Proxy.newProxyInstance(onPress.getClassLoader(),new Class<?>[]{onPress},(p,m,a)->{
            if(m.getDeclaringClass()==Object.class)return switch(m.getName()){
                case "toString"->"programme_v1 button";case "hashCode"->System.identityHashCode(p);case "equals"->p==a[0];default->null;};
            action.run();return null;
        });
        Object builder=stat(MC+"client.gui.components.Button","builder",stat(MC+"network.chat.Component","literal",text),listener);
        // Builder bounds is part of the public Minecraft ABI; pos/size fallback for minor revisions.
        try{builder=call(builder,"bounds",x,y,w,h);}
        catch(RuntimeException e){builder=call(call(builder,"pos",x,y),"size",w,h);}
        return call(builder,"build");
    }
    @SuppressWarnings("unchecked")
    private static void addScriptButton(Object client,Object screen,int width,int height){
        if(screen==null||!screen.getClass().getName().equals(EDITOR)||!yes(client,"hasSingleplayerServer"))return;
        int panelW=((Number)field(EDITOR,"WIDTH")).intValue(),panelH=((Number)field(EDITOR,"HEIGHT")).intValue();
        int right=(width+panelW)/2,top=(height-panelH)/2;
        int x=Math.max(2,Math.min(width-64,right-64)),y=Math.max(0,top-18);
        if(top<16&&width-right>=66){x=right+2;y=Math.max(2,top+2);}
        Object b=button("Scripts",x,y,62,16,()->openScripts(client,screen));
        List<Object> widgets=(List<Object>)stat(SCREEN_API+"Screens","getWidgets",screen);
        widgets.add(b);
        NativeParameters.attach(client,screen);
    }
    private static void openScripts(Object client,Object editor){
        if(opening||current(client)!=editor)return;
        if(NativeParameters.preventLeave(editor))return;
        try{
            Object server=call(client,"getSingleplayerServer"),player=instanceField(client,"player");
            if(server==null||player==null)return;
            UUID uuid=(UUID)call(player,"getUUID");int id=integer(editor,"sourceContainerId");
            // Resolve the authoritative native container while it is still open, not from crosshair.
            opening=true;
            call(server,"execute",(Runnable)()->{
                Object pos=null;
                try{pos=SoloMarketCommands.editorTarget(server,uuid,id);}catch(RuntimeException e){report("Cible editeur",e);}
                final Object verified=pos;
                call(client,"execute",(Runnable)()->{
                    opening=false;
                    if(current(client)!=editor)return;
                    try{
                        // Capture current draft again, including changes while the server was answering.
                        String snapshot=(String)call(editor,"editorText");
                        if(yes(editor,"isDirty")&&!snapshot.isBlank()&&!snapshot.startsWith("echo(\"Programme_v1 protege : ")){
                            // Never throw away an unsaved draft when opening the library.
                            try{
                                var store=new fr.programmev1.core.ScriptStore(scriptsPath(client));
                                String name="Brouillon "+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss"));
                                store.add(name,snapshot);
                            }catch(Exception e){
                                report("Brouillon non sauvegarde : editeur conserve",e);
                                return;
                            }
                        }
                        // The native editor will close its container. The snapshot is still available
                        // in the script library, and no existing code is overwritten.
                        call(editor,"onClose");
                        open(client,server,uuid,verified,snapshot);
                    }catch(RuntimeException|LinkageError e){fail(client,e);}
                });
            });
        }catch(RuntimeException|LinkageError e){opening=false;fail(client,e);}
    }
    static Path scriptsPath(Object client){
        Path config;
        try{config=(Path)call(stat("net.fabricmc.loader.api.FabricLoader","getInstance"),"getConfigDir");}
        catch(RuntimeException e){config=((File)instanceField(client,"gameDirectory")).toPath().resolve("config");}
        return config.resolve("programme_v1").resolve("scripts.properties");
    }
    static String clipboard(Object client){return (String)call(instanceField(client,"keyboardHandler"),"getClipboard");}
    static void clipboard(Object client,String text){call(instanceField(client,"keyboardHandler"),"setClipboard",text);}
}
