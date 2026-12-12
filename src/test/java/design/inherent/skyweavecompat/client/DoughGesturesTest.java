package design.inherent.skyweavecompat.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import punchy.api.PunchyApi;
import static org.junit.jupiter.api.Assertions.*;

class DoughGesturesTest {
    private static final Object PLAYER = new Object(), WORLD = new Object();
    private static final String DOUGH = "kaleidoscope_cookery:raw_dough";

    private static DoughGestures.Use use(boolean main, boolean supportEmpty, int ticks, float partial) {
        return new DoughGestures.Use(PLAYER, WORLD, WORLD, false, true, true, DOUGH, true,
                main, supportEmpty, ticks, partial);
    }

    @Test void nativeMainOffHandAndEmptySupportPolicyArePreserved() {
        for (boolean main : new boolean[]{true, false}) {
            for (boolean supportEmpty : new boolean[]{true, false}) {
                var use = use(main, supportEmpty, 15, 0);
                var request = DoughGestures.request(PLAYER, use, main, true);
                assertNotNull(request);
                assertEquals(main, request.isMainHand(), "Native hand, not a hard-coded physical arm");
                assertEquals(supportEmpty, request.isBothArms());
                assertEquals("skyweave_dough_fp_charge" + (supportEmpty ? "" : "_one"), request.clipName());
                assertEquals(supportEmpty ? PunchyApi.CLIP_TWO_HANDED : PunchyApi.CLIP_USE, request.getPriority());
                assertEquals(.12f, request.getBlendIn());
                assertEquals(.12f, request.getBlendOut());
                assertTrue(request.isHoldLastFrame());
                assertFalse(request.isLoop());
                assertNull(DoughGestures.request(PLAYER, use, !main, true));
                assertEquals(main && supportEmpty ? Boolean.TRUE : null,
                        DoughGestures.supportVisibility(PLAYER, use, true));
                assertNull(DoughGestures.supportVisibility(PLAYER, use, false));
            }
        }
    }

    @Test void progressUsesOnlyCurrentNativeUseAndNeverRetainsARelease() {
        assertEquals(0, DoughGestures.request(PLAYER, use(true, true, 0, 0), true, true).getFollowProgress());
        assertEquals(.525f, DoughGestures.request(PLAYER, use(true, true, 15, .75f), true, true).getFollowProgress());
        assertEquals(1, DoughGestures.request(PLAYER, use(true, true, 30, 0), true, true).getFollowProgress());
        assertEquals(1, DoughGestures.request(PLAYER, use(true, true, 300, .75f), true, true).getFollowProgress());
        var released = new DoughGestures.Use(PLAYER, WORLD, WORLD, false, true, false, DOUGH, true, true, true, 0, 0);
        assertNull(DoughGestures.request(PLAYER, released, true, true));
        assertNull(DoughGestures.request(PLAYER, null, true, true));
        // A later native use starts at its actual time; there is no cached completion or release clock.
        assertEquals(0, DoughGestures.request(PLAYER, use(true, true, 0, 0), true, true).getFollowProgress());
    }

    @Test void interruptionAndOwnershipChangesReturnNoOpinion() {
        assertNull(DoughGestures.request(new Object(), use(true, true, 10, 0), true, true));
        assertNull(DoughGestures.request(null, use(true, true, 10, 0), true, true));
        assertNull(DoughGestures.request(PLAYER, use(true, true, 10, 0), true, false));
        for (var invalid : new DoughGestures.Use[]{
                new DoughGestures.Use(PLAYER, null, WORLD, false, true, true, DOUGH, true, true, true, 10, 0),
                new DoughGestures.Use(PLAYER, WORLD, new Object(), false, true, true, DOUGH, true, true, true, 10, 0),
                new DoughGestures.Use(PLAYER, WORLD, WORLD, true, true, true, DOUGH, true, true, true, 10, 0),
                new DoughGestures.Use(PLAYER, WORLD, WORLD, false, false, true, DOUGH, true, true, true, 10, 0),
                new DoughGestures.Use(PLAYER, WORLD, WORLD, false, true, true, DOUGH, false, true, true, 10, 0),
                new DoughGestures.Use(PLAYER, WORLD, WORLD, false, true, true, "kaleidoscope_cookery:raw_noodles", true, true, true, 10, 0),
                new DoughGestures.Use(PLAYER, WORLD, WORLD, false, true, true, "minecraft:stone", true, true, true, 10, 0)}) {
            assertNull(DoughGestures.request(PLAYER, invalid, true, true));
        }
    }

    @Test void everyOwningResourceMustStillWinAfterReload() {
        var sources = new HashMap<ResourceLocation, String>();
        DoughGestures.RESOURCES.forEach(id -> sources.put(id, DoughGestures.PACK_ID));
        assertTrue(DoughGestures.ownsResources(sources::get));
        for (var id : DoughGestures.RESOURCES) {
            sources.remove(id);
            assertFalse(DoughGestures.ownsResources(sources::get), "Missing " + id);
            sources.put(id, "file/skyweave-dough-native-v5.zip");
            assertFalse(DoughGestures.ownsResources(sources::get), "Foreign winner " + id);
            sources.put(id, DoughGestures.PACK_ID);
            assertTrue(DoughGestures.ownsResources(sources::get));
        }
    }

    @Test void wrongBundleBytesAreRefused(@TempDir Path directory) throws Exception {
        var file = directory.resolve("dough-gestures.zip");
        Files.writeString(file, "unrelated or changed animation data");
        assertFalse(DoughGestures.matches(file));
        assertThrows(java.io.IOException.class, () -> DoughGestures.matches(directory.resolve("missing.zip")));
        assertEquals("unrelated or changed animation data", Files.readString(file));
    }
}
