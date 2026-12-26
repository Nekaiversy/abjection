package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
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
    private List<Segment> previous,current;
    private AABB box;
    private long sampleTick;
    private int span=1;

    RagBody(int id,Appearance look,RagPhysics physics,long tick,long expires) {
        this.id=id; this.look=look; this.physics=physics; this.expires=expires; born=tick;
    }
    public int id(){return id;}
    public boolean dead(){return look.dead();}
    public UUID owner(){return look.owner();}
    public RagPhysics physics(){return physics;}
    public List<Segment> segments(){return physics==null?current:physics.segments();}
    public AABB bounds(){return physics==null?box:physics.bounds();}
    public Appearance appearance(){return look;}

    void receive(List<Segment> incoming,long tick) {
        previous=current==null?incoming:current;
        current=incoming;
        span=Math.clamp((int)(tick-sampleTick),1,4);
        sampleTick=tick;
        box=incoming.getFirst().bounds();
        for(int i=1;i<incoming.size();i++)box=box.minmax(incoming.get(i).bounds());
    }
    public List<Segment> renderPose(long tick,float partial) {
        float t=Math.clamp((tick-sampleTick+partial)/span,0,1);
        if(t>=1||previous==current||previous.size()!=current.size())return current;
        List<Segment> result=new ArrayList<>(current.size());
        for(int i=0;i<current.size();i++) {
            Segment a=previous.get(i),b=current.get(i);
            result.add(new Segment(b.name(),b.part(),b.parent(),a.center().lerp(b.center(),t),b.half(),
                    new Quaternionf(a.rotation()).slerp(b.rotation(),t)));
        }
        return result;
    }
    public float opacity(long now,float partial) {
        return dead()?Math.clamp((expires-now-partial)/14f,0,1):1;
    }
}
