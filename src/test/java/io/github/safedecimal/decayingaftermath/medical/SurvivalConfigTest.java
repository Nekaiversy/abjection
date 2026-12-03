package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurvivalConfigTest {
    @Test void legacyDefaultsMigrateOnceWithoutLosingCustomItemOrUnknownFields() {
        var source=JsonParser.parseString("""
                {"carryingCapacity":48,"blockMass":0.25,"backpackCapacityBonus":35,
                 "itemMass":{"example:heavy_thing":8},"extensionSetting":true}
                """).getAsJsonObject();
        assertTrue(SurvivalConfig.migrateLegacyDefaults(source));
        assertEquals(120,source.get("carryingCapacity").getAsFloat());
        assertEquals(.75f,source.get("blockMass").getAsFloat());
        assertEquals(35,source.get("backpackCapacityBonus").getAsFloat());
        assertEquals(8,source.getAsJsonObject("itemMass").get("example:heavy_thing").getAsFloat());
        assertTrue(source.get("extensionSetting").getAsBoolean());
        assertFalse(SurvivalConfig.migrateLegacyDefaults(source));
    }

    @Test void customCapacityAndMassArePreservedIncludingExplicitModernOldNumbers() {
        var source=JsonParser.parseString("{\"carryingCapacity\":180,\"blockMass\":1.2}").getAsJsonObject();
        SurvivalConfig.migrateLegacyDefaults(source);
        assertEquals(180,source.get("carryingCapacity").getAsFloat());
        assertEquals(1.2f,source.get("blockMass").getAsFloat());
        var modern=JsonParser.parseString("{\"configVersion\":2,\"carryingCapacity\":48,\"blockMass\":0.25}").getAsJsonObject();
        assertFalse(SurvivalConfig.migrateLegacyDefaults(modern));
        assertEquals(48,modern.get("carryingCapacity").getAsFloat());
        assertEquals(.25f,modern.get("blockMass").getAsFloat());
    }
}
