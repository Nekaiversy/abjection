package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The injured pose feeds rendering, ray casts, surface blood and the final physics pose. */
final class MobPosture {
    private MobPosture() {}

    static List<Segment> trim(List<Segment> original, MobInjuries.State state) {
        var result=new ArrayList<Segment>(original.size());
        int[] indices=new int[original.size()];
        Arrays.fill(indices,-1);
        boolean[] lost=new boolean[original.size()];
        for (int i=0;i<original.size();i++) {
            var s=original.get(i);
            if (s.parent()>=0 && lost[s.parent()]) {
                lost[i]=true;
                continue;
            }
            if (i>0) for (var cut:state.losses()) if (cut.name().equals(s.name())) {
                lost[i]=true;
                if (cut.keep()>0) s=s.crop(0,cut.keep());
                else s=null;
                break;
            }
            if (s==null) continue;
            indices[i]=result.size();
            result.add(s.parent()<0?s:s.reparent(indices[s.parent()]));
        }
        return List.copyOf(result);
    }

    /** Take just the detached subtree and rebuild every parent index in the smaller rig. */
    static List<Segment> detached(List<Segment> pose, int root, int from) {
        if (root<=0 || root>=pose.size()) return List.of();
        int[] indices=new int[pose.size()];
        Arrays.fill(indices,-1);
        var result=new ArrayList<Segment>();
        for (int i=root;i<pose.size();i++) {
            var s=pose.get(i);
            if (i==root) s=s.crop(from,s.slice().end()).reparent(-1);
            else if (s.parent()<0 || indices[s.parent()]<0) continue;
            else s=s.reparent(indices[s.parent()]);
            indices[i]=result.size();
            result.add(s);
        }
        return List.copyOf(result);
    }

    static List<Segment> apply(List<Segment> pose, MobInjuries.State state, Vec3 feet, Quaternionf frame,
                                long now, float age, float stride, boolean moving) {
        if (state.losses().isEmpty() || pose.isEmpty()) return pose;
        var parts=trim(pose,state);
        int paws=state.count(MobInjuries.Role.PAW);
        if (state.count(MobInjuries.Role.LEG)==0 && paws==0) return parts;
        boolean flat=state.prone(now);
        boolean horizontal=flat && paws==0;
        boolean crawl=state.crawling() && moving && !state.armless();
        float phase=age*.36f;
        float side=state.missing(BodyPart.LEFT_LEG)?1:-1;
        float lean=flat ? (horizontal?Mth.HALF_PI:.08f) : .08f+.04f*Math.abs(stride);
        float roll=horizontal ? (crawl?.07f*Mth.sin(phase):0) : -side*(.105f+.042f*stride);
        var tilt=new Quaternionf(frame).rotateX(lean).rotateZ(roll).mul(new Quaternionf(frame).conjugate());
        Vec3 pivot=parts.getFirst().center();
        var tilted=new ArrayList<Segment>(parts.size());
        double floor=Double.POSITIVE_INFINITY;
        for (var s:parts) {
            Vec3 relative=Segment.transform(tilt,s.center().subtract(pivot),1);
            Vec3 center=pivot.add(relative);
            var rotation=new Quaternionf(tilt).mul(s.rotation());
            if (horizontal && s.part().isArm()) {
                // Preserve the shoulder pivot while each remaining hand reaches, plants and pulls.
                float sign=s.part()==BodyPart.LEFT_ARM?1:-1;
                float pull=crawl ? sign*Mth.sin(phase) : 0;
                Vec3 shoulder=center.add(Segment.transform(rotation,new Vec3(0,s.half().y,0),1));
                rotation=new Quaternionf(frame).rotateY(sign*(.17f+.14f*pull))
                        .rotateX(-1.23f+.35f*pull);
                center=shoulder.add(Segment.transform(rotation,new Vec3(0,-s.half().y,0),1));
            } else if (horizontal && ModelRig.leaf(s.name()).equals("head")) {
                rotation=new Quaternionf(frame).rotateX(.18f);
            }
            var part=s.moved(center,rotation);
            floor=Math.min(floor,center.y-part.verticalExtent(rotation,0));
            tilted.add(part);
        }
        double offset=feet.y+.006-floor;
        for (int i=0;i<tilted.size();i++) {
            var part=tilted.get(i);
            tilted.set(i,part.moved(part.center().add(0,offset,0),part.rotation()));
        }
        return List.copyOf(tilted);
    }
}
