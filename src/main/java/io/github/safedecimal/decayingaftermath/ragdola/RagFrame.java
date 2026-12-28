package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Geometry and appearance travel once. Further packets contain only changed segment transforms. */
record RagFrame(Identifier dimension,int id,int ttl,long tick,RagBody.Appearance look,List<Change> changes) implements CustomPacketPayload {
    static final Type<RagFrame> TYPE=new Type<>(Identifier.fromNamespaceAndPath("abjection","ragdola_v3"));
    static final StreamCodec<RegistryFriendlyByteBuf,RagFrame> CODEC=CustomPacketPayload.codec(RagFrame::write,RagFrame::read);
    @Override public Type<RagFrame> type(){return TYPE;}
    record Change(int index, Segment value) {}
    static RagFrame of(Identifier dimension,RagBody body,int ttl,long tick,boolean full) {
        var pose=body.segments();
        var edits=new ArrayList<Change>();
        for(int i=0;i<pose.size()&&ttl>0;i++) {
            Segment s=pose.get(i);
            if(!full&&body.lastSent!=null) {
                Segment before=body.lastSent.get(i);
                if(s.center().distanceToSqr(before.center())<1e-9 && Math.abs(s.rotation().dot(before.rotation()))>.9999999f)continue;
            }
            edits.add(new Change(i,s));
        }
        return new RagFrame(dimension,body.id(),ttl,tick,full?body.look:null,List.copyOf(edits));
    }
    private void write(RegistryFriendlyByteBuf b) {
        b.writeIdentifier(dimension); b.writeVarInt(id); b.writeVarInt(ttl); b.writeVarLong(tick);
        b.writeBoolean(look!=null);
        if(look!=null){
            b.writeUUID(look.owner()); b.writeVarInt(look.entity()); b.writeIdentifier(look.type());
            b.writeBoolean(look.dead()); b.writeBoolean(look.player()); b.writeVarInt(look.mounts());
            for(int flags:look.care())b.writeVarInt(flags);
            b.writeVarInt(look.equipment().size());
            look.equipment().forEach((slot,stack)->{b.writeEnum(slot);ItemStack.STREAM_CODEC.encode(b,stack);});
            b.writeVarInt(look.variant().size());
            for(var v:look.variant())v.write(b);
        }
        b.writeVarInt(changes.size());
        if(changes.isEmpty())return;
        Vec3 origin=changes.getFirst().value.center();
        b.writeDouble(origin.x);b.writeDouble(origin.y);b.writeDouble(origin.z);
        for(var c:changes) {
            var s=c.value;
            b.writeVarInt(c.index);
            if(look!=null) {
                b.writeUtf(s.name(),96);b.writeEnum(s.part());b.writeVarInt(s.parent()+1);
                b.writeByte(s.slice().start());b.writeByte(s.slice().end());
                b.writeFloat((float)s.half().x);b.writeFloat((float)s.half().y);b.writeFloat((float)s.half().z);
            }
            Vec3 d=s.center().subtract(origin);
            b.writeVarInt(zig(d.x)); b.writeVarInt(zig(d.y)); b.writeVarInt(zig(d.z));
            Quaternionf q=s.rotation();
            b.writeShort(Math.round(q.x*32767));b.writeShort(Math.round(q.y*32767));
            b.writeShort(Math.round(q.z*32767));b.writeShort(Math.round(q.w*32767));
        }
    }
    private static int zig(double v){int n=(int)Math.round(v*2048);return (n<<1)^(n>>31);}
    private static double unzig(int n){return ((n>>>1)^-(n&1))/2048.0;}
    private static int count(RegistryFriendlyByteBuf b,int max) {
        int n=b.readVarInt();
        if(n<0||n>max)throw new IllegalArgumentException("RAgDOLA frame too large");
        return n;
    }
    private static RagFrame read(RegistryFriendlyByteBuf b) {
        Identifier dimension=b.readIdentifier();int id=b.readVarInt(),ttl=b.readVarInt();long tick=b.readVarLong();
        RagBody.Appearance look=null;
        if(b.readBoolean()) {
            UUID owner=b.readUUID();int entity=b.readVarInt();Identifier type=b.readIdentifier();
            boolean dead=b.readBoolean(),player=b.readBoolean();int mounts=b.readVarInt();
            var care=new ArrayList<Integer>();
            if(player)for(int i=0;i<6;i++)care.add(b.readVarInt());
            var gear=new EnumMap<EquipmentSlot,ItemStack>(EquipmentSlot.class);
            for(int i=count(b,EquipmentSlot.values().length);i>0;i--)gear.put(b.readEnum(EquipmentSlot.class),ItemStack.STREAM_CODEC.decode(b));
            var data=new ArrayList<DataValue<?>>();
            for(int i=count(b,255);i>0;i--)data.add(DataValue.read(b,b.readUnsignedByte()));
            look=new RagBody.Appearance(owner,entity,type,dead,player,mounts,care,gear,data);
        }
        int n=count(b,256);
        var edits=new ArrayList<Change>(n);
        if(n>0) {
            Vec3 origin=new Vec3(b.readDouble(),b.readDouble(),b.readDouble());
            for(int i=0;i<n;i++) {
                int index=count(b,255);
                String name="";BodyPart part=BodyPart.TORSO;int parent=-1;Vec3 half=Vec3.ZERO;
                Segment.Slice slice=Segment.Slice.FULL;
                if(look!=null) {
                    name=b.readUtf(96);part=b.readEnum(BodyPart.class);parent=b.readVarInt()-1;
                    slice=new Segment.Slice(b.readUnsignedByte(),b.readUnsignedByte());
                    half=new Vec3(b.readFloat(),b.readFloat(),b.readFloat());
                }
                Vec3 center=origin.add(unzig(b.readVarInt()),unzig(b.readVarInt()),unzig(b.readVarInt()));
                var q=new Quaternionf(b.readShort(),b.readShort(),b.readShort(),b.readShort()).normalize();
                edits.add(new Change(index,new Segment(name,part,parent,center,half,q,slice)));
            }
        }
        return new RagFrame(dimension,id,ttl,tick,look,edits);
    }
}
