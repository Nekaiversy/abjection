package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CinematicThoughtTest {
    @Test void glyphsArriveIndividuallyAndAnimateRatherThanOnlyAppearing() {
        var thought = new CinematicThought(); thought.begin("Нет прав");
        assertEquals(0, thought.glyph(0, 0).alpha());
        assertTrue(thought.advance(.04));
        var arriving = thought.glyph(0, 0);
        assertTrue(arriving.alpha() > 0 && arriving.alpha() < 1);
        assertNotEquals(0, arriving.yOffset());
        assertTrue(arriving.flash() > 0);
        assertEquals(0, thought.glyph(3, 0).alpha());
        thought.advance(.5);
        assertEquals(1, thought.glyph(0, 0).alpha(), .00001);
        assertEquals(0, thought.glyph(0, 0).yOffset(), .00001);
        assertEquals(1, thought.glyph(0, 0).scale(), .00001);
    }

    @Test void glyphChoreographyIsIndependentOfFrameRate() {
        var slow = new CinematicThought(); var fast = new CinematicThought();
        slow.begin("Открыть инвентарь"); fast.begin("Открыть инвентарь");
        for (int i = 0; i < 20; i++) slow.advance(.05);
        for (int i = 0; i < 120; i++) fast.advance(1d / 120);
        for (int i = 0; i < slow.size(); i++) {
            assertEquals(slow.glyph(i, 0).alpha(), fast.glyph(i, 0).alpha(), .00001);
            assertEquals(slow.glyph(i, 0).yOffset(), fast.glyph(i, 0).yOffset(), .00001);
        }
    }

    @Test void wholeCodePointsAreKeptAndWhitespaceDoesNotTriggerVoice() {
        var thought = new CinematicThought(); thought.begin("🙂 x");
        assertEquals(3, thought.size()); assertEquals("🙂", thought.text(0));
        assertTrue(thought.advance(.025));
        assertFalse(thought.advance(.03));
        assertTrue(thought.advance(.04));
    }

    @Test void messageHoldsThenFadesAndResetClearsIt() {
        var thought = new CinematicThought(); thought.begin("Нет");
        thought.advance(thought.duration() - .325);
        assertEquals(.5, thought.glyph(0, 0).alpha(), .00001);
        thought.advance(.4); assertFalse(thought.active());
        assertEquals(0, thought.glyph(0, 0).alpha());
        thought.begin("новое"); assertTrue(thought.active());
        thought.reset(); assertFalse(thought.active()); assertEquals(0, thought.size());
    }

    @Test void invalidElapsedTimeCannotCorruptAnimation() {
        var thought = new CinematicThought(); thought.begin("Тест");
        assertFalse(thought.advance(Double.NaN)); assertFalse(thought.advance(-1));
        assertEquals(0, thought.elapsed()); assertEquals(0, thought.glyph(0, Double.NaN).alpha());
        thought.begin(" "); assertFalse(thought.active());
        thought.begin(null); assertFalse(thought.active());
    }
}
