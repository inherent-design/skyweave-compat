/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.bootstrap;

import cpw.mods.modlauncher.api.ITransformer;
import cpw.mods.modlauncher.api.ITransformerVotingContext;
import cpw.mods.modlauncher.api.TargetType;
import cpw.mods.modlauncher.api.TransformerVoteResult;
import java.util.Set;
import java.util.stream.Collectors;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/** Independently authored exact-boundary interop; native lighting and shader safety bodies remain. */
public final class GrassriseTransformer implements ITransformer<ClassNode> {
    private final Set<Target<ClassNode>> targets;
    private final String sodium;

    public GrassriseTransformer(Set<String> names, String sodium) {
        if (!GrassriseBackend.portedPath(sodium)) throw new IllegalArgumentException("Unreviewed Sodium backend: " + sodium);
        this.sodium = sodium;
        targets = names.stream().map(Target::<ClassNode>targetClass).collect(Collectors.toUnmodifiableSet());
    }

    @Override public ClassNode transform(ClassNode node, ITransformerVotingContext context) {
        adapt(node, sodium);
        return node;
    }
    @Override public TransformerVoteResult castVote(ITransformerVotingContext context) { return TransformerVoteResult.YES; }
    @Override public Set<Target<ClassNode>> targets() { return targets; }
    @Override public TargetType<ClassNode> getTargetType() { return TargetType.CLASS; }

    public static void adapt(ClassNode node) {
        adapt(node, GrassriseBackend.BETA);
    }

    public static void adapt(ClassNode node, String sodium) {
        if (!GrassriseBackend.portedPath(sodium)) throw new IllegalArgumentException("Unreviewed Sodium backend: " + sodium);
        if (node.name.equals(GrassriseBackend.INTEGRATION.replace('.', '/'))) {
            String mode = node.name + "$Mode";
            var method = method(node, "select", "(ZLjava/lang/String;Ljava/lang/String;)L" + mode + ";");
            require(literals(method, GrassriseBackend.STABLE) == 1 && literals(method, GrassriseBackend.BETA) == 0,
                    "backend selector");
            var original = new LabelNode();var prefix = new InsnList();
            prefix.add(new VarInsnNode(Opcodes.ILOAD, 0));prefix.add(new JumpInsnNode(Opcodes.IFEQ, original));
            exact(prefix, 1, "1.21.1", original);exact(prefix, 2, sodium, original);
            prefix.add(new FieldInsnNode(Opcodes.GETSTATIC, mode, "SODIUM", "L" + mode + ";"));
            prefix.add(new InsnNode(Opcodes.ARETURN));prepend(method, prefix, original);
        } else if (node.name.equals(GrassriseBackend.SHADER_INTEGRATION.replace('.', '/'))) {
            var method = method(node, "supports", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Z");
            require(literals(method, GrassriseBackend.STABLE) == 1 && literals(method, GrassriseBackend.BETA) == 0
                    && literals(method, "1.21.1") == 1 && literals(method, GrassriseBackend.IRIS) == 1, "shader selector");
            var original = new LabelNode();var prefix = new InsnList();
            exact(prefix, 0, "1.21.1", original);exact(prefix, 1, sodium, original);
            exact(prefix, 2, GrassriseBackend.IRIS, original);
            prefix.add(new InsnNode(Opcodes.ICONST_1));prefix.add(new InsnNode(Opcodes.IRETURN));
            prepend(method, prefix, original);
        } else if (node.name.equals(GrassriseBackend.RUNTIME_GATE.replace('.', '/'))) {
            var method = method(node, "isRuntimeCompatible", "()Z");
            var stable = new java.util.ArrayList<LdcInsnNode>();int versions = 0, markers = 0;
            for (var instruction : method.instructions) {
                if (instruction instanceof LdcInsnNode literal && GrassriseBackend.STABLE.equals(literal.cst)) stable.add(literal);
                if (instruction instanceof MethodInsnNode call && call.owner.equals(node.name)) {
                    if (call.name.equals("hasExactVersion") && call.desc.equals("(Ljava/lang/String;Ljava/lang/String;)Z")) versions++;
                    if (call.name.equals("markerMathIsSafe") && call.desc.equals("()Z")) markers++;
                }
            }
            require(stable.size() == 1 && literals(method, GrassriseBackend.IRIS) == 1
                    && literals(method, GrassriseBackend.BETA) == 0 && versions == 2 && markers == 1, "runtime shader safety");
            stable.getFirst().cst = sodium;
        } else if (node.name.equals(GrassriseBackend.EMITTER.replace('.', '/'))) {
            var method = method(node, "grassriseShaders$mark", "(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;Lnet/caffeinemc/mods/sodium/client/render/frapi/mesh/MutableQuadViewImpl;[FLnet/caffeinemc/mods/sodium/client/render/chunk/terrain/material/Material;)V");
            var calls = new java.util.ArrayList<MethodInsnNode>();
            for (var instruction : method.instructions)
                if (instruction instanceof MethodInsnNode call
                        && call.owner.equals("net/caffeinemc/mods/sodium/client/render/frapi/mesh/MutableQuadViewImpl")
                        && call.name.equals("getY") && call.desc.equals("(I)F")) calls.add(call);
            require(calls.size() == 1 && calls.getFirst().getOpcode() == Opcodes.INVOKEVIRTUAL, "quad emitter");
            calls.getFirst().name = "sodium$getY";
        } else throw new IllegalArgumentException("Unexpected Grassrise target: " + node.name);
    }

    private static MethodNode method(ClassNode node, String name, String descriptor) {
        var methods = node.methods.stream().filter(method -> method.name.equals(name) && method.desc.equals(descriptor)).toList();
        require(methods.size() == 1, name);return methods.getFirst();
    }
    private static int literals(MethodNode method, String value) {
        int count = 0;
        for (var instruction : method.instructions)
            if (instruction instanceof LdcInsnNode literal && value.equals(literal.cst)) count++;
        return count;
    }
    private static void exact(InsnList code, int local, String value, LabelNode original) {
        code.add(new LdcInsnNode(value));code.add(new VarInsnNode(Opcodes.ALOAD, local));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFEQ, original));
    }
    private static void prepend(MethodNode method, InsnList code, LabelNode original) {
        code.add(original);code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(code);method.maxStack = Math.max(method.maxStack, 2);
    }
    private static void require(boolean valid, String boundary) {
        if (!valid) throw new IllegalStateException("Native Grassrise " + boundary + " contract changed; refusing adaptation");
    }
}
