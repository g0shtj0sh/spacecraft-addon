package fr.programmev1;

import fr.programmev1.core.SoloMarket.NativeForm;
import fr.programmev1.core.SoloMarket.NativeField;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import java.util.*;
import static fr.programmev1.Reflect.*;

/** Client-only form inside the editor's existing CodeEditor bounds. No private source is received. */
public final class NativeParameters {
    private static final String MC=MarketClient.MC,EDITOR_WIDGET="com.spacecraft.client.logic.CodeEditor";
    private static final String SCREENS="net.fabricmc.fabric.api.client.screen.v1.Screens";
    private static final Map<Object,State> STATES=new IdentityHashMap<>();
    private static final int ROWS=4, EXCERPT_ROWS=7;
    private static final int TEXT=0xffdddddd, MUTED=0xffa8afb5, GOLD=0xffebb44d,
        GREEN=0xff91d395, RED=0xffff8989, BG=0xff202428, ROW=0xff252b30;
    private NativeParameters(){}
    private static class State {
        final Object client,screen,server;final UUID owner;final int container;
        NativeForm form; final Map<String,String> proposed=new LinkedHashMap<>();
        final List<Object> controls=new ArrayList<>();final Map<String,Object> fields=new LinkedHashMap<>();
        Object code;Font font;int x,y,w,h, page,excerptPage;
        boolean active,pending,excerpts,failed; String message="";int messageColor=MUTED;
        State(Object client,Object screen,Object server,UUID owner,int container){
            this.client=client;this.screen=screen;this.server=server;this.owner=owner;this.container=container;
        }
        void capture(){fields.forEach((name,widget)->proposed.put(name,(String)call(widget,"getValue")));}
        boolean dirty(){capture();return form!=null&&!form.values().equals(proposed);}
        void msg(String text,int color){message=text;messageColor=color;}
    }
    @SuppressWarnings("unchecked")
    private static List<Object> widgets(Object screen){return (List<Object>)stat(SCREENS,"getWidgets",screen);}
    static void attach(Object client,Object screen){
        try{
            Object server=call(client,"getSingleplayerServer"),player=MarketClient.instanceField(client,"player");
            if(server==null||player==null)return;
            State previous=STATES.remove(screen);
            Map<String,String> draft=Map.of(),baseline=Map.of();int page=0;
            if(previous!=null&&previous.form!=null){previous.capture();draft=new LinkedHashMap<>(previous.proposed);baseline=previous.form.values();page=previous.page;}
            var keptDraft=draft;var keptBaseline=baseline;int keptPage=page;
            State s=new State(client,screen,server,(UUID)call(player,"getUUID"),integer(screen,"sourceContainerId"));
            STATES.put(screen,s);
            call(server,"execute",(Runnable)()->{
                NativeForm form=null;
                try{form=SoloMarketCommands.editorForm(s.server,s.owner,s.container);}
                catch(RuntimeException e){MarketClient.report("Lecture paramètres natifs",e);}
                final NativeForm response=form;
                call(client,"execute",(Runnable)()->{
                    if(STATES.get(screen)!=s||MarketClient.current(client)!=screen)return;
                    if(response==null){STATES.remove(screen);return;}
                    s.form=response;s.proposed.putAll(response.values());
                    if(response.values().equals(keptBaseline)&&keptDraft.keySet().equals(response.values().keySet()))s.proposed.putAll(keptDraft);
                    s.page=keptPage;
                });
            });
        }catch(RuntimeException|LinkageError failure){MarketClient.report("Préparation paramètres natifs",failure);}
    }
    private static void flag(Object widget,String name,boolean value){
        try{widget.getClass().getField(name).setBoolean(widget,value);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("Champ widget "+name,e);}
    }
    private static Font editorFont(State s){
        try{return (Font)MarketClient.instanceField(s.client,"font");}
        catch(RuntimeException missing){
            // The inspected editor ABI also uses its inherited Screen.font. Some mappings expose it
            // only on Screen, not on the Minecraft client object.
            for(Class<?> c=s.screen.getClass();c!=null;c=c.getSuperclass()){
                try{var f=c.getDeclaredField("font");if(f.trySetAccessible())return (Font)f.get(s.screen);}
                catch(NoSuchFieldException ignored){}
                catch(ReflectiveOperationException e){throw new IllegalStateException("Police de l’éditeur indisponible",e);}
            }
            throw missing;
        }
    }
    private static void activate(State s){
        var list=widgets(s.screen);
        s.code=list.stream().filter(w->is(w,EDITOR_WIDGET)).findFirst().orElseThrow(()->new IllegalStateException("Zone de code non trouvée"));
        s.x=integer(s.code,"getX");s.y=integer(s.code,"getY");s.w=integer(s.code,"getWidth");s.h=integer(s.code,"getHeight");
        s.font=editorFont(s);
        if(s.w<160||s.h<100)throw new IllegalStateException("Zone de code trop petite");
        flag(s.code,"visible",false);flag(s.code,"active",false);call(s.code,"setFocused",false);
        try{call(s.screen,"clearFocus");}catch(RuntimeException ignored){}
        s.active=true;build(s);
        System.out.println("[programme_v1] Paramètres natifs intégrés dans la zone de code.");
    }
    private static String fit(State s,String text,int max){
        if(s.font.width(text)<=max)return text;
        int n=text.length();while(n>0&&s.font.width(text.substring(0,n)+"…")>max)n--;
        return text.substring(0,n)+"…";
    }
    private static void add(State s,Object widget){s.controls.add(widget);widgets(s.screen).add(widget);}
    private static void removeControls(State s){
        if(s.controls.isEmpty())return;
        try{call(s.screen,"clearFocus");}catch(RuntimeException ignored){}
        widgets(s.screen).removeAll(s.controls);s.controls.clear();s.fields.clear();
    }
    private static List<String> excerptLines(State s){
        var result=new ArrayList<String>();
        for(String line:s.form.excerpts()){
            String rest=line;
            while(s.font.width(rest)>s.w-12&&rest.length()>1){
                int n=rest.length();while(n>1&&s.font.width(rest.substring(0,n))>s.w-12)n--;
                result.add(rest.substring(0,n));rest=rest.substring(n);
            }
            result.add(rest);
        }
        return result;
    }
    private static int pages(State s){return Math.max(1,(s.form.fields().size()+ROWS-1)/ROWS);}
    private static int excerptPages(State s){return Math.max(1,(excerptLines(s).size()+EXCERPT_ROWS-1)/EXCERPT_ROWS);}
    private static void move(State s,int delta){
        if(s.pending)return;s.capture();
        if(s.excerpts)s.excerptPage=Math.clamp(s.excerptPage+delta,0,excerptPages(s)-1);
        else s.page=Math.clamp(s.page+delta,0,pages(s)-1);
        build(s);
    }
    private static void toggleExcerpts(State s){
        if(s.pending)return;s.capture();s.excerpts=!s.excerpts;s.excerptPage=0;build(s);
    }
    private static String cycleLabel(NativeField f,String value){
        return f.kind().equals("BOOL")?(value.equals("true")?"Activé":"Désactivé"):value+"  ›";
    }
    private static void build(State s){
        removeControls(s);
        int right=s.x+s.w, bottom=s.y+s.h, fieldW=Math.min(116,s.w/2-5), fx=right-fieldW-5;
        s.page=Math.clamp(s.page,0,pages(s)-1);
        if(!s.excerpts){
            List<NativeField> list=s.form.fields();
            for(int i=s.page*ROWS;i<Math.min(list.size(),(s.page+1)*ROWS);i++){
                NativeField f=list.get(i);int y=s.y+16+(i%ROWS)*18;String value=s.proposed.get(f.name());
                if(f.kind().equals("BOOL")||f.kind().equals("ENUM")){
                    final Object[] self=new Object[1];
                    Object b=MarketClient.button(cycleLabel(f,value),fx,y,fieldW,15,()->{
                        if(s.pending)return;
                        String now=s.proposed.get(f.name());
                        String next=f.kind().equals("BOOL")?String.valueOf(!Boolean.parseBoolean(now)):
                            f.options().get((f.options().indexOf(now)+1)%f.options().size());
                        s.proposed.put(f.name(),next);s.msg("",MUTED);
                        call(self[0],"setMessage",PanelScreen.component(cycleLabel(f,next)));
                    });
                    self[0]=b;add(s,b);
                }else {
                    Object box=construct(MC+"client.gui.components.EditBox",s.font,fx,y,fieldW,15,PanelScreen.component(f.name()));
                    call(box,"setMaxLength",f.kind().equals("TEXT")?f.max():9);
                    call(box,"setValue",value);s.fields.put(f.name(),box);add(s,box);
                }
            }
        }
        int end=right-5, navY=bottom-17, count=s.excerpts?excerptPages(s):pages(s);
        if(!s.form.excerpts().isEmpty()){
            int bw=48;end-=bw;add(s,MarketClient.button(s.excerpts?"Param.":"Extraits",end,navY,bw,14,()->toggleExcerpts(s)));end-=3;
        }
        if(count>1){
            end-=20;add(s,MarketClient.button("›",end,navY,20,14,()->move(s,1)));
            end-=23;add(s,MarketClient.button("‹",end,navY,20,14,()->move(s,-1)));
        }
    }
    private static void draw(State s,GuiGraphicsExtractor g){
        int right=s.x+s.w,bottom=s.y+s.h;
        // Only the former editor area is painted. The native toolbar, output and sidebar remain untouched.
        g.fill(s.x,s.y,right,bottom,BG);
        g.text(s.font,fit(s,s.form.title()+" · "+(s.excerpts?"Extraits publics":"Paramètres"),s.w-10),s.x+5,s.y+4,GOLD,false);
        if(s.excerpts){
            List<String> lines=excerptLines(s);
            for(int i=s.excerptPage*EXCERPT_ROWS;i<Math.min(lines.size(),(s.excerptPage+1)*EXCERPT_ROWS);i++)
                g.text(s.font,lines.get(i),s.x+5,s.y+16+(i%EXCERPT_ROWS)*10,TEXT,false);
        }else{
            List<NativeField> list=s.form.fields();
            if(list.isEmpty())g.text(s.font,"Aucun paramètre modifiable.",s.x+5,s.y+22,MUTED,false);
            int fieldW=Math.min(116,s.w/2-5);
            for(int i=s.page*ROWS;i<Math.min(list.size(),(s.page+1)*ROWS);i++){
                NativeField f=list.get(i);int y=s.y+16+(i%ROWS)*18;
                g.fill(s.x+3,y,right-3,y+15,ROW);
                String label=f.name()+(f.kind().equals("INT")?" ("+f.constraint()+")":"");
                g.text(s.font,fit(s,label,s.w-fieldW-15),s.x+6,y+4,TEXT,false);
            }
        }
        boolean dirty=s.dirty();
        int count=s.excerpts?excerptPages(s):pages(s);
        String page=count>1?((s.excerpts?s.excerptPage:s.page)+1)+"/"+count+" · ":"";
        String status=s.pending?"Validation…":dirty&&s.messageColor!=RED&&!s.message.equals("Paramètres valides")?"Modifié · Enregistrer":!s.message.isEmpty()?s.message:dirty?"Modifié · Enregistrer":"Code privé";
        int color=s.pending?GOLD:!s.message.isEmpty()?s.messageColor:dirty?GOLD:MUTED;
        int max=s.w-14-(s.form.excerpts().isEmpty()?0:51)-(count>1?46:0);
        g.text(s.font,fit(s,page+status,max),s.x+5,bottom-12,color,false);
    }
    public static void render(Object screen,GuiGraphicsExtractor graphics){
        State s=STATES.get(screen);if(s==null||s.form==null||s.failed)return;
        try{
            // Activation only after the actual render hook is reached: no invisible editor if the mixin fails to apply.
            if(!s.active)activate(s);
            draw(s,graphics);
        }catch(RuntimeException|LinkageError failure){
            MarketClient.report("Interface paramètres natifs",failure);s.failed=true;restore(s);
        }
    }
    private static void restore(State s){
        try{removeControls(s);if(s.code!=null){flag(s.code,"visible",true);flag(s.code,"active",true);}}catch(RuntimeException ignored){}
        s.active=false;
    }
    public static void detach(Object screen){State s=STATES.remove(screen);if(s!=null)restore(s);}
    private static State state(Object screen){State s=STATES.get(screen);return s!=null&&s.active&&!s.failed?s:null;}
    private static void request(State s,boolean save){
        if(s.pending)return;s.capture();s.pending=true;
        var proposed=Map.copyOf(s.proposed);var baseline=s.form;
        s.msg(save?"Enregistrement…":"Vérification…",GOLD);
        // Freeze edits while validating, without replacing the native screen or closing the menu.
        for(Object w:s.controls)try{flag(w,"active",false);if(s.fields.containsValue(w))call(w,"setEditable",false);}catch(RuntimeException ignored){}
        try{call(s.server,"execute",(Runnable)()->{
            NativeForm result=null;String error=null;
            try{result=SoloMarketCommands.saveEditorForm(s.server,s.owner,s.container,baseline,proposed,save);}
            catch(RuntimeException e){error=Objects.toString(e.getMessage(),"Validation refusée");}
            final NativeForm response=result;final String failure=error;
            call(s.client,"execute",(Runnable)()->{
                if(STATES.get(s.screen)!=s||MarketClient.current(s.client)!=s.screen)return;
                s.pending=false;
                if(failure!=null||response==null){s.msg("Refus : "+Objects.toString(failure,"Bloc indisponible"),RED);build(s);return;}
                if(save){s.form=response;s.proposed.clear();s.proposed.putAll(response.values());s.msg("Enregistré",GREEN);}
                else s.msg("Paramètres valides",GREEN);
                build(s);
            });
        });}catch(RuntimeException e){s.pending=false;s.msg("Validation indisponible",RED);build(s);}
    }
    /** The actual native toolbar's save and Ctrl+S use this path for installed programmes only. */
    public static boolean save(Object screen){State s=state(screen);if(s==null)return false;request(s,true);return true;}
    static boolean preventLeave(Object screen){
        State s=state(screen);if(s==null)return false;
        if(s.pending||s.dirty()){s.msg("Enregistre d’abord",GOLD);return true;}return false;
    }
    private static boolean inside(double x,double y,int px,int py,int w,int h){return x>=px&&y>=py&&x<px+w&&y<py+h;}
    public static boolean mouse(Object screen,MouseButtonEvent e){
        State s=state(screen);if(s==null||e.button()!=0)return false;
        double x=e.x(),y=e.y();int left=s.x-8;
        // Express native button positions relative to the measured code widget:
        // in 0.4.1 EDITOR_Y moved from 45 to 48, TOOLBAR_Y and RUN_Y moved with it.
        if(inside(x,y,left+8,s.y-16,56,12)){request(s,false);return true;}
        if(inside(x,y,left+164,s.y+s.h+5,62,12)&&(s.pending||s.dirty())){s.msg("Enregistre d’abord",GOLD);return true;}
        // Sidebar browsing is still available, but inserting into the locked code is not.
        if(inside(x,y,left+280,s.y+14,112,s.h-14))return true;
        return false;
    }
    /** SpaceCraft 0.4.1 added a native copy/paste settings bar.
     * A licensed launcher is not a transferable personal script. Use Scripts to install instead. */
    public static net.minecraft.network.chat.Component copyGuard(Object screen){
        State s=STATES.get(screen);
        if(s==null||s.form==null||s.failed)return null;
        return PanelScreen.component("Script protégé : utilise Scripts pour installer ou remplacer.");
    }
    public static boolean key(Object screen,Object event){
        State s=state(screen);if(s==null)return false;
        try{
            if(yes(event,"isConfirmation")&&(s.pending||s.dirty())&&call(screen,"getFocused")!=null&&!s.fields.containsValue(call(screen,"getFocused"))){
                s.msg("Enregistre d’abord",GOLD);return true;
            }
        }catch(RuntimeException ignored){}
        return false;
    }
}
