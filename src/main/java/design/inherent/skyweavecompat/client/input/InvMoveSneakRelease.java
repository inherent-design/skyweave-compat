package design.inherent.skyweavecompat.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/** Retires InvMove's maintained hold state when a screen actually returns to gameplay. */
public final class InvMoveSneakRelease {
    private InvMoveSneakRelease() {}

    // Lives only on the setScreen call stack, including nested or cancelled screen changes.
    public record Exit(LocalPlayer player, KeyboardInput input, KeyMapping mapping,
                       InputConstants.Key key, KeyModifier modifier, long window) {}

    public static Exit before(Minecraft mc) {
        if (mc.screen == null || mc.player == null || mc.options.toggleCrouch().get()
                || mc.player.input.getClass() != KeyboardInput.class) return null;
        var mapping = mc.options.keyShift;
        return new Exit(mc.player, (KeyboardInput) mc.player.input, mapping, mapping.getKey(),
                mapping.getKeyModifier(), mc.getWindow().getWindow());
    }

    public static void after(Minecraft mc, Exit exit) {
        if (exit == null || mc.screen != null || mc.player != exit.player
                || mc.player.input != exit.input || mc.options.toggleCrouch().get()
                || mc.options.keyShift != exit.mapping || !exit.key.equals(exit.mapping.getKey())
                || exit.modifier != exit.mapping.getKeyModifier() || mc.getWindow().getWindow() != exit.window
                || held(exit)) return;
        // Both values matter: InvMove reads the cached input before polling the next world tick.
        exit.mapping.setDown(false);
        exit.input.shiftKeyDown = false;
    }

    private static boolean held(Exit exit) {
        boolean key;
        if (exit.key.getType() == InputConstants.Type.KEYSYM) {
            if (exit.key.getValue() == GLFW.GLFW_KEY_UNKNOWN) return true;
            key = InputConstants.isKeyDown(exit.window, exit.key.getValue());
        } else if (exit.key.getType() == InputConstants.Type.MOUSE) {
            key = GLFW.glfwGetMouseButton(exit.window, exit.key.getValue()) == GLFW.GLFW_PRESS;
        } else {
            // GLFW has no inverse scancode query. Preserve an uncertain binding.
            return true;
        }
        return key && exit.modifier.isActive(KeyConflictContext.IN_GAME);
    }
}
