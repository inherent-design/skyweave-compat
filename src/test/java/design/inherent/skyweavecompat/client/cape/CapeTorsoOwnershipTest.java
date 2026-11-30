package design.inherent.skyweavecompat.client.cape;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import punchymoves.client.render.LegacyTorsoAttachments;
import static org.junit.jupiter.api.Assertions.*;

class CapeTorsoOwnershipTest {
    private static final UUID ACTOR = UUID.fromString("c69b8e2c-c0d3-4d44-a260-273911401a12");
    private static ModelPart part() { return new ModelPart(List.of(), Map.of()); }
    private static CapeTorsoOwnership.Snapshot snapshot(UUID actor, ModelPart part) {
        var result = new CapeTorsoOwnership.Snapshot[1];
        CapeTorsoOwnership.remember(actor, part, () -> result[0] = CapeTorsoOwnership.recordSnapshot());
        return result[0];
    }
    private static void carried(PoseStack stack, ModelPart part, Runnable draw) {
        var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
        // Execute the actual pinned provider's push/ModelPart.translateAndRotate/finally/pop.
        LegacyTorsoAttachments.body(stack, part,
                () -> CapeTorsoOwnership.carried(stack, part, root, normal, draw));
    }

    @Test void originalNativeBodyProvesNoncommutingRotationsAndPartScales() {
        var random = new Random(80317);
        for (int i = 0; i < 240; i++) {
            var body = part();
            body.x = random.nextFloat() * 10 - 5; body.y = random.nextFloat() * 10 - 5; body.z = random.nextFloat() * 10 - 5;
            body.xRot = random.nextFloat() * 2 - 1; body.yRot = random.nextFloat() * 2 - 1; body.zRot = random.nextFloat() * 2 - 1;
            body.xScale = i % 3 == 0 ? -.8f : .7f; body.yScale = 1.3f; body.zScale = .45f;
            var cached = snapshot(ACTOR, body);
            var stack = new PoseStack();
            stack.translate(2.5, -1.75, 8.25);
            stack.mulPose(new Quaternionf().rotationZYX(.37f, -.52f, .18f));
            stack.scale(.6f, 1.4f, .85f);
            var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
            carried(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () ->
                    assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached))));
            assertEquals(root, stack.last().pose()); assertEquals(normal, stack.last().normal());
            assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached));
        }
    }

    @Test void restoredBodiesForeignActorsModelsAndRenderTransformsKeepNativeFallback() {
        var body = part(); body.xRot = .5f; body.yRot = -.3f; body.zScale = .8f;
        var cached = snapshot(ACTOR, body); var stack = new PoseStack(); var other = UUID.randomUUID();
        carried(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () -> {
            assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached));
            assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, null));
            assertFalse(CapeTorsoOwnership.owns(stack, other, cached));
            assertFalse(CapeTorsoOwnership.owns(new PoseStack(), ACTOR, cached));
            assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, snapshot(other, body)));
            assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, snapshot(ACTOR, part())));
            CapeTorsoOwnership.render(other, body, stack, () -> assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached)));
            CapeTorsoOwnership.render(ACTOR, part(), stack, () -> assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached)));
            assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached));
            float old = body.xRot; body.xRot = 0;
            assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached)); body.xRot = old;
            stack.pushPose();
            try {
                stack.mulPose(new Quaternionf().rotationY(.2f));
                assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached));
            } finally { stack.popPose(); }
            assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached));
        }));
    }

    @Test void nestedExceptionsRetireEveryScopeAndNativeStackRestores() {
        var outer = part(); outer.xRot = .6f; var inner = part(); inner.zRot = .3f;
        var cached = snapshot(ACTOR, outer); var nestedId = UUID.randomUUID(); var stack = new PoseStack();
        var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
        carried(stack, outer, () -> CapeTorsoOwnership.render(ACTOR, outer, stack, () -> {
            assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached));
            assertThrows(IllegalArgumentException.class, () -> carried(stack, inner, () ->
                    CapeTorsoOwnership.render(nestedId, inner, stack, () -> {
                        assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached));
                        throw new IllegalArgumentException("owned nested control");
                    })));
            assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached));
        }));
        assertEquals(root, stack.last().pose()); assertEquals(normal, stack.last().normal());
        assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached));
        assertNull(CapeTorsoOwnership.recordSnapshot());
        assertThrows(IllegalArgumentException.class, () -> CapeTorsoOwnership.remember(ACTOR, outer, () -> {
            assertNotNull(CapeTorsoOwnership.recordSnapshot());
            throw new IllegalArgumentException("owned capture failure");
        }));
        assertNull(CapeTorsoOwnership.recordSnapshot());
    }

    @Test void unprovenBodyCarryCannotOwnTouchsNativeDelta() {
        var body = part(); body.xRot = .7f; var cached = snapshot(ACTOR, body); var stack = new PoseStack();
        var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
        CapeTorsoOwnership.carried(stack, body, root, normal, () ->
                CapeTorsoOwnership.render(ACTOR, body, stack, () -> assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached))));
        body.xScale = Float.NaN;
        assertNull(snapshot(ACTOR, body));
    }
}
