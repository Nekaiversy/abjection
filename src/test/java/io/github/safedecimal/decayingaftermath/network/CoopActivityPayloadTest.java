package io.github.safedecimal.decayingaftermath.network;

import static org.junit.jupiter.api.Assertions.*;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

final class CoopActivityPayloadTest {
    private static RegistryFriendlyByteBuf buffer(){return new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);}

    @Test void fullSnapshotRoundTripsMultipleHelpersAndTheirActions() {
        var state=new CoopActivityNetwork.State(List.of(
                new CoopActivityNetwork.Entry("AideOne",CoopActivityNetwork.INVENTORY,-1,-1),
                new CoopActivityNetwork.Entry("AideTwo",CoopActivityNetwork.TREATMENT,2,3),
                new CoopActivityNetwork.Entry("AideThree",CoopActivityNetwork.CPR,-1,-1)));
        var buffer=buffer();
        try {
            CoopActivityNetwork.State.CODEC.encode(buffer,state);
            assertEquals(state,CoopActivityNetwork.State.CODEC.decode(buffer));
            assertEquals(0,buffer.readableBytes());
        } finally {buffer.release();}
    }

    @Test void wirePayloadCapsHelperCountAndSnapshotsAreImmutable() {
        var entries=new ArrayList<CoopActivityNetwork.Entry>();
        for(int i=0;i<12;i++)entries.add(new CoopActivityNetwork.Entry("Helper"+i,CoopActivityNetwork.CHECKING,-1,-1));
        var state=new CoopActivityNetwork.State(entries);
        entries.clear();
        assertEquals(12,state.entries().size());
        assertThrows(UnsupportedOperationException.class,()->state.entries().clear());
        var buffer=buffer();
        try {
            CoopActivityNetwork.State.CODEC.encode(buffer,state);
            assertEquals(8,CoopActivityNetwork.State.CODEC.decode(buffer).entries().size());
            assertEquals(0,buffer.readableBytes());
        } finally {buffer.release();}
    }
}
