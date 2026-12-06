package io.github.safedecimal.decayingaftermath.coop;

import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static io.github.safedecimal.decayingaftermath.coop.CoopSocialData.Result.*;
import static org.junit.jupiter.api.Assertions.*;

class CoopSocialDataTest {
    private static final UUID ALICE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID STRANGER = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private CoopSocialData data;
    @BeforeEach void setUp() {
        data = new CoopSocialData(); data.joined(ALICE, "Alice"); data.joined(BOB, "Bob");
    }
    private void befriend() {
        assertEquals(REQUEST_SENT, data.request(ALICE, "Bob")); assertEquals(ACCEPTED, data.accept(BOB, ALICE));
    }
    @Test void onlyKnownVisitorsCanBeRequestedAndSelfIsRejected() {
        assertEquals(UNKNOWN_PLAYER, data.request(ALICE, "NeverJoined"));
        assertEquals(UNKNOWN_PLAYER, data.request(STRANGER, "Bob"));
        assertEquals(SELF, data.request(ALICE, "ALICE"));
    }
    @Test void requestIsPendingWithoutAnyConsentAndRequiresRecipientAcceptance() {
        assertEquals(REQUEST_SENT, data.request(ALICE, "bOb"));
        assertFalse(data.friends(ALICE, BOB)); assertEquals(0, data.permissions(ALICE, BOB));
        assertEquals(NO_REQUEST, data.accept(ALICE, BOB));
        assertEquals(CoopSocialData.OUTGOING, data.entries(ALICE).getFirst().relation());
        assertEquals(CoopSocialData.INCOMING, data.entries(BOB).getFirst().relation());
        assertEquals(ACCEPTED, data.accept(BOB, ALICE));
        assertTrue(data.friends(ALICE, BOB)); assertEquals(0, data.permissions(ALICE, BOB));
        assertEquals(0, data.permissions(BOB, ALICE));
    }
    @Test void reciprocalRequestNeverImplicitlyAcceptsOrGrantsRights() {
        data.request(ALICE, "Bob");
        assertEquals(ALREADY_PENDING, data.request(ALICE, "Bob"));
        assertEquals(INCOMING_EXISTS, data.request(BOB, "Alice"));
        assertFalse(data.friends(ALICE, BOB));
    }
    @Test void grantsAreDirectionalAndEachTreatmentIsIndependent() {
        befriend();
        long mask = CoopPermission.BANDAGE.bit() | CoopPermission.CPR.bit();
        assertEquals(PERMISSIONS_SAVED, data.setPermissions(ALICE, BOB, mask));
        assertTrue(data.allows(ALICE, BOB, CoopPermission.BANDAGE));
        assertTrue(data.allows(ALICE, BOB, CoopPermission.CPR));
        assertFalse(data.allows(ALICE, BOB, CoopPermission.FENTANYL));
        assertFalse(data.allows(BOB, ALICE, CoopPermission.BANDAGE));
        assertEquals(mask, data.entries(ALICE).getFirst().permissions());
        assertEquals(0, data.entries(BOB).getFirst().permissions());
    }
    @Test void allAndNoneWorkAcrossMoreThanThirtyTwoRights() {
        befriend(); assertTrue(CoopPermission.values().length > 32);
        data.setPermissions(ALICE, BOB, CoopPermission.ALL_MASK);
        for (var p : CoopPermission.values()) assertTrue(data.allows(ALICE, BOB, p), p.name());
        assertTrue(data.allows(ALICE, BOB, CoopPermission.MANUAL_DEFIB));
        data.setPermissions(ALICE, BOB, 0);
        for (var p : CoopPermission.values()) assertFalse(data.allows(ALICE, BOB, p), p.name());
    }
    @Test void unknownMaskBitsAndStrangerGrantsAreRejected() {
        assertEquals(NOT_FRIENDS, data.setPermissions(ALICE, BOB, CoopPermission.ALL_MASK));
        befriend();
        assertEquals(INVALID, data.setPermissions(ALICE, BOB, -1));
        assertEquals(INVALID, data.setPermissions(ALICE, BOB, 1L << 50));
        assertEquals(0, data.permissions(ALICE, BOB));
    }
    @Test void removingFriendRevokesBothSidesAndReAddingStartsFromZero() {
        befriend(); data.setPermissions(ALICE, BOB, CoopPermission.ALL_MASK); data.setPermissions(BOB, ALICE, CoopPermission.ALL_MASK);
        assertEquals(REMOVED, data.remove(BOB, ALICE));
        assertFalse(data.friends(ALICE, BOB)); assertEquals(0, data.permissions(ALICE, BOB));
        assertEquals(0, data.permissions(BOB, ALICE));
        assertTrue(data.entries(ALICE).isEmpty()); assertTrue(data.entries(BOB).isEmpty());
        befriend(); assertEquals(0, data.permissions(ALICE, BOB));
    }
    @Test void declineAndCancelCanOnlyAffectTheCorrectRequestDirection() {
        data.request(ALICE, "Bob"); assertEquals(NO_REQUEST, data.cancel(BOB, ALICE));
        assertEquals(NO_REQUEST, data.decline(ALICE, BOB));
        assertEquals(DECLINED, data.decline(BOB, ALICE)); assertTrue(data.entries(ALICE).isEmpty());
        data.request(ALICE, "Bob"); assertEquals(CANCELLED, data.cancel(ALICE, BOB));
        assertTrue(data.entries(BOB).isEmpty()); assertEquals(NO_REQUEST, data.accept(BOB, ALICE));
    }
    @Test void offlinePendingAndGrantsSurviveSerializationWithoutAutoAccept() {
        data.request(ALICE, "Bob"); data = CoopSocialData.fromJson(data.toJson());
        assertFalse(data.friends(ALICE, BOB)); assertEquals(ACCEPTED, data.accept(BOB, ALICE));
        data.setPermissions(ALICE, BOB, CoopPermission.AED.bit());
        data = CoopSocialData.fromJson(data.toJson());
        assertTrue(data.friends(ALICE, BOB)); assertTrue(data.allows(ALICE, BOB, CoopPermission.AED));
        assertFalse(data.allows(BOB, ALICE, CoopPermission.AED));
    }
    @Test void currentNameUpdatesKeepUuidRelationships() {
        befriend(); data.setPermissions(ALICE, BOB, CoopPermission.SALINE.bit());
        assertTrue(data.joined(BOB, "NewBob")); assertFalse(data.joined(BOB, "NewBob"));
        assertNull(data.findName("Bob")); assertEquals(BOB, data.findName("newbob"));
        assertEquals("NewBob", data.entries(ALICE).getFirst().name());
        assertTrue(data.allows(ALICE, BOB, CoopPermission.SALINE));
    }
    @Test void invalidNamesAndAmbiguousNamesCannotResolveToGuessedIdentity() {
        assertEquals(INVALID, data.request(ALICE, "../Bob"));
        assertEquals(INVALID, data.request(ALICE, "Bob\n"));
        assertFalse(data.joined(STRANGER, "Bad name")); assertFalse(data.knows(STRANGER));
        data.joined(STRANGER, "BOB"); assertNull(data.findName("Bob"));
        assertEquals(UNKNOWN_PLAYER, data.request(ALICE, "Bob"));
    }
    @Test void permissionMappingCoversEveryExistingTreatmentAndBitsAreUnique() {
        long bits = 0;
        for (CoopPermission permission : CoopPermission.values()) {
            assertEquals(0, bits & permission.bit()); bits |= permission.bit(); assertTrue(permission.key().startsWith("abjection.coop.permission."));
        }
        assertEquals(CoopPermission.ALL_MASK, bits);
        for (TreatmentKind kind : TreatmentKind.values()) assertNotNull(CoopPermission.forTreatment(kind));
        assertEquals(CoopPermission.POTIONS, CoopPermission.forTreatment(TreatmentKind.HEALING_POTION));
        assertNotEquals(CoopPermission.BANDAGE, CoopPermission.forTreatment(TreatmentKind.PRESSURE_DRESSING));
    }
    @Test void malformedOrAsymmetricSavedRightsFailClosed() {
        befriend(); var json = data.toJson();
        json.getAsJsonArray("players").get(0).getAsJsonObject().getAsJsonObject("friends").addProperty(BOB.toString(), -1);
        assertThrows(IllegalArgumentException.class, () -> CoopSocialData.fromJson(json));
        var asymmetry = data.toJson();
        asymmetry.getAsJsonArray("players").get(1).getAsJsonObject().getAsJsonObject("friends").remove(ALICE.toString());
        assertThrows(IllegalArgumentException.class, () -> CoopSocialData.fromJson(asymmetry));
        var version = data.toJson(); version.addProperty("version", 2);
        assertThrows(IllegalArgumentException.class, () -> CoopSocialData.fromJson(version));
    }
    @Test void pendingLimitBoundsPacketSizeAndRejectsAdditionalSenders() {
        for (int i = 0; i < CoopSocialData.MAX_CONNECTIONS; i++) {
            UUID id = new UUID(2, i); data.joined(id, "Friend" + i);
            assertEquals(REQUEST_SENT, data.request(id, "Bob"));
        }
        assertEquals(FULL, data.request(ALICE, "Bob"));
        assertEquals(CoopSocialData.MAX_CONNECTIONS, data.entries(BOB).size());
        assertDoesNotThrow(() -> CoopSocialData.fromJson(data.toJson()));
    }
}
