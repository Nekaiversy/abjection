package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import static io.github.safedecimal.decayingaftermath.client.MinecraftBodyLayout.Box;
import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.BACK;
import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.LEFT;
import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.RIGHT;

/** All positions use Minecraft GUI units. Only small windows need an extra downscale. */
record FieldLayout(float scale, int left, int top) {
    static final int WIDTH=600, HEIGHT=292, CENTER=275, HOTBAR=271, STEP=26;
    static final int BOOK_X=444, BOOK_Y=90, BOOK_W=147, BOOK_H=166;
    static final Box BOOK_BUTTON=new Box(548,41,31,29);
    static final Box TURN=new Box(215,213,120,24);
    static final Box SLEEP=new Box(7,259,64,21), FRIENDS=new Box(75,259,64,21);
    static final Box LOAD=new Box(7,221,132,32);
    static final Box PACK=new Box(240,55,70,78);
    static final Box PACK_LABEL=new Box(334,81,69,25);
    static final Box BOOK=new Box(405,87,189,173);

    static FieldLayout fit(int width,int height) {
        float scale=Math.min(1,Math.min(width/(float)WIDTH,height/(float)HEIGHT));
        int left=Math.round(Math.min(width-WIDTH*scale,width*.5f-CENTER*scale));
        return new FieldLayout(scale, Math.max(0,left), Math.round((height-HEIGHT*scale)/2));
    }
    MedicalPanelLayout.Box monitor() {
        return new MedicalPanelLayout.Box(sx(7),sy(17),Math.round(133*scale),Math.round(196*scale),false,scale);
    }
    double x(double screen){return (screen-left)/scale;}
    double y(double screen){return (screen-top)/scale;}
    int sx(float x){return left+Math.round(x*scale);}
    int sy(float y){return top+Math.round(y*scale);}

    static float dragTurn(double start,double dx) {
        return Math.abs(dx)<3?(float)start:(float)Math.IEEEremainder(start+dx*1.65,360);
    }

    static int slot(double x,double y,boolean open,boolean crafting) {
        double first=CENTER-4.5*STEP;
        if(x>=first&&x<first+9*STEP&&y>=HOTBAR-24&&y<HOTBAR+10)return 36+(int)((x-first)/STEP);
        if(open&&x>=422&&x<584&&y>=120&&y<174)return 9+(int)((x-422)/18)+9*(int)((y-120)/18);
        if(crafting&&x>=424&&x<464&&y>=36&&y<76)return 1+(int)((x-424)/20)+2*(int)((y-36)/20);
        if(crafting&&Math.abs(x-500)<12&&Math.abs(y-56)<12)return 0;
        return -1;
    }
    static int cx(int slot) {
        if(slot>=36)return CENTER+(slot-40)*STEP;
        if(slot>=9)return 431+(slot-9)%9*18;
        return slot==0?500:434+(slot-1)%2*20;
    }
    static int cy(int slot) {
        if(slot>=36)return HOTBAR-9;
        if(slot>=9)return 129+(slot-9)/9*18;
        return slot==0?56:46+(slot-1)/2*20;
    }
    static Box box(BodyPart part,boolean slim) {
        int arm=slim?18:24;
        return switch(part) {
            case HEAD -> new Box(CENTER-24,15,48,48);
            case TORSO -> new Box(CENTER-24,63,48,72);
            case RIGHT_ARM -> new Box(CENTER-24-arm,63,arm,72);
            case LEFT_ARM -> new Box(CENTER+24,63,arm,72);
            case RIGHT_LEG -> new Box(CENTER-24,135,24,72);
            case LEFT_LEG -> new Box(CENTER,135,24,72);
        };
    }
    static Box visibleBox(BodyPart part, boolean slim, BodySnapshot body) {
        var full = box(part,slim);
        if (!part.isLimb()) return full;
        var limb = body.part(part).limb();
        // Six GUI units per skin pixel. A fully removed limb still has a
        // shoulder/hip target for treating the stump.
        int height = limb.retained()==0 ? 18 : full.height()*limb.length()/12;
        return new Box(full.x(),full.y(),full.width(),height);
    }
    static BodyPart inspectAt(double x,double y,boolean slim,BodySnapshot body) {
        var label = labelAt(x,y);
        if (label!=null) return label;
        var part = part(x,y,slim);
        return part!=null && visibleBox(part,slim,body).contains(x,y) ? part : null;
    }
    static Box callout(BodyPart part) {
        return switch(part) {
            case HEAD -> new Box(147,20,69,25);
            case TORSO -> new Box(334,38,69,25);
            case RIGHT_ARM -> new Box(147,90,69,25);
            case LEFT_ARM -> new Box(334,100,69,25);
            case RIGHT_LEG -> new Box(147,172,69,25);
            case LEFT_LEG -> new Box(334,172,69,25);
        };
    }
    static BodyPart part(double x,double y,boolean slim) {
        for(var part:BodyPart.values())if(box(part,slim).contains(x,y))return part;
        return null;
    }
    static BodyPart labelAt(double x,double y) {
        for(var part:BodyPart.values())if(callout(part).contains(x,y))return part;
        return null;
    }
    static Box caseBox(int mount,boolean rear) {
        if(mount==BACK)return rear?new Box(234,54,82,72):box(BodyPart.TORSO,false);
        return new Box((mount==LEFT)!=rear?299:228,135,23,43);
    }
    static Box caseLabel(int mount,boolean rear) {
        if(mount==BACK)return PACK_LABEL;
        return new Box((mount==LEFT)!=rear?334:147,136,69,25);
    }
    /** Dropping accepts the whole limb. Clicking only targets the visible shell, leaving treatment accessible. */
    static int caseAt(double x,double y,boolean rear,boolean drop) {
        if((rear||drop)&&caseBox(BACK,rear).contains(x,y))return BACK;
        if(caseBox(LEFT,rear).contains(x,y))return LEFT;
        if(caseBox(RIGHT,rear).contains(x,y))return RIGHT;
        if(drop) {
            var limb=part(x,y,false);
            if(!rear&&limb==null)limb=labelAt(x,y);
            if(limb==BodyPart.TORSO)return BACK;
            if(limb==BodyPart.LEFT_LEG)return rear?RIGHT:LEFT;
            if(limb==BodyPart.RIGHT_LEG)return rear?LEFT:RIGHT;
        }
        return 0;
    }
    static int armor(BodyPart part,double y) {
        return switch(part) {
            case HEAD -> 5;
            case TORSO -> 6;
            case RIGHT_LEG, LEFT_LEG -> y<182?7:8;
            case LEFT_ARM, RIGHT_ARM -> 45;
        };
    }
}
