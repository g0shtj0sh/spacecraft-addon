package fr.astral;
import com.spacecraft.client.logic.ClientToolbar;
import com.spacecraft.client.ship.ClientSeat;
import com.spacecraft.logic.*;
import com.spacecraft.network.payload.SeatToolbarPayload;
import com.spacecraft.ship.ShipEntity;
import net.minecraft.client.Minecraft;
import java.util.StringJoiner;
final class Arms {
    record Preset(int bar,int index,ActionSlot action,double length){}
    static Preset get(int slot){
        var toolbar=ClientToolbar.toolbar();var seat=ClientSeat.commanded();
        if(toolbar==null || seat==null || toolbar.vehicleId()!=seat.vehicleId()
            || !toolbar.seat().equals(seat.pos()) || slot<0 || slot>8)return null;
        var bar=toolbar.bar(ClientToolbar.bar());
        if(bar==null)return null;
        var button=bar.slot(slot);
        if(button==null || button.has(SeatToolbarPayload.MISSING))return null;
        var action=button.action().orElse(null);
        if(action==null || !action.actionId().equals("set_target")
            || !(action.target() instanceof ActionTarget.BlockRef)
            || !(action.arg() instanceof ActionArg.Num num)
            || !validLength(num.value()))return null;
        return new Preset(ClientToolbar.bar(),slot,action,num.value());
    }
    static String problem(){
        if(ClientSeat.commanded()==null || Helm.cockpit()==null)return "Prends les commandes du vaisseau depuis le cockpit.";
        if(ClientToolbar.toolbar()==null)return "Barre du siège indisponible. Ouvre Terminal de grille → Barre d’outils, puis réessaie.";
        return null;
    }
    static String explain(SeatToolbarPayload.Slot b){
        if(b==null || b.action().isEmpty())return "vide";
        if(b.has(SeatToolbarPayload.MISSING))return "bloc introuvable • réattribue le piston";
        var a=b.action().get();
        if(!"set_target".equals(a.actionId()))return "action « "+a.actionId()+" » • choisis Régler la cible";
        if(!(a.target() instanceof ActionTarget.BlockRef))return "choisis un seul piston, hors groupe";
        if(!(a.arg() instanceof ActionArg.Num num))return "valeur numérique absente";
        return Helm.fmt(num.value())+" m"+(validLength(num.value())?" • action compatible":" • hors plage 0,25 à "+Helm.fmt(Math.min(5,Helm.limit()))+" m");
    }
    static boolean validLength(double x){return x>=.25 && x<=Math.min(5,Helm.limit());}
    static void describe(){
        String issue=problem();
        if(issue!=null){Helm.say(issue);return;}
        var toolbar=ClientToolbar.toolbar();
        int id=ClientToolbar.bar();
        var active=toolbar.bar(id);
        Helm.say("0.1.11 • barre du cockpit "+(id+1)+" • le numéro de case va de 1 à 9");
        StringJoiner empty=new StringJoiner(", ");
        for(int i=0;i<9;i++){
            var b=active.slot(i);
            if(b==null || b.action().isEmpty())empty.add(""+(i+1));
            else Helm.say("Case "+(i+1)+" • "+explain(b));
        }
        if(empty.length()>0)Helm.say("Cases vides • "+empty);
        for(var bar:toolbar.bars()){
            if(bar.index()==id)continue;
            for(int i=0;i<9;i++){
                var b=bar.slot(i);
                if(b!=null && b.action().isPresent() && b.action().get().actionId().equals("set_target")){
                    Helm.say("Ctrl + "+(bar.index()+1)+" • case "+(i+1)+" • "+explain(b));
                    break;
                }
            }
        }
    }
    static int unique(){
        int slot=-1;
        for(int i=0;i<9;i++){
            var p=get(i);
            if(p==null)continue;
            if(slot>=0 && !get(slot).action.target().equals(p.action.target()))return -2;
            if(slot<0)slot=i;
        }
        return slot;
    }
    static ShipEntity owner;
    static Preset selected;
    static boolean mother;
    static int stable,timeout;
    static Helm.Pair watch;
    static void clear(){owner=null;selected=null;mother=false;stable=timeout=0;watch=null;}
    static void configure(boolean base,int slot){
        if(Helm.ship!=null)Helm.stop("Guidage interrompu.");
        clear();
        var h=Helm.cockpit();
        String issue=problem();
        if(issue!=null){Helm.say(issue);return;}
        if(slot<0)slot=unique();
        if(slot<0){
            Helm.say(slot==-2?"Plusieurs blocs compatibles • précise le numéro de case.":"Aucune action compatible sur la barre active. Ajoute Régler la cible au piston.");
            describe();return;
        }
        var p=get(slot);
        if(p==null){
            Helm.say("Case "+(slot+1)+" • "+explain(ClientToolbar.toolbar().bar(ClientToolbar.bar()).slot(slot)));
            int candidate=unique();
            if(candidate>=0)Helm.say("Case compatible • /astral "+(base?"mere ":"fille ")+(candidate+1));
            else describe();
            return;
        }
        Helm.say("Barre "+(p.bar+1)+" • case "+(slot+1)+" sélectionnée.");
        owner=h;selected=p;mother=base;
        Helm.say((base?"Mère • veille active 5 min":"Fille • appuie sur J")+" • piston rentré requis • cible "+Helm.fmt(p.length)+" m");
    }
    static boolean valid(){
        return selected!=null && Helm.cockpit()==owner && selected.equals(get(selected.index));
    }
    static double distance(){return 2*selected.length+.10;}
    // Other positions on this same bar may contain alternate targets for the same piston.
    static void choose(double gap){
        if(!valid())return;
        Preset best=selected;
        for(int i=0;i<9;i++){
            var p=get(i);
            if(p==null || !p.action.target().equals(selected.action.target()))continue;
            double length=Flight.choose(gap,new double[]{best.length,p.length});
            if(length==p.length && length!=best.length)best=p;
        }
        selected=best;
    }
    static boolean aligned(Helm.Pair p){
        var gap=p.delta();var n=p.target().normal();
        double axial=-gap.dot(n);
        return p.front() && p.own().valid() && p.target().valid() &&
          Flight.ready(p.angle(),gap.fma(axial,n).length(),axial,distance(),owner.getVelocity().length())
          && owner.getAngularVelocity().length()<.025 && !p.target().moving();
    }
    static void fire(){
        if(!valid()){Helm.say("Barre modifiée • extension annulée.");clear();return;}
        int slot=selected.index;
        clear();
        ClientToolbar.trigger(slot);
        Helm.say("Action piston envoyée • case "+(slot+1)+" • vérifie le verrouillage.");
    }
    static void tick(Minecraft mc){
        if(selected==null)return;
        if(mc.level==null || !valid() || ++timeout>6000){clear();Helm.say("Commande piston désarmée.");return;}
        if(!mother)return;
        if(mc.gui.screen()!=null || !mc.isWindowActive()){stable=0;return;}
        if(watch==null || timeout%40==0){
            if(timeout%5!=0)return;
            var own=new java.util.ArrayList<Helm.Port>();var others=new java.util.ArrayList<Helm.Port>();
            Helm.scan(owner,own,others,false);
            Helm.Pair found=null;
            for(var o:own)for(var t:others){
                var pair=new Helm.Pair(o,t);
                if(!Flight.inRange(pair.range()) || pair.angle()>1.3)continue;
                choose(Flight.axialGap(pair.delta(),t.normal()));
                if(!aligned(pair))continue;
                if(found!=null){clear();Helm.say("Plusieurs cibles • veille annulée.");return;}
                found=pair;
            }
            if(found!=null)choose(Flight.axialGap(found.delta(),found.target().normal()));
            if(!java.util.Objects.equals(watch,found))stable=0;
            watch=found;
        }
        if(watch!=null && aligned(watch)){
            if(++stable>=5)fire();
        }else {watch=null;stable=0;}
    }
}
