package design.inherent.skyweavecompat.fishing;

import design.inherent.skyweavecompat.mixin.fishing.StarcatcherTeamCatchMixin;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StarcatcherTeamCatchTest {
    private static boolean selected(boolean sameCatcher) {
        try {
            var method = StarcatcherTeamCatchMixin.class.getDeclaredMethod("skyweave$otherMember", boolean.class);
            method.setAccessible(true); return (Boolean) method.invoke(null, sameCatcher);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    /** Native caller credits the source first; native helper filters only resolved online members. */
    private static Map<UUID, Integer> awards(UUID source, List<UUID> members, Set<UUID> online, boolean repair) {
        var result = new HashMap<UUID, Integer>(); result.put(source, 1);
        for (var member : members) {
            if (!online.contains(member)) continue;
            boolean sameCatcher = member.equals(source);
            if (repair ? selected(sameCatcher) : sameCatcher) result.merge(member, 1, Integer::sum);
        }
        return result;
    }

    @Test void originalFilterDuplicatesTheCatcherAndMissesTheOnlineTeammate() {
        UUID source = UUID.randomUUID(), teammate = UUID.randomUUID();
        assertEquals(Map.of(source, 2), awards(source, List.of(source, teammate), Set.of(source, teammate), false));
    }

    @Test void sourceKeepsOneAwardAndOnlyOtherOnlineMembersReceiveOneSharedAward() {
        UUID source = UUID.randomUUID(), teammate = UUID.randomUUID(), offline = UUID.randomUUID(), outsider = UUID.randomUUID();
        assertEquals(Map.of(source, 1, teammate, 1), awards(source, List.of(source, teammate, offline),
                Set.of(source, teammate, outsider), true));
    }

    @Test void equalUuidObjectsStillExcludeTheCatcherAndEmptyOrOfflinePartiesDoNothing() {
        UUID source = UUID.randomUUID(), sameUuid = UUID.fromString(source.toString()), offline = UUID.randomUUID();
        assertNotSame(source, sameUuid);
        assertEquals(Map.of(source, 1), awards(source, List.of(sameUuid, offline), Set.of(source), true));
        assertEquals(Map.of(source, 1), awards(source, List.of(), Set.of(source), true));
    }
}
