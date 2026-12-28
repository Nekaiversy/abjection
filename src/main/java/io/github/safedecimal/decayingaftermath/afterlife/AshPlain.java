package io.github.safedecimal.decayingaftermath.afterlife;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The same ground plan is available to the terrain generator and detached corpse renderer.
 * All souls arrive in the same clearing, facing the light in the arch. */
public final class AshPlain {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath("abjection","afterlife"));
    public static final int FLOOR=42, CELL=8, ARCH=13;
    private AshPlain() {}

    public static boolean contains(Level level) { return level!=null && LEVEL.equals(level.dimension()); }

    public static Vec3 arrival(long token) {
        double a=(token & 15)*Math.PI/8;
        return new Vec3(.5+Math.sin(a)*2.75, FLOOR, .5+Math.cos(a)*2.75);
    }

    /** Horizontal bearing to the shared lantern. Independent of the player's
     * height, so a hill or a jump cannot flip the direction on the clock. */
    public record Bearing(double dx,double dz,double distance) {
        public boolean arrived() { return distance<=2; }
        public float relativeAngle(float yaw) {
            return arrived()?0:(float)(Math.atan2(-dx,dz)-Math.toRadians(yaw));
        }
        public Vec3 spark(Vec3 from,double step) {
            double travel=Math.clamp(step,0,distance);
            double x=from.x+travel*dx, z=from.z+travel*dz;
            return new Vec3(x,height((int)Math.floor(x),(int)Math.floor(z))+.28,z);
        }
    }
    public static Bearing toArch(Vec3 from) {
        double x=.5-from.x, z=ARCH+.5-from.z, length=Math.hypot(x,z);
        return length<1e-6?new Bearing(0,0,0):new Bearing(x/length,z/length,length);
    }

    public static int hash(int x,int z) {
        int n=x*0x1f1f1f1f ^ Integer.rotateLeft(z*0x74b0dc51,13) ^ 0x624b57ed;
        n=(n^(n>>>16))*0x7feb352d;
        n=(n^(n>>>15))*0x846ca68b;
        return n^(n>>>16);
    }

    public record Site(int x, int z, int variant) {
        public boolean body() { return (variant&7)<5; }
        public boolean tree() { return (variant&7)>=5; }
        public boolean near(int bx,int bz) { return Math.abs(bx-x)<=1 && Math.abs(bz-z)<=1; }
    }

    /** Sites are inset by two blocks. Branches and bodies never need cross-chunk writes. */
    public static Site site(int cx,int cz) {
        int seed=hash(cx,cz);
        int x=cx*CELL+2+((seed>>>4)&3), z=cz*CELL+2+((seed>>>7)&3);
        // Keep the arrival ring and the arch open, with fallen travellers
        // on both sides of the paths rather than a bare plaza at the spawn.
        if ((cx==-1 || cx==0) && cz>=-1 && cz<=1) {
            x=cx==-1?(cz==0?-3:-5):(cz==0?4:5);
            z=cz<0?-5:cz==0?5:10;
            seed&=~7;
        }
        return new Site(x,z,seed);
    }

    public static boolean path(int x,int z) {
        return Math.abs(x-1.8*Math.sin(z*.115))<1.2 || Math.abs(z+1.9*Math.sin(x*.14))<.95;
    }

    public static int height(int x,int z) {
        Site s=site(Math.floorDiv(x,CELL),Math.floorDiv(z,CELL));
        if(s!=null && s.near(x,z)) return surface(s.x,s.z);
        return surface(x,z);
    }

    private static int surface(int x,int z) {
        double distance=Math.hypot(x,z);
        if (distance<18) return FLOOR;
        double hills=3.1*Math.sin(.071*x+.036*z)+2.5*Math.cos(.092*z-.03*x)
                +1.4*Math.sin(.18*x)*Math.cos(.147*z)+.65*Math.sin(.23*(x-z));
        return FLOOR+(int)Math.round(hills*Math.min(1,(distance-18)/27));
    }
}
