package fr.programmev1;

import net.fabricmc.api.ModInitializer;
import java.lang.reflect.Proxy;
import java.time.*;
import java.util.*;
import fr.programmev1.core.Diagnostics;
import static fr.programmev1.Reflect.*;

/**
 * Experimental Fabric add-on for the unobfuscated Minecraft 26.2 runtime.
 * All Minecraft/SpaceCraft integration goes through public signatures.
 */
public final class ProgrammeV1 implements ModInitializer {
    static final String MOD_ID="programme_v1";
    private static final String MC="net.minecraft.";
    private static final String REG=MC+"core.registries.BuiltInRegistries";
    private static final String SERVER_PLAYER=MC+"server.level.ServerPlayer";
    private static final String POS=MC+"core.BlockPos";
    private static final String DAMAGE="com.spacecraft.combat.VanillaBlockDamage";
    private static final String RESULT=MC+"world.InteractionResult";
    private static final int DEFAULT_RADIUS=5;
    private static final int MAX_RADIUS=8;
    private static final int MAX_DEVICES=16;
    private static Object scanner;
    private static long tick;
    private static final LinkedHashMap<DeviceKey,Device> DEVICES=new LinkedHashMap<>();
    private record DeviceKey(Object world,Object pos) {}
    record Metric(String label,String value) {}
    record DeviceView(boolean running,int radius,String status,String lastScan,String location,
                      String anchor,List<Metric> metrics,List<String> damages) {
        DeviceView {metrics=List.copyOf(metrics);damages=List.copyOf(damages);}
    }
    private static final class Device {
        final DeviceKey key; final UUID user;
        int radius=DEFAULT_RADIUS;
        boolean running;
        long due;
        String status="ARRETE",lastScan="—",anchorLabel="Zone fixe";
        List<Metric> metrics=List.of();
        List<String> damages=List.of();
        Device(DeviceKey key,UUID user){this.key=key;this.user=user;}
        DeviceView view(){return new DeviceView(running,radius,status,lastScan,coords(key.pos),anchorLabel,metrics,damages);}
    }
    @Override public void onInitialize() {
        try {
            scanner=registerBlock("damage_scanner");
            // Ordinary Fabric interaction callback, no client mixin, no private access.
            subscribe("net.fabricmc.fabric.api.event.player.UseBlockCallback","EVENT",
                "net.fabricmc.fabric.api.event.player.UseBlockCallback",args->use(args[0],args[1],args[2],args[3]));
            subscribe("net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents","END_SERVER_TICK",
                "net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents$EndTick",args->{onTick(args[0]);return null;});
            subscribe("net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents","SERVER_STOPPED",
                "net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents$ServerStopped",args->{DEVICES.clear();tick=0;return null;});
            System.out.println("[programme_v1] Scanner de degats enregistre; prototype 0.1.8 solo.");
        }catch(RuntimeException e) {
            System.err.println("[programme_v1] Initialisation incomplete; ne pas utiliser les blocs : "+e);
            e.printStackTrace();
        }
        try {
            // Register on both physical sides so property descriptions are visible in the editor.
            System.out.println("[programme_v1] Proprietes GS ajoutees : "+GsProperties.register());
        }catch(RuntimeException e){System.err.println("[programme_v1] GS non disponible: "+e);}
        // Register independently: a block/GS failure cannot prevent testing the solo Market.
        try {
            SoloMarketCommands.register();
            System.out.println("[programme_v1] Market solo : /programmarket");
        }catch(RuntimeException e){System.err.println("[programme_v1] Commande Market indisponible : "+e);}
    }

    // Called only after SoloMarketCommands has verified the integrated-server owner.
    static List<String> giveTestKit(Object player) {
        List<String> messages=new ArrayList<>();
        Object inventory=call(player,"getInventory");
        if(scanner==null)return List.of("Scanner indisponible : enregistrement incomplet.");
        Object stack=construct(MC+"world.item.ItemStack",scanner);
        boolean ok=yes(inventory,"add",stack);
        messages.add(ok?"Scanner de degats ajoute a ton inventaire.":"Inventaire plein, fais de la place puis relance le kit.");
        return messages;
    }
    private static Object registerBlock(String name) {
        Object id=stat(MC+"resources.Identifier","fromNamespaceAndPath",MOD_ID,name);
        Object blockKey=stat(MC+"resources.ResourceKey","create",field(MC+"core.registries.Registries","BLOCK"),id);
        Object bp=stat(MC+"world.level.block.state.BlockBehaviour$Properties","of");
        bp=call(bp,"setId",blockKey);
        bp=call(bp,"strength",3.0f,6.0f);
        Object block=construct(MC+"world.level.block.Block",bp);
        stat(MC+"core.Registry","register",field(REG,"BLOCK"),blockKey,block);
        Object itemKey=stat(MC+"resources.ResourceKey","create",field(MC+"core.registries.Registries","ITEM"),id);
        Object ip=construct(MC+"world.item.Item$Properties");
        ip=call(ip,"setId",itemKey);
        Object bi=construct(MC+"world.item.BlockItem",block,ip);
        stat(MC+"core.Registry","register",field(REG,"ITEM"),itemKey,bi);
        return block;
    }
    @FunctionalInterface interface Callback {Object run(Object[] args);}
    static void subscribe(String holder,String eventName,String iface,Callback callback) {
        Class<?> listener=type(iface);
        Object handler=Proxy.newProxyInstance(listener.getClassLoader(),new Class<?>[]{listener},(proxy,method,args)->{
            if(method.getDeclaringClass()==Object.class) return switch(method.getName()){
                case "toString"->"programme_v1:"+iface;case "hashCode"->System.identityHashCode(proxy);case "equals"->proxy==args[0];default->null;};
            return callback.run(args==null?new Object[0]:args);
        });
        Object event=field(holder,eventName);
        try {
            // Fabric Event's public register(T) signature is erased to Object.
            type("net.fabricmc.fabric.api.event.Event").getMethod("register",Object.class).invoke(event,handler);
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Event "+eventName,e);}
    }
    private static Object use(Object player,Object world,Object hand,Object hit) {
        Object pass=field(RESULT,"PASS");
        if(!"MAIN_HAND".equals(((Enum<?>)hand).name()))return pass;
        try{
            Object p=call(hit,"getBlockPos");
            Object block=call(call(world,"getBlockState",p),"getBlock");
            if(block!=scanner)return pass;
            Object ok=field(RESULT,"SUCCESS");
            // Client opens the GUI; server interaction no longer toggles state nor writes chat.
            if(!is(player,SERVER_PLAYER)){
                try{if(MarketClient.openDevice(p))return ok;}
                catch(RuntimeException|LinkageError failure){System.err.println("[programme_v1] Ouverture appareil: "+failure);}
                return pass;
            }
            return ok;
        }catch(RuntimeException e){System.err.println("[programme_v1] interaction appareil: "+e);return pass;}
    }
    private static boolean loaded(Object world,Object p){return yes(world,"hasChunkAt",p);}
    private static Object offset(Object p,int dx,int dy,int dz){return call(p,"offset",dx,dy,dz);}
    private static Diagnostics.Position position(Object p){
        return new Diagnostics.Position(integer(p,"getX"),integer(p,"getY"),integer(p,"getZ"));
    }
    private static String coords(Object p){var v=position(p);return v.x()+", "+v.y()+", "+v.z();}
    private static boolean validDevice(Object player,Device d,int range){
        Object w=d.key.world;
        return call(player,"level")==w&&position(call(player,"blockPosition")).distanceSquared(position(d.key.pos))<=(long)range*range
            &&loaded(w,d.key.pos)&&call(call(w,"getBlockState",d.key.pos),"getBlock")==scanner
            &&yes(w,"mayInteract",player,d.key.pos);
    }
    private static DeviceView unavailable(String reason){
        return new DeviceView(false,DEFAULT_RADIUS,reason,"—","—","Non lié",List.of(),List.of());
    }
    /** Integrated-server thread only. No chat, no untrusted network endpoint. */
    static DeviceView deviceAction(Object server,UUID uuid,Object pos,String action,int value){
        Object player=call(call(server,"getPlayerList"),"getPlayer",uuid);
        if(player==null||yes(server,"isDedicatedServer")||!yes(server,"isSingleplayerOwner",call(player,"nameAndId")))
            return unavailable("MONDE SOLO REQUIS");
        Object world=call(player,"level");
        DeviceKey key=new DeviceKey(world,pos);
        Device d=DEVICES.get(key);
        if(d==null){
            d=new Device(key,uuid);
            if(!validDevice(player,d,8))return unavailable("APPAREIL INACCESSIBLE");
            if(DEVICES.size()>=MAX_DEVICES)return unavailable("LIMITE DE 16 APPAREILS");
            DEVICES.put(key,d);
            // On first opening the GUI, read the damage report.
            try{process(d,player);}catch(RuntimeException ex){d.status="ERREUR API — voir latest.log";System.err.println("[programme_v1] Lecture appareil : "+ex);}
        }
        if(!d.user.equals(uuid)||!validDevice(player,d,8))return unavailable("APPAREIL INACCESSIBLE");
        try{
            switch(action){
                case "start" -> {d.running=true;d.due=tick;process(d,player);}
                case "stop" -> {d.running=false;d.due=tick+100;}
                case "scan" -> {process(d,player);}
                case "radius" -> {
                    if(value<1||value>MAX_RADIUS)break;
                    if(d.radius==value)break;
                    d.radius=value;
                    d.metrics=List.of();d.damages=List.of();d.status="RAYON MODIFIE";
                    process(d,player);
                }
                case "view" -> {}
                default -> throw new IllegalArgumentException("Action inconnue");
            }
        }catch(RuntimeException ex){d.running=false;d.status="ERREUR API — voir latest.log";d.due=tick+100;
            System.err.println("[programme_v1] Appareil: "+ex);ex.printStackTrace(System.err);}
        return d.view();
    }
    private static void onTick(Object server){
        tick++;
        if(tick%100==0)DEVICES.entrySet().removeIf(entry->{
            Device d=entry.getValue();
            try{return loaded(d.key.world,d.key.pos)&&call(call(d.key.world,"getBlockState",d.key.pos),"getBlock")!=scanner;}
            catch(RuntimeException e){return false;}
        });
        // One active scan max per tick, never load chunks or spam chat.
        for(Iterator<Device> it=DEVICES.values().iterator();it.hasNext();){
            Device d=it.next();if(!d.running||d.due>tick)continue;
            try{
                Object player=call(call(server,"getPlayerList"),"getPlayer",d.user);
                if(loaded(d.key.world,d.key.pos)&&call(call(d.key.world,"getBlockState",d.key.pos),"getBlock")!=scanner){it.remove();continue;}
                if(player==null||!validDevice(player,d,32)){
                    d.status="EN PAUSE — joueur ou zone indisponible";d.due=tick+100;continue;
                }
                process(d,player);
            }catch(RuntimeException ex){d.running=false;d.status="ERREUR API — voir latest.log";d.due=tick+100;System.err.println("[programme_v1] Appareil desarme: "+ex);}
            break;
        }
    }
    private static void process(Device d,Object player){
        d.due=tick+100;
        Object world=d.key.world;
        var center=position(d.key.pos);
        Object manager=stat("com.spacecraft.grid.staticgrid.StaticGridManager","get",world);
        boolean vanillaEnabled=Boolean.TRUE.equals(stat(DAMAGE,"enabled",world));
        var rights=new IdentityHashMap<Object,Boolean>();
        // One sphere, any accessible static grid or standalone declared block.
        var report=Diagnostics.scanSphere(center,d.radius,cell->{
            Object p=offset(d.key.pos,cell.x()-center.x(),cell.y()-center.y(),cell.z()-center.z());
            return inspect(world,player,manager,rights,p,cell,vanillaEnabled);
        });
        d.lastScan=ZonedDateTime.now(ZoneId.of("Europe/Paris")).toLocalTime().withNano(0).toString();
        d.status=report.status();
        d.anchorLabel=vanillaEnabled?"Zone fixe":"Zone fixe (usure vanilla désactivée)";
        d.metrics=List.of(new Metric("Anomalies",String.valueOf(report.damages().size())),new Metric("Critiques",String.valueOf(report.critical())),
            new Metric("Mesurés",String.valueOf(report.measured())),new Metric("Non lus",String.valueOf(report.unavailable())));
        var lines=new ArrayList<String>();
        for(var item:report.damages()){
            String value=Double.isFinite(item.integrityPercent())?String.format(Locale.ROOT,"%.1f%%",item.integrityPercent()):"fissure "+item.crackStage();
            if(item.incomplete())value+=" | incomplet/abîmé";
            lines.add((item.severity()==Diagnostics.Severity.CRITICAL?"! ":"")+item.blockId()+" | "+item.position().x()+","+item.position().y()+","+item.position().z()+" | "+value);
        }
        d.damages=List.copyOf(lines);
    }
    static Diagnostics.Reading inspect(Object world,Object player,Object manager,Map<Object,Boolean> rights,
                                                Object p,Diagnostics.Position cell,boolean vanillaEnabled){
        if(!loaded(world,p))return Diagnostics.Reading.unknown();
        Object state=call(world,"getBlockState",p);
        if(yes(state,"isAir")||call(state,"getBlock")==scanner)return Diagnostics.Reading.skip();
        Object def=stat("com.spacecraft.core.definition.ConstructionDefinitions","get",state);
        boolean declared=def!=null&&yes(def,"isDeclared");
        // Terrain without wear is ignored; native constructible blocks need no nearby functional anchor.
        double points=0;
        if(!declared&&vanillaEnabled)points=((Number)stat(DAMAGE,"worldPoints",world,p)).doubleValue();
        if(!declared&&points<=0)return Diagnostics.Reading.skip();
        if(!yes(world,"mayInteract",player,p))return Diagnostics.Reading.unknown();
        Object grid=call(manager,"gridAt",p);
        if(grid!=null&&!rights.computeIfAbsent(grid,g->Boolean.TRUE.equals(stat("com.spacecraft.logic.GridRights","mayRead",player,null,g))))
            return Diagnostics.Reading.unknown();
        // Non-chat ownership check independent of the player's interaction distance.
        if(stat("com.spacecraft.access.ContainerOwnership","deniedBy",player,world,p)!=null)return Diagnostics.Reading.unknown();
        double integrity,critical;
        boolean incomplete=false;int crack=-1;
        if(declared){
            Object original=stat("com.spacecraft.grid.construction.ChunkConstructionStore","get",world,p);
            Object current=stat("com.spacecraft.grid.construction.ConstructionAccess","read",def,state,original);
            double maximum=num(def,"maxIntegrity");
            integrity=Diagnostics.percent(num(current,"integrity"),maximum);
            critical=Diagnostics.percent(num(def,"criticalIntegrity"),maximum);
            incomplete=integer(current,"mounted")<integer(def,"unitCount");
            if(!Double.isFinite(critical))critical=50;
        }else{
            double resistance=((Number)stat(DAMAGE,"resistance",state,world,p)).doubleValue();
            integrity=Diagnostics.percent(Math.max(0,resistance-points),resistance);
            crack=((Number)stat(DAMAGE,"worldStage",world,p)).intValue();
            critical=50;
        }
        if(!Double.isFinite(integrity)&&crack<0)return Diagnostics.Reading.unknown();
        Object id=call(field(REG,"BLOCK"),"getKey",call(state,"getBlock"));
        return Diagnostics.Reading.measured(new Diagnostics.Damage(cell,String.valueOf(id),integrity,crack,critical,incomplete));
    }
}
