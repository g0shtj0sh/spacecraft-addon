package fr.programmev1;

import fr.programmev1.core.SoloMarket;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.UnaryOperator;
import static fr.programmev1.Reflect.*;

/** Server-side entrypoint. No packet endpoint, dedicated-server economy or elevated permissions. */
final class SoloMarketCommands {
    private static final String MC="net.minecraft.";
    private static final String CMD=MC+"commands.Commands";
    private static final String ARG="com.mojang.brigadier.arguments.StringArgumentType";
    private static final Map<Object,SoloMarket> SESSIONS=new IdentityHashMap<>();
    private SoloMarketCommands(){}
    static void register(){
        ProgrammeV1.subscribe("net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback","EVENT",
            "net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback",args->{
                try {
                    registerRoot(args[0],"programmarket");
                    registerRoot(args[0],"programme_v1");
                }catch(RuntimeException e){
                    // A command adapter mismatch must not abort world startup.
                    System.err.println("[programme_v1] Enregistrement des commandes Market incomplet : "+e);
                }
                return null;
            });
        ProgrammeV1.subscribe("net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents","SERVER_STOPPED",
            "net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents$ServerStopped",args->{SESSIONS.remove(args[0]);ProtectedRuntime.clear(args[0]);return null;});
    }
    private static void registerRoot(Object dispatcher,String name){
        Object root=stat(CMD,"literal",name);
        call(root,"executes",command(false));
        // Explicit subcommands are discoverable using the normal Brigadier suggestions.
        for(String action:List.of("gui","chat","home","market","library","developer","updates","transactions","help","reset","preset","details","trial","confirm","reserve","transaction","accept","refund","install","check","publish","review","source","kit","role","publicinfo","manage","configure","setparam","start","stop","author","authorpreview","paramadd","paramremove","excerptadd","excerptclear")){
            Object node=stat(CMD,"literal",action);
            call(node,"executes",command(action,false));
            Object arg=stat(CMD,"argument","arguments",stat(ARG,"greedyString"));
            call(arg,"executes",command(action,true));
            call(node,"then",arg);
            call(root,"then",node);
        }
        // Support arbitrary typed commands (the menu returns help for unknown actions).
        Object args=stat(CMD,"argument","arguments",stat(ARG,"greedyString"));
        call(args,"executes",command(true));
        call(root,"then",args);
        call(dispatcher,"register",root);
    }
    private static Object command(boolean hasArgs){return command("",hasArgs);}
    private static Object command(String prefix,boolean hasArgs){
        Class<?> iface=type("com.mojang.brigadier.Command");
        return Proxy.newProxyInstance(iface.getClassLoader(),new Class<?>[]{iface},(p,m,a)->{
            if(m.getDeclaringClass()==Object.class)return switch(m.getName()){
                case "toString"->"programme_v1 command";case "hashCode"->System.identityHashCode(p);case "equals"->p==a[0];default->null;};
            Object ctx=a[0];
            String args=hasArgs?(String)stat(ARG,"getString",ctx,"arguments"):"";
            return execute(call(ctx,"getSource"),(prefix+" "+args).strip());
        });
    }
    private static int execute(Object source,String input){
        Object player=null;
        try{
            player=call(source,"getPlayer");
            if(player==null)return 0;
            Object server=call(source,"getServer");
            // Verified SpaceCraft 0.3.0 uses these public methods for its solo ownership checks.
            // Non-owner LAN guests and all dedicated-server players are refused.
            if(yes(server,"isDedicatedServer")||!yes(server,"isSingleplayerOwner",call(player,"nameAndId"))){
                tell(player,"[programme_v1] Market de demonstration reserve au proprietaire du monde SOLO.");
                return 0;
            }
            if(input.isBlank()||input.equals("gui")){
                try{MarketClient.openFromServer(server,(UUID)call(player,"getUUID"));return 1;}
                catch(RuntimeException|LinkageError failure){System.err.println("[programme_v1] UI indisponible : "+failure);return 0;}
            }
            SoloMarket market=SESSIONS.computeIfAbsent(server,s->new SoloMarket());
            if(input.equals("chat")||input.equals("gui"))input="home";
            if(input.equals("kit")){
                for(String message:ProgrammeV1.giveTestKit(player))tell(player,"[programme_v1] "+message);
                input="home";
            }
            render(player,market.command(input));
            return 1;
        }catch(RuntimeException ex){
            System.err.println("[programme_v1] Market command: "+ex);
            if(player!=null)try{tell(player,"[programme_v1] Menu indisponible : voir latest.log.");}catch(RuntimeException ignored){}
            return 0;
        }
    }
    /** Called exclusively by the integrated server thread, never by a remote client. */
    static SoloMarket.Page guiAction(Object server,UUID uuid,Object pos,String input){
        Object player=call(call(server,"getPlayerList"),"getPlayer",uuid);
        if(player==null||yes(server,"isDedicatedServer")||!yes(server,"isSingleplayerOwner",call(player,"nameAndId")))
            throw new SecurityException("Market reserve au proprietaire solo.");
        SoloMarket market=SESSIONS.computeIfAbsent(server,s->new SoloMarket());
        if(input.startsWith("nav ")){
            String tab=input.substring(4);
            if(!Set.of("market","library","updates","transactions","developer","block","help","home").contains(tab))
                throw new IllegalArgumentException("Onglet inconnu.");
            if(!tab.equals("help")&&!tab.equals("home"))market.command(tab.equals("developer")?"role developer":"role buyer");
            input=tab;
        }
        if(input.equals("kit")){
            for(String msg:ProgrammeV1.giveTestKit(player))tell(player,"[programme_v1] "+msg);
            input="home";
        }
        return market.targeted(input,validateTarget(player,pos));
    }
    private static Object owner(Object server,UUID uuid){
        Object player=call(call(server,"getPlayerList"),"getPlayer",uuid);
        if(player==null||yes(server,"isDedicatedServer")||!yes(server,"isSingleplayerOwner",call(player,"nameAndId")))
            throw new SecurityException("Market réservé au propriétaire solo.");
        return player;
    }
    private static SoloMarket session(Object server,UUID uuid){owner(server,uuid);return SESSIONS.computeIfAbsent(server,s->new SoloMarket());}
    static SoloMarket.Page marketPortal(Object server,UUID uuid,String action){
        return session(server,uuid).simple(action);
    }
    static SoloMarket.Page publish(Object server,UUID uuid,String id,int major,int minor,long price,String source){
        return session(server,uuid).simplePublication(id,major,minor,price,source,ProtectedRuntime::compile);
    }
    static Object editorTarget(Object server,UUID uuid,int containerId){
        Object player=owner(server,uuid);
        try{
            Object menu=player.getClass().getField("containerMenu").get(player);
            if(!is(menu,"com.spacecraft.content.menu.ProgramMenu")||integer(menu,"configContainerId")!=containerId||!yes(menu,"stillValid",player))return null;
            return ProtectedRuntime.resolve(server,uuid,player,call(menu,"program"));
        }catch(ReflectiveOperationException e){throw new IllegalStateException("containerMenu",e);}
    }
    static SoloMarket.NativeForm editorForm(Object server,UUID uuid,int containerId){
        var m=session(server,uuid);
        Object h=editorTarget(server,uuid,containerId);
        return h instanceof ProtectedRuntime.Handle handle?ProtectedRuntime.form(handle,m):null;
    }
    static SoloMarket.NativeForm saveEditorForm(Object server,UUID uuid,int containerId,SoloMarket.NativeForm baseline,Map<String,String> values,boolean save){
        var m=session(server,uuid);
        Object h=editorTarget(server,uuid,containerId);
        if(!(h instanceof ProtectedRuntime.Handle handle))throw new SecurityException("Bloc inaccessible. Rouvre-le.");
        return ProtectedRuntime.applyForm(handle,m,baseline,values,save);
    }
    static SoloMarket.Page blockAction(Object server,UUID uuid,Object handle,String action){
        SoloMarket market=session(server,uuid);
        if(!(handle instanceof ProtectedRuntime.Handle h)||h.server()!=server||!h.owner().equals(uuid)||!ProtectedRuntime.valid(h,true))
            return message("SCRIPTS DU BLOC","Cible non vérifiée. Ferme cet écran et ouvre de nouveau le bloc.");
        String status="";
        try{
            String[] a=action.split("\\s+");
            switch(a[0]){
                case "ctxblock" -> {}
                case "ctxinstall" -> status=ProtectedRuntime.install(h,market,new fr.programmev1.core.Market.VersionKey(a[1],Integer.parseInt(a[2]),Integer.parseInt(a[3])));
                case "ctxremove" -> status=ProtectedRuntime.remove(h,market);
                default -> throw new IllegalArgumentException("Action inconnue.");
            }
        }catch(RuntimeException ex){status="Refus : "+Objects.toString(ex.getMessage(),"Action impossible.");}
        String state=status.isEmpty()?ProtectedRuntime.state(h,market):status;
        return market.blockPortal(h.target(),state);
    }
    private static SoloMarket.Page message(String title,String message){
        return new SoloMarket.Page(List.of(new SoloMarket.Row(List.of(new SoloMarket.Segment(title,null,false))),
            new SoloMarket.Row(List.of(new SoloMarket.Segment("Bloc programmable",null,false))),
            new SoloMarket.Row(List.of(new SoloMarket.Segment(message,null,false)))));
    }
    private static SoloMarket.Target validateTarget(Object player,Object pos){
        if(pos==null)return null;
        try{
            Object world=call(player,"level");
            int x=integer(pos,"getX"),y=integer(pos,"getY"),z=integer(pos,"getZ");
            double dx=num(player,"getX")-x-0.5,dy=num(player,"getY")-y-0.5,dz=num(player,"getZ")-z-0.5;
            if(dx*dx+dy*dy+dz*dz>64||!yes(world,"hasChunkAt",pos)||!yes(world,"mayInteract",player,pos))return null;
            Object entity=call(world,"getBlockEntity",pos);
            if(!is(entity,"com.spacecraft.logic.program.ProgrammableBlockEntity")||
               !Objects.equals(call(player,"getUUID"),call(entity,"placer")))return null;
            Object ctx=call(entity,"gridContext");
            if(ctx==null||yes(ctx,"isShip")||!yes(ctx,"canInteract",player,pos))return null;
            String label=x+", "+y+", "+z;
            return new SoloMarket.Target(call(world,"dimension")+":"+label+":"+call(entity,"blockId"),label);
        }catch(RuntimeException failure){System.err.println("[programme_v1] Validation bloc : "+failure);return null;}
    }
    private static void render(Object player,SoloMarket.Page page){
        for(SoloMarket.Row row:page.rows()){
            Object line=literal("");
            for(SoloMarket.Segment segment:row.parts()){
                Object c=literal(segment.text());
                if(segment.command()!=null){
                    try{
                        Object click=construct(MC+"network.chat.ClickEvent$"+(segment.suggest()?"SuggestCommand":"RunCommand"),segment.command());
                        UnaryOperator<Object> style=s->{
                            Object next=call(s,"withColor",field(MC+"ChatFormatting","AQUA"));
                            return call(next,"withClickEvent",click);
                        };
                        c=call(c,"withStyle",style);
                    }catch(RuntimeException ex){
                        // If click styling changes in a future API, all actions remain usable as text commands.
                        c=literal(segment.text()+" "+segment.command());
                    }
                }
                line=call(line,"append",c);
            }
            call(player,"sendSystemMessage",line);
        }
    }
    private static Object literal(String s){return stat(MC+"network.chat.Component","literal",s);}
    private static void tell(Object player,String s){call(player,"sendSystemMessage",literal(s));}
}
