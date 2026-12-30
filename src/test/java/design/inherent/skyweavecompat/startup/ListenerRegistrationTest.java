package design.inherent.skyweavecompat.startup;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import static org.junit.jupiter.api.Assertions.*;

class ListenerRegistrationTest {
    @Test void onlyTheQueueOwnerIsSynchronized() {
        var target = new ClassNode();
        target.name = "com/tterrag/registrate/util/OneTimeEventReceiver";
        String prefix = "(Lcom/tterrag/registrate/AbstractRegistrate;";
        String suffix = "Ljava/lang/Class;Ljava/util/function/Consumer;)V";
        int flags = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        var forward = new MethodNode(flags, "addModListener", prefix + suffix, null, null);
        var owner = new MethodNode(flags, "addModListener", prefix + "Lnet/neoforged/bus/api/EventPriority;" + suffix, null, null);
        var callback = new MethodNode(Opcodes.ACC_PUBLIC, "accept", "(Ljava/lang/Object;)V", null, null);
        target.methods.add(forward);
        target.methods.add(callback);
        target.methods.add(owner);
        assertThrows(IllegalStateException.class, () -> ListenerRegistration.serialize(target));
        target.fields.add(new FieldNode(Opcodes.ACC_STATIC, "waitingModListeners", "Lcom/google/common/collect/Table;", null, null));
        ListenerRegistration.serialize(target);
        ListenerRegistration.serialize(target);
        assertEquals(flags, forward.access);
        assertEquals(Opcodes.ACC_PUBLIC, callback.access);
        assertEquals(flags | Opcodes.ACC_SYNCHRONIZED, owner.access);
        target.methods.remove(owner);
        assertThrows(IllegalStateException.class, () -> ListenerRegistration.serialize(target));
    }
}
