package design.inherent.skyweavecompat.terrain;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandScopeTest {
    @Test void clusterSuggestionsRoundTripSignedCellsWithoutDisclosingSeeds() {
        for (var id : new String[]{"skyweave:main/-12/23", "skyweave:companion/-12/23/2"}) {
            var cluster = IslandLocator.clusterFromMember(id);
            assertEquals("skyweave:cluster/-12/23", cluster);
            var cell = IslandLocator.parseCluster(cluster, 256);
            assertEquals(-12, cell.x());
            assertEquals(23, cell.z());
        }
        for (var id : new String[]{"skyweave:cluster/99999999/1", "skyweave:cluster/0/0/1",
                "other:cluster/0/0", "skyweave:main/1/1", "skyweave:cluster/1/z"})
            assertNull(IslandLocator.parseCluster(id, 256));
    }

    @Test void takeoverRequiresBothAuthorityAndTheLiveOperation() {
        var job = UUID.randomUUID();
        assertTrue(SearchCancellation.takeover(job, job, true));
        assertFalse(SearchCancellation.takeover(job, job, false));
        assertFalse(SearchCancellation.takeover(job, UUID.randomUUID(), true));
        assertFalse(SearchCancellation.takeover(job, null, true));
        assertFalse(SearchCancellation.takeover(null, null, true));
    }
}
