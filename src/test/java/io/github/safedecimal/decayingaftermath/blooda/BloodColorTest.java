package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BloodColorTest {
    private static int red(int argb) { return (argb >>> 16) & 255; }

    @Test void wetAndDryShadesKeepTheirContrastAndOpacity() {
        var wet = BloodColor.shades(BloodColor.DEFAULT, 0, 181);
        var dry = BloodColor.shades(BloodColor.DEFAULT, 360, 181);
        for (var tint : new BloodColor.Shades[]{wet, dry}) {
            assertTrue(red(tint.film()) > red(tint.body()));
            assertTrue(red(tint.body()) > red(tint.deep()));
            assertEquals(181, tint.film() >>> 24);
            assertEquals(181, tint.body() >>> 24);
            assertEquals(181, tint.deep() >>> 24);
        }
        assertTrue(red(wet.film()) - red(wet.deep()) > 60);
        assertTrue(red(wet.film()) > red(dry.film()));
        assertTrue(red(wet.body()) > red(dry.body()));
        assertTrue(red(wet.deep()) > red(dry.deep()));
        assertEquals(dry, BloodColor.shades(BloodColor.DEFAULT, 1200, 181));
    }

    @Test void variationDoesNotHideTheTypeOfBleeding() {
        var body = new BodyModel().snapshot();
        int arterial = BloodColor.player(body, new BleedProfile(0,0,1));
        int capillary = BloodColor.player(body, new BleedProfile(1,0,0));
        int venous = BloodColor.player(body, new BleedProfile(0,1,0));
        for (int i = 0; i < 16; i++) {
            assertTrue(red(BloodColor.deposit(arterial,i)) > red(BloodColor.deposit(capillary,i)));
            assertTrue(red(BloodColor.deposit(capillary,i)) > red(BloodColor.deposit(venous,i)));
        }
        assertTrue(red(BloodColor.vary(capillary,0)) > red(BloodColor.vary(capillary,1)));
    }

    @Test void poolVariationsAreStableAcrossFrames() {
        int[] first = IntStream.range(0,32).map(i -> BloodColor.deposit(BloodColor.DEFAULT,i)).toArray();
        assertTrue(IntStream.of(first).distinct().count() >= 8);
        for (int i = first.length-1; i >= 0; i--)
            assertEquals(first[i], BloodColor.deposit(BloodColor.DEFAULT,i));
    }
}
