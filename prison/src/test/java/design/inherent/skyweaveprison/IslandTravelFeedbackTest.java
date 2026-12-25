/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IslandTravelFeedbackTest {
    @Test void firstAndRepeatContactsHaveDistinctGuidanceForTheLiveDetector() throws Exception {
        try (var bytes=getClass().getResourceAsStream("/assets/skyweave_prison/lang/en_us.json")) {
            assertNotNull(bytes);
            var language=JsonParser.parseReader(new InputStreamReader(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            var seen=new java.util.HashSet<String>();
            for (boolean detecting:new boolean[]{true,false}) {
                var status=language.get("skyweave_prison.status."+(detecting ? "discovered" : "saved_paused")).getAsString();
                assertTrue(status.contains(detecting ? "Visit the island before crossing" : "No island visit recorded"));
                assertTrue(seen.add(status));
                for (boolean fresh:new boolean[]{true,false}) {
                    var key=IslandTravel.refusal(fresh,detecting);
                    var text=language.get("skyweave_prison.travel."+key).getAsString();
                    assertTrue(seen.add(text),key);
                    assertEquals(fresh,text.contains("Exit discovered"),key);
                    assertEquals(detecting,text.contains("Overworld"),key);
                    assertEquals(!detecting,text.contains("paused"),key);
                    assertFalse(text.contains("%"),key);
                }
            }
        }
    }

    @Test void timeoutAdviceKeepsPersonalProgressAndDoesNotDiscloseCoordinates() throws Exception {
        try (var bytes=getClass().getResourceAsStream("/assets/skyweave_prison/lang/en_us.json")) {
            assertNotNull(bytes);
            var language=JsonParser.parseReader(new InputStreamReader(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            var seen=new java.util.HashSet<String>();
            for (var key:List.of("held_preview_timeout","held_loading_timeout","held_retry","retry")) {
                var text=language.get("skyweave_prison.status."+key).getAsString();
                assertTrue(seen.add(text));
                assertTrue(text.contains("discovery saved"));
                assertFalse(text.matches(".*[%0-9].*"));
                assertEquals(key.startsWith("held_"),text.contains("Step out"));
                assertEquals(key.endsWith("retry"),text.contains("soon"));
            }
        }
    }

    @Test void onlyAnExistingPersonalRequestSuggestsCancelling() throws Exception {
        for (int count=0;count<=5;count++) {
            assertEquals("attachment",PrisonServer.admissionRefusal("attachment",true,count));
            assertEquals("busy",PrisonServer.admissionRefusal(null,true,count));
            assertEquals(count>=4 ? "capacity" : null,PrisonServer.admissionRefusal(null,false,count));
        }
        assertEquals("return_capacity",IslandTravel.feedback("capacity"));
        assertEquals("busy",IslandTravel.feedback("busy"));
        try (var bytes=getClass().getResourceAsStream("/assets/skyweave_prison/lang/en_us.json")) {
            assertNotNull(bytes);
            var language=JsonParser.parseReader(new InputStreamReader(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            var seen=new java.util.HashSet<String>();
            for (var key:List.of("travel.busy","travel.capacity","travel.return_capacity","status.held_capacity",
                    "travel.no_pending","travel.cancel_unavailable")) {
                var text=language.get("skyweave_prison."+key).getAsString();
                assertTrue(seen.add(text));
                assertFalse(text.matches(".*[%0-9].*"));
                assertFalse(text.contains("/prison cancel")); // Only the live trip supplies its cancel link.
                assertEquals(key.endsWith("_capacity"),text.contains("Step out"));
            }
        }
    }

    @Test void onlyIslandSearchFailuresUseTheNewRecoveryMessages() throws Exception {
        assertEquals("return_occupied",IslandTravel.feedback("occupied"));
        assertEquals("return_timeout",IslandTravel.feedback("timeout"));
        for (var reason:List.of("denied","cancelled","stale","unsafe","no_landing","unavailable"))
            assertEquals(reason,IslandTravel.feedback(reason));
        try (var bytes=getClass().getResourceAsStream("/assets/skyweave_prison/lang/en_us.json")) {
            assertNotNull(bytes);
            var language=JsonParser.parseReader(new InputStreamReader(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            for (var reason:List.of("occupied","timeout")) {
                var prefix="skyweave_prison.travel.";
                var command=language.get(prefix+reason).getAsString();
                var contact=language.get(prefix+IslandTravel.feedback(reason)).getAsString();
                assertFalse(command.isBlank());
                assertFalse(contact.isBlank());
                assertNotEquals(command,contact);
            }
        }
    }
}
