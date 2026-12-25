package design.inherent.reflection;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Local rendering preferences. The server only sets the visibility ceiling. */
public final class MirrorOptions {
    public enum Resolution { ADAPTIVE, LOW, MEDIUM, HIGH }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.BooleanValue ENABLED = BUILDER.define("enabled", true);
    private static final ModConfigSpec.BooleanValue SCREEN = BUILDER.define("screenOnly", false);
    private static final ModConfigSpec.IntValue DEPTH = BUILDER.defineInRange("reflectionDepth", 8, 1, 16);
    private static final ModConfigSpec.IntValue RATE = BUILDER.defineInRange("refreshRate", 30, 1, 60);
    private static final ModConfigSpec.EnumValue<Resolution> RESOLUTION = BUILDER.defineEnum("resolution", Resolution.ADAPTIVE);
    private static final ModConfigSpec.BooleanValue BACKOFF = BUILDER.define("frameBackoff", true);
    static final ModConfigSpec SPEC = BUILDER.build();

    private MirrorOptions() {}

    public record Settings(boolean enabled, boolean screenOnly, int depth, int rate, Resolution resolution, boolean backoff) {
        public Reflection.Visibility effective(Reflection.Visibility policy) {
            if (!enabled || policy == Reflection.Visibility.SOLID) return Reflection.Visibility.SOLID;
            return screenOnly ? Reflection.Visibility.SCREEN : policy;
        }

        public int quality(int adaptive) {
            return switch (resolution) {
                case ADAPTIVE -> adaptive;
                case LOW -> 0;
                case MEDIUM -> 1;
                case HIGH -> 2;
            };
        }
    }

    private static final Settings OFF = new Settings(false, false, 1, 30, Resolution.ADAPTIVE, true);

    public static Settings current() {
        return SPEC.isLoaded() ? new Settings(ENABLED.get(), SCREEN.get(), DEPTH.get(), RATE.get(),
                RESOLUTION.get(), BACKOFF.get()) : OFF;
    }
}
