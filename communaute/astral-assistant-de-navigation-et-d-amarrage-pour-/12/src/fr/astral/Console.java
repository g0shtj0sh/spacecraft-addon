package fr.astral;
import com.spacecraft.client.logic.LogicButton;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.logic.ClientToolbar;
import com.spacecraft.content.block.ship.ConnectorBlock;
import com.spacecraft.ship.ShipEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import org.joml.Vector3d;
import java.util.*;
final class Console extends Screen {
    static final Identifier IMAGE=Identifier.fromNamespaceAndPath("astral","cockpit");
    static final int[] COLORS={0xff42c8fa,0xff51e98a,0xffffa23b,0xffffdf54,0xffbc8bff,0xffff75bc,0xffff5b59,0xffdadfe7};
    static final int GOLD=0xffffb413,TEXT=0xffe6edf2,MUTED=0xffa4afb9;
    static int tint=0;
    static boolean spin=true;
    static double zoom=1;
    static String[] coords={"","",""};
    final ShipEntity pilot;
    final Holo model=new Holo();
    DynamicTexture image;
    int x,y,w,left,right,rw,page,slot=-1;
    long frame;
    double angle=.68;
    boolean drag;
    EditBox[] fields;
    String info="";
    final List<Helm.Pair> options=new ArrayList<>();
    int offset=0,chosen=-1;
    String noTarget="";
    record Mark(Helm.Port port,Holo.Cell at){}
    record Hit(int number,int u,int v,int half){}
    final List<Mark> marks=new ArrayList<>();
    final List<Hit> hits=new ArrayList<>();
    List<Release.Key> keys=List.of();
    int portIndex=-1,portPage=0,keyPage=0;
    Release.Key pending;
    int pendingIndex=-1;
    double cx,cy,cz;
    void collect(){
        hits.clear();marks.clear();model.points.clear();model.radius=1;
        var own=new ArrayList<Helm.Port>();var others=new ArrayList<Helm.Port>();
        Helm.scan(pilot,own,others,false);
        own.sort(Comparator.comparingInt((Helm.Port p)->p.hull()==pilot?0:1)
            .thenComparingInt(p->p.hull().getId()).thenComparingLong(p->p.pos().asLong()));
        var grids=new LinkedHashSet<ShipEntity>();grids.add(pilot);
        for(var p:own)grids.add(p.hull());
        var pose=pilot.getTransform();
        int stride=Math.max(1,(grids.stream().mapToInt(g->g.getStorage().blockCount()).sum()+11999)/12000);
        int[] index={0};
        for(var g:grids){
            var transform=g.getTransform();
            g.getStorage().forEachBlock((i,j,k,state)->{
                if(state.isAir() || (!(state.getBlock() instanceof ConnectorBlock) && index[0]++%stride!=0))return;
                var r=pose.worldToLocal(transform.localToWorld(i+.5,j+.5,k+.5,new Vector3d()),new Vector3d());
                model.add(r.x-cx,r.y-cy,r.z-cz,state.getBlock() instanceof ConnectorBlock);
            });
        }
        for(var p:own){
            var r=pose.worldToLocal(p.center(),new Vector3d());
            marks.add(new Mark(p,new Holo.Cell(r.x-cx,r.y-cy,r.z-cz,true)));
        }
        keys=Release.keys();frame=0;
    }
    int number(Release.Key key){
        if(key.id()==0)return -1;
        int result=-1;
        for(int i=0;i<marks.size();i++)if(Release.id(marks.get(i).port)==key.id()){
            if(result!=-1)return -1;
            result=i;
        }
        return result;
    }
    void selectPort(int i){
        portIndex=i;portPage=i<0?0:i/4*4;pending=null;pendingIndex=-1;
        if(i>=0){
            spin=false;
            for(int j=0;j<keys.size();j++)if(number(keys.get(j))==i){keyPage=j/3*3;break;}
        }
        nav(3);
    }
    void markers(GuiGraphicsExtractor g,int a,int b){
        hits.clear();
        if(page!=1 && page!=3)return;
        for(int pass=0;pass<2;pass++)for(int i=0;i<marks.size();i++){
            if((i==portIndex)!=(pass==0))continue;
            var mark=marks.get(i);var pt=Holo.project(mark.at,angle,zoom,model.radius);
            int px=8+(left-a)/2+(int)Math.round(pt[0]*a/Holo.W);
            int py=43+(109-b)/2+(int)Math.round(pt[1]*b/Holo.H);
            String n=""+(i+1);int half=Math.max(6,(font.width(n)+5)/2);
            int u=0,v=0;boolean placed=false;
            for(int j=0;j<90 && !placed;j++){
                double r=9+4*Math.sqrt(j)*1.75;
                u=Math.min(left+6-half,Math.max(10+half,px+(int)(r*Math.cos(j*2.4))));
                v=Math.min(132,Math.max(62,py+(int)(r*Math.sin(j*2.4))));
                placed=true;
                for(var old:hits)if(Math.abs(u-old.u)<half+old.half+2 && Math.abs(v-old.v)<13){placed=false;break;}
            }
            if(!placed)continue;
            int color=i==portIndex?GOLD:mark.port.locked()?0xff5fe6ac:0xff85daff;
            px=Math.max(9,Math.min(left+6,px));py=Math.max(44,Math.min(150,py));
            int steps=Math.max(1,Math.max(Math.abs(px-u),Math.abs(py-v)));
            for(int j=0;j<steps;j++){
                int dx=x+px+(u-px)*j/steps,dy=y+py+(v-py)*j/steps;
                g.fill(dx,dy,dx+1,dy+1,color);
            }
            g.fill(x+px-1,y+py-1,x+px+2,y+py+2,color);
            hits.add(new Hit(i,u,v,half));
        }
        for(var h:hits){
            String n=""+(h.number+1);
            int color=h.number==portIndex?GOLD:marks.get(h.number).port.locked()?0xff5fe6ac:0xff85daff;
            g.fill(x+h.u-h.half,y+h.v-6,x+h.u+h.half,y+h.v+6,color);
            g.fill(x+h.u-h.half+1,y+h.v-5,x+h.u+h.half-1,y+h.v+5,0xff121b23);
            g.text(font,n,x+h.u-font.width(n)/2,y+h.v-4,color,false);
        }
    }
    void portControls(){
        button(right+rw-49,42,22,"<",false,()->{portPage=Math.max(0,portPage-4);nav(3);});
        button(right+rw-24,42,22,">",false,()->{if(portPage+4<marks.size())portPage+=4;nav(3);});
        int cell=rw/4;
        for(int j=0;j<4 && j+portPage<marks.size();j++){
            int i=portPage+j;
            button(right+j*cell,60,cell-2,"N° "+(i+1),i==portIndex,()->selectPort(i));
        }
        if(pending!=null){
            button(right,139,rw,"Confirmer la libération",true,()->{
                var k=pending;var port=pendingIndex<0?null:marks.get(pendingIndex).port;
                go(()->Release.send(pilot,k,port));
            });
            button(right,159,rw,"Annuler",false,()->{pending=null;nav(3);});
            return;
        }
        if(keys.size()>3)button(right+rw-44,96,44,"Suite",false,()->{keyPage=(keyPage+3>=keys.size()?0:keyPage+3);nav(3);});
        for(int j=0;j<3 && j+keyPage<keys.size();j++){
            var key=keys.get(j+keyPage);
            int id=number(key);
            String title=(id<0?"Case "+(key.slot()+1):"N° "+(id+1)+" • "+(key.slot()+1))+"  "+key.name();
            button(right,113+17*j,rw,LogicUi.trim(font,title,rw-10),id>=0 && id==portIndex,()->{
                portIndex=id;if(id>=0)portPage=id/4*4;
                pendingIndex=id;pending=key;spin=false;nav(3);
            });
        }
        button(right,177,(rw-4)/2,"Actualiser",false,()->{collect();keyPage=0;selectPort(-1);});
        button(right+(rw-4)/2+4,177,(rw-4)/2,"Amarrer",false,()->nav(1));
    }
    void portLabels(GuiGraphicsExtractor g){
        label(g,right,46,rw-50,"Ports   "+marks.size(),GOLD);
        if(portIndex>=0){
            var port=marks.get(portIndex).port;
            line(g,81,"N° "+(portIndex+1)+(port.locked()?" verrouillé":" libre")+" • "+port.pos().toShortString(),TEXT);
        }else line(g,81,"Sélectionne un port sur le plan",TEXT);
        if(pending!=null){
            line(g,99,"Libérer • case "+(pending.slot()+1)+"  "+pending.name(),GOLD);
            line(g,113,pendingIndex<0?"N° inconnu • vérifie la case":"Connecteur n° "+(pendingIndex+1),TEXT);
            line(g,126,"Aucune poussée automatique",MUTED);
        }else{
            label(g,right,99,rw-46,"Déverrouiller",GOLD);
            if(keys.isEmpty()){
                line(g,117,"Dans la barre du cockpit,",TEXT);
                line(g,130,"ajoute « Déverrouiller »",TEXT);
                line(g,143,"sur un seul connecteur.",TEXT);
            }else line(g,165,"Case seule = n° inconnu",MUTED);
        }
    }
    void refresh(){
        var own=new ArrayList<Helm.Port>();var others=new ArrayList<Helm.Port>();
        Helm.scan(pilot,own,others,false);
        options.clear();chosen=-1;offset=0;
        for(var target:others){
            Helm.Pair best=null;
            for(var port:own){
                if(portIndex>=0 && !port.equals(marks.get(portIndex).port))continue;
                var q=new Helm.Pair(port,target);
                if(q.range()>=15 || !port.valid() || !target.valid())continue;
                if(best==null || q.range()+q.angle()*.015<best.range()+best.angle()*.015)best=q;
            }
            if(best!=null)options.add(best);
        }
        options.sort(Comparator.comparingDouble(Helm.Pair::range));
        if(!options.isEmpty())chosen=0;
        noTarget=own.isEmpty()?"Pas de connecteur à bord":"Aucun port libre à moins de 15 m";
    }
    void startDock(){
        if(chosen<0)return;
        var pair=options.get(chosen);
        go(()->Helm.dockNow(false,Arms.selected==null?0:-1,pair));
    }
    Console(ShipEntity h){
        super(Component.literal("Astral • Poste de pilotage"));
        pilot=h;
        var storage=h.getStorage();
        var box=storage.bounds();
        if(box==null || storage.isEmpty())return;
        cx=(box.minX()+box.maxX()+1)*.5;cy=(box.minY()+box.maxY()+1)*.5;cz=(box.minZ()+box.maxZ()+1)*.5;
        collect();
    }
    static void open(){
        var h=Helm.cockpit();
        if(h==null){Helm.say("Prends les commandes du vaisseau pour ouvrir Astral.");return;}
        if(Helm.ship!=null)Helm.stop("Guidage interrompu à l’ouverture du panneau.");
        Minecraft.getInstance().gui.setScreen(new Console(h));
    }
    void button(int a,int b,int len,String title,boolean lit,Runnable task){
        LogicButton btn=LogicButton.button(x+a,y+b,len,15,Component.literal(title),q->task.run());
        btn.setLit(lit);addRenderableWidget(btn);
    }
    void nav(int i){save();if(i!=3)pending=null;if(i==1 && page!=1)refresh();page=i;info="";rebuildWidgets();}
    void save(){if(fields!=null)for(int i=0;i<3;i++)coords[i]=fields[i].getValue();}
    void go(Runnable action){save();onClose();if(Helm.cockpit()==pilot)action.run();}
    void flight(boolean preview){
        save();
        double[] a=new double[3];
        try{
            for(int i=0;i<3;i++){
                a[i]=Double.parseDouble(coords[i].trim().replace(',','.'));
                if(!Double.isFinite(a[i]) || Math.abs(a[i])>30000000)throw new NumberFormatException();
            }
        }catch(NumberFormatException ex){info="Vérifie les trois coordonnées.";return;}
        var goal=new Vector3d(a);
        if(preview){
            Route.preview(pilot,goal);
            info=Route.viewer==null?Route.reason:Route.previewBend?"Détour proposé":"Trajet direct libre";
            if(Route.showTrail && Route.viewer!=null)onClose();
        }else go(()->Helm.launch(pilot,goal));
    }
    @Override protected void init(){
        save();fields=null;
        w=Math.min(414,width-8);x=(width-w)/2;y=Math.max(0,(height-226)/2);
        left=(int)(w*.42);right=left+14;rw=w-right-8;
        if(image==null){
            image=new DynamicTexture("astral_hull",Holo.W,Holo.H,false);
            minecraft.getTextureManager().register(IMAGE,image);
        }
        String[] tabs={"Navigation","Amarrage","Pistons"};
        for(int i=0;i<3;i++){
            final int t=i;int size=(w-20)/3;
            button(8+(size+2)*i,21,size,tabs[i],(page==i || (page==3 && i==1)),()->nav(t));
        }
        int half=(rw-4)/2;
        if(page==0){
            fields=new EditBox[3];
            for(int i=0;i<3;i++){
                int cell=rw/3;
                fields[i]=new EditBox(font,x+right+cell*i,y+59,cell-3,15,Component.literal("XYZ".substring(i,i+1)));
                fields[i].setMaxLength(16);fields[i].setValue(coords[i]);addRenderableWidget(fields[i]);
            }
            button(right,80,half,"Aperçu",false,()->flight(true));
            button(right+half+4,80,half,"Décoller",true,()->flight(false));
            button(right,103,rw,"Particules   "+(Route.showTrail?"ON":"OFF"),Route.showTrail,()->{Route.showTrail=!Route.showTrail;nav(0);});
        }else if(page==1){
            button(right+rw-49,42,22,"<",false,()->{offset=Math.max(0,offset-3);nav(1);});
            button(right+rw-24,42,22,">",false,()->{if(offset+3<options.size())offset+=3;nav(1);});
            for(int i=0;i<3 && offset+i<options.size();i++){
                final int k=offset+i;var q=options.get(k);var t=q.target();
                String name=t.hull()==null?"Base":(t.piston()?"Piston ":"Grille ")+t.hull().getId();
                button(right,61+i*17,rw,name+"   "+Helm.fmt(q.range())+" m   "+Math.round(q.angle())+"°",chosen==k,()->{chosen=k;nav(1);});
            }
            button(right,139,half,"Actualiser",false,()->{refresh();nav(1);});
            button(right+half+4,139,half,portIndex>=0?"Tous les ports":"Pistons",false,()->{if(portIndex>=0){portIndex=-1;refresh();nav(1);}else nav(2);});
            if(chosen>=0)button(right,160,rw,Arms.mother?"Désarmer la veille":"Aligner et approcher",true,this::startDock);
            button(right,179,rw,"Libérer le vaisseau fille",false,()->{keys=Release.keys();keyPage=0;nav(3);});
        }else if(page==3){
            portControls();
        }else{
            for(int i=0;i<9;i++){
                final int k=i;int a=rw/9;
                button(right+a*i,58,a-1,Integer.toString(i+1),slot==i,()->{slot=k;nav(2);});
            }
            button(right,104,rw,"Vaisseau mère",Arms.mother,()->go(()->Arms.configure(true,slot)));
            button(right,124,rw,"Vaisseau fille",!Arms.mother && Arms.selected!=null,()->go(()->Arms.configure(false,slot)));
            button(right,144,rw,"Diagnostic de la barre",false,()->go(Arms::describe));
        }
        button(8,201,left,spin?"Rotation   ON":"Rotation   OFF",spin,()->{spin=!spin;nav(page);});
        button(right,201,half,"Arrêt",false,()->go(()->Helm.stop("Arrêt manuel")));
        button(right+half+4,201,half,"Fermer",false,this::onClose);
    }
    void label(GuiGraphicsExtractor g,int a,int b,int len,String t,int color){
        g.text(font,LogicUi.trim(font,t,len),x+a,y+b,color,false);
    }
    void line(GuiGraphicsExtractor g,int b,String t,int color){label(g,right,b,rw,t,color);}
    void updateImage(){
        long now=System.nanoTime()/100000000;
        if(now==frame)return;
        frame=now;if(spin&&!drag)angle+=.033;
        model.draw(angle,zoom,COLORS[tint]);
        var pixels=image.getPixels();
        if(pixels==null)return;
        for(int j=0;j<Holo.H;j++)for(int i=0;i<Holo.W;i++)pixels.setPixel(i,j,model.pixels[j*Holo.W+i]);
        image.upload();
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){
        super.extractBackground(g,mx,my,partial);
        LogicUi.panel(g,x,y,w,226);LogicUi.header(g,x,y,w);
        label(g,8,6,w-96,title.getString(),GOLD);
        label(g,w-81,6,76,"ASTRAL  0.1.11",MUTED);
        LogicUi.well(g,x+8,y+42,left,111);
        updateImage();
        int a=Math.min(left-2,145),b=a*3/4;
        g.blit(RenderPipelines.GUI_TEXTURED,IMAGE,x+8+(left-a)/2,y+43+(109-b)/2,0f,0f,a,b,Holo.W,Holo.H,Holo.W,Holo.H);
        label(g,12,46,left-6,pilot.getStorage().blockCount()+" blocs",COLORS[tint]);
        label(g,12,140,left-6,Helm.fmt(pilot.getVelocity().length())+" m/s",TEXT);
        markers(g,a,b);
        int xx=x+8;
        label(g,8,157,left,"Zoom  × "+Helm.fmt(zoom),MUTED);
        g.fill(xx,y+171,xx+left,y+174,0xff15191d);
        int knob=xx+3+(int)((left-6)*(zoom-.6)/1.2);
        g.fill(knob-3,y+168,knob+3,y+177,TEXT);
        for(int i=0;i<8;i++){
            int l=xx+left*i/8,r=xx+left*(i+1)/8-2;
            if(i==tint)g.fill(l-1,y+181,r+1,y+196,GOLD);
            g.fill(l+1,y+183,r-1,y+194,COLORS[i]);
        }
        if(page==0){
            for(int i=0;i<3;i++)label(g,right+rw/3*i,46,rw/3,"XYZ".substring(i,i+1),MUTED);
            line(g,125,"Position du vaisseau",MUTED);
            var p=pilot.getTransform().position();
            line(g,137,Math.round(p.x())+"   "+Math.round(p.y())+"   "+Math.round(p.z()),TEXT);
            line(g,152,info.isEmpty()?"Dernier contrôle":info,GOLD);
            line(g,164,Route.reason,TEXT);
            if(Route.viewer==pilot && Route.previewLeg!=null){
                var v=Route.previewLeg;
                line(g,178,"Δ  "+Math.round(v.x)+"   "+Math.round(v.y)+"   "+Math.round(v.z)+"  m",COLORS[tint]);
            }else line(g,178,"Horizon local  24–48 m",MUTED);
        }else if(page==1){
            label(g,right,46,rw-52,"Cibles   "+options.size(),GOLD);
            if(chosen<0)line(g,77,portIndex>=0 && marks.get(portIndex).port.locked()?"Port verrouillé • libération en bas":noTarget,TEXT);
            else{
                var q=options.get(chosen);
                line(g,114,(portIndex>=0?"N° "+(portIndex+1)+" → ":"Cible  ")+q.target().pos().toShortString(),MUTED);
                line(g,126,Helm.fmt(q.range())+" m   •   "+Helm.fmt(q.angle())+"°",COLORS[tint]);
            }
        }else if(page==3){
            portLabels(g);
        }else{
            line(g,45,"Case du cockpit",GOLD);
            var bar=ClientToolbar.toolbar();
            String desc=slot<0?"Sélection automatique":bar==null?"Barre indisponible":Arms.explain(bar.bar(ClientToolbar.bar()).slot(slot));
            line(g,80,desc,slot<0 || Arms.get(slot)!=null?TEXT:GOLD);
            line(g,91,"Action   Régler la cible",MUTED);
            line(g,166,"Un pilote par cockpit",MUTED);
            line(g,180,"Pistons rentrés au départ",MUTED);
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice){
        int u=(int)e.x()-x-8,v=(int)e.y()-y;
        if(e.button()==0 && (page==1 || page==3))for(var hit:hits){
            if(Math.abs(u+8-hit.u)<=hit.half && Math.abs(v-hit.v)<=6){selectPort(hit.number);return true;}
        }
        if(e.button()==0 && u>=0 && u<left){
            if(v>=181 && v<=196){tint=Math.min(7,u*8/left);frame=0;return true;}
            if(v>=166 && v<=179){zoom=.6+1.2*u/left;frame=0;return true;}
            if(v>=42 && v<=153){drag=true;return true;}
        }
        return super.mouseClicked(e,twice);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(drag){angle+=dx*.025;frame=0;return true;}
        return super.mouseDragged(e,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){drag=false;return super.mouseReleased(e);}
    @Override public void tick(){if(Helm.cockpit()!=pilot || pilot.isRemoved())onClose();}
    @Override public void removed(){save();if(image!=null){minecraft.getTextureManager().release(IMAGE);image=null;}super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
