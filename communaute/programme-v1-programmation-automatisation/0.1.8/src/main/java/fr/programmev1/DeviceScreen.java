package fr.programmev1;
import java.util.*;
import static fr.programmev1.Reflect.*;

final class DeviceScreen extends PanelScreen {
    private final Object server,pos;private final UUID uuid;
    private ProgrammeV1.DeviceView view;
    private boolean pending,details;private int poll,scroll,maxScroll;
    DeviceScreen(Object client,Object server,UUID uuid,Object pos){
        super(client,"Scanner de dégâts");this.server=server;this.uuid=uuid;this.pos=pos;
    }
    @Override protected void init(){super.init();if(view==null&&!pending)request("view",0);}
    @Override public void tick(){if(++poll>=20){poll=0;if(!pending&&!closed)request("view",0);}}
    private void request(String action,int value){
        if(closed||pending||failed)return;pending=true;
        try{call(server,"execute",(Runnable)()->{
            ProgrammeV1.DeviceView received;
            try{received=ProgrammeV1.deviceAction(server,uuid,pos,action,value);}
            catch(RuntimeException e){MarketClient.report("Diagnostic",e);received=new ProgrammeV1.DeviceView(false,5,"ERREUR — voir latest.log","—","—","Non lié",List.of(),List.of());}
            final ProgrammeV1.DeviceView next=received;
            call(client,"execute",(Runnable)()->{
                if(closed||failed)return;pending=false;
                boolean changed=!Objects.equals(view,next);view=next;
                if(changed||!action.equals("view"))redraw();
            });
        });}catch(RuntimeException|LinkageError e){error(e);}
    }
    @Override void layout(){
        String title="SCANNER DE DÉGÂTS";
        int pw=Math.min(width-8,374),ph=Math.min(height-8,244),px=(width-pw)/2,py=(height-ph)/2,bt=py+ph;
        frame(px,py,pw,ph,title);
        int x=px+8,w=pw-16,y=py+34;
        if(view==null){label("Connexion à l'appareil…",x,y,MUTED);return;}
        boolean wide=pw>=350;
        int statusColor=view.status().contains("CRITIQUE")||view.status().contains("ERREUR")?BAD:
            view.status().equals("NORMAL")?GOOD:WARN;
        rect(x,y,w,29,PANEL);rect(x,y,3,29,statusColor);
        label(fit(view.status(),w-14),x+8,y+5,statusColor);
        label(fit((view.running()?"SURVEILLANCE ACTIVE":"SURVEILLANCE ARRÊTÉE")+"  |  "+view.lastScan(),w-14),x+8,y+16,MUTED);
        y+=34;
        int buttonW=Math.min(110,(w-8)/3);
        button(view.running()?"Arrêter":"Activer",x,y,buttonW,19,view.running()?WARN:ACCENT,true,()->request(view.running()?"stop":"start",0));
        button("Actualiser",x+buttonW+4,y,buttonW,19,()->request("scan",0));
        {
            int posX=x+2*(buttonW+4),remain=w-2*(buttonW+4);
            if(remain>=75){
                button("−",posX,y,18,19,()->request("radius",Math.max(1,view.radius()-1)));
                button("+",x+w-18,y,18,19,()->request("radius",Math.min(8,view.radius()+1)));
                label(view.radius()+" blocs",posX+21,y+6,ACCENT);
                y+=23;
            }else{
                y+=23;label("Rayon : "+view.radius()+" blocs",x,y+5,ACCENT);
                button("−",x+115,y,24,18,()->request("radius",Math.max(1,view.radius()-1)));
                button("+",x+143,y,24,18,()->request("radius",Math.min(8,view.radius()+1)));y+=23;
            }
        }
        label(fit("Position : "+view.location()+"  |  "+view.anchor(),w),x,y,MUTED);y+=12;
        {
            int bw=Math.max(54,(w-5)/2);
            button("Rapport",x,y,bw,18,ACCENT,!details,()->{details=false;scroll=0;redraw();});
            button("Dégâts ("+view.damages().size()+")",x+bw+5,y,w-bw-5,18,ACCENT,details,()->{details=true;scroll=0;redraw();});
            y+=20;
        }
        int bottom=bt-23;
        if(!details){
            List<ProgrammeV1.Metric> metrics=view.metrics();
            int cols=wide?3:2,cellW=(w-(cols-1)*4)/cols;
            int cellH=wide?30:23;
            int totalRows=(metrics.size()+cols-1)/cols;
            int capacity=Math.max(1,(bottom-y)/cellH);
            maxScroll=Math.max(0,totalRows-capacity);scroll=Math.min(scroll,maxScroll);
            for(int i=scroll*cols;i<metrics.size();i++){
                int local=i-scroll*cols,cx=x+(local%cols)*(cellW+4),cy=y+(local/cols)*cellH;
                if(cy+cellH>bottom)break;
                var m=metrics.get(i);rect(cx,cy,cellW,cellH-3,PANEL);
                if(wide){label(fit(m.label(),cellW-8),cx+4,cy+4,MUTED);label(fit(m.value(),cellW-8),cx+4,cy+15,TEXT);}
                else label(fit(m.label()+": "+m.value(),cellW-8),cx+4,cy+6,TEXT);
            }
            if(metrics.isEmpty()){
                String help="Aucun rapport. Vérifie la zone et actualise.";
                for(String line:wrap(help,w)){if(y>bottom-10)break;label(line,x,y,MUTED);y+=11;}
            }
        }else{
            List<String> lines=view.damages();int capacity=Math.max(1,(bottom-y)/28);
            maxScroll=Math.max(0,lines.size()-capacity);scroll=Math.min(scroll,maxScroll);
            if(lines.isEmpty()&&y<bottom-10)label(view.metrics().isEmpty()?"Lance un scan.":"Aucune anomalie mesurée.",x,y,MUTED);
            for(int i=scroll;i<lines.size()&&y+26<=bottom;i++){
                String line=lines.get(i);String[] parts=line.split(java.util.regex.Pattern.quote(" | "),2);
                rect(x,y,w,25,PANEL);label(fit(parts[0],w-10),x+5,y+4,line.startsWith("!")?BAD:WARN);
                if(parts.length>1)label(fit(parts[1],w-10),x+5,y+15,MUTED);y+=28;
            }
        }
        if(maxScroll>0){
            button("▲",x,bt-21,24,17,()->{scroll=Math.max(0,scroll-1);redraw();});
            label((scroll+1)+" / "+(maxScroll+1),x+30,bt-16,MUTED);
            button("▼",x+88,bt-21,24,17,()->{scroll=Math.min(maxScroll,scroll+1);redraw();});
        }
    }
    @Override public boolean mouseScrolled(double x,double y,double sx,double sy){
        if(sy==0)return false;scroll=Math.max(0,Math.min(maxScroll,scroll+(sy<0?1:-1)));redraw();return true;
    }
}
