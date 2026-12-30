package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalDeathPolicy;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

/** CU gameplay branches and serialized UI bindings, adapted to the authoritative Minecraft body. */
public final class MedicalClient {
    private static boolean registered;
    private static double beatPhase;
    private static double patientBeatPhase;
    private static String activeBeat;
    private static int patientMonitorSession=-1;
    private static long nextPatientAlarmNanos;
    private static BodySnapshot.Mode previousMode = BodySnapshot.Mode.CONSCIOUS;
    private static LongSupplier clockNanos = System::nanoTime;
    private static long lastTickNanos;
    private static double blackoutRelief;
    private static boolean standKeyHeld;
    private static int pauseHintTicks;
    private static boolean playedDrone;
    private static MedicalLoopSound criticalLoop, unconsciousLoop;
    private static MedicalLoopSound exhaustionAmbience;
    private static MedicalMusicSound scoreMusic;
    private static final MedicalScoreState SCORE=new MedicalScoreState();
    private static MedicalMusicSound dyingMusic,deadMusic;
    private static final MedicalDeathMusicState DEATH_MUSIC=new MedicalDeathMusicState();
    private static final MedicalPainState PAIN=new MedicalPainState();
    private static Object currentPlayer;
    private static boolean waitingForLiveBody;
    private static int depressionThoughtTicks;
    private static int ptsdThoughtTicks;
    private static int ptsdThoughtIndex;
    private static int hungerGrowlTicks = 120;
    private static int hungerThoughtIndex;
    private static final FourthWallThoughts FOURTH_WALL = new FourthWallThoughts();
    private static boolean previousWorldMuted;
    private static boolean lastPtsd;
    private static boolean lastPtsdFlashback;
    private static io.github.safedecimal.decayingaftermath.medical.DepressionType lastDepression =
            io.github.safedecimal.decayingaftermath.medical.DepressionType.NONE;
    private static final MedicalPresentationTimeline TIMELINE = new MedicalPresentationTimeline();
    private static final RecoveryIndicator RECOVERY = new RecoveryIndicator();
    private static final ConsciousnessVision CONSCIOUSNESS_VISION = new ConsciousnessVision();
    private static final EcgTrace CONSCIOUSNESS_ECG = new EcgTrace(
            ConsciousnessLayout.ECG_WIDTH, ConsciousnessLayout.ECG_HEIGHT);
    private static final List<MedicalOverlay> overlays = new ArrayList<>();

    private MedicalClient() {}

    /** Called by client entrypoints. The base HUD and controls need no installed overlays. */
    public static void registerOverlay(MedicalOverlay overlay) {
        overlays.add(Objects.requireNonNull(overlay));
    }

    static boolean overlayBlocksInventory() {
        for (var overlay : overlays) if (overlay.blocksInventory()) return true;
        return false;
    }

    static boolean hasForegroundMessage() {
        for (var overlay : overlays) if (overlay.hasForegroundMessage()) return true;
        return false;
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->clearPresentation());
    }

    private static void tick(Minecraft client) {
        if (AftermathClient.active()) { if (currentPlayer!=null) clearPresentation(); return; }
        if (client.player == null || client.level == null) {
            clearPresentation();
            return;
        }
        if(currentPlayer!=client.player) {
            boolean staleDeath=currentPlayer!=null&&previousMode==BodySnapshot.Mode.DEAD
                    &&ClientMedicalState.received()&&ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.DEAD;
            clearPresentation();currentPlayer=client.player;waitingForLiveBody=staleDeath;
        }
        long now = clockNanos.getAsLong();
        double seconds = lastTickNanos == 0 ? .05 : Math.max(0, (now - lastTickNanos) / 1_000_000_000.0);
        lastTickNanos = now;
        if (!ClientMedicalState.received()) return;
        BodySnapshot body = ClientMedicalState.snapshot();
        if(waitingForLiveBody) {if(body.mode()==BodySnapshot.Mode.DEAD)return;waitingForLiveBody=false;}
        boolean patientMonitorOpen=CoopPatientScreen.active()&&CoopPatientScreen.isCareScreen(client.gui.screen());
        BodySnapshot patientBody=patientMonitorOpen?CoopPatientScreen.snapshot():null;
        if(patientMonitorOpen) {
            int session=CoopPatientScreen.session();
            if(patientMonitorSession!=session) {
                patientMonitorSession=session;patientBeatPhase=0;nextPatientAlarmNanos=0;
            }
        } else {
            patientMonitorSession=-1;nextPatientAlarmNanos=0;
        }
        if(pauseHintTicks>0)pauseHintTicks--;
        if(!blocksPause(client))pauseHintTicks=0;
        VoluntarySleepScreen.sync(client);
        updateUnconsciousControls(client);
        if(body.mode()==BodySnapshot.Mode.DEAD||!client.player.isAlive())PAIN.reset();
        else PAIN.advance(body.pain(),client.isPaused()?0:seconds);
        boolean worldMutedNow = UnconsciousPresentationPolicy.worldSoundsMuted(body);
        if (worldMutedNow && !previousWorldMuted) {
            ClientAudioGate.silenceWorldSounds(client, body);
        }
        previousWorldMuted = worldMutedNow;
        if (body.mode() != previousMode) {
            previousMode = body.mode();
            // A blackout cuts the player off from the world: stop what is already sounding and
            // drop queued thoughts, because nothing new may start while fainted.
            if (body.mode() == BodySnapshot.Mode.UNCONSCIOUS) {
                ClientAudioGate.silenceWorldSounds(client, body);
                ThoughtTyper.reset();
            }
            if (body.mode() == BodySnapshot.Mode.LAST_STANDING) {
                TIMELINE.beginLastStand(); playedDrone = false;
                if (!MedicalPresentationPolicy.criticalAlarm(body)) sound("last_standing", 1f, 1f);
            } else if (body.mode() == BodySnapshot.Mode.DEAD || body.mode()==BodySnapshot.Mode.DYING) {
                stop("last_standing"); stop("last_standing_drone");
            }
        }
        // LastStandSequence and blackout fades use unscaled time, even while the game is paused.
        TIMELINE.advance(body, seconds);
        for (var overlay : overlays) overlay.update(client, TIMELINE.lastStandActive());
        RECOVERY.advance(body, TIMELINE.lastStandActive(), seconds);
        CONSCIOUSNESS_VISION.advance(body, TIMELINE.lastStandActive(), seconds);
        updateDeathMusic(body,seconds);
        if(body.mode()==BodySnapshot.Mode.DYING||body.mode()==BodySnapshot.Mode.DEAD)
            closeCriticalLoops();
        if (TIMELINE.lastStandActive() && TIMELINE.droneDue() && !playedDrone) {
            playedDrone = true; sound("last_standing_drone", 1f, 1f);
        }
        boolean intro = TIMELINE.lastStandActive();
        boolean audioAlive = !intro && body.mode() != BodySnapshot.Mode.DEAD;
        updateCriticalLoops(body, seconds, audioAlive && body.mode() != BodySnapshot.Mode.DYING
                && MedicalPresentationPolicy.criticalAmbience(body));
        updateScore(body,seconds,!audioAlive);
        updateExhaustion(client,body,seconds,!audioAlive);
        // The monitor track is also the heartbeat for the blackout HUD.
        boolean woundView = client.gui.screen() instanceof MedicalInventoryScreen;
        BodySnapshot monitorBody=MedicalPresentationPolicy.monitorSource(body,patientBody,patientMonitorOpen);
        String beat = patientMonitorOpen
                ? MedicalPresentationPolicy.beatSound(true,monitorBody)
                : intro && !MedicalPresentationPolicy.criticalAlarm(body)
                        ? null : MedicalPresentationPolicy.beatSound(woundView,body);
        if (!Objects.equals(activeBeat, beat)) {
            if (activeBeat != null) stop(activeBeat);
            activeBeat = beat;
        }
        if (client.isPaused()) return;
        // Thoughts are action-bar text: a fainted player neither reads nor hears them, and
        // nothing accumulates for the moment of waking up either.
        boolean foreground = hasForegroundMessage();
        boolean thoughtsAllowed = foreground || !UnconsciousPresentationPolicy.hintsHidden(body);
        if (thoughtsAllowed) {
            if (!foreground) {
                updateDepressionFeedback(client, body);
                updateHungerFeedback(client, body);
                String aside = FOURTH_WALL.tick(body.mode() == BodySnapshot.Mode.CONSCIOUS
                        && !client.player.isCreative() && !client.player.isSpectator() && !client.player.isSleeping()
                        && client.gui.screen() == null && !client.gui.hud.isHidden(), ThoughtTyper.idle());
                if (aside != null) ThoughtTyper.enqueueSilent(Component.translatable(aside).getString());
            }
            if (ThoughtTyper.tick()) sound("thought_type", 0.45f, 1f);
            if (ThoughtTyper.hasMessage())
                client.gui.hud.setOverlayMessage(Component.literal(ThoughtTyper.visible()), false);
        } else ThoughtTyper.reset();
        double previousPhase = beatPhase;
        double advance = Math.min(seconds, .1) * body.bpm() / 60;
        beatPhase = body.bpm() <= 0 ? 0 : (beatPhase + advance) % 1;
        CONSCIOUSNESS_ECG.follow(seconds, body.bpm(), beatPhase);
        double previousPatientPhase=patientBeatPhase;
        double patientAdvance=patientMonitorOpen?Math.min(seconds,.1)*monitorBody.bpm()/60:0;
        if(patientMonitorOpen)patientBeatPhase=monitorBody.bpm()<=0?0:(patientBeatPhase+patientAdvance)%1;
        // Body.Update emits its one selected heartbeat at heartProg > .3, not a second alarm layer.
        boolean patientFlatline=patientMonitorOpen&&MedicalPresentationPolicy.monitorFlatline(monitorBody);
        if(patientMonitorOpen&&!patientFlatline)nextPatientAlarmNanos=0;
        if(patientFlatline) {
            if(nextPatientAlarmNanos==0||now>=nextPatientAlarmNanos) {
                sound("heartbeat_monitor",.4f,1f);nextPatientAlarmNanos=now+1_000_000_000L;
            }
        } else if(patientMonitorOpen&&MedicalPresentationPolicy.crossedBeat(previousPatientPhase,patientAdvance)) {
            if(beat!=null)sound(beat,beat.equals("heartbeat_monitor")?.4f:.55f,1f);
        } else if(!patientMonitorOpen&&MedicalPresentationPolicy.crossedBeat(previousPhase, advance)) {
            if (beat != null) sound(beat, beat.equals("heartbeat_monitor") ? .4f : .55f, 1f);
        }
    }

    private static void updateCriticalLoops(BodySnapshot body, double seconds, boolean enabled) {
        if (enabled && criticalLoop == null) {
            criticalLoop = MedicalLoopSound.start("critical", 0, 1);
            unconsciousLoop = MedicalLoopSound.start("unconscious", 0, 1);
        }
        if (criticalLoop == null) return;
        boolean unconscious = body.mode() == BodySnapshot.Mode.UNCONSCIOUS;
        float ambience=scoreMusic!=null||dyingMusic!=null?.12f:.65f;
        criticalLoop.fadeTo(enabled && !unconscious ? ambience : 0, seconds);
        unconsciousLoop.fadeTo(enabled && unconscious ? ambience : 0, seconds);
        if (!enabled && criticalLoop.volume() == 0 && unconsciousLoop.volume() == 0) closeCriticalLoops();
    }
    private static void closeCriticalLoops() {
        if (criticalLoop != null) criticalLoop.close();
        if (unconsciousLoop != null) unconsciousLoop.close();
        criticalLoop = unconsciousLoop = null;
    }
    private static void updateScore(BodySnapshot body,double seconds,boolean suppressed) {
        var action=SCORE.advance(body,suppressed,net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(
                io.github.safedecimal.decayingaftermath.network.VoicePreferencePayload.TYPE));
        if(action.stop()&&scoreMusic!=null) {scoreMusic.close();scoreMusic=null;}
        if(action.start())scoreMusic=MedicalMusicSound.start(action.cue(),action.loop(),action.volume());
        if(scoreMusic!=null) {
            scoreMusic.fadeTo(dyingMusic!=null?action.volume()*.3f:action.volume(),seconds);
            if(scoreMusic.finished(seconds)) {scoreMusic.close();scoreMusic=null;}
        }
    }
    private static void closeScore() {
        if(scoreMusic!=null)scoreMusic.close();scoreMusic=null;SCORE.reset();
    }
    private static void updateExhaustion(Minecraft client,BodySnapshot body,double seconds,boolean suppressed) {
        if(body.mode()!=BodySnapshot.Mode.CONSCIOUS||body.voluntarySleeping()||body.cardiacArrest()) {
            if(exhaustionAmbience!=null)exhaustionAmbience.close();exhaustionAmbience=null;
            return;
        }
        boolean disabled=suppressed||client.player==null||client.player.isCreative()||client.player.isSpectator()
                ||client.player.isUnderWater()||client.player.isSleeping()||overlayBlocksInventory();
        float volume=ExhaustionLoopState.volume(body,disabled);
        if(exhaustionAmbience==null&&volume>0f)
            exhaustionAmbience=MedicalLoopSound.start("exhaustion_loop",0f,1f);
        if(exhaustionAmbience==null)return;
        exhaustionAmbience.fadeTo(volume,client.isPaused()?0:seconds);
        if(volume==0f&&exhaustionAmbience.volume()==0f) {
            exhaustionAmbience.close();exhaustionAmbience=null;
        }
    }
    private static void updateDeathMusic(BodySnapshot body,double seconds) {
        var action=DEATH_MUSIC.advance(body);
        if(action.stopDying()&&dyingMusic!=null) {dyingMusic.close();dyingMusic=null;}
        if(action.stopDead()&&deadMusic!=null) {deadMusic.close();deadMusic=null;}
        // DrawYourLastBreath1 is a one-shot CU clip, not a loop. It is armed only
        // near the end of the DYING grace window by MedicalDeathMusicState.
        if(action.startDying())dyingMusic=MedicalMusicSound.start("brain_dying_music",false);
        if(action.playDead()) {
            if(dyingMusic!=null) {dyingMusic.close();dyingMusic=null;}
            if (!AftermathClient.suppressDeathScreen()) deadMusic=MedicalMusicSound.start("death_music",false);
        }
        if(dyingMusic!=null) {
            dyingMusic.fadeTo(.8f,seconds);
            if(dyingMusic.finished(seconds)) {dyingMusic.close();dyingMusic=null;}
        }
        if(deadMusic!=null&&deadMusic.finished(seconds)) {deadMusic.close();deadMusic=null;}
    }
    private static void updateDepressionFeedback(Minecraft client, BodySnapshot body) {
        var s = body.survival();
        var dep = s.depression();
        if (dep != lastDepression) {
            if (dep.active() && !ThoughtTyper.hasMessage()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.depression." + dep.id()).getString());
            }
            lastDepression = dep;
            depressionThoughtTicks = 20 * 45;
        }
        if (dep.active()) {
            if (depressionThoughtTicks > 0) depressionThoughtTicks--;
            if (depressionThoughtTicks == 0) {
                depressionThoughtTicks = dep == io.github.safedecimal.decayingaftermath.medical.DepressionType.PSYCHOTIC ? 20 * 35 : 20 * 75;
                if (dep == io.github.safedecimal.decayingaftermath.medical.DepressionType.PSYCHOTIC && client.player != null) {
                    client.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMBIENT_CAVE, 0.7f, 0.28f));
                }
                if (!ThoughtTyper.hasMessage()) {
                    ThoughtTyper.enqueue(Component.translatable("abjection.thought.depression." + dep.id()).getString());
                }
            }
        } else {
            depressionThoughtTicks = 0;
        }

        boolean ptsd = s.ptsd();
        boolean flashback = s.ptsdFlashback();
        if (flashback && !lastPtsdFlashback && client.player != null) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMBIENT_CAVE, 0.65f, 0.34f));
            if (!ThoughtTyper.hasMessage()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.ptsd." + (ptsdThoughtIndex++ & 3)).getString());
            }
            ptsdThoughtTicks = 20 * 45;
        } else if (ptsd && !lastPtsd) {
            if (!ThoughtTyper.hasMessage()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.ptsd." + (ptsdThoughtIndex++ & 3)).getString());
            }
            ptsdThoughtTicks = 20 * 50;
        }
        lastPtsd = ptsd;
        lastPtsdFlashback = flashback;
        if (!ptsd) {
            ptsdThoughtTicks = 0;
            return;
        }
        if (ptsdThoughtTicks > 0) ptsdThoughtTicks--;
        if (ptsdThoughtTicks == 0) {
            ptsdThoughtTicks = flashback ? 20 * 30 : 20 * 65;
            if (!ThoughtTyper.hasMessage()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.ptsd." + (ptsdThoughtIndex++ & 3)).getString());
            }
        }
    }

    private static void updateHungerFeedback(Minecraft client, BodySnapshot body) {
        if (client.player == null || body.mode() != BodySnapshot.Mode.CONSCIOUS || body.voluntarySleeping()) return;
        float nutrition = body.survival().nutrition();
        if (nutrition > 0.35f) {
            hungerGrowlTicks = Math.min(hungerGrowlTicks, 120);
            return;
        }
        if (hungerGrowlTicks > 0) hungerGrowlTicks--;
        if (hungerGrowlTicks == 0) {
            boolean starving = nutrition <= 0.15f;
            hungerGrowlTicks = starving ? 20 * 24 : 20 * 48;
            sound("stomach_growl", starving ? 0.80f : 0.50f, starving ? 0.92f : 1.04f);
            if (!ThoughtTyper.hasMessage()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.hunger." + (hungerThoughtIndex++ & 3)).getString());
            }
        }
    }

    public static float euphoriaSwayYaw(Minecraft client) {
        if (!isEuphoricCameraActive(client)) return 0f;
        double t = clockNanos.getAsLong() / 1_000_000_000.0;
        return (float) (Math.sin(t * 1.35) * 0.28 + Math.cos(t * 2.15) * 0.12);
    }

    public static float euphoriaSwayPitch(Minecraft client) {
        if (!isEuphoricCameraActive(client)) return 0f;
        double t = clockNanos.getAsLong() / 1_000_000_000.0;
        return (float) (Math.cos(t * 1.65) * 0.22 + Math.sin(t * 0.90) * 0.08);
    }

    private static boolean isEuphoricCameraActive(Minecraft client) {
        return client != null && client.level != null && client.player != null && client.player == currentPlayer
                && client.player.isAlive() && !client.player.isSpectator() && !client.isPaused()
                && client.gui.screen() == null && ClientMedicalState.received()
                && MedicalPhysiology.isEuphoric(ClientMedicalState.snapshot());
    }
    private static void clearPresentation() {
        SurvivalVision.reset();
        stop("heartbeat");stop("heartbeat_heavy");stop("heartbeat_monitor");activeBeat=null;
        stop("unconscious");stop("last_standing");stop("last_standing_drone");
        closeCriticalLoops(); closeScore();
        if(exhaustionAmbience!=null)exhaustionAmbience.close();exhaustionAmbience=null;
        if(dyingMusic!=null)dyingMusic.close();if(deadMusic!=null)deadMusic.close();
        dyingMusic=deadMusic=null;DEATH_MUSIC.reset();
        ThoughtTyper.reset();beatPhase=0;patientBeatPhase=0;patientMonitorSession=-1;nextPatientAlarmNanos=0;lastTickNanos=0;playedDrone=false;
        blackoutRelief = 0;
        standKeyHeld = false;
        pauseHintTicks=0;
        for (var overlay : overlays) overlay.reset();
        depressionThoughtTicks=0; ptsdThoughtTicks=0; ptsdThoughtIndex=0;
        hungerGrowlTicks=120; hungerThoughtIndex=0;
        FOURTH_WALL.reset();
        previousWorldMuted=false;
        lastPtsd=false; lastPtsdFlashback=false;
        lastDepression=io.github.safedecimal.decayingaftermath.medical.DepressionType.NONE;
        TIMELINE.reset();RECOVERY.reset();CONSCIOUSNESS_VISION.reset();CONSCIOUSNESS_ECG.reset();PAIN.reset();previousMode=BodySnapshot.Mode.CONSCIOUS;
        VanillaMusicGate.reset();
        currentPlayer=null;waitingForLiveBody=false;
    }
    public static boolean blocksInventory(Minecraft client) {
        if (AftermathClient.active() || AftermathClient.spirit() || overlayBlocksInventory()) return true;
        return client.player != null && client.player.isAlive() && !client.player.isCreative()
                && !client.player.isSpectator() && ClientMedicalState.received()
                && (ClientMedicalState.snapshot().mode() == BodySnapshot.Mode.UNCONSCIOUS
                        || ClientMedicalState.snapshot().voluntarySleeping());
    }
    public static boolean blocksPause(Minecraft client) {
        // During disconnect Minecraft clears the level *before* opening its
        // saving screen. That screen must stay up while it removes the player.
        if (client.level==null || client.player==null || client.gameMode==null) return false;
        if (AftermathClient.locked() || overlayBlocksInventory() || hasForegroundMessage()) return true;
        return client.player.isAlive() && ClientMedicalState.received()
                && MedicalPausePolicy.blocked(ClientMedicalState.snapshot());
    }
    public static void pauseDenied() {pauseHintTicks=80;}
    public static void adminHealConfirmed() {clearPresentation();}

    private static void updateUnconsciousControls(Minecraft client) {
        boolean jumpDown = client.options.keyJump.isDown();
        boolean attempt = jumpDown && !standKeyHeld;
        standKeyHeld = jumpDown;
        if (!blocksInventory(client)) return;
        while (client.options.keyInventory.consumeClick()) { /* discard queued inventory presses */ }
        var screen = client.gui.screen();
        if (screen instanceof AbstractContainerScreen<?> || screen instanceof MedicalProcedureScreen) {
            // Close through the player so both sides release the container and the procedure is cleaned up.
            client.player.closeContainer();
        } else if (screen == null && !client.isPaused() && attempt) {
            ClientMedicalState.tryStandUp();
        }
    }

    public static double beatPhase() { return beatPhase; }
    public static double patientBeatPhase() { return patientBeatPhase; }

    // Called during frame update so the world blur and the HUD use the same opening.
    public static void requestConsciousnessVision(Minecraft client, java.util.List<Identifier> effects) {
        blackoutRelief = 0;
        if (client.level == null || client.player == null || client.player != currentPlayer
                || !client.player.isAlive() || client.player.isSpectator() || AftermathClient.active()
                || !ClientMedicalState.received()) return;
        blackoutRelief = TIMELINE.blackoutRelief(secondsSinceTick());
        CONSCIOUSNESS_VISION.request(effects, blackoutRelief);
    }

    private static double secondsSinceTick() {
        return lastTickNanos == 0 ? 0 : Math.clamp((clockNanos.getAsLong() - lastTickNanos) / 1_000_000_000.0, 0, .05);
    }

    public static void extractHud(GuiGraphicsExtractor graphics) {
        if (AftermathClient.active()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ClientMedicalState.received()) return;
        BodySnapshot body = ClientMedicalState.snapshot();
        extractPain(graphics);
        if(body.racingHeart() && client.gui.screen()==null && body.mode()==BodySnapshot.Mode.CONSCIOUS) {
            graphics.centeredText(client.font,Component.translatable("abjection.defib.racing",
                    Math.round(body.bpm())).getString(),graphics.guiWidth()/2,graphics.guiHeight()-68,0xFFFFAE72);
        }
        double sleepBlack=MedicalPresentationPolicy.sleepBlackout(body,TIMELINE.black(),blackoutRelief);
        double pulse = CONSCIOUSNESS_VISION.darkness(secondsSinceTick());
        if (!isMedicalPanelOpen(client)) sleepBlack += (1 - sleepBlack) * pulse;
        var s = body.survival();
        if (s.temperature() > 38.2f && body.mode() != BodySnapshot.Mode.DEAD) {
            float heat = Math.clamp((s.temperature() - 38.2f) / 6.0f, 0f, 1f);
            double shimmer = 0.85 + 0.15 * Math.sin(clockNanos.getAsLong() / 1_000_000_000.0 * (3.0 + heat * 4.0));
            double heatAlpha = Math.clamp(heat * 0.88 * shimmer, 0, 0.90) * (isMedicalPanelOpen(client) ? 0.50 : 1.0);
            blit(graphics, "heat_overlay", 0, 0, graphics.guiWidth(), graphics.guiHeight(),
                    256, 256, color(heatAlpha, 0xFFFFFF));
        }
        // This ambience belongs to the world; drawing it over menus turns neutral black UI green.
        if (client.gui.screen()==null && BerserkClient.active()) {
            double breath=.5+.5*Math.sin(clockNanos.getAsLong()/1_000_000_000.0*3.2);
            int edge=Math.max(3,Math.min(graphics.guiWidth(),graphics.guiHeight())/28);
            for(int i=0;i<edge;i++){
                int tint=color((.13+.05*breath)*(1-i/(double)edge),0xE02020);
                graphics.outline(i,i,graphics.guiWidth()-2*i,graphics.guiHeight()-2*i,tint);
            }
        } else if (client.gui.screen()==null && MedicalPhysiology.isEuphoric(body)) {
            double breath = 0.5 + 0.5 * Math.sin(clockNanos.getAsLong() / 1_000_000_000.0 * 1.8);
            double euphoriaAlpha = 0.065 + 0.035 * breath;
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), color(euphoriaAlpha, 0x2CE66B));
        }
        var dep = s.depression();
        if ((dep.active() || s.ptsd() || s.ptsdFlashback()) && body.mode() != BodySnapshot.Mode.DEAD) {
            double gloom = dep == io.github.safedecimal.decayingaftermath.medical.DepressionType.PSYCHOTIC ? 0.24
                    : dep == io.github.safedecimal.decayingaftermath.medical.DepressionType.MELANCHOLIC ? 0.18
                    : dep == io.github.safedecimal.decayingaftermath.medical.DepressionType.SEASONAL ? 0.12
                    : dep.active() ? 0.08 : 0.0;
            if (s.ptsdFlashback()) gloom = Math.max(gloom, 0.22);
            else if (s.ptsd()) gloom = Math.min(0.28, gloom + 0.07);
            if (isMedicalPanelOpen(client)) gloom *= 0.4;
            if (gloom > 0) graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), color(gloom, s.ptsdFlashback() ? 0x14080A : 0x0A0B10));
        }
        if (sleepBlack > 0 || TIMELINE.vignette() > 0) {
            double black = MedicalPresentationPolicy.blackOverlay(body,sleepBlack,isMedicalPanelOpen(client));
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), color(black, 0));
            blit(graphics, "consciousness_vignette", 0, 0, graphics.guiWidth(), graphics.guiHeight(),
                    256, 256, color(TIMELINE.vignette(), 0xFFFFFF));
        }
        double alpha = RECOVERY.alpha(secondsSinceTick());
        var ring = RECOVERY.body();
        if (alpha > 0 && ring != null && body.mode() != BodySnapshot.Mode.DEAD && !TIMELINE.lastStandActive()) {
            var box = ConsciousnessLayout.at(graphics.guiWidth(), graphics.guiHeight());
            for (var overlay : overlays) box = overlay.layout(graphics, box);
            extractRecoveryRing(graphics, box, ring, alpha);
            if(ring.cardiacArrest()) graphics.centeredText(client.font,
                    Component.translatable("abjection.defib.arrest",(-ring.cardiacTicks()+19)/20).getString(),
                    graphics.guiWidth()/2,Math.max(3,box.y()-13),color(Math.max(4d / 255, alpha), 0xF19486));
            else if (ring.mode() == BodySnapshot.Mode.DYING) {
                String reason = switch (MedicalDeathPolicy.crisis(ring)) {
                    case HEAD -> "abjection.crisis.head";
                    case TORSO -> "abjection.crisis.torso";
                    case OXYGEN -> "abjection.crisis.oxygen";
                    case BLOOD -> "abjection.crisis.blood";
                    case NONE -> null;
                };
                if (reason != null) graphics.centeredText(client.font, Component.translatable(reason).getString(),
                        graphics.guiWidth()/2, Math.max(3,box.y()-13), color(alpha, 0xFF9999));
            }
            // Blackout feedback belongs to the world HUD, not to an inventory screen.
            if (alpha>0) {
                for (int column = 0; column < CONSCIOUSNESS_ECG.width(); column++) {
                    for (int row = 0; row < CONSCIOUSNESS_ECG.height(); row++) {
                        int pixelAlpha = CONSCIOUSNESS_ECG.alpha(column, row);
                        if (pixelAlpha == 0) continue;
                        int x0 = box.ecgX() + column * box.ecgWidth() / CONSCIOUSNESS_ECG.width();
                        int x1 = box.ecgX() + (column + 1) * box.ecgWidth() / CONSCIOUSNESS_ECG.width();
                        int y0 = box.ecgY() + row * box.ecgHeight() / CONSCIOUSNESS_ECG.height();
                        int y1 = box.ecgY() + (row + 1) * box.ecgHeight() / CONSCIOUSNESS_ECG.height();
                        if (x1 > x0 && y1 > y0) graphics.fill(x0, y0, x1, y1,
                                color(alpha * pixelAlpha / 255, 0xFFFFFF));
                    }
                }
            }
        }
        if (TIMELINE.lastStandActive()) {
            int frame = TIMELINE.lastStandFrame();
            if (frame == 0) graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF000000);
            else {
                double brightness = TIMELINE.lastStandBrightness();
                double flicker = TIMELINE.lastStandFlicker() ? .75 + Math.random() * .25 : 1;
                int shade = (int) Math.round(Math.clamp(brightness * flicker, 0, 1) * 255);
                blit(graphics, "last_standing_" + frame, 0, 0, graphics.guiWidth(), graphics.guiHeight(),
                        640, 360, color(TIMELINE.lastStandAlpha(), shade * 0x010101));
            }
            // level1/LastStand has one Image and zero text children. Never draw a red title here.
        }
        // Keep the medical readouts legible above the edge-darkening during the rescue window.
        if(alpha>0&&ring!=null&&isMedicalPanelOpen(client))
            MedicalPanelRenderer.extract(graphics,client.gui.screen() instanceof FieldInventoryScreen field ? field.layout().monitor()
                    : MedicalPanelLayout.forScreen(graphics.guiWidth(),graphics.guiHeight()));
    }
    /** Single late-frame owner: all critical UI is above the world/screen, never a cached HUD child. */
    public static void extractFinalOverlay(GuiGraphicsExtractor graphics) {
        if (AftermathClient.active()) {
            AftermathClient.extractOverlay(graphics);
            if (AftermathClient.blackedOut()) return;
            for (var overlay : overlays) overlay.extract(graphics);
            return;
        }
        Minecraft client=Minecraft.getInstance();
        if(client.level==null||client.player==null||!ClientMedicalState.received())return;
        var screen=client.gui.screen();
        // Chat/menus must never hide medical effects. Actual death/respawn UI stays available.
        if(screen instanceof net.minecraft.client.gui.screens.DeathScreen)return;
        graphics.nextStratum();graphics.pose().pushMatrix();graphics.pose().identity();
        try {
            extractHud(graphics);
            for (var overlay : overlays) overlay.extract(graphics);
            if(pauseHintTicks>0) {
                int tint=color(.65*Math.min(1,pauseHintTicks/20d),0xEEEEEE);
                var lines=client.font.split(Component.translatable("abjection.pause.denied"),Math.max(60,graphics.guiWidth()-24));
                for(int i=0;i<lines.size();i++)graphics.centeredText(client.font,lines.get(i),graphics.guiWidth()/2,10+i*10,tint);
            }
        } finally {graphics.pose().popMatrix();}
    }

    static void extractRecoveryRing(GuiGraphicsExtractor graphics, ConsciousnessLayout box, BodySnapshot body, double alpha) {
        // A full dim track remains visible even when progress is zero or recovery is paused.
        blit(graphics, "unconscious_ring", box.x(), box.y(), box.diameter(), box.diameter(),
                149, 149, color(alpha * .35, 0xFFFFFF));
        radialTexture(graphics, "unconscious_ring", box.x(), box.y(), box.diameter(),
                149, body.voluntarySleeping() ? body.sleepProgress()
                        : body.cardiacArrest() ? -body.cardiacTicks()/(float)io.github.safedecimal.decayingaftermath.medical.CardiacRhythm.RESCUE
                        : body.consciousnessProgress(), color(alpha, 0xFFFFFF));
    }

    private static int color(double alpha, int rgb) {
        return ((int) Math.round(Math.clamp(alpha, 0, 1) * 255) << 24) | rgb;
    }

    /** CU's shader painimage/paingrain red mix, rendered before black/fatal screens. */
    public static void extractPain(GuiGraphicsExtractor graphics) {
        Minecraft client=Minecraft.getInstance();
        if(client.player==null||!client.player.isAlive()||!ClientMedicalState.received()
                ||ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.DEAD)return;
        int index=PAIN.maskIndex()+(PAIN.maskBlend()>=.5?1:0);
        // One shader-derived mask per frame: 96 fine levels avoid double-alpha crossfade artifacts.
        if(index>0)blit(graphics,"pain_mask_"+index,0,0,graphics.guiWidth(),graphics.guiHeight(),256,256,0xFFFFFFFF);
    }

    /** Pixel-accurate top/clockwise radial mask; contiguous source-pixel rows, no coarse 32x32 mosaic. */
    static void radialTexture(GuiGraphicsExtractor graphics,String texture,int x,int y,int size,
            int sourceSize,float progress,int color) {
        if (!Float.isFinite(progress) || progress <= 0 || size <= 0 || sourceSize <= 0) return;
        if (progress >= 1) { blit(graphics, texture, x, y, size, size, sourceSize, sourceSize, color); return; }
        double limit = progress * Math.PI * 2, center = sourceSize / 2.0;
        var textureId = id("textures/gui/procedures/" + texture + ".png");
        for (int row = 0; row < sourceSize; row++) {
            int y0 = y + row * size / sourceSize, y1 = y + (row + 1) * size / sourceSize;
            if (y1 <= y0) continue;
            int start = -1;
            for (int column = 0; column <= sourceSize; column++) {
                double angle = column == sourceSize ? Double.POSITIVE_INFINITY
                        : (Math.atan2(column + .5 - center, center - row - .5) + Math.PI * 2) % (Math.PI * 2);
                boolean included = angle <= limit;
                if (included && start < 0) start = column;
                if (!included && start >= 0) {
                    int x0 = x + start * size / sourceSize, x1 = x + column * size / sourceSize;
                    if (x1 > x0) graphics.blit(GuiPipeline.TEXTURED, textureId,
                            x0, y0, (float) start, (float) row, x1 - x0, y1 - y0,
                            column - start, 1, sourceSize, sourceSize, color);
                    start = -1;
                }
            }
        }
    }

    public static void sound(String name, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                net.minecraft.core.Holder.direct(SoundEvent.createVariableRangeEvent(id(name))), pitch, volume));
    }
    public static boolean isInventoryOpen(Minecraft client) {
        return client.player != null && (client.gui.screen() instanceof MedicalInventoryScreen
                || client.gui.screen() instanceof InventoryScreen);
    }
    public static boolean isMedicalPanelOpen(Minecraft client) {
        return isInventoryOpen(client)||client.player!=null&&(client.gui.screen() instanceof MedicalProcedureScreen
                ||client.gui.screen() instanceof DefibScreen)||CoopPatientScreen.active()&&CoopPatientScreen.isCareScreen(client.gui.screen());
    }
    private static void stop(String name) { Minecraft.getInstance().getSoundManager().stop(id(name), null); }
    static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID,path); }
    static void blit(GuiGraphicsExtractor graphics,String texture,int x,int y,int w,int h,int sw,int sh,int color) {
        graphics.blit(GuiPipeline.TEXTURED,id("textures/gui/procedures/"+texture+".png"),x,y,
                0f,0f,w,h,sw,sh,sw,sh,color);
    }
}
