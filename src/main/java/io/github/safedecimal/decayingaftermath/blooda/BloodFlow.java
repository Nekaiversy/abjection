package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import net.minecraft.world.phys.Vec3;
import io.github.safedecimal.decayingaftermath.medical.DamageKind;
import static io.github.safedecimal.decayingaftermath.blooda.BloodDelta.*;

/** Gameplay flow units. Transfer is server-owned and independent of visibility or particle limits. */
final class BloodFlow {
    private BloodFlow() {}

    record Contact(Wound wound,boolean detached) {}

    /** A surviving limb always starts at zero. The removed interval tells us its old end,
     * including when a stump has been shortened a second time. Preserve the world contact. */
    static Contact partition(Wound w,Segment.Slice removed) {
        if (removed.start()==0) return new Contact(w,true);
        var p=w.position();
        double along=(1-p.y)*.5*removed.end();
        boolean off=along>=removed.start();
        int start=off?removed.start():0;
        int length=off?removed.end()-start:removed.start();
        var point=new Vec3(p.x,Math.clamp(1-2*(along-start)/length,-1,1),p.z);
        return new Contact(new Wound(w.bone(),w.part(),point,w.face(),w.kind(),w.size(),
                w.stream(),w.pressure(),w.dressing(),w.born(),w.rgb()),off);
    }

    static int mobStream(int kind,float damage) {
        var type = switch (kind) {
            case CUT -> DamageKind.CUT;
            case PUNCTURE -> DamageKind.PUNCTURE;
            case SCRAPE -> DamageKind.FALL_IMPACT;
            default -> DamageKind.BLUNT;
        };
        var flow = BleedProfile.fromImpact(type,damage);
        return flow.arterial()>0 ? ARTERY : flow.venous()>0 ? VEIN : flow.capillary()>0 ? CAPILLARY : 0;
    }

    static int pressure(BleedProfile channel) {
        if (channel.arterial()>0) return Math.clamp(7+Math.round(channel.arterial()*112),8,32);
        if (channel.venous()>0) return Math.clamp(3+Math.round(channel.venous()*70),4,16);
        if (channel.capillary()>0) return channel.capillary()<.035f ? 1 : 2;
        return 0;
    }

    static int initial(int stream, int size) {
        return switch (stream) {
            case ARTERY -> Math.clamp(size+6,14,32);
            case VEIN -> Math.clamp(size-2,4,16);
            case CAPILLARY -> size<9 ? 1 : 2;
            default -> 0;
        };
    }

    static int clotTicks(int stream, int size) {
        return switch (stream) {
            case ARTERY -> 180+size*16;
            case VEIN -> 90+size*12;
            default -> 36+size*6;
        };
    }

    static int clotted(int stream, int size, long age) {
        return Math.round(initial(stream,size) * Math.clamp(1f-(float)age/clotTicks(stream,size),0,1));
    }

    // No circulation after death. Wounds drain under gravity and clot, even if a body is moved.
    static int passive(int stream, int size, int previous, long age, float remaining) {
        if (remaining<=0 || previous<=0) return 0;
        float head = Math.min(1,remaining*4);
        float open = Math.clamp(1f-(float)age/clotTicks(stream,size),0,1);
        return Math.min(previous, Math.round(initial(stream,size)*.72f*open*head));
    }

    static float rate(int stream, int pressure) {
        return pressure * switch (stream) {
            case ARTERY -> .000155f;
            case VEIN -> .000043f;
            case CAPILLARY -> .000008f;
            default -> 0;
        };
    }

    static float spend(float available, float outflow, float capacity) {
        return Math.max(0, available - Math.max(0,outflow)/Math.max(.25f,capacity));
    }

    static int burst(int stream,int size) {
        return switch (stream) {
            case ARTERY -> Math.min(64,size*2+16);
            case VEIN -> size;
            default -> 0;
        };
    }

    /** First few ticks of each beat produce the jet. A corpse has neither a beat nor a jet. */
    static int drops(int stream, int force, int bpm, long age) {
        if (force<=0 || age<0) return 0;
        if (stream==CAPILLARY) return age>0 && age%(force==1 ? 90 : 65)==0 ? 1 : 0;
        if (stream==ARTERY && bpm>0) {
            int beat=Math.max(5,1200/bpm);
            int phase=(int)(age%beat);
            if (phase<Math.min(5,beat-1)) return Math.max(1,2+force/6-phase/2);
            return phase%4==0 ? 1 : 0;
        }
        int interval=switch (stream) {
            case ARTERY -> Math.max(2,7-force/4);
            case VEIN -> Math.max(2,7-force/3);
            default -> 0;
        };
        return interval>0 && age%interval==0 ? 1 : 0;
    }

    static float poolArea(int stream, int force) {
        return switch (stream) {
            case ARTERY -> .006f + force*.0027f;
            case VEIN -> .0025f + force*.0013f;
            default -> 0;
        };
    }
}
