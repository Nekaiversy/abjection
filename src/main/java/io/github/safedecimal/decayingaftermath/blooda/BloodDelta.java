package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One bounded server-to-client batch. A mark or subject id belongs to one level only. */
record BloodDelta(Identifier dimension, int markTicks, List<Subject> wounds, List<Mark> marks, List<Burst> bursts, List<Integer> gone)
        implements CustomPacketPayload {
    static final Type<BloodDelta> TYPE = new Type<>(Identifier.fromNamespaceAndPath("abjection","blooda_v2"));
    static final StreamCodec<RegistryFriendlyByteBuf,BloodDelta> CODEC =
            CustomPacketPayload.codec(BloodDelta::write,BloodDelta::read);
    static final int CUT=0, PUNCTURE=1, SCRAPE=2, BRUISE=3, BURN=4, STUMP=5;
    static final int POOL=0, LEFT=1, RIGHT=2, SLIME=3, STAIN=4, RUNOFF=5, PAW=6, HOOF=7, SEEP=8, SIDE=9, CEILING=10;
    static final int CLOUD=11; // transient client-only water dispersion
    static final int CAPILLARY=1, VEIN=2, ARTERY=3;
    static final int MAX_ROWS=512;

    /** Normalized local coordinates stay valid when an entity changes scale. */
    record Wound(String bone, BodyPart part, Vec3 position, Direction face, int kind, int size,
                 int stream, int pressure, int dressing, long born, int rgb) {
        Vec3 point(Segment segment) { return segment.toWorld(position.multiply(segment.half())); }
        Vec3 normal(Segment segment) { return segment.rotate(face.getUnitVec3()); }
        Wound flow(int type, int force, int wrap, int color) {
            // Closing a wound leaves its last blood visible while the stain dries.
            if (force==0) color=rgb;
            if (type==stream && force==pressure && wrap==dressing && color==rgb) return this;
            return new Wound(bone,part,position,face,kind,size,type,force,wrap,born,color);
        }
    }
    record Subject(int id, UUID owner, int entity, boolean corpse, int bpm, List<Wound> lesions) {}
    record Mark(int id, Vec3 point, Direction face, int kind, float size, float yaw, long touched, int strength, int rgb) {}
    record Burst(Vec3 point, Vec3 normal, String material, int intensity, int rgb) {}

    @Override public Type<BloodDelta> type() { return TYPE; }
    private static void vec(RegistryFriendlyByteBuf b,Vec3 v) {
        b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z);
    }
    private static Vec3 vec(RegistryFriendlyByteBuf b) { return new Vec3(b.readDouble(),b.readDouble(),b.readDouble()); }
    private static void unit(RegistryFriendlyByteBuf b, Vec3 v) {
        b.writeByte((int)Math.round(127*v.x)); b.writeByte((int)Math.round(127*v.y)); b.writeByte((int)Math.round(127*v.z));
    }
    private static Vec3 unit(RegistryFriendlyByteBuf b) { return new Vec3(b.readByte()/127.,b.readByte()/127.,b.readByte()/127.); }

    private void write(RegistryFriendlyByteBuf b) {
        b.writeUtf(dimension.toString());
        b.writeVarInt(markTicks);
        b.writeVarInt(wounds.size());
        for (var s : wounds) {
            b.writeVarInt(s.id); b.writeUUID(s.owner); b.writeVarInt(s.entity); b.writeBoolean(s.corpse);
            b.writeByte(s.bpm); b.writeByte(s.lesions.size());
            for (var w : s.lesions) {
                b.writeUtf(w.bone,128); b.writeByte(w.part.ordinal()); unit(b,w.position);
                b.writeByte(w.face.get3DDataValue()); b.writeByte(w.kind); b.writeByte(w.size);
                b.writeByte(w.stream); b.writeByte(w.pressure); b.writeByte(w.dressing); b.writeVarLong(w.born);
                b.writeMedium(w.rgb);
            }
        }
        b.writeVarInt(marks.size());
        for (var m : marks) {
            b.writeVarInt(m.id); vec(b,m.point); b.writeByte(m.face.get3DDataValue()); b.writeByte(m.kind);
            b.writeFloat(m.size); b.writeFloat(m.yaw); b.writeVarLong(m.touched); b.writeByte(m.strength);
            b.writeMedium(m.rgb);
        }
        b.writeVarInt(bursts.size());
        for (var p : bursts) {
            vec(b,p.point); unit(b,p.normal); b.writeUtf(p.material,32); b.writeByte(p.intensity);
            b.writeMedium(p.rgb);
        }
        b.writeVarInt(gone.size());
        for (int id : gone) b.writeVarInt(id);
    }

    private static int count(RegistryFriendlyByteBuf b) {
        int n=b.readVarInt();
        if (n<0 || n>MAX_ROWS) throw new IllegalArgumentException("Invalid BLooDA batch size");
        return n;
    }
    private static BloodDelta read(RegistryFriendlyByteBuf b) {
        var dim=Identifier.parse(b.readUtf());
        int lifetime=b.readVarInt();
        var subjects=new ArrayList<Subject>();
        var marks=new ArrayList<Mark>();
        var bursts=new ArrayList<Burst>();
        var gone=new ArrayList<Integer>();
        for (int i=count(b);i>0;i--) {
            int id=b.readVarInt(); UUID owner=b.readUUID(); int entity=b.readVarInt();
            boolean corpse=b.readBoolean(); int bpm=b.readUnsignedByte();
            var wounds=new ArrayList<Wound>();
            for (int j=b.readUnsignedByte();j>0;j--) {
                String bone=b.readUtf(128); var part=BodyPart.values()[b.readUnsignedByte()]; Vec3 pos=unit(b);
                var face=Direction.from3DDataValue(b.readUnsignedByte());
                wounds.add(new Wound(bone,part,pos,face,b.readUnsignedByte(),b.readUnsignedByte(),
                        b.readUnsignedByte(),b.readUnsignedByte(),b.readUnsignedByte(),b.readVarLong(),b.readUnsignedMedium()));
            }
            subjects.add(new Subject(id,owner,entity,corpse,bpm,List.copyOf(wounds)));
        }
        for (int i=count(b);i>0;i--) {
            int id=b.readVarInt(); Vec3 pos=vec(b); Direction face=Direction.from3DDataValue(b.readUnsignedByte());
            marks.add(new Mark(id,pos,face,b.readUnsignedByte(),b.readFloat(),b.readFloat(),b.readVarLong(),
                    b.readUnsignedByte(),b.readUnsignedMedium()));
        }
        for (int i=count(b);i>0;i--) bursts.add(new Burst(vec(b),unit(b),b.readUtf(32),b.readUnsignedByte(),b.readUnsignedMedium()));
        for (int i=count(b);i>0;i--) gone.add(b.readVarInt());
        return new BloodDelta(dim,lifetime,subjects,marks,bursts,gone);
    }
}
