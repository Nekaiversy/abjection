package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class DeathBlackoutTest {
    @Test void noEarlyAckAndBoundedWaitForMissingAudio() throws IOException {
        int duration=AftermathPolicy.DEATH_MILLIS;
        assertEquals(duration,(int)Math.ceil(oggSeconds("death_music")*1000));
        assertFalse(AftermathPolicy.blackoutComplete(duration-1,true));
        assertTrue(AftermathPolicy.blackoutComplete(duration,true));
        assertFalse(AftermathPolicy.blackoutComplete(duration,false));
        assertTrue(AftermathPolicy.blackoutComplete(duration+5000,false));
        assertEquals(20,AftermathPolicy.SURPRISE_ODDS);
    }

    @Test void movieUsesElapsedTimeAndKeepsItsLastFrameThroughAudioEnd() throws IOException {
        assertEquals(DeathSurprise.DURATION_NANOS/1e9,oggSeconds("death_surprise"),.002);
        assertEquals(0,DeathSurprise.frameAt(0));
        assertEquals(30,DeathSurprise.frameAt(1_000_000_000L));
        assertEquals(525,DeathSurprise.frameAt(17_500_000_000L));
        assertEquals(DeathSurprise.FRAMES-1,DeathSurprise.frameAt(DeathSurprise.DURATION_NANOS));
    }

    @Test void everyBundledFrameFitsTheStreamingDecoder() throws IOException {
        try(var frames=new ZipInputStream(getClass().getResourceAsStream(DeathSurprise.RESOURCE))) {
            for(int i=0;i<DeathSurprise.FRAMES;i++) {
                var entry=frames.getNextEntry();
                assertNotNull(entry);
                byte[] jpeg=frames.readAllBytes();
                assertTrue(jpeg.length>0 && jpeg.length<=32768);
                if(i%30==0 || i==DeathSurprise.FRAMES-1) {
                    var image=ImageIO.read(new ByteArrayInputStream(jpeg));
                    assertEquals(DeathSurprise.SIZE,image.getWidth());
                    assertEquals(DeathSurprise.SIZE,image.getHeight());
                }
            }
            assertNull(frames.getNextEntry());
        }
    }

    // Final Ogg page granule = samples per channel. Read both actual Vorbis assets.
    private double oggSeconds(String name) throws IOException {
        try(var stream=getClass().getResourceAsStream("/assets/abjection/sounds/"+name+".ogg")) {
            var bytes=ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            int rate=bytes.getInt(27+Byte.toUnsignedInt(bytes.get(26))+12);
            for(int p=bytes.limit()-27;p>=0;p--) {
                if(bytes.getInt(p)==0x5367674f && (bytes.get(p+5)&4)!=0) return bytes.getLong(p+6)/(double)rate;
            }
            throw new IOException("Missing final Ogg page in "+name);
        }
    }
}
