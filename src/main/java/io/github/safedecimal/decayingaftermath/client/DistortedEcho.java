package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

public final class DistortedEcho implements TickableSoundInstance {
    private final SoundInstance original;
    private final ClientLevel level;
    private final Sound sound;
    private final WeighedSoundEvents event;

    public DistortedEcho(SoundInstance original, ClientLevel level) {
        this.original = original;
        this.level = level;
        this.sound = original.getSound();
        this.event = new WeighedSoundEvents(original.getIdentifier(), null);
    }

    public SoundInstance original() { return original; }
    @Override public Identifier getIdentifier() { return original.getIdentifier(); }
    @Override public WeighedSoundEvents getOrResolve(SoundManager manager) { return event; }
    @Override public Sound getSound() { return sound; }
    @Override public WeighedSoundEvents getSoundEvent() { return event; }
    @Override public SoundSource getSource() { return original.getSource(); }
    @Override public boolean isLooping() { return original.isLooping() && original.getDelay() == 0; }
    @Override public boolean isRelative() { return original.isRelative(); }
    @Override public int getDelay() { return 0; }
    @Override public float getVolume() { return original.getVolume() * .39f; }
    @Override public float getPitch() { return original.getPitch(); }
    @Override public double getX() { return original.getX(); }
    @Override public double getY() { return original.getY(); }
    @Override public double getZ() { return original.getZ(); }
    @Override public Attenuation getAttenuation() { return original.getAttenuation(); }
    @Override public boolean canStartSilent() { return original.canStartSilent(); }
    @Override public boolean canPlaySound() { return !isStopped() && original.canPlaySound(); }
    @Override public void tick() {}

    @Override public boolean isStopped() {
        var client = Minecraft.getInstance();
        return !ActorVoicePlayback.allowed(original) || !DepressionSoundPolicy.affected(original) || client.level != level
                || !SurvivalPerception.distorted(SurvivalPerception.mood(client))
                || (original instanceof TickableSoundInstance ticking && ticking.isStopped())
                || (isLooping() && !client.getSoundManager().isActive(original));
    }
}
