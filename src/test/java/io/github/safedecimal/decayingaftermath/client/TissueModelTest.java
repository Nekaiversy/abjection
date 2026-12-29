package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TissueModelTest {
    @Test void cursorDoesNotChangeTheOrganMeshOrRevealMissingLimbSegments() {
        var body=new BodyModel().snapshot();
        var resting=TissueModel.build(32,48,body,BodyPart.TORSO,null,0);
        var pointed=TissueModel.build(32,48,body,BodyPart.TORSO,MedicalOrgan.HEART,0);
        for(int y=0;y<48;y++) for(int x=0;x<32;x++) assertEquals(resting.depth(x,y),pointed.depth(x,y));
        assertTrue(resting.depth(18,12)>resting.depth(7,12));
        assertTrue(resting.depth(7,12)>resting.depth(0,12));
        for(int width:new int[]{12,16}) {
            var upper=TissueModel.build(width,24,body,BodyPart.LEFT_ARM,null,0);
            assertTrue(upper.depth(4,12)>upper.depth(4,2));
            assertEquals(0,upper.depth(4,24));
        }
    }
}
