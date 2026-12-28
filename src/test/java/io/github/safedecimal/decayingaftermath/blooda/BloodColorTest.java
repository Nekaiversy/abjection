package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import java.util.stream.IntStream;
import net.minecraft.resources.Identifier;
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

    private static int pigment(String mob, int stream) {
        return BloodColor.mob(Identifier.parse("minecraft:" + mob), stream, 1, 1);
    }

    private static int green(int rgb) { return (rgb >>> 8) & 255; }
    private static int blue(int rgb) { return rgb & 255; }
    private static int brightness(int rgb) { return red(rgb) + green(rgb) + blue(rgb); }

    @Test void speciesKeepTheirHueAcrossDropsPuddlesAndDrying() {
        for (int stream : new int[]{BloodDelta.VEIN, BloodDelta.CAPILLARY, BloodDelta.ARTERY}) {
            int creeper = pigment("creeper", stream);
            int zombie = pigment("zombie", stream);
            int allay = pigment("allay", stream);
            int warden = pigment("warden", stream);
            assertTrue(green(creeper) > green(zombie) + 65);
            assertTrue(green(allay) > 150 && red(allay) < green(allay));
            assertTrue(blue(warden) < 150 && blue(warden) > green(warden));
            for (int source : new int[]{creeper, zombie, allay, warden}) {
                for (int id = 0; id < 16; id++) {
                    int drop = BloodColor.vary(source, id / 15.);
                    int pool = BloodColor.deposit(source, id);
                    for (int rgb : new int[]{drop, pool}) {
                        for (long age : new long[]{0, 180, 360, 1200}) {
                            var shades = BloodColor.shades(rgb, age, 188);
                            assertTrue(brightness(shades.film()) > brightness(shades.body()));
                            assertTrue(brightness(shades.body()) > brightness(shades.deep()));
                            for (int layer : new int[]{shades.film(), shades.body(), shades.deep()}) {
                                assertEquals(188, layer >>> 24);
                                if (source == creeper || source == zombie)
                                    assertTrue(green(layer) > Math.max(red(layer), blue(layer)));
                                else assertTrue(blue(layer) > Math.max(red(layer), green(layer)));
                            }
                        }
                        assertTrue(brightness(BloodColor.aged(rgb, 360)) < brightness(rgb));
                    }
                }
            }
        }
    }

    @Test void flowAndOxygenRemainVisibleAcrossPigments() {
        for (String mob : new String[]{"creeper", "allay", "zombie", "warden", "enderman", "guardian",
                "spider", "ghast", "witch", "pig", "wolf", "salmon", "chicken", "horse"}) {
            int capillary = pigment(mob, BloodDelta.CAPILLARY);
            assertTrue(brightness(pigment(mob, BloodDelta.ARTERY)) > brightness(capillary), mob);
            assertTrue(brightness(pigment(mob, BloodDelta.VEIN)) < brightness(capillary), mob);
            int lowAir = BloodColor.mob(Identifier.parse("minecraft:" + mob), BloodDelta.CAPILLARY, 0, 1);
            assertTrue(brightness(lowAir) < brightness(capillary), mob);
        }
        for (String animal : new String[]{"pig", "cow", "wolf", "salmon", "chicken", "horse"}) {
            int rgb = pigment(animal, BloodDelta.CAPILLARY);
            assertTrue(red(rgb) > Math.max(green(rgb), blue(rgb)));
        }
        assertEquals(BloodColor.DEFAULT, BloodColor.mob(Identifier.parse("example:creeper"), BloodDelta.CAPILLARY, 1, 1));
    }
}
