/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

/** Observes the actual native query and resource reload; never writes its timer or ownership flags. */
final class ClientDiegesisEmfProbe {
    private static final String PACK = "file/skyweave-emf-query-fixture";
    private final JsonObject result = new JsonObject();
    private Method query;
    private Field checkedAt, emf;
    private int phase;
    private long started;
    private CompletableFuture<Void> reload;

    JsonObject tick() throws Exception {
        var mc = Minecraft.getInstance();
        if (phase == 0) {
            boolean repair = OptionalIntegrations.enabled(Feature.DIEGESIS_EMF_SCAN);
            boolean expected = Boolean.getBoolean("skyweave_compat.probe.emfRepairExpected");
            require(repair == expected, "Actual feature selection differs from control");
            var type = Class.forName("com.pockyl.diegesis.impl.client.body.OtherAnimations");
            query = type.getDeclaredMethod("emfPlayerModel"); query.setAccessible(true);
            checkedAt = type.getDeclaredField("emfCheckedAt"); checkedAt.setAccessible(true);
            emf = type.getDeclaredField("emf"); emf.setAccessible(true);
            // The public native entry runs its lazy metadata discovery; no flags are simulated.
            type.getMethod("drawsOwnHands").invoke(null);
            result.addProperty("nativeOwnerDiscovery", true);
            boolean present = ModList.get().isLoaded("entity_model_features");
            require(emf.getBoolean(null) == present, "Native EMF presence differs from actual ModList");
            result.addProperty("repair", repair);result.addProperty("emfLoaded", present);
            result.addProperty("diegesis", ModList.get().getModContainerById("diegesis").orElseThrow().getModInfo().getVersion().toString());
            long before = checkedAt.getLong(null);
            require(before == Long.MIN_VALUE, "First-query control already consumed");
            boolean resource = hasPlayerResource();
            if (present) require(resource, "Positive native resource fixture not mounted");
            boolean value = (Boolean)query.invoke(null);
            long after = checkedAt.getLong(null);
            result.addProperty("initialTimestamp", before); result.addProperty("afterTimestamp", after);
            result.addProperty("initialQuery", value);result.addProperty("resourcePresent", resource);
            if (!repair || !present) {
                require(!value && after == Long.MIN_VALUE, "Original/absence control must retain native unset behavior");
                return finish();
            }
            require(value && after != Long.MIN_VALUE, "Repaired initial query must scan native resources");
            require((Boolean)query.invoke(null) && checkedAt.getLong(null) == after, "Native cached query rewrote its timestamp");
            var ids = new ArrayList<>(mc.getResourcePackRepository().getSelectedIds());
            require(ids.remove(PACK), "Fixture pack not selected");
            mc.getResourcePackRepository().setSelected(ids);
            reload = mc.reloadResourcePacks();started = net.minecraft.Util.getMillis(); phase = 1;
            return null;
        }
        if (!reload.isDone() || net.minecraft.Util.getMillis() - started <= 5500) return null;
        reload.join();require(!hasPlayerResource(), "Resource withdrawal did not remove actual native paths");
        require(!(Boolean)query.invoke(null), "Native refresh did not release EMF resource ownership");
        require(checkedAt.getLong(null) > result.get("afterTimestamp").getAsLong(), "Native five-second timestamp did not advance");
        result.addProperty("withdrawalAndRefresh", true);
        return finish();
    }
    private JsonObject finish() { result.addProperty("passed", true);result.addProperty("scope", "Actual global player-JEM resource detection and native timer; no resolved per-player model or animation rendering claim");return result; }
    private static boolean hasPlayerResource() {
        var resources = Minecraft.getInstance().getResourceManager();
        for (String path : new String[]{"optifine/cem/player.jem", "optifine/cem/player_slim.jem", "emf/cem/player.jem", "emf/cem/player_slim.jem"})
            if (resources.getResource(ResourceLocation.withDefaultNamespace(path)).isPresent()) return true;
        return false;
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
