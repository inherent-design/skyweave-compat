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
        CapeTorsoOwnership.carry(stack, part, () -> {
            var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
            // The real-Mixin probe separately verifies the observation's exact native call site.
            LegacyTorsoAttachments.body(stack, part, () -> {
                CapeTorsoOwnership.translated(stack, part, root, normal);
                CapeTorsoOwnership.draw(stack, part, draw);
            });
        });
    }

    @Test void palBodyProofNeedsCurrentActorPartStackPoseAndNormalButNoTouchCache() {
        var body = part(); body.x = 1.5f; body.xRot = .45f; body.yRot = -.23f;
        body.xScale = 1.2f; body.yScale = .8f; body.zScale = 1.1f;
        var stack = new PoseStack();
        carried(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () -> {
            assertTrue(CapeTorsoOwnership.carries(stack, ACTOR));
            assertFalse(CapeTorsoOwnership.carries(stack, UUID.randomUUID()));
            assertFalse(CapeTorsoOwnership.carries(new PoseStack(), ACTOR));
            var pose = new Matrix4f(stack.last().pose());
            stack.translate(.1f, 0, 0);
            assertFalse(CapeTorsoOwnership.carries(stack, ACTOR));
            stack.last().pose().set(pose);
            var normal = new Matrix3f(stack.last().normal());
            stack.last().normal().scale(1.01f);
            assertFalse(CapeTorsoOwnership.carries(stack, ACTOR));
            stack.last().normal().set(normal);
            body.xScale = 1;
            assertFalse(CapeTorsoOwnership.carries(stack, ACTOR));
            body.xScale = 1.2f;
            assertTrue(CapeTorsoOwnership.carries(stack, ACTOR));
            CapeTorsoOwnership.render(ACTOR, part(), stack,
                    () -> assertFalse(CapeTorsoOwnership.carries(stack, ACTOR)));
            assertTrue(CapeTorsoOwnership.carries(stack, ACTOR));
        }));
        assertFalse(CapeTorsoOwnership.carries(stack, ACTOR));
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

    @Test void nativeOptimizedBodyMathStillOwnsItsActualCarry() {
        var body = part();
        body.x = -.04109256f; body.y = .17651176f; body.z = -.97010994f;
        body.xRot = .065603316f; body.yRot = -.04599376f; body.zRot = -.019532166f;
        var nativeTransform = new net.caffeinemc.mods.sodium.mixin.features.render.entity.ModelPartMixin();
        nativeTransform.x = body.x; nativeTransform.y = body.y; nativeTransform.z = body.z;
        nativeTransform.xRot = body.xRot; nativeTransform.yRot = body.yRot; nativeTransform.zRot = body.zRot;
        nativeTransform.xScale = body.xScale; nativeTransform.yScale = body.yScale; nativeTransform.zScale = body.zScale;
        var cached = snapshot(ACTOR, body); var stack = new PoseStack();
        stack.mulPose(new Quaternionf().rotationZYX(.37f, -.52f, .18f));
        var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
        CapeTorsoOwnership.carry(stack, body, () -> {
            stack.pushPose();
            try {
                // Execute the pinned optimizer's actual method; no copy of its matrix algorithm.
                nativeTransform.translateAndRotate(stack);
                CapeTorsoOwnership.translated(stack, body, root, normal);
                CapeTorsoOwnership.draw(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () ->
                        assertTrue(CapeTorsoOwnership.owns(stack, ACTOR, cached))));
            } finally { stack.popPose(); }
        });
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
        CapeTorsoOwnership.carry(stack, body, () -> CapeTorsoOwnership.draw(stack, body, () ->
                CapeTorsoOwnership.render(ACTOR, body, stack, () -> assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached)))));
        body.xScale = Float.NaN;
        assertNull(snapshot(ACTOR, body));
    }

    @Test void duplicateForeignOrChangedNativeCallCannotBorrowOwnership() {
        var body = part(); body.xRot = .7f; var cached = snapshot(ACTOR, body); var stack = new PoseStack();
        var root = new Matrix4f(stack.last().pose()); var normal = new Matrix3f(stack.last().normal());
        CapeTorsoOwnership.carry(stack, body, () -> {
            stack.pushPose();
            try {
                body.translateAndRotate(stack);
                CapeTorsoOwnership.translated(stack, part(), root, normal);
                CapeTorsoOwnership.draw(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () ->
                        assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached))));
                CapeTorsoOwnership.translated(stack, body, root, normal);
                stack.translate(.001f, 0, 0);
                CapeTorsoOwnership.draw(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () ->
                        assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached))));
            } finally { stack.popPose(); }
        });
        CapeTorsoOwnership.carry(stack, body, () -> {
            stack.pushPose();
            try {
                body.translateAndRotate(stack);
                CapeTorsoOwnership.translated(stack, body, root, normal);
                CapeTorsoOwnership.translated(stack, body, root, normal);
                CapeTorsoOwnership.draw(stack, body, () -> CapeTorsoOwnership.render(ACTOR, body, stack, () ->
                        assertFalse(CapeTorsoOwnership.owns(stack, ACTOR, cached))));
            } finally { stack.popPose(); }
        });
    }
}
