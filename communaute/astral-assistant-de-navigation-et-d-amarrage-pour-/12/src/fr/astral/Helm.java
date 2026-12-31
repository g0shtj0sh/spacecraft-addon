package fr.astral;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.ship.*;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.ship.ConnectorBlock;
import com.spacecraft.ship.*;
import com.spacecraft.ship.control.PilotInput;
import com.spacecraft.network.payload.PilotStatusPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import org.joml.Vector3d;
import java.util.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.spacecraft.ship.control.SeatFrame;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.*;

public final class Helm implements ClientModInitializer {
    static ShipEntity ship;
    static Vector3d goal;
    static Pair dock;
    static int ticks;
    static double previousDistance;
    static String offsets(Vector3d e){
        return String.format(Locale.ROOT,"Écarts en blocs • X %+.1f  Y %+.1f  Z %+.1f",e.x,e.y,e.z);
    }
    static void say(String s) {
        var p=Minecraft.getInstance().player;
        if(p!=null)p.sendSystemMessage(Component.literal("§b[Astral] §f"+s));
    }
    static void stop(String s){ Arms.clear(); Route.reset();ship=null; goal=null; dock=null; ticks=0; say(s); }
    static ShipEntity cockpit(){
        var seat=ClientSeat.commanded();
        return seat!=null && ClientSeat.isAtControls()?seat.ship():null;
    }
    static Vector3d axis(Direction d){return new Vector3d(d.getStepX(),d.getStepY(),d.getStepZ());}
    record Port(ShipEntity hull,BlockPos pos,Direction face,boolean headBlock) {
        Vector3d normal(){return hull==null?axis(face):hull.getTransform().localDirToWorld(axis(face),new Vector3d());}
        Vector3d center(){
            var p=new Vector3d(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);
            return hull==null?p:hull.getTransform().localToWorld(p,new Vector3d());
        }
        Vector3d tip(){return center().fma(.5,normal());}
        boolean locked(){
            if(hull==null || hull.isRemoved())return false;
            var state=hull.getStorage().getBlockState(pos);
            return state.getBlock() instanceof ConnectorBlock && state.getValue(ConnectorBlock.LINK)==ConnectorBlock.LinkState.LOCKED;
        }
        boolean valid(){
            if(hull!=null && hull.isRemoved())return false;
            var state=hull==null?Minecraft.getInstance().level.getBlockState(pos):hull.getStorage().getBlockState(pos);
            return state.getBlock() instanceof ConnectorBlock && SEBlock.facing(state)==face
                && state.getValue(ConnectorBlock.LINK)!=ConnectorBlock.LinkState.LOCKED;
        }
        boolean moving(){return hull!=null && (hull.getVelocity().length()>.08 || hull.getAngularVelocity().length()>.01);}
        boolean piston(){return headBlock || (hull!=null && ClientDocking.pistonHead(hull.getId())!=null);}
    }
    record Pair(Port own,Port target) {
        double range(){return own.center().distance(target.center());}
        double angle(){return Flight.angle(own.normal(),target.normal());}
        boolean aligned(){return angle()<=2;}
        boolean front(){return own.tip().sub(target.tip()).dot(target.normal())>=-.1;}
        Vector3d delta(){return target.tip().sub(own.tip());}
    }
    static List<Port> ports(ShipEntity hull){
        List<Port> out=new ArrayList<>();
        boolean[] head={false};
        hull.getStorage().forEachBlock((x,y,z,s)->{
            if(s.getBlock() instanceof com.spacecraft.content.block.mech.JointHeadBlock j && j.kind()==com.spacecraft.ship.joint.JointKind.PISTON)head[0]=true;
            if(s.getBlock() instanceof ConnectorBlock)out.add(new Port(hull,new BlockPos(x,y,z),SEBlock.facing(s),false));
        });
        if(head[0])out.replaceAll(p->new Port(hull,p.pos,p.face,true));
        return out;
    }
    static boolean aboard(ShipEntity main,ShipEntity other){
        return Flight.sameAssembly(main.getId(),ClientDocking.frameOf(main.getId()),
            other.getId(),ClientDocking.frameOf(other.getId()));
    }
    static void scan(ShipEntity h,List<Port> own,List<Port> out,boolean inspect){
        var level=Minecraft.getInstance().level;
        Map<Integer,ShipEntity> grids=new LinkedHashMap<>();
        for(var g:ShipManager.get(level).ships())if(!g.isRemoved())grids.put(g.getId(),g);
        for(var entity:level.entitiesForRendering())if(entity instanceof ShipEntity g && !g.isRemoved())grids.put(g.getId(),g);
        grids.put(h.getId(),h);
        int main=0,attached=0,external=0,pistons=0;
        for(var g:grids.values()){
            boolean ours=aboard(h,g);
            if(!ours && ClientDocking.pistonHead(g.getId())==null && !h.getWorldBounds().inflate(64).intersects(g.getWorldBounds()))continue;
            var found=ports(g);
            if(ours){
                own.addAll(found);
                if(g==h)main+=found.size();else attached+=found.size();
            }else{
                out.addAll(found);
                external+=found.size();
                if(!found.isEmpty() && found.get(0).piston())pistons+=found.size();
            }
        }
        // Search actual block states, including connectors without a client block entity.
        Set<Long> visited=new HashSet<>();
        List<Vector3d> centers=new ArrayList<>();
        for(var port:own)centers.add(port.center());
        if(centers.isEmpty())centers.add(new Vector3d(h.getTransform().position()));
        for(var v:centers){
            int cx=(int)Math.floor(v.x)>>4,cz=(int)Math.floor(v.z)>>4,cy=(int)Math.floor(v.y)>>4;
            for(int i=cx-1;i<=cx+1;i++)for(int j=cz-1;j<=cz+1;j++){
                var chunk=level.getChunkSource().getChunk(i,j,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false);
                if(chunk==null)continue;
                for(int k=cy-1;k<=cy+1;k++){
                    if(!visited.add(SectionPos.asLong(i,k,j)))continue;
                    int idx=level.getSectionIndexFromSectionY(k);
                    if(idx<0 || idx>=level.getSectionsCount())continue;
                    var section=chunk.getSection(idx);
                    if(!section.maybeHas(s->s.getBlock() instanceof ConnectorBlock))continue;
                    for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++){
                        var state=section.getBlockState(x,y,z);
                        if(state.getBlock() instanceof ConnectorBlock)
                            out.add(new Port(null,new BlockPos(16*i+x,16*k+y,16*j+z),SEBlock.facing(state),false));
                    }
                }
            }
        }
        if(inspect || (!Arms.mother && (own.isEmpty() || out.isEmpty()))){
            say("0.1.11 • À bord "+main+" • parties reliées "+attached+" • grilles chargées "+grids.size());
            say("Connecteurs externes "+external+" (dont sur piston "+pistons+") • fixes "+(out.size()-external));
        }
    }
    static String blockReason(ShipEntity h){
        var s=ClientPilotStatus.forShip(h.getId());
        if(s==null)return "Données de pilotage indisponibles.";
        if(!s.controlling())return "Tu n’as pas le contrôle du vaisseau.";
        if(s.hasDockFlag(PilotStatusPayload.GEAR_LOCKED))return "Déverrouille le train d’atterrissage.";
        if(s.hasDockFlag(PilotStatusPayload.CONNECTOR_LOCKED))return "Un connecteur est déjà verrouillé.";
        if(!s.dampeners())return "Active les amortisseurs.";
        if(s.powerFactor()<=0)return "Puissance de propulsion indisponible.";
        return null;
    }
    static String fmt(double v){return String.format(Locale.FRANCE,"%.2f",v);}
    static Vector3d anchor;
    static double lastGap;
    static int started;
    static boolean automatic,localArm,remoteArm;
    static double initialOwn,initialOther;
    static Flight.Plan planned;
    static double reading(Port p){
        if(p.hull==null)return Double.NaN;
        var head=ClientDocking.pistonHead(p.hull.getId());
        if(head==null || !ClientJoints.known(head.joint().id()))return Double.NaN;
        double value=ClientDocking.renderValue(head,1f);
        return Double.isFinite(value) && value>=0 && value<=limit()?value:Double.NaN;
    }
    static double limit(){return com.spacecraft.core.definition.BlockDefinitions.PISTON.maxValue();}
    static double capacity(boolean active,double value){
        return !active?0:Math.max(0,limit()-(Double.isFinite(value)?value:0));
    }
    static String setting(double current,double add){
        return Double.isFinite(current)?fmt(current+add)+" m (+"+fmt(add)+")":"+"+fmt(add)+" m";
    }
    static Flight.Plan calculate(Pair q,boolean local,boolean remote,double a,double b){
        return Flight.plan(Flight.axialGap(q.delta(),q.target.normal()),capacity(local,a),capacity(remote,b));
    }
    static void report(Flight.Plan plan, double a,double b,boolean local,boolean remote){
        say("Course à ajouter "+fmt(plan.stroke())+" m • avance du vaisseau "+fmt(plan.approach())+" m");
        if(local)say("Piston piloté • "+setting(a,plan.own()));
        if(remote)say("Piston distant • "+setting(b,plan.other()));
        if((local&&!Double.isFinite(a))||(remote&&!Double.isFinite(b)))say("Valeur actuelle inconnue • + indique la course supplémentaire. Vérifie la butée.");
    }
    static boolean turning,paired;
    static double bestAngle;
    static int rotationTicks;
    static PilotInput rotate(Vector3d error){
        var seat=ClientSeat.commanded();
        var state=ship.getStorage().getBlockState(seat.pos());
        var frame=SeatFrame.orientation(state);
        var local=ship.getTransform().worldDirToLocal(error,new Vector3d());
        double pitch=local.dot(SeatFrame.rotationToLocal(new PilotInput(0,0,0,1,0,0),frame,new Vector3d()));
        double yaw=local.dot(SeatFrame.rotationToLocal(new PilotInput(0,0,0,0,1,0),frame,new Vector3d()));
        double roll=local.dot(SeatFrame.rotationToLocal(new PilotInput(0,0,0,0,0,1),frame,new Vector3d()));
        return new PilotInput(0,0,0,(float)pitch,(float)yaw,(float)roll);
    }
    static double travel;
    static int steady,waiting,brakeTicks,captureWait;
    static void dockNow(boolean inspect){
        // Without an armed cockpit, fly all the way to the stationary port.
        dockNow(inspect,inspect || Arms.selected!=null ? -1 : 0);
    }
    static void dockNow(boolean inspect,double external){dockNow(inspect,external,null);}
    static void dockNow(boolean inspect,double external,Pair chosen){
        if(ship!=null){stop("Guidage coupé");if(!inspect)return;}
        if(Arms.mother && !inspect){Arms.clear();say("Veille mère désactivée.");return;}
        var h=cockpit();
        if(h==null){say("Prends les commandes du vaisseau.");return;}
        List<Port> own=new ArrayList<>(),targets=new ArrayList<>();
        scan(h,own,targets,inspect);
        if(own.isEmpty()){say("Connecteur du côté piloté introuvable. Essaie le cockpit du vaisseau avec le connecteur monté directement sur sa coque.");return;}
        Pair best=null, nearest=null;
        for(var p:targets) for(var o:own){
            Pair q=new Pair(o,p);
            if(chosen!=null && !chosen.equals(q))continue;
            if(nearest==null || q.range()<nearest.range())nearest=q;
            if(!Flight.inRange(q.range()) || !p.valid() || !o.valid() || p.moving())continue;
            if(best==null || q.range()+q.angle()*.015<best.range()+best.angle()*.015)best=q;
        }
        var reason=blockReason(h);
        if(reason!=null)say(reason);
        if(chosen!=null && nearest==null){say("Cible perdue • actualise la liste.");return;}
        if(nearest==null){say("Connecteur à bord détecté. Aucune cible externe visible dans la zone analysée.");return;}
        var q=best==null?nearest:best;
        say((q.target.hull==null?"Base fixe":q.target.piston()?"Grille sur piston":"Grille externe")+" • "+fmt(q.range())+" blocs • écart "+fmt(q.angle())+"° • "+q.target.pos.toShortString());
        if(best==null){
            say(!Flight.inRange(q.range())?"Rapproche les connecteurs à moins de 15 blocs.":q.target.moving()?"Immobilise la cible.":"Connecteur verrouillé ou indisponible.");return;
        }
        if(reason!=null)return;
        if(h.getVelocity().length()>3){say("Ralentis avant d’engager l’approche.");return;}
        paired=Arms.selected!=null && !Arms.mother && external<0;
        if(paired && !Arms.valid()){say("Vérifie la barre de commandes.");return;}
        localArm=external==-2 || best.own.piston();
        remoteArm=external==-2 || best.target.piston();
        automatic=external<0 && (localArm || remoteArm);
        if(paired){
            automatic=false;
            external=Arms.distance()-.10;
            say("Deux pistons • écart visé "+fmt(Arms.distance())+" m entre les faces.");
        }else if(automatic){
            if(external==-2)say("Mode duo • deux pistons supposés, un de chaque côté.");
            initialOwn=reading(best.own); initialOther=reading(best.target);
            planned=calculate(best,localArm,remoteArm,initialOwn,initialOther);
            report(planned,initialOwn,initialOther,localArm,remoteArm);
            external=planned.stroke();
        }else if(external<0){
            say("Aucun piston identifié • approche directe des connecteurs.");
            external=0;
        }
        if(inspect){say("Aperçu • J pour lancer");return;}
        turning=true;rotationTicks=0;bestAngle=best.angle();
        travel=external;steady=waiting=brakeTicks=captureWait=0;
        if(travel>0 && !automatic && !paired)say("Course distante prévue "+fmt(travel)+" m • commande du piston côté base.");
        dock=best; ship=h; ticks=0; started=0;
        signal(best);
        anchor=best.target.tip();lastGap=best.delta().length();
        say((paired?"Pistons armés":travel>0?"Attente à distance":"Approche directe, pistons inactifs")+" • J pour arrêter");
    }
    static boolean requestConsole;
    static void launch(ShipEntity h,Vector3d target){
        Route.reset();Arms.clear();ship=h; dock=null;ticks=0;goal=target;
        var gap=new Vector3d(goal).sub(h.getTransform().position());
        previousDistance=Math.hypot(gap.x,gap.z);
        say(offsets(gap)+" • J pour couper");
    }
    static void signal(Pair pair){
        var pilot=cockpit();
        if(pilot!=null && pair!=null && pair.target().hull()!=null && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(Intent.ID))
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Intent(pilot.getId(),pair.target().hull().getId()));
    }
    @Override public void onInitializeClient(){
        var menu=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.astral.open_panel",InputConstants.Type.KEYSYM,InputConstants.KEY_U,ModKeyMappings.CATEGORY));
        var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.astral.dock",InputConstants.Type.KEYSYM,InputConstants.KEY_J,ModKeyMappings.CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            while(menu.consumeClick())if(mc.gui.screen()==null)requestConsole=true;
            if(requestConsole){
                requestConsole=false;
                if(mc.level!=null && mc.gui.screen()==null)Console.open();
            }
            if(mc.level!=null && ship!=null && mc.level.getGameTime()%20==0)signal(dock);
            Arms.tick(mc);
            Route.previewTick();
            if(ship!=null && (mc.gui.screen()!=null || mc.level==null || cockpit()!=ship || !mc.isWindowActive())) stop("Guidage interrompu");
            if(dock!=null && ticks==0 && ++started>30)stop("Aucune commande de vol reçue. Vérifie le siège de pilotage.");
            boolean pressed=false;
            while(key.consumeClick())pressed=true;
            if(pressed && mc.gui.screen()==null && mc.level!=null)dockNow(false);
        });
        ClientCommandRegistrationCallback.EVENT.register((d,ctx)->d.register(literal("astral")
          .then(literal("menu").executes(c->{requestConsole=true;return 1;}))
          .then(literal("barre").executes(c->{Arms.describe();return 1;}))
          .then(literal("mere").executes(c->{Arms.configure(true,-1);return 1;}).then(argument("case",IntegerArgumentType.integer(1,9)).executes(c->{Arms.configure(true,IntegerArgumentType.getInteger(c,"case")-1);return 1;})))
          .then(literal("fille").executes(c->{Arms.configure(false,-1);return 1;}).then(argument("case",IntegerArgumentType.integer(1,9)).executes(c->{Arms.configure(false,IntegerArgumentType.getInteger(c,"case")-1);return 1;})))
          .then(literal("dock").executes(c->{dockNow(false);return 1;}))
          .then(literal("attente").executes(c->{dockNow(false,-1);return 1;}).then(argument("course",DoubleArgumentType.doubleArg(.25,5)).executes(c->{dockNow(false,DoubleArgumentType.getDouble(c,"course"));return 1;})))
          .then(literal("duo").executes(c->{dockNow(false,-2);return 1;}))
          .then(literal("direct").executes(c->{dockNow(false,0);return 1;}))
          .then(literal("diag").executes(c->{dockNow(true);return 1;}))
          .then(literal("stop").executes(c->{stop("Guidage coupé");return 1;}))
          .then(literal("apercu").then(argument("x",DoubleArgumentType.doubleArg(-30000000,30000000))
            .then(argument("y",DoubleArgumentType.doubleArg(-30000000,30000000))
            .then(argument("z",DoubleArgumentType.doubleArg(-30000000,30000000)).executes(c->{
                var h=cockpit();
                if(h==null || ship!=null){say("Arrête le guidage et prends les commandes.");return 0;}
                Route.preview(h,new Vector3d(DoubleArgumentType.getDouble(c,"x"),DoubleArgumentType.getDouble(c,"y"),DoubleArgumentType.getDouble(c,"z")));
                return 1;
            })))))
          .then(literal("vol").then(argument("x",DoubleArgumentType.doubleArg(-30000000,30000000))
            .then(argument("y",DoubleArgumentType.doubleArg(-30000000,30000000))
            .then(argument("z",DoubleArgumentType.doubleArg(-30000000,30000000)).executes(c->{
                var h=cockpit(); if(h==null){say("Installe-toi au poste de pilotage.");return 0;}
                launch(h,new Vector3d(DoubleArgumentType.getDouble(c,"x"),DoubleArgumentType.getDouble(c,"y"),DoubleArgumentType.getDouble(c,"z")));
                return 1;
            })))))));
    }
    public static PilotInput guide(PilotInput original){
        if(ship==null)return original;
        var mc=Minecraft.getInstance();
        if(!original.isZero() || mc.gui.screen()!=null || !mc.isWindowActive() || cockpit()!=ship || ship.isRemoved()){
            stop("Reprise manuelle");return original;
        }
        var status=ClientPilotStatus.forShip(ship.getId());
        if(dock!=null && dock.own.locked()){stop("Connecteur de bord verrouillé.");return original;}
        String reason=blockReason(ship);
        if(reason!=null){stop(reason);return original;}
        var pose=ship.getTransform();
        var v=ship.getVelocity();
        Vector3d e;
        if(dock!=null){
            var t=dock.target;
            if(++ticks>2600){stop("Délai d’approche dépassé.");return original;}
            if(waiting>0){
                if(!dock.own.valid() || !t.valid()){stop("Connecteur perdu ou verrouillé.");return original;}
                if(!dock.aligned() || !Flight.inRange(dock.range()) || v.length()>.5){
                    stop("Alignement perdu • contrôle le piston manuellement.");return original;
                }
                if(automatic && waiting%60==0){
                    double gap=Flight.axialGap(dock.delta(),t.normal());
                    say("Écart axial "+fmt(gap)+" m • course totale restante "+fmt(Math.max(0,gap-.10))+" m");
                }
                if(++waiting>1200){stop("Verrouillage non confirmé • vérifie le piston et les connecteurs.");return original;}
                if(waiting==200 && dock.delta().length()>travel-.05)say("Pas d’extension détectée • vérifie la commande du piston et ses limites.");
                if(waiting==150 && status.hasDockFlag(PilotStatusPayload.CONNECTOR_READY))say("Connecteur prêt • utilise le verrouillage du jeu si nécessaire.");
                return original;
            }
            if(!aboard(ship,dock.own.hull) || (t.hull!=null && aboard(ship,t.hull)) || !dock.own.valid() || !t.valid()){stop("Connecteur perdu ou verrouillé.");return original;}
            if(status.hasDockFlag(PilotStatusPayload.CONNECTOR_READY) &&
                dock.delta().length()<=Flight.CAPTURE && dock.angle()<=15){
                stop("Connecteur prêt • verrouillage automatique du jeu ou touche de verrouillage.");return original;
            }
            if(!turning && dock.angle()>1.25){turning=true;steady=0;rotationTicks=0;bestAngle=dock.angle();}
            if(turning){
                if(v.length()>.12)return original;
                if(dock.range()>22 || t.tip().distance(anchor)>.15){stop("Cible déplacée pendant la rotation.");return original;}
                if(dock.angle()>1.0){
                    if(dock.angle()<bestAngle-.3){rotationTicks=0;bestAngle=dock.angle();}
                    if(++rotationTicks>100){stop("Rotation bloquée • vérifie les gyroscopes et le dégagement.");return original;}
                    if(ship.getAngularVelocity().length()>.35)return original;
                    return rotate(Flight.turn(dock.own.normal(),t.normal()));
                }
                if(ship.getAngularVelocity().length()>.025)return original;
                if(!dock.front()){stop("Vaisseau derrière le port • place-toi du côté ouvert.");return original;}
                turning=false;
                if(paired && Arms.valid()){
                    Arms.choose(Flight.axialGap(dock.delta(),t.normal()));
                    travel=Arms.distance()-.1;
                    say("Course retenue par piston "+fmt(travel/2)+" m");
                }
                if(automatic){
                    planned=calculate(dock,localArm,remoteArm,initialOwn,initialOther);
                    travel=planned.stroke();
                }
                say("Rotation terminée • centrage");
            }
            if(!Flight.inRange(dock.range())){stop("Hors de portée (15 blocs).");return original;}
            if(paired){
                if(!Arms.valid()){stop("Commande piston indisponible.");return original;}
                double prior=Arms.distance();
                var d=dock.delta();var normal=t.normal();double gap=-d.dot(normal);
                double lateral=d.fma(gap,normal).length();
                double advance=t.tip().sub(anchor).dot(normal);
                if(advance>.025 && advance<=Arms.selected.length()+.10 &&
                    Flight.ready(dock.angle(),lateral,gap+advance,prior,v.length()) && ship.getAngularVelocity().length()<.025){
                    Arms.fire();waiting=1;return original;
                }
            }
            if(travel<=0 && (t.moving() || t.tip().distance(anchor)>.15)){stop("La cible s’est déplacée.");return original;}
            if(Flight.braking(v.length(),brakeTicks>0)){
                steady=0;
                if(++brakeTicks==1 && v.length()>1.5)say("Freinage • reprise automatique à basse vitesse.");
                if(brakeTicks>100)stop("Freinage insuffisant • reprends les commandes.");
                return original;
            }
            brakeTicks=0;
            if(travel>0){
                if(automatic && localArm && Double.isFinite(initialOwn)){
                    double current=reading(dock.own);
                    if(Double.isFinite(current) && Math.abs(current-initialOwn)>.08){
                        stop("Le piston piloté a bougé • relance après stabilisation.");return original;
                    }
                }
                var n=t.normal();
                var shift=t.tip().sub(anchor);
                if(!Flight.withinCorridor(shift,n,travel)){stop("Piston hors de l’axe prévu.");return original;}
                var toAnchor=anchor.sub(dock.own.tip(),new Vector3d());
                var correction=Flight.staging(toAnchor,n,travel);
                double lateral=Flight.lateral(toAnchor,n);
                boolean positioned=Flight.positioned(dock.angle(),lateral,-toAnchor.dot(n),travel+.10);
                if(shift.dot(n)>.08 && !positioned){
                    stop("Extension trop tôt • réduis la zone du capteur.");return original;
                }
                if(positioned){
                    if(paired?Arms.aligned(dock):v.length()<.10)steady++;else steady=0;
                    if(paired && steady>=20){Arms.fire();waiting=1;return original;}
                    if(paired)return original;
                    if(steady>=5){
                        if(automatic){
                            double a=reading(dock.own),b=reading(t);
                            planned=calculate(dock,localArm,remoteArm,a,b);
                            report(planned,a,b,localArm,remoteArm);
                        }
                        say("En position • déploie les pistons selon les valeurs indiquées.");
                        waiting=1;
                    }
                    return original;
                }
                steady=0;
                if(ticks%100==0){
                    if(Math.abs(lastGap-correction.length())<.015 && v.length()<.04){
                        stop("Positionnement bloqué • vérifie la propulsion.");return original;
                    }
                    lastGap=correction.length();
                }
                double allowance=Math.max(.04,.31-travel*Math.sin(Math.toRadians(dock.angle())));
                e=Flight.center(correction,n,allowance);
            }else{
            var delta=dock.delta();
            if(delta.length()<=Flight.AIM){
                if(Flight.settle(delta.length(),++captureWait)){
                    if(captureWait>45)stop("À portée • verrouillage non confirmé. Vérifie les connecteurs.");
                    return original;
                }
            }else if(delta.length()>.45)captureWait=0;
            if(ticks%100==0){
                if(Math.abs(lastGap-delta.length())<.015 && v.length()<.04){
                    stop("Aucun mouvement détecté • vérifie la poussée latérale et les obstacles. "+offsets(delta));return original;
                }
                lastGap=delta.length();
            }
            if(delta.dot(t.normal())>.1){stop("Approche par l’arrière.");return original;}
            e=Flight.center(delta,t.normal(),captureWait>10?.08:.30);
            }
        }else{
            if(goal.distance(pose.position())<.5 && v.length()<.25){stop("Destination atteinte");return original;}
            e=Route.fly(ship,goal,++ticks);
            if(ship==null)return original;
        }
        var thrust=dock==null?e:Flight.guide(e,v,Flight.dockCap(e.length())).mul(.65);
        var a=pose.worldDirToLocal(thrust,new Vector3d());
        var seat=ClientSeat.commanded();
        var state=ship.getStorage().getBlockState(seat.pos());
        var orientation=SeatFrame.orientation(state);
        var f=axis(orientation.north()); var u=axis(orientation.up()); var r=new Vector3d(f).cross(u);
        double right=a.dot(r),up=a.dot(u),forward=a.dot(f);
        double scale=Math.max(1,Math.max(Math.abs(right),Math.max(Math.abs(up),Math.abs(forward))));
        return new PilotInput((float)(right/scale),(float)(up/scale),(float)(forward/scale),0,0,0);
    }
}