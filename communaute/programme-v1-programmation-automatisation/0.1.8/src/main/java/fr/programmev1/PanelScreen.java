package fr.programmev1;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import static fr.programmev1.Reflect.*;

abstract class PanelScreen extends Screen {
    static final int BG=0x9a101215, SIDEBAR=0xff292d31, PANEL=0xff202428, LINE=0xff50565c,
        TEXT=0xffe0e2e4, MUTED=0xffb3bac0, ACCENT=0xffefb44e, SELECTED=0xff554327,
        GOOD=0xff8ce6ab, WARN=0xffffc875, BAD=0xffff8586;
    final Object client; boolean closed,failed;
    int mouseX,mouseY;
    record Button(int x,int y,int w,int h,String label,int tone,boolean selected,Runnable run){}
    record Text(int x,int y,String value,int color){}
    record Rect(int x,int y,int w,int h,int color){}
    final List<Button> buttons=new ArrayList<>();
    final List<Text> labels=new ArrayList<>();
    final List<Rect> rectangles=new ArrayList<>();
    PanelScreen(Object client,String title){super(component(title));this.client=client;}
    static Component component(String text){return (Component)stat(MarketClient.MC+"network.chat.Component","literal",text);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void removed(){closed=true;super.removed();}
    @Override public void onClose(){MarketClient.show(client,null);}
    @Override protected void init(){redraw();}
    abstract void layout();
    final void redraw(){
        if(closed||failed)return;
        try{buttons.clear();labels.clear();rectangles.clear();clearWidgets();clearFocus();layout();}
        catch(RuntimeException|LinkageError failure){error(failure);}
    }
    void error(Throwable failure){if(failed)return;failed=true;MarketClient.fail(client,failure);}
    void rect(int x,int y,int w,int h,int color){if(w>0&&h>0)rectangles.add(new Rect(x,y,w,h,color));}
    void label(String s,int x,int y,int color){labels.add(new Text(x,y,s,color));}
    int measure(String text){return font.width(text);}
    String fit(String text,int w){
        if(w<=0)return "";
        if(measure(text)<=w)return text;
        int n=text.length();while(n>0&&measure(text.substring(0,n)+"…")>w)n--;
        return text.substring(0,n)+"…";
    }
    List<String> wrap(String text,int w){
        List<String> out=new ArrayList<>();
        for(String paragraph:text.split("\\R",-1)){
            String remaining=paragraph;if(remaining.isEmpty()){out.add("");continue;}
            while(remaining.length()>1&&measure(remaining)>w){
                int end=0;while(end<remaining.length()&&measure(remaining.substring(0,end+1))<=w)end++;
                if(end==0)end=1;int space=remaining.lastIndexOf(' ',end-1);if(space>0)end=space;
                out.add(remaining.substring(0,end));remaining=remaining.substring(end).stripLeading();
            }
            if(!remaining.isEmpty())out.add(remaining);
        }return out;
    }
    void button(String text,int x,int y,int w,int h,int tone,boolean selected,Runnable run){
        if(w<12||h<12)return;buttons.add(new Button(x,y,w,h,fit(text,w-10),tone,selected,run));
    }
    void button(String text,int x,int y,int w,int h,Runnable run){button(text,x,y,w,h,ACCENT,false,run);}
    void frame(int x,int y,int w,int h,String title){
        rect(x,y,w,h,0xff14171a);rect(x+1,y+1,w-2,h-2,0xff646a70);
        rect(x+2,y+2,w-4,h-4,0xff292e33);
        rect(x+5,y+5,w-10,23,0xff1a1e22);
        rect(x+5,y+27,w-10,1,ACCENT);
        label(fit(title,w-48),x+11,y+12,ACCENT);
        button("×",x+w-28,y+7,20,19,MUTED,false,this::onClose);
    }
    void header(String title,String sub){
        rect(0,0,width,27,SIDEBAR);rect(0,26,width,1,LINE);
        label(title,10,9,ACCENT);label(fit(sub,Math.max(0,width-measure(title)-75)),Math.max(measure(title)+18,width-measure(sub)-45),9,MUTED);
        button("×",width-28,4,20,19,MUTED,false,this::onClose);
    }
    @SuppressWarnings("unchecked")
    private <T extends GuiEventListener & Renderable & NarratableEntry> void widget(Object w){addRenderableWidget((T)w);}
    Object edit(int x,int y,int w,int h,String value,String title,int max){
        Object obj=construct(MarketClient.MC+"client.gui.components.EditBox",font,x,y,w,h,component(title));
        call(obj,"setMaxLength",max);call(obj,"setValue",value);widget(obj);return obj;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubled){
        if(event.button()==0){
            for(Button b:List.copyOf(buttons))if(hit(b,event.x(),event.y())){
                try{b.run().run();}catch(RuntimeException|LinkageError ex){error(ex);}return true;
            }
        }
        return super.mouseClicked(event,doubled);
    }
    static boolean hit(Button b,double x,double y){return x>=b.x&&x<b.x+b.w&&y>=b.y&&y<b.y+b.h;}
    int buttonBackground(Button b,boolean hovered){return b.selected?SELECTED:hovered?0xff454b51:0xff30363b;}
    int buttonBorder(Button b){return b.selected?b.tone:LINE;}
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float delta){
        if(failed)return;this.mouseX=mouseX;this.mouseY=mouseY;
        try{
            graphics.fill(0,0,width,height,BG);
            for(Rect r:rectangles)graphics.fill(r.x,r.y,r.x+r.w,r.y+r.h,r.color);
            for(Text t:labels)graphics.text(font,t.value,t.x,t.y,t.color,false);
            for(Button b:buttons){
                boolean hovered=hit(b,mouseX,mouseY);
                int bg=buttonBackground(b,hovered);
                graphics.fill(b.x,b.y,b.x+b.w,b.y+b.h,buttonBorder(b));
                graphics.fill(b.x+1,b.y+1,b.x+b.w-1,b.y+b.h-1,bg);
                graphics.text(font,b.label,b.x+Math.max(4,(b.w-measure(b.label))/2),b.y+(b.h-8)/2,b.selected?TEXT:b.tone,false);
            }
            super.extractRenderState(graphics,mouseX,mouseY,delta);
        }catch(RuntimeException|LinkageError failure){error(failure);}
    }
}
final class ErrorScreen extends PanelScreen {
    private final String message,detail;
    ErrorScreen(Object client,String message,String detail){super(client,"Programme V1");this.message=message;this.detail=detail;}
    @Override void layout(){
        header("Programme V1","Erreur");
        int y=44;for(String line:wrap(message,Math.max(40,width-24))){label(line,12,y,BAD);y+=12;}
        for(String line:wrap(detail,Math.max(40,width-24))){label(line,12,y,MUTED);y+=12;}
        button("Fermer",12,height-30,90,22,this::onClose);
    }
    @Override void error(Throwable failure){failed=true;MarketClient.report("Ecran d'erreur",failure);}
}
