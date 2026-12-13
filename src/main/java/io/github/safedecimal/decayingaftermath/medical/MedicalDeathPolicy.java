package io.github.safedecimal.decayingaftermath.medical;

/** A 0%-consciousness blackout is not the authoritative terminal DEAD state. */
public final class MedicalDeathPolicy {
    private MedicalDeathPolicy() { }

    /** The fatal countdown must be backed by a current injury or a vital deficit, never by its saved timer. */
    public enum Crisis { NONE, HEAD, TORSO, OXYGEN, BLOOD }

    static Crisis crisis(float head, float torso, float blood, float oxygen, float bleedFlow) {
        if (oxygen <= .15f) return Crisis.OXYGEN;
        if (blood <= .04f || blood <= .16f && bleedFlow > .001f) return Crisis.BLOOD;
        if (Math.min(head, torso) <= .08f) return head <= torso ? Crisis.HEAD : Crisis.TORSO;
        return Crisis.NONE;
    }

    public static Crisis crisis(BodySnapshot body) {
        float external = 0, internal = 0;
        for (var part : body.parts()) {
            external += part.externalBleeding().flow();
            internal += part.internalBleeding();
        }
        return crisis(body.part(BodyPart.HEAD).integrity(), body.part(BodyPart.TORSO).integrity(),
                body.blood(), body.oxygen(), external + internal);
    }

    public static boolean rejectBlackoutDeath(BodySnapshot body,boolean explicitLethalSource) {
        return body!=null && body.mode()!=BodySnapshot.Mode.DEAD && !explicitLethalSource
                && body.consciousness()<.005f;
    }
}
