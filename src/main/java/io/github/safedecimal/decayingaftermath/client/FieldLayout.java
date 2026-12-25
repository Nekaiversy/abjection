package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;

record FieldLayout(float scale,int left,int top) {
    static final int WIDTH=448, HEIGHT=250, CENTER=224, HOTBAR=226;
    static FieldLayout fit(int width,int height) {
        float scale=Math.min(width/(float)WIDTH,height/(float)HEIGHT);
        return new FieldLayout(scale,Math.round((width-WIDTH*scale)/2),Math.round((height-HEIGHT*scale)/2));
    }
    double x(double screen){return (screen-left)/scale;}
    double y(double screen){return (screen-top)/scale;}
    int sx(float x){return left+Math.round(x*scale);}
    int sy(float y){return top+Math.round(y*scale);}

    static boolean pack(double x,double y) {return Math.abs(x-318)<28 && Math.abs(y-59)<32;}
    static int slot(double x,double y,boolean open,boolean crafting) {
        if(x>=98&&x<350&&y>=201&&y<239)return 36+(int)((x-98)/28);
        if(open&&x>=280&&x<442&&y>=107&&y<161)return 9+(int)((x-280)/18)+9*(int)((y-107)/18);
        if(crafting&&x>=26&&x<62&&y>=96&&y<132)return 1+(int)((x-26)/18)+2*(int)((y-96)/18);
        if(crafting&&x>=79&&x<97&&y>=105&&y<123)return 0;
        return -1;
    }
    static int cx(int slot) {
        if(slot>=36)return 112+(slot-36)*28;
        if(slot>=9)return 289+(slot-9)%9*18;
        return slot==0?88:35+(slot-1)%2*18;
    }
    static int cy(int slot) {
        if(slot>=36)return HOTBAR-8;
        if(slot>=9)return 116+(slot-9)/9*18;
        return slot==0?114:105+(slot-1)/2*18;
    }
    static MinecraftBodyLayout.Box box(BodyPart part,boolean slim) {
        int arm=slim?16:21;
        return switch(part) {
            case HEAD -> new MinecraftBodyLayout.Box(203,16,42,40);
            case TORSO -> new MinecraftBodyLayout.Box(204,56,40,60);
            case RIGHT_ARM -> new MinecraftBodyLayout.Box(204-arm,56,arm,60);
            case LEFT_ARM -> new MinecraftBodyLayout.Box(244,56,arm,60);
            case RIGHT_LEG -> new MinecraftBodyLayout.Box(204,116,20,60);
            case LEFT_LEG -> new MinecraftBodyLayout.Box(224,116,20,60);
        };
    }
    static BodyPart part(double x,double y,boolean slim) {
        for(var part:BodyPart.values())if(box(part,slim).contains(x,y))return part;
        return null;
    }
    static int armor(BodyPart part,double y) {
        return switch(part) {
            case HEAD -> 5;
            case TORSO -> 6;
            case RIGHT_LEG, LEFT_LEG -> y<155?7:8;
            case LEFT_ARM, RIGHT_ARM -> 45;
        };
    }
}
