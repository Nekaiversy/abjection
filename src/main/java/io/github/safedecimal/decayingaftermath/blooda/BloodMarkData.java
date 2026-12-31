package io.github.safedecimal.decayingaftermath.blooda;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.safedecimal.decayingaftermath.blooda.BloodDelta.Mark;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/** Per-dimension surface marks. Runtime IDs belong to the current Field, never the save. */
final class BloodMarkData extends SavedData {
    private static final int MAX_MARKS=4096; // Hard ceiling, even if the configured limit changed since saving.
    private static final Codec<Mark> MARK=RecordCodecBuilder.<Mark>create(i->i.group(
            Vec3.CODEC.fieldOf("point").forGetter(Mark::point),
            Direction.CODEC.fieldOf("face").forGetter(Mark::face),
            Codec.INT.fieldOf("kind").forGetter(Mark::kind),
            Codec.FLOAT.fieldOf("size").forGetter(Mark::size),
            Codec.FLOAT.fieldOf("yaw").forGetter(Mark::yaw),
            Codec.LONG.fieldOf("touched").forGetter(Mark::touched),
            Codec.INT.fieldOf("strength").forGetter(Mark::strength),
            Codec.INT.fieldOf("rgb").forGetter(Mark::rgb)
    ).apply(i,(point,face,kind,size,yaw,touched,strength,rgb)->
            new Mark(0,point,face,kind,size,yaw,touched,strength,rgb)))
            .validate(m->valid(m)?DataResult.success(m):DataResult.error(()->"Invalid blood mark"));
    static final Codec<BloodMarkData> CODEC=MARK.listOf(0,MAX_MARKS).fieldOf("marks").codec()
            .xmap(BloodMarkData::new,BloodMarkData::snapshot);
    // 26.4.1 calls the fixer unconditionally. Command storage carries opaque, user-defined NBT.
    private static final SavedDataType<BloodMarkData> TYPE=new SavedDataType<>(
            Identifier.fromNamespaceAndPath("abjection","blood_marks"),()->new BloodMarkData(List.of()),
            CODEC,DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private static boolean valid(Mark m) {
        Vec3 p=m.point();
        return Math.abs(p.x)<=30_000_000 && Math.abs(p.z)<=30_000_000 && Math.abs(p.y)<=2048
                && m.kind()>=0 && m.kind()<=10 && m.size()>0 && m.size()<=2 && Float.isFinite(m.yaw())
                && (m.kind()!=BloodDelta.RUNOFF || m.yaw()>0 && m.yaw()<=3)
                && m.touched()>=0 && m.strength()>=0 && m.strength()<=255 && m.rgb()>=0 && m.rgb()<=0xffffff;
    }

    private List<Mark> saved;
    private Collection<Mark> live;

    BloodMarkData(List<Mark> marks) {
        saved=List.copyOf(marks);
        live=saved;
    }

    static void attach(ServerLevel level,BloodFloor floor) {
        level.getDataStorage().computeIfAbsent(TYPE).restore(floor,level.getGameTime());
    }

    void restore(BloodFloor floor,long now) {
        floor.restore(saved,now);
        live=floor.marks.values();
        if (live.size()!=saved.size()) setDirty(); // Expired marks or a lower configured limit.
        saved=List.copyOf(live); // Baseline with freshly allocated IDs.
    }

    // Vanilla asks on save, not every tick. Immutable Mark replacements include same-ID merges.
    @Override public boolean isDirty() {
        if (super.isDirty() || live.size()!=saved.size()) return true;
        int index=0;
        for (Mark m:live) if (m!=saved.get(index++)) return true;
        return false;
    }

    // SavedDataStorage encodes on the server thread before dispatching the NBT to its I/O worker.
    private List<Mark> snapshot() {
        if (live==saved) return saved;
        saved=live.stream().filter(BloodMarkData::valid).limit(MAX_MARKS).toList();
        return saved;
    }
}
