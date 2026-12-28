package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import io.github.safedecimal.decayingaftermath.server.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;
import org.joml.Quaternionf;

/** A body has its own lifetime and never owns an inventory or a second living entity. */
public final class RagBody {
    public record Appearance(UUID owner,int entity,Identifier type,boolean dead,boolean player,
            int mounts,List<Integer> care,Map<EquipmentSlot,ItemStack> equipment,List<DataValue<?>> variant) {
        // Fragments have a skin owner but no corresponding world entity to replace or hide.
        public boolean fragment() { return dead && entity==-1; }
        static Appearance fragmentOf(LivingEntity e) {
            var original=capture(e,true);
            return new Appearance(original.owner,-1,original.type,true,original.player,original.mounts&~15,
                    original.player ? io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload.ZERO_FLAGS : List.of(),
                    Map.of(),original.variant);
        }
        static Appearance capture(LivingEntity e,boolean dead) {
            var worn=new EnumMap<EquipmentSlot,ItemStack>(EquipmentSlot.class);
            for (var slot: EquipmentSlot.values()) {
                if(slot==EquipmentSlot.MAINHAND||slot==EquipmentSlot.OFFHAND)continue;
                ItemStack item=e.getItemBySlot(slot);
                if (item.isEmpty())continue;
                // A cosmetic frame must not replicate the contents of equipped storage.
                var copy=item.copyWithCount(1);
                copy.remove(DataComponents.CONTAINER);
                copy.remove(DataComponents.BUNDLE_CONTENTS);
                copy.remove(DataComponents.BLOCK_ENTITY_DATA);
                copy.remove(DataComponents.CUSTOM_DATA);
                worn.put(slot,copy);
            }
            List<Integer> care=List.of();
            int mounts=0;
            if(e instanceof ServerPlayer player) {
                mounts=ServerBriefcases.worn(player)&7;
                if(ServerBackpackSystem.hasBackpack(player)) mounts|=8;
                for(var layer:net.minecraft.world.entity.player.PlayerModelPart.values())
                    if(player.isModelPartShown(layer))mounts|=16<<layer.ordinal();
                care=MedicalVisualNetwork.flagsFor(ServerMedicalSystem.get(player).snapshot());
            }
            var data=e instanceof ServerPlayer ? null:e.getEntityData().getNonDefaultValues();
            return new Appearance(e.getUUID(),e.getId(),BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()),dead,
                    e instanceof ServerPlayer,mounts,List.copyOf(care),Map.copyOf(worn),data==null?List.of():List.copyOf(data));
        }
    }

    private final int id;
    Appearance look;
    final RagPhysics physics;
    final Set<UUID> watchers=new HashSet<>();
    List<Segment> lastSent;
    long expires, born, lastSound;
    boolean manual;
    double peakY;
    private record Sample(long tick, List<Segment> pose) {}
    private final ArrayDeque<Sample> samples=new ArrayDeque<>(6);
    private List<Segment> current,displayed;
    private double[] padding;
    private int[] owners;
    private AABB box;
    private double clockOffset,playhead,interval,lastRender=Double.NaN;

    RagBody(int id,Appearance look,RagPhysics physics,long tick,long expires) {
        this.id=id; this.look=look; this.physics=physics; this.expires=expires; born=tick;
        if(physics!=null)updateAppearance(look);
    }

    void updateAppearance(Appearance next) {
        look=next;
        // Resend geometry to existing viewers, keeping them registered for removal packets.
        lastSent=null;
        if(!look.player())return;
        var pose=segments();
        padding=new double[pose.size()];
        for(int i=0;i<pose.size();i++){
            var part=pose.get(i);
            padding[i]=RagPlayerLayers.of(part.name(),part.part()).padding(part,look);
        }
        if(physics!=null)physics.fit(padding);
    }
    public int id(){return id;}
    public boolean dead(){return look.dead();}
    public UUID owner(){return look.owner();}
    public RagPhysics physics(){return physics;}
    public List<Segment> segments(){return physics==null?current:physics.segments();}
    public AABB bounds(){return physics==null?box:physics.bounds();}
    public Appearance appearance(){return look;}

    void receive(List<Segment> incoming,long serverTick,long localTick) {
        // Arrival intervals can alternate between zero and two ticks on a healthy 20 TPS server.
        // Keep the authoritative pose for picking, and a short server-timed history for rendering.
        long gap=samples.isEmpty()?0:serverTick-samples.getLast().tick;
        boolean same=current!=null && current.size()==incoming.size() && sameRig(current,incoming);
        if(!same || gap<=0 || gap>5){
            samples.clear();
            if(gap>5 && same)samples.add(new Sample(serverTick-1,current));
            playhead=serverTick-(samples.isEmpty()?0:1);
            clockOffset=serverTick-localTick;
            interval=samples.isEmpty()?0:1;
            lastRender=Double.NaN;
        }else{
            clockOffset+=Math.clamp(serverTick-localTick-clockOffset,-.08,.08);
            interval=interval==0?gap:interval+.25*(gap-interval);
        }
        if(samples.size()==6)samples.removeFirst();
        samples.addLast(new Sample(serverTick,incoming));
        if(!same)owners=RagAttachments.owners(incoming);
        current=incoming;
        box=incoming.getFirst().bounds();
        for(int i=1;i<incoming.size();i++)box=box.minmax(incoming.get(i).bounds());
    }
    public List<Segment> renderPose(long tick,float partial) {
        if(samples.isEmpty())return segments();
        double now=tick+(double)partial;
        if(now==lastRender)return displayed;
        // Use the same interpolated frame for the camera, mesh, debug boxes and wounds.
        // A change in packet cadence must not jump the playhead by several ticks in one frame.
        double target=now+clockOffset-interval-.5;
        if(!Double.isNaN(lastRender))target=Math.min(target,playhead+1.25*Math.max(0,now-lastRender));
        lastRender=now;
        playhead=Math.max(playhead,samples.getFirst().tick);
        playhead=Math.max(playhead,Math.min(samples.getLast().tick,target));
        while(samples.size()>1){
            var from=samples.removeFirst();
            var to=samples.getFirst();
            long span=to.tick-from.tick;
            if(playhead>=to.tick)continue;
            samples.addFirst(from);
            float t=(float)((playhead-from.tick)/span);
            return displayed=t<=0?from.pose:interpolate(from.pose,to.pose,t);
        }
        return displayed=current;
    }

    public List<Segment> visiblePose(){return displayed==null?segments():displayed;}

    private static boolean sameRig(List<Segment> before,List<Segment> after) {
        for(int i=0;i<after.size();i++){
            var a=before.get(i);
            var b=after.get(i);
            if(!a.name().equals(b.name()) || a.parent()!=b.parent() || a.part()!=b.part() || !a.slice().equals(b.slice()))return false;
        }
        return true;
    }

    private List<Segment> interpolate(List<Segment> from,List<Segment> to,float t) {
        List<Segment> result=new ArrayList<>(to.size());
        for(int i=0;i<to.size();i++) {
            if(owners[i]!=i){
                result.add(null);
                continue;
            }
            Segment a=from.get(i),b=to.get(i);
            var center=a.center().lerp(b.center(),t);
            var rotation=new Quaternionf(a.rotation()).slerp(b.rotation(),t);
            if(look.player() && b.part().isLimb()){
                // A rotating corner can dip below both valid server poses between packets.
                double pad=padding[i];
                double floor=Math.min(a.center().y-a.verticalExtent(a.rotation(),pad),
                        b.center().y-b.verticalExtent(b.rotation(),pad));
                double lift=floor+b.verticalExtent(rotation,pad)-center.y;
                if(lift>0)center=center.add(0,lift,0);
            }
            result.add(b.moved(center,rotation));
        }
        for(int i=0;i<to.size();i++){
            int owner=owners[i];
            if(owner==i)continue;
            Segment a=from.get(i), b=to.get(i);
            Segment before=from.get(owner), after=to.get(owner), anchor=result.get(owner);
            // Interpolate the small packet rounding differences in the owner's frame.
            // A world-space lerp would cut across the arc swept out by the face.
            Vec3 local=before.toLocal(a.center()).lerp(after.toLocal(b.center()),t);
            var rotation=new Quaternionf(before.rotation()).conjugate().mul(a.rotation())
                    .slerp(new Quaternionf(after.rotation()).conjugate().mul(b.rotation()),t);
            result.set(i,b.moved(anchor.toWorld(local),
                    new Quaternionf(anchor.rotation()).mul(rotation).normalize()));
        }
        return result;
    }
    public float opacity(long now,float partial) {
        return dead()?Math.clamp((expires-now-partial)/14f,0,1):1;
    }
}
