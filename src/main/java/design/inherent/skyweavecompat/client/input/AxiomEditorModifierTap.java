package design.inherent.skyweavecompat.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/** Input bookkeeping only; Axiom retains its native click consumer, permissions, and UI action. */
public final class AxiomEditorModifierTap {
    private record PhysicalKey(int key, int scan) {}
    private static final ModifierTap TAP = new ModifierTap();
    private static final Set<PhysicalKey> KEYS = new HashSet<>();
    private static final Set<Integer> BUTTONS = new HashSet<>();
    private static KeyMapping editor;
    private static InputConstants.Key key;
    private static KeyModifier modifier;
    private static IKeyConflictContext context;
    private AxiomEditorModifierTap() {}

    public static boolean supported(KeyMapping binding) {
        return binding.getKey().getType() == InputConstants.Type.KEYSYM
                && binding.getKeyModifier() == KeyModifier.NONE
                && KeyModifier.getKeyModifier(binding.getKey()) != KeyModifier.NONE;
    }

    public static boolean resolvedModifierOverlap(KeyMapping binding, KeyMapping other) {
        return supported(binding) && !binding.getKey().equals(other.getKey())
                && binding.hasKeyModifierConflict(other);
    }

    public static void tick(KeyMapping binding) {
        if (editor != binding || !binding.getKey().equals(key)
                || binding.getKeyModifier() != modifier || binding.getKeyConflictContext() != context) {
            TAP.cancelAll(); editor = binding; key = binding.getKey();
            modifier = binding.getKeyModifier(); context = binding.getKeyConflictContext();
        }
        if (!scope() || !supported(binding)) reset();
    }

    public static boolean consume(KeyMapping binding, boolean nativeClick) {
        tick(binding);
        if (!supported(binding)) return nativeClick;
        if (!scope()) return false;
        return TAP.consume(nativeClick);
    }

    public static void keyboard(long window, int code, int scan, int action) {
        if (window != Minecraft.getInstance().getWindow().getWindow()) return;
        var physical = new PhysicalKey(code, scan);
        boolean own = editor != null && supported(editor) && editor.matches(code, scan);
        if (action == GLFW.GLFW_RELEASE) {
            KEYS.remove(physical);
            if (own) TAP.release();
            return;
        }
        if (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_REPEAT) return;
        if (!own) TAP.otherInput();
        if (own && action == GLFW.GLFW_PRESS && scope())
            TAP.press(KEYS.isEmpty() && BUTTONS.isEmpty() && NativeInputAdmission.keyboard(editor, code, scan));
        // GLFW's keysym/scancode identities also cover an unknown keysym without inventing a binding.
        if (KEYS.size() < 512) KEYS.add(physical); else reset();
    }

    public static void mouse(long window, int button, int action) {
        if (window != Minecraft.getInstance().getWindow().getWindow()) return;
        if (action == GLFW.GLFW_PRESS) {
            TAP.otherInput();
            if (button >= 0 && button <= GLFW.GLFW_MOUSE_BUTTON_LAST) BUTTONS.add(button);
        } else if (action == GLFW.GLFW_RELEASE) BUTTONS.remove(button);
    }

    public static void scroll(long window, double x, double y) {
        if (window == Minecraft.getInstance().getWindow().getWindow() && (x != 0 || y != 0)) TAP.otherInput();
    }

    public static void reset() { TAP.cancelAll(); KEYS.clear(); BUTTONS.clear(); }

    private static boolean scope() {
        var mc = Minecraft.getInstance();
        return mc.isWindowActive() && mc.level != null && mc.player != null
                && mc.screen == null && mc.getOverlay() == null;
    }
}
