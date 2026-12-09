/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/** Bounded initialization observations; never calls a provider factory or changes registration. */
public final class ClientExtensionStartupTrace {
    private static final AtomicInteger DECLARATIONS = new AtomicInteger();
    private static final AtomicInteger REGISTRATIONS = new AtomicInteger();
    private ClientExtensionStartupTrace() {}

    public static void declaration(Object builder) {
        try {
            var type = builder.getClass();
            if (!"cardboard_helmet".equals(type.getMethod("getName").invoke(builder))) return;
            int count = DECLARATIONS.incrementAndGet(); if (count > 8) return;
            var row = header("declaration", count); row.addProperty("builderIdentity", System.identityHashCode(builder));
            row.addProperty("builderClass", type.getName());
            var owner = type.getMethod("getOwner").invoke(builder);
            row.addProperty("ownerPresent", owner != null);
            if (owner != null) {
                row.addProperty("ownerIdentity", System.identityHashCode(owner)); row.addProperty("ownerClass", owner.getClass().getName());
            }
            emit(row);
        } catch (ReflectiveOperationException failure) {
            LogUtils.getLogger().warn("CLIENT_EXTENSION_STARTUP_TRACE_UNAVAILABLE: {}", failure.toString());
        }
    }

    public static void registration(Object extension, Map<?, ?> target, Object[] objects) {
        for (var object : objects) {
            if (!(object instanceof Item item) || !BuiltInRegistries.ITEM.getKey(item).toString().equals("create:cardboard_helmet")) continue;
            int count = REGISTRATIONS.incrementAndGet(); if (count > 8) return;
            var row = header("registration", count); row.addProperty("itemIdentity", System.identityHashCode(item));
            row.addProperty("targetMapIdentity", System.identityHashCode(target));
            var old = target.get(object); row.addProperty("oldPresent", old != null);
            row.addProperty("newIdentity", System.identityHashCode(extension)); row.addProperty("newClass", extension.getClass().getName());
            if (old != null) { row.addProperty("oldIdentity", System.identityHashCode(old)); row.addProperty("oldClass", old.getClass().getName()); }
            emit(row);
        }
    }

    private static JsonObject header(String phase, int count) {
        var row = new JsonObject(); row.addProperty("phase", phase); row.addProperty("ordinal", count);
        row.addProperty("thread", Thread.currentThread().getName()); return row;
    }

    private static void emit(JsonObject row) {
        var stack = new JsonArray();
        for (var frame : Thread.currentThread().getStackTrace()) {
            if (frame.getClassName().equals(Thread.class.getName()) || frame.getClassName().equals(ClientExtensionStartupTrace.class.getName())) continue;
            stack.add(frame.toString()); if (stack.size() == 16) break;
        }
        row.add("stack", stack); LogUtils.getLogger().info("CLIENT_EXTENSION_STARTUP_TRACE {}", row);
    }
}
