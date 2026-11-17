package dev.pane.demo;
import dev.pane.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.*;
import org.lwjgl.glfw.GLFW;

/** Real-client checks for the looks gallery: shaped pointer targets, painted controls, focus rings, idle, compact. */
final class LooksAuditTest {
    private UiScreen screen;private int stage,checks,paints;private long until,started;private boolean failed,done;private double clicks;private String last;
    void tick(Minecraft c){
        if(done)return;
        try{
            if(started==0)started=System.nanoTime();
            if(System.nanoTime()-started>200_000_000_000L)throw new IllegalStateException("Fixture timeout");
            if(screen==null){
                if(!(c.gui.screen() instanceof TitleScreen)||c.gui.overlay()!=null)return;
                c.getWindow().setWindowed(1440,810);screen=LooksShowcase.createScreen(null);c.gui.setScreen(screen);
                GLFW.glfwSetCursorPos(c.getWindow().handle(),4,4);waitFor(2000);return;
            }
            if(System.nanoTime()<until||c.gui.overlay()!=null)return;
            switch(stage++){
                case 0->{capture(c,"looks-gallery");check(!screen.rasterQuality().upscaled(),"full-resolution surface");
                    for(String look:LooksShowcase.IDS)for(String id:new String[]{"play","more","gear","star","crew","tabs-0","tabs-2","music","hints","easy","hard","volume","region","name","find","slots:up","key"})
                        if(screen.regionBounds(look+":"+id).isEmpty()){check(false,"missing "+look+":"+id);}
                    check(true,"every look has every control");
                    for(String look:LooksShowcase.IDS)check(screen.regionBounds(look+":sync").isEmpty()&&screen.regionBounds(look+":locked").isEmpty(),look+": disabled controls are not targets");}
                case 1->{var b=screen.regionBounds("soft:gear").orElseThrow();clickAt(b.x()+1.5F,b.y()+1.5F);}
                case 2->{check(screen.numberValue("clicks",0)==0,"a round icon button's corner takes no click");click("soft:gear");}
                case 3->{check(screen.stringValue("last","").equals("soft:gear"),"its centre does");
                    var b=screen.regionBounds("cut:gear").orElseThrow();clickAt(b.x()+1.5F,b.y()+1.5F);var d=screen.regionBounds("lean:gear").orElseThrow();clickAt(d.x()+2,d.y()+2);}
                case 4->{check(screen.numberValue("clicks",0)==1,"hexagon and diamond corners take no click");
                    var t=screen.regionBounds("lean:tabs-1").orElseThrow();clickAt(t.x()+1.5F,t.y()+1.5F);}
                case 5->{check(screen.stringValue("lean:tab","").equals("play"),"a slanted tab's cut-away corner takes no click");click("lean:tabs-1");click("flat:tabs-2");click("line:tabs-1");}
                case 6->{check(screen.stringValue("lean:tab","").equals("gear"),"a slanted tab selects");check(screen.stringValue("flat:tab","").equals("crew"),"an underline tab selects");
                    check(screen.stringValue("line:tab","").equals("gear"),"an outline pill tab selects");
                    click("flat:music");click("line:music");click("lean:hints");click("cut:hints");click("soft:hard");}
                case 7->{check(!screen.booleanValue("flat:music",true),"a square toggle flips");check(!screen.booleanValue("line:music",true),"a painted toggle flips");
                    check(!screen.booleanValue("lean:hints",true),"a painted checkbox flips");check(!screen.booleanValue("cut:hints",true),"a cut checkbox flips");
                    check(screen.stringValue("soft:level","").equals("hard"),"a radio selects");waitFor(500);return;}
                case 8->{capture(c,"looks-changed");var b=screen.regionBounds("line:play").orElseThrow();pointAt(c,b.centerX(),b.centerY());waitFor(600);return;}
                case 9->{capture(c,"looks-hover-line");GLFW.glfwSetCursorPos(c.getWindow().handle(),4,4);screen.mouseMoved(1,1);check(screen.focus("cut:play"),"focus a cut button");}
                case 10->{capture(c,"looks-focus-cut");check(screen.focus("lean:tabs-0"),"focus a slanted tab");}
                case 11->{capture(c,"looks-focus-lean");check(screen.focus("line:name"),"focus a pill text field");}
                case 12->{capture(c,"looks-focus-line");waitFor(300);return;}
                case 13->{screen.clearFocus();var m=screen.regionBounds("soft:music").orElseThrow();clicks=screen.numberValue("clicks",0);
                    clickAt(m.centerX(),m.centerY()+LooksShowcase.DISABLED_ROW);var l=screen.regionBounds("cut:hints").orElseThrow();clickAt(l.centerX(),l.centerY()+LooksShowcase.DISABLED_ROW);}
                case 14->{check(!screen.booleanValue("soft:sync",true)&&screen.numberValue("clicks",0)==clicks,"a disabled toggle ignores a click");check(screen.booleanValue("cut:locked",false),"a disabled checkbox ignores a click");
                    screen.setValue("soft:find","stone");screen.invalidate();}
                case 15->{check(screen.regionBounds("soft:find:clear").isPresent(),"a search field with text shows its clear button");
                    check(screen.regionBounds("flat:find:clear").isEmpty(),"an empty one does not");capture(c,"looks-search");click("soft:find:clear");}
                case 16->{check(screen.stringValue("soft:find","x").isEmpty(),"the clear button empties the field");
                    check(screen.focusedId().orElse("").equals("soft:find"),"and leaves the field focused: "+screen.focusedId().orElse("none"));
                    check(screen.regionBounds("soft:find:clear").isEmpty(),"then hides");screen.clearFocus();click("cut:more");waitFor(600);return;}
                case 17->{check(screen.booleanValue(LooksShowcase.MODAL,false),"Options opens the modal");capture(c,"looks-modal");
                    check(screen.regionBounds("modal:close").isPresent(),"the modal's own controls are targets");
                    last=screen.stringValue("last","");key(GLFW.GLFW_KEY_TAB);}
                case 18->{String f=screen.focusedId().orElse("none");check(f.startsWith("modal:"),"Tab stays inside the modal: "+f);
                    key(GLFW.GLFW_KEY_TAB);key(GLFW.GLFW_KEY_TAB);key(GLFW.GLFW_KEY_TAB);key(GLFW.GLFW_KEY_TAB);f=screen.focusedId().orElse("none");
                    check(f.startsWith("modal:"),"even after going round: "+f);
                    var b=screen.regionBounds("soft:easy").orElseThrow();clickAt(b.centerX(),b.centerY());}
                case 19->{check(screen.stringValue("soft:level","").equals("hard")&&screen.stringValue("last","").equals(last),"a click on a control beneath the modal does nothing to it");
                    check(!screen.booleanValue(LooksShowcase.MODAL,true),"and, outside the panel, closes it");screen.clearFocus();click("lean:more");}
                case 20->{check(screen.booleanValue(LooksShowcase.MODAL,false),"it opens again");key(GLFW.GLFW_KEY_ESCAPE);}
                case 21->{check(!screen.booleanValue(LooksShowcase.MODAL,true),"Escape closes it");check(c.gui.screen()==screen,"and leaves the screen open");
                    screen.setValue(LooksShowcase.MODAL,true);screen.invalidate();}
                case 22->{click("modal:close");}
                case 23->{check(!screen.booleanValue(LooksShowcase.MODAL,true),"its Done button closes it");
                    check(screen.regionBounds("modal:close").isEmpty(),"and its controls are gone");waitFor(800);return;}
                case 24->{paints=screen.paintCount();waitFor(900);return;}
                case 25->{check(screen.paintCount()-paints<=1,"the gallery is idle: "+(screen.paintCount()-paints)+" paints");c.getWindow().setWindowed(960,600);waitFor(1200);return;}
                case 26->{capture(c,"looks-compact");var b=screen.regionBounds("lean:key").orElseThrow();
                    check(b.right()<=screen.width*screen.layoutScale()+1&&b.bottom()<=screen.height*screen.layoutScale()+1,"the last control stays on screen in a small window");}
                default->{System.out.println("[LooksTest] "+checks+" checks");System.out.println("[LooksTest] complete "+(failed?"FAIL":"PASS"));done=true;c.stop();}
            }
            waitFor(450);
        }catch(Throwable e){e.printStackTrace();System.out.println("[LooksTest] complete FAIL "+e);done=true;c.stop();}
    }
    private void key(int key){screen.keyPressed(new KeyEvent(key,0,0));}
    private void waitFor(long ms){until=System.nanoTime()+ms*1_000_000;}
    private void capture(Minecraft c,String n){Screenshot.grab(c.gameDirectory,n+".png",c.gameRenderer.mainRenderTarget(),1,m->{});}
    private void check(boolean ok,String name){checks++;failed|=!ok;System.out.println("[LooksTest] "+name+": "+(ok?"PASS":"FAIL"));}
    private void click(String id){var b=screen.regionBounds(id).orElseThrow(()->new IllegalStateException("Missing hit target: "+id));clickAt(b.centerX(),b.centerY());}
    /** Moves the real pointer to a layout point, so hover shows as a player would see it. */
    private void pointAt(Minecraft c,float x,float y){var w=c.getWindow();double toWindow=(double)w.getScreenWidth()/w.getGuiScaledWidth();
        GLFW.glfwSetCursorPos(w.handle(),x/screen.layoutScale()*toWindow,y/screen.layoutScale()*toWindow);
        System.out.println("[LooksTest] pointer screen="+w.getScreenWidth()+" gui="+w.getGuiScaledWidth()+" fb="+w.getWidth()+" layout="+screen.layoutScale()+" at "+x+","+y);screen.mouseMoved(x/screen.layoutScale(),y/screen.layoutScale());}
    private void clickAt(float x,float y){var e=new MouseButtonEvent(x/screen.layoutScale(),y/screen.layoutScale(),new MouseButtonInfo(0,0));screen.mouseClicked(e,false);screen.mouseReleased(e);}
}
