package design.inherent.reflection;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

@Mod("reflection")
public final class Reflection {
    public enum Visibility { SOLID, SCREEN, REFLECTED }
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final ModConfigSpec.EnumValue<Visibility> MODE = BUILDER
            .comment("SOLID disables reflections. SCREEN samples only visible pixels. REFLECTED allows another view of loaded terrain.")
            .defineEnum("mirrorVisibility", Visibility.REFLECTED);
    private static final ModConfigSpec SPEC = BUILDER.build();

    public Reflection(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, MirrorOptions.SPEC);
    }

    static boolean known() { return SPEC.isLoaded(); }
    public static Visibility visibility() { return SPEC.isLoaded() ? MODE.get() : Visibility.SOLID; }
}
