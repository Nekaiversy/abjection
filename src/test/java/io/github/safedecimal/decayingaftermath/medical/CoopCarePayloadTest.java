package io.github.safedecimal.decayingaftermath.medical;

import static org.junit.jupiter.api.Assertions.*;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.network.CoopCareNetwork;
import io.github.safedecimal.decayingaftermath.network.MedicalActionPayload;
import io.github.safedecimal.decayingaftermath.network.DefibNetwork;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

final class CoopCarePayloadTest {
    private static RegistryFriendlyByteBuf buffer(){return new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);}
    @Test void patientSnapshotKeepsPrivateBodyDataInItsOwnTypedMessage() {
        var body=new BodyModel();body.damage(BodyPart.RIGHT_LEG,2,DamageKind.CUT);
        assertTrue(body.amputate(BodyPart.LEFT_ARM,2));
        body.damage(BodyPart.TORSO,6,DamageKind.PUNCTURE,TorsoRegion.RIGHT_CHEST);
        var snapshot=body.snapshot().withBloodGroup(BloodGroup.values()[0]);
        var message=new CoopCareNetwork.State(725,51,"Patient",CoopPermission.BANDAGE.bit(),snapshot,true);
        var b=buffer();
        try {
            CoopCareNetwork.State.CODEC.encode(b,message);var copy=CoopCareNetwork.State.CODEC.decode(b);
            assertEquals(message.session(),copy.session());assertEquals(message.entityId(),copy.entityId());
            assertEquals(message.name(),copy.name());assertEquals(message.permissions(),copy.permissions());assertTrue(copy.open());
            assertEquals("coop_patient_v4",CoopCareNetwork.State.TYPE.id().getPath());
            assertEquals(snapshot.survival(),copy.body().survival());
            assertTrue(copy.body().survival().organs().punctures().right()>0);
            assertEquals(new LimbState(2,0),copy.body().part(BodyPart.LEFT_ARM).limb());
            for(BodyPart part:BodyPart.values())assertEquals(snapshot.part(part),copy.body().part(part));
            assertEquals(snapshot.bloodGroup(),copy.body().bloodGroup());assertEquals(snapshot.cardiacTicks(),copy.body().cardiacTicks());
            assertEquals(0,b.readableBytes());
        } finally {b.release();}
    }
    @Test void treatmentCarriesSessionAndSenderSupplyWithoutClientSelectedPatient() {
        var message=new CoopCareNetwork.Action(19,new MedicalActionPayload(MedicalActionPayload.APPLY,13,
                BodyPart.LEFT_ARM.ordinal(),TreatmentKind.BANDAGE.ordinal(),.1f));
        var b=buffer();
        try {
            CoopCareNetwork.Action.CODEC.encode(b,message);assertEquals(message,CoopCareNetwork.Action.CODEC.decode(b));
            assertEquals(0,b.readableBytes());
        } finally {b.release();}
    }
    @Test void oldMenuControlsStayBoundToTheirOwnSession() {
        var b=buffer();
        try {
            var a=new CoopCareNetwork.Control(45,CoopCareNetwork.CLOSE);
            var d=new CoopCareNetwork.Defib(45,17);
            CoopCareNetwork.Control.CODEC.encode(b,a);CoopCareNetwork.Defib.CODEC.encode(b,d);
            assertEquals(a,CoopCareNetwork.Control.CODEC.decode(b));assertEquals(d,CoopCareNetwork.Defib.CODEC.decode(b));
        } finally {b.release();}
    }
    @Test void defibrillatorStateNamesItsServerSelectedPatientWithoutUsingTheHelpersGaze() {
        var state=new DefibNetwork.State(17,DefibNetwork.PROGRESS,true,0,-1,100,100,0,
                0,100,1,0,0,0,0,72,1,-600,50,150,false,851);
        var b=buffer();
        try {
            DefibNetwork.State.CODEC.encode(b,state);var copy=DefibNetwork.State.CODEC.decode(b);
            assertEquals(state,copy);assertEquals(851,copy.patientEntityId());assertEquals(0,b.readableBytes());
            assertTrue(DefibNetwork.State.TYPE.id().getPath().endsWith("_v2"));
        } finally {b.release();}
    }
}
