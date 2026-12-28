package fr.programmev1;

import fr.programmev1.core.Market.VersionKey;
import fr.programmev1.core.SoloMarket;
import java.util.*;
import static fr.programmev1.Reflect.*;

/** Server-side integration only. The native source contains a harmless launcher, not purchased source. */
public final class ProtectedRuntime {
    record Handle(Object server,UUID owner,Object block,SoloMarket.Target target) {}
    private record Binding(Handle handle,SoloMarket market,String marker,String source,Object compiled,boolean invoked) {}
    private static final Map<Object,Binding> BINDINGS=new IdentityHashMap<>();
    static Handle resolve(Object server,UUID owner,Object player,Object block){
        if(!is(block,"com.spacecraft.logic.program.ProgrammableBlockEntity"))return null;
        Object ctx=call(block,"gridContext"),pos=call(block,"gridPos");
        if(ctx==null||!yes(ctx,"isLoaded",pos)||call(ctx,"getBlockEntity",pos)!=block||
            !yes(ctx,"canInteract",player,pos)||!yes(block,"stillValid",player)||
            !Objects.equals(owner,call(block,"placer")))return null;
        String location=integer(pos,"getX")+", "+integer(pos,"getY")+", "+integer(pos,"getZ");
        return new Handle(server,owner,block,new SoloMarket.Target(call(block,"blockId").toString(),location));
    }
    static boolean valid(Handle h,boolean distance){
        try{
            Object p=call(call(h.server,"getPlayerList"),"getPlayer",h.owner);
            if(p==null||yes(h.server,"isDedicatedServer")||!yes(h.server,"isSingleplayerOwner",call(p,"nameAndId")))return false;
            Object ctx=call(h.block,"gridContext"),pos=call(h.block,"gridPos");
            return ctx!=null&&yes(ctx,"isLoaded",pos)&&call(ctx,"getBlockEntity",pos)==h.block&&
                Objects.equals(h.owner,call(h.block,"placer"))&&h.target.id().equals(call(h.block,"blockId").toString())&&
                yes(ctx,"canInteract",p,pos)&&(!distance||yes(h.block,"stillValid",p));
        }catch(RuntimeException e){return false;}
    }
    static String marker(VersionKey k){return "echo(\"Programme_v1 protege : "+k.listing()+" v"+k.major()+"."+k.minor()+" - ouvrir Scripts\")";}
    private static String source(Object b){return (String)call(b,"source");}
    private static boolean isLauncher(String s){return s.matches("echo\\(\"Programme_v1 protege : [a-z0-9_]{1,32} v[0-9]+\\.[0-9]+ - ouvrir Scripts\"\\)");}
    static Object compile(String code){
        try{
            Object obj=stat("com.spacecraft.script.ScriptCompiler","compile",code,stat("com.spacecraft.logic.program.ProgramSettings","limits"));
            if(obj==null)throw new IllegalStateException();
            return obj;
        }catch(RuntimeException|LinkageError failure){throw new IllegalArgumentException("Le compilateur GS refuse ce programme ou ce paramètre.");}
    }
    private static void write(Object block,String value){
        Object result=call(block,"setSource",value);
        if(result!=null||!source(block).equals(value))throw new IllegalStateException("Le bloc a refusé le lanceur.");
    }
    static synchronized String install(Handle h,SoloMarket m,VersionKey k){
        if(!valid(h,true))throw new SecurityException("Bloc non accessible.");
        Object b=h.block;String old=source(b);
        if(!old.isBlank()&&!isLauncher(old))throw new IllegalStateException("Le bloc contient ton code. Utilise un bloc vide (ou sauvegarde et efface le code).");
        var spec=m.prospective(h.target,k);Object compiled=compile(spec.source());String marker=marker(k);
        compile(marker);
        call(b,"stop");
        try{write(b,marker);m.commitRuntime(h.target,k);}
        catch(RuntimeException e){if(source(b).equals(marker))try{write(b,old);}catch(RuntimeException ignored){}throw e;}
        BINDINGS.put(b,new Binding(h,m,marker,spec.source(),compiled,false));
        return "Installé. Rouvre le bloc pour configurer et exécuter.";
    }
    static synchronized String parameter(Handle h,SoloMarket m,String name,String value){
        Binding binding=require(h,m);
        var spec=m.previewRuntimeParameter(h.target,name,value);Object compiled=compile(spec.source());
        call(h.block,"stop");m.changeRuntimeParameter(h.target,name,value);
        BINDINGS.put(h.block,new Binding(h,m,binding.marker,spec.source(),compiled,false));
        return "Paramètre enregistré. Relance le programme.";
    }
    static synchronized SoloMarket.NativeForm form(Handle h,SoloMarket m){
        try{require(h,m);return m.nativeForm(h.target);}catch(RuntimeException e){return null;}
    }
    static synchronized SoloMarket.NativeForm applyForm(Handle h,SoloMarket m,SoloMarket.NativeForm old,Map<String,String> values,boolean save){
        Binding binding=require(h,m);
        if(!h.target.id().equals(old.targetId()))throw new SecurityException("Cible modifiée. Rouvre le bloc.");
        var spec=m.previewNativeForm(h.target,old.version(),old.values(),values);
        Object compiled=compile(spec.source());
        if(save&&!old.values().equals(values)){
            call(h.block,"stop");
            m.commitNativeForm(h.target,old.version(),old.values(),values);
            BINDINGS.put(h.block,new Binding(h,m,binding.marker,spec.source(),compiled,false));
        }
        return m.nativeForm(h.target);
    }
    private static Binding require(Handle h,SoloMarket m){
        Binding b=BINDINGS.get(h.block);
        if(!valid(h,true)||b==null||b.market!=m||!source(h.block).equals(b.marker)||m.runtime(h.target)==null)
            throw new IllegalStateException("Programme absent, modifié ou licence indisponible. Réinstalle-le.");
        return b;
    }
    static synchronized String run(Handle h,SoloMarket m){
        require(h,m);return yes(h.block,"runFromEditor","")?"Exécution demandée au bloc natif.":"Le bloc refuse de démarrer. Vérifie sa configuration et son énergie.";
    }
    static synchronized String stop(Handle h,SoloMarket m){require(h,m);call(h.block,"stop");return "Programme arrêté.";}
    static synchronized String remove(Handle h,SoloMarket m){
        if(!valid(h,true))throw new SecurityException("Bloc non accessible.");
        Binding b=BINDINGS.remove(h.block);
        if(b!=null && source(h.block).equals(b.marker)||b==null&&isLauncher(source(h.block))){call(h.block,"stop");write(h.block,"");}
        m.detachRuntime(h.target);return "Programme retiré.";
    }
    static synchronized String state(Handle h,SoloMarket m){
        Binding b=BINDINGS.get(h.block);
        if(b!=null&&b.market==m&&source(h.block).equals(b.marker)&&m.runtime(h.target)!=null)
            return b.invoked?"Exécution GS confirmée par le moteur natif.":"Installé : en attente de la première exécution GS.";
        if(isLauncher(source(h.block)))return "Lanceur sans liaison active : réinstalle le script.";
        if(!source(h.block).isBlank())return "Script personnel présent : installation protégée contre l'écrasement.";
        return "Bloc vide.";
    }
    /** Called at the native interpreter invocation; no additional privileges, source, or remote API. */
    public static synchronized Object compiledFor(Object block,Object original){
        Binding b=BINDINGS.get(block);if(b==null)return original;
        try{
            if(!source(block).equals(b.marker)||!valid(b.handle,false))return original;
            var spec=b.market.runtime(b.handle.target);if(spec==null||!spec.source().equals(b.source))return original;
            if(!b.invoked){
                BINDINGS.put(block,new Binding(b.handle,b.market,b.marker,b.source,b.compiled,true));
                System.out.println("[programme_v1] Execution protege GS native confirmee.");
            }
            return b.compiled;
        }catch(RuntimeException|LinkageError e){return original;}
    }
    static synchronized void clear(Object server){BINDINGS.entrySet().removeIf(x->x.getValue().handle.server==server);}
}
