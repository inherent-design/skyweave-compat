package design.inherent.skyweavecompat.startup;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** Registrate 1.3.0+67 and Azimuth 1.4.10 share a startup table across parallel mod constructors. */
public final class ListenerRegistration {
    private ListenerRegistration() {}

    private static final String RECEIVER = "com/tterrag/registrate/util/OneTimeEventReceiver";
    private static final String REGISTER = "(Lcom/tterrag/registrate/AbstractRegistrate;"
            + "Lnet/neoforged/bus/api/EventPriority;Ljava/lang/Class;Ljava/util/function/Consumer;)V";

    public static void serialize(ClassNode target) {
        if (!RECEIVER.equals(target.name) || target.fields.stream().noneMatch(field ->
                "waitingModListeners".equals(field.name) && "Lcom/google/common/collect/Table;".equals(field.desc)
                && (field.access & Opcodes.ACC_STATIC) != 0))
            throw new IllegalStateException("Registrate listener table changed. Check create.listener_registration.");
        var register = target.methods.stream().filter(method -> "addModListener".equals(method.name)
                && REGISTER.equals(method.desc) && (method.access & Opcodes.ACC_STATIC) != 0).findFirst()
                .orElseThrow(() -> new IllegalStateException("Registrate listener signature changed. Check create.listener_registration."));

        // The short overload forwards here. Azimuth checks the owner, marks it, then drains its row
        // and registers a load-complete listener recursively. The class monitor is reentrant, covers
        // every owner sharing this table, and is released before the event bus dispatches callbacks.
        register.access |= Opcodes.ACC_SYNCHRONIZED;
    }
}
