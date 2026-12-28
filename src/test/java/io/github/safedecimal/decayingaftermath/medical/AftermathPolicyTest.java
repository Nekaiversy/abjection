package io.github.safedecimal.decayingaftermath.medical;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class AftermathPolicyTest {
    @Test void onlyTheDisplayedMinus100SelectsTheSeverePresentation() {
        for(float mood:new float[]{100,-75,-76,-99,-99.49f,Float.NaN,Float.NEGATIVE_INFINITY})
            assertEquals(AftermathPolicy.Cause.ORDINARY,AftermathPolicy.fromMood(mood));
        assertEquals(AftermathPolicy.Cause.SEVERE_DEPRESSION,AftermathPolicy.fromMood(-100));
        assertEquals(AftermathPolicy.Cause.SEVERE_DEPRESSION,AftermathPolicy.fromMood(-99.9f));
    }
    @Test void freeWalkingAndFlightAreNotCinematicPhases() {
        for(var phase:AftermathPolicy.Phase.values()) {
            assertEquals(phase==AftermathPolicy.Phase.WALK || phase==AftermathPolicy.Phase.SPIRIT,phase.free());
            assertNotEquals(phase.free(),phase.cinematic() || phase==AftermathPolicy.Phase.INACTIVE);
            assertEquals(phase==AftermathPolicy.Phase.WALK || phase==AftermathPolicy.Phase.DEPARTURE,phase.inAsh());
        }
    }
    @Test void countdownUsesCeilingAndNeverShowsNegativeValues() {
        assertEquals("06:00",AftermathPolicy.timerText(360));
        assertEquals("05:59",AftermathPolicy.timerText(358.9));
        assertEquals("00:01",AftermathPolicy.timerText(.01));
        assertEquals("00:00",AftermathPolicy.timerText(-20));
        assertEquals("00:00",AftermathPolicy.timerText(Double.NaN));
    }
    @Test void durationConfigIsBoundedAndDefaultsToSixMinutes() {
        assertEquals(360,AftermathPolicy.DEFAULT_SECONDS);
        assertEquals(360,AftermathPolicy.checkedSeconds(360));
        assertThrows(IllegalArgumentException.class,()->AftermathPolicy.checkedSeconds(0));
        assertThrows(IllegalArgumentException.class,()->AftermathPolicy.checkedSeconds(3601));
    }
    @Test void cameraTracksTheBodyAndAscendsWithoutLeavingTheClearing() {
        var anchor=new AftermathPolicy.Point(10,64,20);
        double last=0;
        for(int tick=0;tick<=AftermathPolicy.DEPARTURE_TICKS;tick++) {
            double t=tick/20.;
            var shot=AftermathPolicy.camera(anchor,t);
            assertTrue(shot.position().y()>=last && shot.position().y()>65);
            assertTrue(Math.hypot(shot.position().x()-10,shot.position().z()-20)<4.5);
            assertEquals(10,shot.target().x(),1e-5);
            assertTrue(Float.isFinite(shot.yaw()) && Float.isFinite(shot.pitch()));
            last=shot.position().y();
        }
        assertTrue(last>71);
        assertEquals(0,AftermathPolicy.rise(0));
        assertEquals(1,AftermathPolicy.rise(7));
    }
    @Test void oneMemoryAppearsAtATimeThenLeavesTheScreenClear() {
        var seen=new java.util.HashSet<Integer>();
        for(int i=0;i<AftermathPolicy.THOUGHT_COUNT;i++) {
            var m=AftermathPolicy.memory(550,i*16+4);
            assertTrue(m.opacity()>.8 && m.index()>=0 && m.index()<AftermathPolicy.THOUGHT_COUNT);
            assertTrue(seen.add(m.index()));
            assertEquals(0,AftermathPolicy.memory(550,i*16+12).opacity());
        }
    }
    @Test void nativeSignedMoodCanReachHeavyDepressionAndHealthyMoodIsUnchanged() {
        var healthy=new BodyModel().snapshot();assertEquals(1,MedicalPhysiology.mood(healthy));
        var survival=new SurvivalSnapshot(.01f,.01f,37,1,1,1,1,0,0,0,0,0,1,0,1);
        var low=new BodySnapshot(1,1,1,1,0,72,BodySnapshot.Mode.CONSCIOUS,1,0,1,healthy.parts(),survival);
        assertEquals(-1,MedicalPhysiology.mood(low));
        assertEquals(AftermathPolicy.Cause.SEVERE_DEPRESSION,AftermathPolicy.fromMood(MedicalPhysiology.mood(low)*100));
    }
    @Test void onlyTheExistingLowMoodStreamRemains() throws Exception {
        Path assets=Path.of("src/main/resources/assets/abjection");
        var sounds=JsonParser.parseString(Files.readString(assets.resolve("sounds.json"))).getAsJsonObject();
        assertEquals(java.util.Set.of("afterlife_depression"),sounds.keySet().stream()
                .filter(k->k.startsWith("afterlife_")).collect(java.util.stream.Collectors.toSet()));
        assertTrue(sounds.getAsJsonObject("afterlife_depression").getAsJsonArray("sounds").get(0)
                .getAsJsonObject().get("stream").getAsBoolean());
        var manifest=JsonParser.parseString(Files.readString(assets.resolve("aftermath_audio_manifest.json"))).getAsJsonObject();
        assertEquals(0,manifest.getAsJsonArray("normal_playlist").size());
        var numb=manifest.getAsJsonObject("depression");
        byte[] ogg=Files.readAllBytes(assets.resolve(numb.get("path").getAsString()));
        assertEquals("OggS",new String(ogg,0,4));
        assertEquals(numb.get("sha256").getAsString(),java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(ogg)));
    }
    @Test void finalThoughtAndMemoriesAreLocalized() throws Exception {
        for(String locale:new String[]{"ru_ru","en_us"}) {
            var strings=JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/abjection/lang/"+locale+".json"))).getAsJsonObject();
            if(locale.equals("ru_ru")) assertEquals("Надо было ценить жизнь. Теперь я просто дух.",strings.get("abjection.afterlife.final").getAsString());
            for(int i=0;i<AftermathPolicy.THOUGHT_COUNT;i++) assertTrue(strings.has("abjection.afterlife.thought."+i));
        }
    }
    @Test void thinFontUsesValidLowercaseNativeResourceLocation() throws Exception {
        Path assets=Path.of("src/main/resources/assets/abjection");
        var json=JsonParser.parseString(Files.readString(assets.resolve("font/aftermath_thin.json"))).getAsJsonObject();
        String file=json.getAsJsonArray("providers").get(0).getAsJsonObject().get("file").getAsString();
        assertEquals("abjection:vcr_osd_mono.ttf",file);
        assertEquals(75864,Files.size(assets.resolve("font/vcr_osd_mono.ttf")));
    }
    @Test void cameraAndEveryDeathBranchAreBoundIntoNativeMixinsAndServerAuthority() throws Exception {
        String client=Files.readString(Path.of("src/main/resources/decaying-aftermath.client.mixins.json"));
        for(String name:new String[]{"AftermathCameraMixin","AftermathKeyboardMixin","AftermathMouseMixin","AftermathGuiMixin","AftermathVisionMixin","AftermathRedactionMixin"})assertTrue(client.contains(name));
        String server=Files.readString(Path.of("src/main/java/io/github/safedecimal/decayingaftermath/server/ServerAftermathSystem.java"));
        assertTrue(server.contains("AftermathPolicy.fromMood(mood)"));assertFalse(server.contains("SEVERE_DEPRESSION ="));
        assertTrue(server.contains("player.setGameMode(GameType.SPECTATOR)"));assertTrue(server.contains("LIVE_MOOD"));
        assertTrue(server.contains("session.hardcore"));assertTrue(server.contains("remaining_ticks"));
    }
}
