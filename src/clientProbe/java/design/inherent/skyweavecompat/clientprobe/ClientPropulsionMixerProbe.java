package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import dev.propulsionteam.propulsionsimulated.PropulsionConfig;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Real full-pack native predicates on hot states; no world, fuel, or thermal-store writes. */
final class ClientPropulsionMixerProbe {
    static JsonObject observe(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        if (server == null || !ClientResourcesProbe.markedWorld(server)) throw new IllegalStateException("Marked owner-selected review world required");
        var basin = BasinBlockEntity.class.getDeclaredMethod("getHeatLevelOf", net.minecraft.world.level.block.state.BlockState.class); basin.setAccessible(true);
        return server.submit(() -> {
            var report = new JsonObject(); var rows = new JsonArray(); report.add("cases", rows);
            boolean saved = PropulsionConfig.BURNERS_POWER_HEATED_MIXERS.get();
            check(!saved && PropulsionConfig.BURNERS_HEAT_STEAM_ENGINES.get() && !PropulsionConfig.BURNERS_SUPERHEAT_STEAM_ENGINES.get(), "Expected selected mixer-Off / ordinary-boiler policy");
            var methods = Arrays.stream(BasinBlockEntity.class.getDeclaredMethods())
                    .filter(m -> m.getName().contains("createpropulsion$checkCustomBurners")).toList();
            check(methods.size() == 1, "Exact upstream injected callback not available");
            var upstream = methods.getFirst(); upstream.setAccessible(true);

            try {
                for (boolean mixers : new boolean[]{false, true}) {
                    PropulsionConfig.BURNERS_POWER_HEATED_MIXERS.set(mixers);
                    for (String id : new String[]{"createpropulsion:solid_burner", "createpropulsion:liquid_burner", "create:blaze_burner"}) {
                        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
                        check(block != net.minecraft.world.level.block.Blocks.AIR, "Missing admitted native burner " + id);
                        for (var heat : HeatLevel.values()) {
                            var state = block.defaultBlockState().setValue(BlazeBurnerBlock.HEAT_LEVEL, heat);
                            var raw = state.getValue(BlazeBurnerBlock.HEAT_LEVEL);
                            var callback = new CallbackInfoReturnable<HeatLevel>("getHeatLevelOf", true, raw);
                            try { upstream.invoke(null, state, callback); }
                            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
                            check(callback.getReturnValue() == raw, "Upstream callback differs from source-supported hot-property bypass");
                            HeatLevel actual;
                            try { actual = (HeatLevel) basin.invoke(null, state); }
                            catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
                            var expected = !mixers && id.startsWith("createpropulsion:") ? HeatLevel.NONE : raw;
                            check(actual == expected, "Actual basin heat differs for " + id + "/" + heat + "/mixers=" + mixers);
                            check(state.getValue(BlazeBurnerBlock.HEAT_LEVEL) == raw, "Mixer query changed actual block heat");
                            float boiler = BoilerHeater.findHeat(server.overworld(), BlockPos.ZERO, state);
                            float expectedBoiler = heat == HeatLevel.NONE ? -1 : heat == HeatLevel.SMOULDERING ? 0 : heat == HeatLevel.SEETHING && id.equals("create:blaze_burner") ? 2 : 1;
                            check(boiler == expectedBoiler, "Boiler contribution changed " + id + "/" + heat + ": " + boiler);
                            var row = new JsonObject(); row.addProperty("block", id); row.addProperty("nativeMixerEnabled", mixers);
                            row.addProperty("rawHeat", raw.name()); row.addProperty("originalCallbackHeat", callback.getReturnValue().name());
                            row.addProperty("actualBasinHeat", actual.name()); row.addProperty("nativeBoilerHeat", boiler); rows.add(row);
                        }
                    }
                }
            } finally { PropulsionConfig.BURNERS_POWER_HEATED_MIXERS.set(saved); }
            report.addProperty("configRestored", PropulsionConfig.BURNERS_POWER_HEATED_MIXERS.get() == saved);
            report.addProperty("scope", "Full-pack loaded native block states, actual upstream callback, repaired basin predicate, and registered boiler heater; temporary in-memory config restored. No block, thermal store, fuel, redstone, recipe-menu or owner-acceptance claim.");
            report.addProperty("passed", true); return report;
        }).get(10, TimeUnit.SECONDS);
    }
    private static void check(boolean pass, String message) { if (!pass) throw new IllegalStateException(message); }
}
