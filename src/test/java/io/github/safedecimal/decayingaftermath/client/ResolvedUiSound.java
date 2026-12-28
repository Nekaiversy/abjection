package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/** Echoes receive an already selected sample from the 26.4.1 sound engine. */
final class ResolvedUiSound extends AbstractSoundInstance {
    ResolvedUiSound(String id) {
        super(Identifier.parse(id), SoundSource.MASTER, RandomSource.create());
        relative = true;
        attenuation = Attenuation.NONE;
        sound = new Sound(getIdentifier(), ConstantFloat.of(1), ConstantFloat.of(1), 1,
                Sound.Type.FILE, false, false, 16);
    }
}
