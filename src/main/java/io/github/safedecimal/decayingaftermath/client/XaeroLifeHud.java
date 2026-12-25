package io.github.safedecimal.decayingaftermath.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;

/** Optional Xaero 26.4 bridge: the actual map rectangle, including HUD editor offsets. */
final class XaeroLifeHud {
    private static Object module;
    private static Method sessionMethod,activeMethod,rectangleMethod;
    private static Field x,y,w,h;
    private static boolean unavailable;
    private XaeroLifeHud() {}
    static int[] corner(int width,int height,int hudWidth) {
        int[] fallback={10,10};
        if(unavailable||!(FabricLoader.getInstance().isModLoaded("xaerominimap")||FabricLoader.getInstance().isModLoaded("xaerominimapfair")))return fallback;
        try {
            if(module==null) {
                module=Class.forName("xaero.hud.minimap.BuiltInHudModules").getField("MINIMAP").get(null);
                sessionMethod=module.getClass().getMethod("getCurrentSession");
                rectangleMethod=module.getClass().getMethod("getPushState");
                Class<?> bounds=rectangleMethod.getReturnType();
                x=bounds.getField("x");y=bounds.getField("y");w=bounds.getField("w");h=bounds.getField("h");
            }
            Object session=sessionMethod.invoke(module);
            if(session==null)return fallback;
            if(activeMethod==null)activeMethod=session.getClass().getMethod("isActive");
            if(!Boolean.TRUE.equals(activeMethod.invoke(session)))return fallback;
            Object bounds=rectangleMethod.invoke(module);
            int left=x.getInt(bounds),top=y.getInt(bounds),mapWidth=w.getInt(bounds),mapHeight=h.getInt(bounds);
            if(mapWidth<=0||mapHeight<=0)return fallback;
            int bx=left+mapWidth+7,by=top+4;
            if(bx+hudWidth>width-6) {
                bx=left;by=top+mapHeight+7;
                if(by+14>height-6){bx=left-hudWidth-7;by=top+4;}
            }
            return new int[]{Math.clamp(bx,6,Math.max(6,width-hudWidth-6)),Math.clamp(by,6,Math.max(6,height-20))};
        } catch(ReflectiveOperationException|RuntimeException|LinkageError ex) {
            unavailable=true;return fallback;
        }
    }
}
