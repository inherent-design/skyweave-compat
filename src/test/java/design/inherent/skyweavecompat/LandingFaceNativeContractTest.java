package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.FaceLandingPolicy;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import static org.junit.jupiter.api.Assertions.*;

/** Runs the pinned native face rules; it does not claim Mixin transformation or rendered pixels. */
class LandingFaceNativeContractTest {
    @TempDir Path temporary;

    private URLClassLoader expressions() throws Exception {
        byte[] bytes;
        try (var input = getClass().getResourceAsStream(
                "/META-INF/jarjar/punchy-expressions-1.21.1-neoforge-1.0.9.jar")) {
            assertNotNull(input, "Missing nested Expressions in pinned Moves");
            bytes = input.readAllBytes();
        }
        assertEquals("a78d13ff1b7305fed389760be2ee8b0e2f7e2ddd72e5b7f7366b13ae281dbf59",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        var path = temporary.resolve("expressions.jar"); Files.write(path, bytes);
        return new URLClassLoader(new java.net.URL[]{path.toUri().toURL()}, getClass().getClassLoader());
    }

    @Test void nativePainAndWinceRequireNoHurtBeforeRepairAndDisappearWithLightCue() throws Exception {
        try (var loader = expressions()) {
            var cues = loader.loadClass("punchymoves.client.face.FaceCues");
            var reactions = loader.loadClass("punchymoves.client.face.FaceReactions");
            var expression = loader.loadClass("punchymoves.client.face.FaceExpression");
            for (var rule : new String[][]{{"2", "lambda$static$12", "WINCE"}, {"3", "lambda$static$8", "PAIN"}}) {
                var sample = cues.getConstructor().newInstance();
                var landing = cues.getField("landingWeight");
                int weight = Integer.parseInt(rule[0]); landing.setInt(sample, weight);
                cues.getField("sinceLanding").setInt(sample, 0);
                cues.getField("hurtTicks").setFloat(sample, 1_000_000);
                var nativeRule = reactions.getDeclaredMethod(rule[1], cues); nativeRule.setAccessible(true);
                var expected = expression.getField(rule[2]).get(null);
                assertSame(expected, nativeRule.invoke(null, sample), "Original non-hurt counterexample");
                landing.setInt(sample, FaceLandingPolicy.weight(weight, false, 1_000_000));
                assertNull(nativeRule.invoke(null, sample));
                // A received injury still uses the exact original rule and severity.
                landing.setInt(sample, FaceLandingPolicy.weight(weight, true, 0));
                assertSame(expected, nativeRule.invoke(null, sample));
            }
        }
    }

    @Test void cueReturnBoundaryPrecedesExplicitPreviewAndWinner() throws Exception {
        try (var loader = expressions(); var input = loader.getResourceAsStream("punchymoves/client/face/FaceObserver.class")) {
            assertNotNull(input); var node = new ClassNode(); new ClassReader(input).accept(node, 0);
            var cues = node.methods.stream().filter(m -> m.name.equals("cues")).toList();
            assertEquals(1, cues.size());
            assertEquals("(Lpunchymoves/client/face/api/FacePose;Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;)Lpunchymoves/client/face/FaceCues;", cues.getFirst().desc);
            int returns = 0;
            for (var instruction : cues.getFirst().instructions) if (instruction.getOpcode() == Opcodes.ARETURN) returns++;
            assertEquals(1, returns);
            var frame = node.methods.stream().filter(m -> m.name.equals("frame")).findFirst().orElseThrow();
            int cueIndex = -1, previewIndex = -1, winnerIndex = -1, index = 0;
            for (var instruction : frame.instructions) {
                if (instruction instanceof MethodInsnNode call) {
                    if (call.name.equals("cues") && call.owner.equals(node.name)) cueIndex = index;
                    if (call.name.equals("stage") && call.owner.endsWith("/FaceReactions")) previewIndex = index;
                    if (call.name.equals("winner") && call.owner.endsWith("/FaceReactions")) winnerIndex = index;
                }
                index++;
            }
            assertTrue(cueIndex >= 0 && cueIndex < previewIndex && previewIndex < winnerIndex);
        }
    }
}
