package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.CrisisClickPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CrisisButtonTest {
    private static BodySnapshot body(BodySnapshot.Mode mode, float oxygen, int cardiac, boolean asleep) {
        var b = new BodyModel().snapshot();
        return new BodySnapshot(b.condition(), b.blood(), oxygen, b.pain(), b.drug(), b.bpm(), mode,
                .6f, b.energy(), b.consciousness(), b.parts(), b.survival(), b.bloodGroup(), cardiac, 1, asleep, 0);
    }

    @Test void onlyLiveFatalCrisesQualify() {
        assertFalse(CrisisConfirmation.eligible(null));
        assertFalse(CrisisConfirmation.eligible(body(BodySnapshot.Mode.CONSCIOUS, 1, 0, true)));
        assertFalse(CrisisConfirmation.eligible(body(BodySnapshot.Mode.CONSCIOUS, .1f, -20, true)));
        for (var mode : BodySnapshot.Mode.values()) {
            assertFalse(CrisisConfirmation.eligible(body(mode, 1, 0, false)), mode.name());
            assertEquals(mode == BodySnapshot.Mode.DYING, CrisisConfirmation.eligible(body(mode, .15f, 0, false)));
            assertEquals(mode != BodySnapshot.Mode.DEAD && mode != BodySnapshot.Mode.LAST_STANDING,
                    CrisisConfirmation.eligible(body(mode, 1, -900, false)));
        }
        assertFalse(CrisisConfirmation.eligible(body(BodySnapshot.Mode.UNCONSCIOUS, 1, 0, false).withBrainHealth(.04f)));
        assertFalse(CrisisConfirmation.eligible(body(BodySnapshot.Mode.DYING, .151f, 0, false)));
    }

    @Test void independentServerSequenceRejectsSkippedReorderedExpiredAndExtraSteps() {
        var seq = new CrisisConfirmation();
        assertFalse(seq.press(3, 1));
        assertFalse(seq.press(2, 2));
        assertTrue(seq.press(1, 3));
        assertFalse(seq.press(3, 4));
        assertTrue(seq.press(1, 5));
        assertTrue(seq.press(2, 6));
        assertFalse(seq.press(2, 7));
        assertFalse(seq.press(3, 8));
        long limit = CrisisConfirmation.TIMEOUT_NANOS;
        assertTrue(seq.press(1, 9));
        assertFalse(seq.press(2, 9 + limit));
        assertTrue(seq.press(1, 10 + limit));
        assertTrue(seq.press(2, 11 + limit));
        assertTrue(seq.press(3, 12 + limit));
        assertEquals(3, seq.count(13 + limit));
        assertFalse(seq.press(3, 14 + limit));
        assertFalse(seq.press(4, 14 + limit));
        assertFalse(seq.press(1, 14 + limit));
        assertEquals(0, seq.count(12 + 2 * limit));
    }

    @Test void rescueClearsEitherPartialConfirmationOrAConfirmedCountdownEvenAtItsLastTick() {
        var seq = new CrisisConfirmation();
        assertTrue(seq.press(1, 1));
        assertFalse(seq.keep(false, false, 2));
        assertFalse(seq.keep(true, true, 2));
        assertTrue(seq.press(2, 3));
        assertTrue(seq.keep(true, false, 4));
        assertTrue(seq.press(3, 5));
        for (int tick = 0; tick < 83; tick++) {
            long now = 5 + 100_000_000L * tick; // A slow server can exceed five real seconds.
            assertTrue(seq.keep(true, true, now));
            assertFalse(seq.keep(false, true, now));
        }
        assertFalse(new CrisisConfirmation().press(3, 9_000_000_000L));
    }

    @Test void onlySeparatePressesOnTheVisibleButtonAdvanceItsThreeLabels() {
        var b = new CrisisButton(0);
        long t = 2_000_000_000L;
        var prompt = b.frame(480,270,t);
        var r = prompt.rect();
        assertEquals("abjection.crisis.suicide", b.label(t));
        assertEquals(0,b.press(null,0,0,t));
        assertEquals(0,b.press(prompt,r.x()-1,r.y(),t));
        assertEquals(0,b.press(prompt,r.x()+r.width(),r.y(),t));
        assertEquals(0,b.press(prompt,r.x(),r.y()+r.height(),t));
        assertEquals(1,b.press(prompt,r.x(),r.y(),t));
        assertEquals("abjection.crisis.sure", b.label(t));
        assertEquals(0,b.press(b.frame(480,270,t+1),r.x(),r.y(),t+1));
        b.release();
        assertEquals(2,b.press(b.frame(480,270,t+2),r.x(),r.y(),t+2));
        assertEquals("abjection.crisis.confirm", b.label(t+3));
        b.release();
        assertEquals(3,b.press(b.frame(480,270,t+4),r.x(),r.y(),t+4));
        assertEquals("abjection.crisis.sending", b.label(t+4));
        b.release();
        assertEquals(0,b.press(b.frame(480,270,t+5),r.x(),r.y(),t+5));
    }

    @Test void queuedClicksCannotSkipPromptsOrConfirmAnExpiredLabel() {
        var b = new CrisisButton(0);
        long t = 4_000_000_000L;
        var first = b.frame(480,270,t);
        var r = first.rect();
        long click = t + 300_000_000L;
        assertEquals(1,b.press(first,r.x(),r.y(),click));
        b.release();
        assertEquals(0,b.press(first,r.x(),r.y(),click+1));
        b.release();
        var second = b.frame(480,270,click+2_000_000_000L);
        assertEquals(r,second.rect());
        assertEquals(2,b.press(second,r.x(),r.y(),second.time()));
        b.release();
        assertEquals(0,b.press(second,r.x(),r.y(),second.time()+1));
        b.release();
        var last = b.frame(480,270,second.time()+2);
        assertEquals(0,b.press(last,r.x(),r.y(),second.time()+CrisisConfirmation.TIMEOUT_NANOS));
        assertEquals(0,b.count(second.time()+CrisisConfirmation.TIMEOUT_NANOS));
    }

    @Test void timeoutAndReopeningNeverCarryPartialConfirmation() {
        long now = 6_000_000_000L;
        var b = new CrisisButton(0);
        var prompt = b.frame(480,270,0);
        var r = prompt.rect();
        assertEquals(1,b.press(prompt,r.x(),r.y(),0));
        b.release();
        assertEquals(0,b.count(now));
        assertNotEquals(r,b.rect(480,270,now));
        assertEquals(0,new CrisisButton(now).count(now));
    }

    @Test void riseKeepsThePulseAndDiagnosisInViewAtAllGuiScales() {
        for (int[] size : new int[][]{{320,180},{320,240},{480,270},{640,360},{854,480},{3440,1440}}) {
            int w=size[0],h=size[1];
            var b=new CrisisButton(0);
            int previous=h;
            for (long now=0;now<=CrisisButton.RISE_NANOS;now+=50_000_000L) {
                var r=b.rect(w,h,now);
                var ring=ConsciousnessLayout.aboveButton(w,h,r.y());
                assertTrue(ring.y() >= 17 && ring.y()+ring.diameter() <= r.y()-8);
                assertTrue(r.x()>=0 && r.x()+r.width()<=w && r.y()+r.height()<=h);
                assertTrue(r.y()<=previous);
                assertEquals(w/2, r.x()+r.width()/2, 1);
                previous=r.y();
            }
            var last=b.rect(w,h,CrisisButton.RISE_NANOS);
            assertEquals(h/2,last.y()+last.height()/2,1);
            assertEquals(last,b.rect(w,h,60_000_000_000L));
        }
    }

    @Test void wireCarriesOnlyOneUnsignedStep() {
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            for(int step:new int[]{1,2,3,0,255}) {
                var payload=new CrisisClickPayload(step);
                CrisisClickPayload.CODEC.encode(buffer,payload);
                assertEquals(1,buffer.readableBytes());
                assertEquals(payload,CrisisClickPayload.CODEC.decode(buffer));
                assertEquals(0,buffer.readableBytes());
            }
        } finally {buffer.release();}
    }
}
