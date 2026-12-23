/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TravelBlockerTest {
    @Test void theNativeLeadContractIsWiderThanMob() {
        assertTrue(Leashable.class.isAssignableFrom(Mob.class));
        assertTrue(Leashable.class.isAssignableFrom(Boat.class));
        assertTrue(Leashable.class.isAssignableFrom(ChestBoat.class));
        assertFalse(Mob.class.isAssignableFrom(Boat.class));
    }

    @Test void providerRefusalCannotSelectAChatKeyOrOpenTravel() {
        assertNull(TravelBlocker.carried(null));
        assertEquals(TravelBlocker.CARRIED,TravelBlocker.carried("skyweave_prison.travel.attachment"));
        for (String key:List.of("skyweave_prison.travel.carry_guard_unavailable","skyweave_prison.travel.arrived",""))
            assertEquals(TravelBlocker.GUARD,TravelBlocker.carried(key));
    }

    @Test void missingVisitPendingAndOffDoorAnswersNeverPollAttachments() {
        for (String reply:List.of("away","unavailable","unvisited","discovered","paused","saved_paused",
                "unvisited_pending","visited_pending","preparing","other_pending"))
            assertEquals(reply,ExitStatus.guidance(reply,()->fail("Unexpected traveller check")));
    }

    @Test void clearingAnAttachmentRestoresTheActualContactAndTimeoutAdvice() {
        for (var reason:TravelBlocker.values()) {
            for (String reply:List.of("visited","eligible","retry","held","held_capacity","held_timeout",
                    "held_loading_timeout","held_preview_timeout","held_retry")) {
                String prefix=switch (reply) {
                    case "visited" -> "before_";
                    case "eligible","retry" -> "beside_";
                    default -> "inside_";
                };
                assertEquals(prefix+reason.key,ExitStatus.guidance(reply,()->reason));
                assertEquals(reply,ExitStatus.guidance(reply,()->null));
            }
        }
    }

    @Test void blockedRepliesNameTheFixAndPreservePersonalFactsWithoutArguments() throws Exception {
        try (var bytes=getClass().getResourceAsStream("/assets/skyweave_prison/lang/en_us.json")) {
            assertNotNull(bytes);
            var language=JsonParser.parseReader(new InputStreamReader(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            var messages=new java.util.HashSet<String>();
            for (var reason:TravelBlocker.values()) {
                var direct=language.get("skyweave_prison.travel."+reason.key).getAsString();
                assertTrue(messages.add(direct));
                String retry=" If you're in an exit, step out and back in to retry.";
                assertTrue(direct.endsWith(retry));
                var fix=direct.substring(0,direct.length()-retry.length());
                assertFalse(fix.isBlank());
                for (String prefix:List.of("before_","beside_","inside_")) {
                    var text=language.get("skyweave_prison.status."+prefix+reason.key).getAsString();
                    assertTrue(messages.add(text));
                    assertTrue(text.contains(fix));
                    assertEquals(prefix.equals("before_"),text.contains("Walk in to discover"));
                    assertEquals(!prefix.equals("before_"),text.contains("Visit and discovery saved"));
                    assertEquals(prefix.equals("inside_"),text.contains("Step out"));
                    assertFalse(text.matches(".*[%0-9].*"));
                }
            }
        }
    }
}
