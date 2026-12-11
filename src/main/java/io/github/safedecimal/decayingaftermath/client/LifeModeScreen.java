package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.sdl.SDLMouse;
import java.util.Random;

/** Deliberately escalating confirmation, followed by a non-pausing life selector. */
public final class LifeModeScreen extends Screen {
    private static final String KEY="abjection.lives.";
    private static final int TEXT=0xFFF4ECEE,MUTED=0xFFB8A9B0,ACCENT=0xFFF08092;
    private static final int PANEL=0xF5111017,BORDER=0xFF49313C;
    private final boolean dedicated;
    private final long revision;
    private final Random random=new Random();
    private int stage,selected=3,preview=3,dodges,lastBeat=-1;
    private int px,py,pw,ph;
    private Button yes,no,confirm,cancel;
    private EditBox number;
    private long splitAt,chooserAt,armedUntil,sentAt,nextDodge;
    private boolean choosing,waiting,applyingField,timedOut;
    private double lastFrame;
    private final float[] opacity=new float[100];
    private final float[] heartX=new float[100],heartY=new float[100],heartSize=new float[100];

    public LifeModeScreen(boolean dedicated,long revision) {
        super(Component.translatable(KEY+"warning"));this.dedicated=dedicated;this.revision=revision;
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void init(){
        pw=Math.min(width-16,430);ph=Math.min(height-16,290);px=(width-pw)/2;py=(height-ph)/2;
        if(choosing)buildChooser();else buildWarning();
    }
    private Button button(String key,int x,int y,int w,int h,Runnable run) {
        return addRenderableWidget(new LifeButton(key,x,y,w,h,run));
    }
    private final class LifeButton extends Button {
        private final boolean primary;
        private LifeButton(String key,int x,int y,int w,int h,Runnable run){
            super(x,y,w,h,Component.translatable(KEY+key),b->run.run(),DEFAULT_NARRATION);
            primary=key.equals("confirm")||key.equals("yes");
        }
        @Override protected void extractContents(GuiGraphicsExtractor g){
            boolean hover=active&&isHighlighted();
            int edge=!active?0xFF382C34:hover?TEXT:primary?ACCENT:BORDER;
            int fill=!active?0xFF18151C:hover?0xFF51303D:primary?0xFF38202D:0xFF211A24;
            g.fill(getX(),getY(),getRight(),getBottom(),fill);
            g.outline(getX(),getY(),getWidth(),getHeight(),edge);
            float scale=Math.min(1f,(getWidth()-10f)/Math.max(1,font.width(getMessage())));
            g.pose().pushMatrix();g.pose().translate(getX()+getWidth()/2f,getY()+(getHeight()-font.lineHeight*scale)/2f);
            g.pose().scale(scale,scale);
            g.text(font,getMessage(),-font.width(getMessage())/2,0,!active?MUTED:TEXT,false);
            g.pose().popMatrix();
        }
    }
    private void buildWarning(){
        clearWidgets();
        int y=py+ph-35,yesWidth=Math.max(26,90-stage*13),noWidth=Math.min(pw-yesWidth-36,90+stage*34);
        no=button("no",px+pw/2+8,y,noWidth,20,this::onClose);
        if(no.getRight()>px+pw-10)no.setX(px+pw-noWidth-10);
        yes=button("yes",px+18,y,yesWidth,Math.max(14,20-stage),this::acceptWarning);
        if(stage>0&&stage<5)moveYes();
    }
    private void moveYes(){
        int left=px+10,right=Math.max(left,px+pw-yes.getWidth()-10);
        int top=Math.max(py+ph/2,py+ph-90),bottom=Math.max(top,py+ph-yes.getHeight()-10);
        for(int attempt=0;attempt<30;attempt++) {
            int x=left+random.nextInt(Math.max(1,right-left+1)),y=top+random.nextInt(Math.max(1,bottom-top+1));
            if(x+yes.getWidth()+4>no.getX()&&x<no.getRight()+4&&y+yes.getHeight()+4>no.getY()&&y<no.getBottom()+4)continue;
            yes.setX(x);yes.setY(y);return;
        }
        yes.setX(px+10);yes.setY(py+ph-65);
    }
    private void acceptWarning(){
        if(splitAt!=0)return;
        if(stage<5){stage++;dodges=0;nextDodge=System.nanoTime()+500_000_000L;buildWarning();}
        else {
            splitAt=System.nanoTime();yes.active=false;no.active=false;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SOUL_ESCAPE,.6f,1f));
        }
    }
    private void buildChooser(){
        clearWidgets();
        int fieldY=py+ph-65;
        number=addRenderableWidget(new EditBox(font,px+pw/2-45,fieldY+5,90,12,Component.translatable(KEY+"number")));
        number.setMaxLength(3);
        number.setBordered(false);
        number.setCentered(true);
        number.setTextShadow(false);
        number.setTextColor(TEXT);
        number.setTextColorUneditable(MUTED);
        number.setValue(Integer.toString(selected));
        number.setResponder(value->{
            if(applyingField)return;
            try {int count=Integer.parseInt(value);if(count>=1&&count<=100){selected=preview=count;armedUntil=0;}}
            catch(NumberFormatException ignored){}
        });
        int bw=Math.min(154,(pw-36)/2);
        confirm=button("confirm",px+pw/2-bw-5,py+ph-36,bw,20,this::confirm);
        cancel=button("cancel",px+pw/2+5,py+ph-36,bw,20,this::onClose);
    }
    private void select(int count){
        selected=preview=Math.clamp(count,1,100);armedUntil=0;applyingField=true;
        number.setValue(Integer.toString(selected));applyingField=false;
    }
    private boolean valid(){
        try {return Integer.parseInt(number.getValue())==selected&&selected>=1&&selected<=100;}
        catch(NumberFormatException ex){return false;}
    }
    private void confirm(){
        if(waiting||!valid())return;long now=System.nanoTime();timedOut=false;
        if(armedUntil==0||now>armedUntil){armedUntil=now+5_000_000_000L;return;}
        waiting=true;sentAt=now;armedUntil=0;LifeClient.choose(selected,revision);
    }
    @Override public void onClose(){
        if(waiting)return;
        LifeClient.choose(0,revision);minecraft.gui.setScreen(null);
    }
    @Override public void tick(){
        if(splitAt!=0&&!choosing&&(System.nanoTime()-splitAt)>1_250_000_000L){
            choosing=true;chooserAt=System.nanoTime();lastFrame=chooserAt/1e9;buildChooser();
        }
        if(choosing){
            long now=System.nanoTime();if(armedUntil!=0&&now>armedUntil)armedUntil=0;
            confirm.active=!waiting&&valid();
            cancel.active=!waiting;
            number.setEditable(!waiting);
            number.setTextColor(valid()?TEXT:ACCENT);
            confirm.setMessage(Component.translatable(KEY+(waiting?"waiting":armedUntil!=0?"sure":timedOut?"timeout":"confirm")));
            if(waiting&&now-sentAt>8_000_000_000L){waiting=false;timedOut=true;}
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
        if(waiting||splitAt!=0&&!choosing)return true;
        if(choosing&&event.button()==SDLMouse.SDL_BUTTON_LEFT){
            int heart=heartAt(event.x(),event.y());
            if(heart>0){
                select(heart);clearFocus();
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
                return true;
            }
        }
        return super.mouseClicked(event,doubleClick);
    }
    /** Hover and click share the same visible cell, including the spacing around its sprite. */
    private int heartAt(double x,double y){
        if(!inside(x,y,px+6,py+48,pw-12,ph-134))return 0;
        for(int i=0;i<Math.max(10,selected);i++){
            if(opacity[i]>.2f&&inside(x,y,heartX[i]-1.5f,heartY[i]-1.5f,heartSize[i]+3,heartSize[i]+3))return i+1;
        }
        return 0;
    }
    private static boolean inside(double x,double y,double left,double top,double w,double h){return x>=left&&y>=top&&x<left+w&&y<top+h;}
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        // Own backdrop only: no vanilla gradient, menu texture or menu blur.
        g.fill(0,0,width,height,0xB309080E);
    }
    private void panel(GuiGraphicsExtractor g){
        g.fill(px+3,py+4,px+pw+3,py+ph+4,0x55000000);
        g.fill(px,py,px+pw,py+ph,PANEL);
        g.outline(px,py,pw,ph,BORDER);
        g.fill(px+1,py+1,px+pw-1,py+3,ACCENT);
        g.fill(px+16,py+36,px+pw-16,py+37,BORDER);
    }
    private void centered(GuiGraphicsExtractor g,Component text,int y,int color,float desiredScale){
        float scale=Math.min(desiredScale,(pw-32f)/Math.max(1,font.width(text)));
        g.pose().pushMatrix();g.pose().translate(px+pw/2f,y);g.pose().scale(scale,scale);
        g.text(font,text,-font.width(text)/2,0,color,false);g.pose().popMatrix();
    }
    private void warning(GuiGraphicsExtractor g,int mx,int my,float partial){
        panel(g);centered(g,Component.translatable(KEY+"warning"),py+15,ACCENT,1.25f);
        String key=stage==0?"explanation":stage==1?"really":stage==2?"dots3":stage==3?"dots4":stage==4?"dots5":dedicated?"final_server":"final_world";
        var lines=font.split(Component.translatable(KEY+key),pw-32);
        // Scale long warnings as a block on small GUI resolutions, leaving a separate button zone.
        float scale=Math.min(1f,(ph-102f)/Math.max(1,lines.size()*11));scale=Math.max(.45f,scale);
        g.pose().pushMatrix();g.pose().translate(width/2f,py+42);g.pose().scale(scale,scale);
        int y=0;for(var line:lines){g.text(font,line,-font.width(line)/2,y,stage==0?TEXT:ACCENT,false);y+=11;}
        g.pose().popMatrix();super.extractRenderState(g);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx=g.mouseX(), my=g.mouseY(); float partial=g.partialTicks();
        long now=System.nanoTime();
        if(!choosing){
            if(splitAt==0){
                // Three evasions, then a generous click window. Keyboard activation remains native.
                if(stage==5&&inside(mx,my,yes.getX()-3,yes.getY()-3,yes.getWidth()+6,yes.getHeight()+6)&&now>=nextDodge){
                    if(dodges<3){moveYes();dodges++;nextDodge=now+450_000_000L;}
                    else {dodges=0;nextDodge=now+1_800_000_000L;}
                }
                warning(g,mx,my,partial);return;
            }
            double t=(now-splitAt)/1e9;
            for(int half=0;half<2;half++){
                float sign=half==0?-1:1;g.pose().pushMatrix();
                g.pose().translate(sign*(float)t*35,(float)(t*t*(height+ph)*.9));
                g.pose().rotate(sign*(float)t*.075f);
                g.enableScissor(half==0?0:width/2,0,half==0?width/2:width,height);
                warning(g,-999,-999,partial);g.disableScissor();g.pose().popMatrix();
            }
            return;
        }
        panel(g);double elapsed=(now-chooserAt)/1e9,dt=Math.min(.1,Math.max(0,now/1e9-lastFrame));lastFrame=now/1e9;
        int target=Math.max(10,selected),cols=10,rows=(target+cols-1)/cols;
        float spaceH=Math.max(10,ph-134),cell=Math.min((pw-36f)/cols,spaceH/rows),size=Math.min(23,cell-3);
        for(int i=0;i<100;i++){
            float desired=i<target?(i<3?1:(float)LifeHearts.ease((elapsed-.85)/.5)):0;
            opacity[i]+=(desired-opacity[i])*(float)(1-Math.exp(-dt*8));
            // Stable cells: cosmetic animation must never move a target away from a click.
            heartSize[i]=size;
            heartX[i]=px+pw/2f-cols*cell/2+(i%cols)*cell+(cell-size)/2;
            heartY[i]=py+48+(spaceH-rows*cell)/2+(i/cols)*cell+(cell-size)/2;
        }
        int hovered=waiting?0:heartAt(mx,my);
        preview=hovered>0?hovered:selected;
        centered(g,Component.translatable(KEY+"choose",selected),py+15,TEXT,1.2f);
        int beat=Math.min(2,(int)(elapsed/.28));
        if(beat>lastBeat){lastBeat=beat;minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASEDRUM,.65f,.9f));}
        g.enableScissor(px+6,py+36,px+pw-6,py+ph-86);
        for(int i=0;i<100;i++){
            if(i>=target||opacity[i]<.01f)continue;
            float pop=1;
            if(i<3){double local=(elapsed-i*.28)/.45;if(local<0)continue;pop=(float)(1+1.6*Math.exp(-local*5)*Math.cos(local*7));}
            else if(elapsed<.9)continue;
            boolean filled=i<selected,previewFill=hovered>0&&i>=selected&&i<hovered;
            float alpha=opacity[i]*(previewFill?.45f:1);
            float dx=(pop-1)*heartSize[i]/2;
            LifeHearts.heart(g,heartX[i]-dx,heartY[i]-dx,heartSize[i]*pop,filled||previewFill,alpha,!filled&&!previewFill);
        }
        g.disableScissor();
        centered(g,Component.translatable(KEY+(hovered>0?"preview":"range"),preview),py+ph-78,MUTED,1f);
        int fieldX=number.getX()-1,fieldY=number.getY()-5;
        g.fill(fieldX,fieldY,fieldX+number.getWidth()+2,fieldY+22,0xFF0D0B11);
        g.outline(fieldX,fieldY,number.getWidth()+2,22,number.isFocused()?ACCENT:BORDER);
        centered(g,Component.translatable(KEY+(armedUntil!=0?"confirm_hint":"hint")),py+ph-12,armedUntil!=0?ACCENT:MUTED,.8f);
        super.extractRenderState(g);
    }
}
