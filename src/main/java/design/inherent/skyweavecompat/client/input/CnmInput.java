package design.inherent.skyweavecompat.client.input;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.neoforged.fml.loading.LoadingModList;

/** Native key-owner priority and focused text ownership for CNM's raw callbacks. */
public final class CnmInput {
    private static final BooleanSupplier RECIPE_SEARCH = recipeSearch();
    private CnmInput() {}

    public static boolean allowed(KeyMapping mapping) {
        return NativeInputAdmission.active(mapping) && !textFocused();
    }

    private static boolean textFocused() {
        var screen = Minecraft.getInstance().screen;
        if (screen == null) return false;
        if (RECIPE_SEARCH.getAsBoolean()) return true;
        GuiEventListener current = screen;
        Set<GuiEventListener> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int depth = 0; depth < 32; depth++) {
            if (!visited.add(current)) return true;
            if (current instanceof EditBox field && field.visible && field.isFocused()
                    || current instanceof MultiLineEditBox multiline && multiline.visible && multiline.isFocused()) return true;
            if (!(current instanceof ContainerEventHandler container) || container.getFocused() == null) return false;
            current = container.getFocused();
        }
        return true;
    }

    private static BooleanSupplier recipeSearch() {
        if (LoadingModList.get().getModFileById("emi") == null) return () -> false;
        try {
            var method = java.lang.invoke.MethodHandles.publicLookup().findStatic(Class.forName("dev.emi.emi.api.EmiApi"),
                    "isSearchFocused", java.lang.invoke.MethodType.methodType(boolean.class));
            return () -> {
                try { return (boolean) method.invokeExact(); }
                catch (Throwable failure) { throw new IllegalStateException("Cannot observe admitted EMI search focus", failure); }
            };
        } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Cannot bind admitted EMI search focus", failure); }
    }
}
