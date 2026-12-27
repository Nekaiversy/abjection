package io.github.safedecimal.decayingaftermath.blooda;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.safedecimal.decayingaftermath.blooda.BloodDelta.Wound;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Preserve the same reserve and contact sites across a mob's chunk unload or dimension change. */
record MobBlood(float remaining, List<Wound> wounds) {
    private static final Codec<BodyPart> PART = Codec.intRange(0,BodyPart.values().length-1)
            .xmap(i -> BodyPart.values()[i], BodyPart::ordinal);
    private static final Codec<Wound> WOUND = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0,128).fieldOf("bone").forGetter(Wound::bone),
            PART.fieldOf("part").forGetter(Wound::part),
            Vec3.CODEC.fieldOf("position").forGetter(Wound::position),
            Direction.CODEC.fieldOf("face").forGetter(Wound::face),
            Codec.intRange(0,5).fieldOf("kind").forGetter(Wound::kind),
            Codec.intRange(1,32).fieldOf("size").forGetter(Wound::size),
            Codec.intRange(0,3).fieldOf("stream").forGetter(Wound::stream),
            Codec.intRange(0,32).fieldOf("pressure").forGetter(Wound::pressure),
            Codec.LONG.fieldOf("born").forGetter(Wound::born),
            Codec.INT.fieldOf("color").forGetter(Wound::rgb)
    ).apply(i,(bone,part,pos,face,kind,size,stream,pressure,born,rgb) ->
            new Wound(bone,part,pos,face,kind,size,stream,pressure,0,born,rgb)));
    static final Codec<MobBlood> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.floatRange(0,1).fieldOf("remaining").forGetter(MobBlood::remaining),
            WOUND.listOf(0,24).fieldOf("wounds").forGetter(MobBlood::wounds)
    ).apply(i,MobBlood::new));

    static AttachmentType<MobBlood> register() {
        return AttachmentRegistry.create(Identifier.fromNamespaceAndPath("abjection","mob_blood"),
                builder -> builder.persistent(CODEC));
    }
}
