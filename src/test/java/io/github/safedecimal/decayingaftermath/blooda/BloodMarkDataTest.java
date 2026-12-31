package io.github.safedecimal.decayingaftermath.blooda;

import com.mojang.serialization.JsonOps;
import io.github.safedecimal.decayingaftermath.blooda.BloodDelta.Mark;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BloodMarkDataTest {
    private static Mark mark(int id,int kind,long touched) {
        return new Mark(id,new Vec3(-18.25,72,5.5),Direction.WEST,kind,.125f,
                kind==BloodDelta.RUNOFF?2.75f:-1.5f,touched,245,0x831526);
    }

    private static BloodFloor floor() {
        return new BloodFloor(null,new AtomicInteger(100)::incrementAndGet);
    }

    @Test void nbtKeepsAllKindsAndRunoffLengthButNotSessionIds() {
        var marks=IntStream.rangeClosed(0,10).mapToObj(kind->mark(kind+1,kind,900)).toList();
        var nbt=BloodMarkData.CODEC.encodeStart(NbtOps.INSTANCE,new BloodMarkData(marks)).getOrThrow();
        var data=BloodMarkData.CODEC.parse(NbtOps.INSTANCE,nbt).getOrThrow();
        var floor=floor();
        data.restore(floor,901);
        assertEquals(11,floor.marks.size());
        for (int kind=0;kind<=10;kind++) assertEquals(mark(101+kind,kind,900),floor.marks.get(101+kind));
        assertFalse(data.isDirty());
    }

    @Test void restoreDropsExpiredAndFutureMarksWithoutResettingGameTime() {
        long now=BloodFloor.LIFETIME*10L;
        var data=new BloodMarkData(List.of(mark(1,0,1),mark(2,0,now-23),mark(3,0,now+1)));
        var floor=floor();
        data.restore(floor,now);
        assertEquals(1,floor.marks.size());
        assertEquals(now-23,floor.marks.values().iterator().next().touched());
        assertTrue(data.isDirty());
    }

    @Test void saveDetectsInPlaceReplacementAndLastRemoval() {
        var data=new BloodMarkData(List.of(mark(1,0,10)));
        var floor=floor();
        data.restore(floor,10);
        assertFalse(data.isDirty());
        floor.marks.put(101,mark(101,0,12));
        assertTrue(data.isDirty());
        var nbt=BloodMarkData.CODEC.encodeStart(NbtOps.INSTANCE,data).getOrThrow();
        data.setDirty(false);
        assertFalse(data.isDirty());
        floor.marks.clear();
        assertTrue(data.isDirty());
        var restored=floor();
        BloodMarkData.CODEC.parse(NbtOps.INSTANCE,nbt).getOrThrow().restore(restored,13);
        assertEquals(mark(101,0,12),restored.marks.get(101));
        var empty=BloodMarkData.CODEC.encodeStart(NbtOps.INSTANCE,data).getOrThrow();
        var cleared=floor();
        BloodMarkData.CODEC.parse(NbtOps.INSTANCE,empty).getOrThrow().restore(cleared,13);
        assertTrue(cleared.marks.isEmpty());
    }

    @Test void rejectsMalformedRowsAndOversizedLists() {
        var runoff=mark(1,BloodDelta.RUNOFF,10);
        var json=BloodMarkData.CODEC.encodeStart(JsonOps.INSTANCE,new BloodMarkData(List.of(runoff))).getOrThrow();
        var row=json.getAsJsonObject().getAsJsonArray("marks").get(0).getAsJsonObject();
        assertFalse(row.has("id"));
        for (var field:List.of("kind","strength","size","yaw","rgb","touched")) {
            var original=row.get(field);
            row.addProperty(field,-1);
            assertTrue(BloodMarkData.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent(),field);
            row.add(field,original);
        }
        row.addProperty("yaw",Float.NaN);
        assertTrue(BloodMarkData.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent());
        var oversized=new BloodMarkData(Collections.nCopies(4097,runoff));
        assertTrue(BloodMarkData.CODEC.encodeStart(JsonOps.INSTANCE,oversized).error().isPresent());
    }
}
