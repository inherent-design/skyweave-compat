package design.inherent.skyweavecompat.rendering;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import design.inherent.skyweavecompat.mixin.dh.CoverageWindowAccess;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.Arrays;
import java.util.Map;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import static org.junit.jupiter.api.Assertions.*;

/** Execute the actual transformed observer with controlled native data boundaries; no game or GPU claim. */
final class CoverageObservationProbe {
    public static final class Full {
        public final ByteArrayList columnGenerationSteps;
        public Full() {
            byte[] steps = new byte[4096]; Arrays.fill(steps, EDhApiWorldGenerationStep.TERRAIN.value);
            columnGenerationSteps = new ByteArrayList(steps);
        }
        public static int relativePosToIndex(int x, int z) { return x * 64 + z; }
    }
    public static class Source implements CoverageCarrier {
        public final long pos = DhSectionPos.encode((byte)6, 0, 0);
        public int maxVerticalSliceCount = 1;
        public final LongArrayList voidRenderDataContainer;
        public final CoverageWindow window;
        private CoverageColumns coverage;
        public long point;
        Source(CoverageWindow window) {
            this.window = window;
            long[] empty = new long[(window.maxX()-window.minX()) * (window.maxZ()-window.minZ())];
            Arrays.fill(empty, 1L); voidRenderDataContainer = new LongArrayList(empty);
        }
        public long getDataPoint(int x, int z, int y) { window.index(x,z); return point; }
        public CoverageColumns skyweave$coverage() { return coverage; }
        public void skyweave$coverage(CoverageColumns value) { coverage = value; }
    }
    public static final class Cropped extends Source implements CoverageWindowAccess {
        Cropped(CoverageWindow window) { super(window); }
        public int skyweave$minX() { return window.minX(); }
        public int skyweave$maxX() { return window.maxX(); }
        public int skyweave$minZ() { return window.minZ(); }
        public int skyweave$maxZ() { return window.maxZ(); }
    }
    static void verify(ClassNode transformed) throws Exception {
        var extracted = new ClassNode(); extracted.version = Opcodes.V21;
        extracted.access = Opcodes.ACC_PUBLIC; extracted.name = "ExtractedCoverageObserver"; extracted.superName = "java/lang/Object";
        var observer = transformed.methods.stream().filter(method -> method.name.contains("skyweave$observe")).findFirst().orElseThrow();
        observer.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
        extracted.methods.add(observer);
        var names = Map.of(transformed.name, extracted.name,
                "com/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2", Type.getInternalName(Full.class),
                "com/seibel/distanthorizons/core/dataObjects/render/ColumnRenderSource", Type.getInternalName(Source.class),
                "com/seibel/distanthorizons/api/interfaces/render/renderDef/AbstractDhApiRenderDefinition", "java/lang/Object");
        var writer = new ClassWriter(0); extracted.accept(new ClassRemapper(writer, new SimpleRemapper(names)));
        class Loader extends ClassLoader { Class<?> define(byte[] bytes) { return defineClass(null, bytes, 0, bytes.length); } }
        var type = new Loader().define(writer.toByteArray());
        var method = type.getDeclaredMethods()[0]; var definition = new Object();
        for (var window : new CoverageWindow[]{new CoverageWindow(0,64,0,64), new CoverageWindow(0,64,0,1),
                new CoverageWindow(0,64,63,64), new CoverageWindow(0,1,0,64), new CoverageWindow(63,64,0,64)}) {
            Source source = window.maxX()==64 && window.maxZ()==64 && window.minX()==0 && window.minZ()==0
                    ? new Source(window) : new Cropped(window);
            var full = new Full();
            method.invoke(null, new CallbackInfoReturnable<>("coverage", false, source), full, definition);
            assertSame(definition, source.coverage.definition());
            assertEquals(source instanceof Cropped ? CoverageColumns.State.UNKNOWN : CoverageColumns.State.EMPTY, source.coverage.cell(0,0));
            source.point = RenderDataPointUtil.MAX_Y_MASK;
            method.invoke(null, new CallbackInfoReturnable<>("coverage", false, source), full, definition);
            assertEquals(source instanceof Cropped ? CoverageColumns.State.UNKNOWN : CoverageColumns.State.READY, source.coverage.cell(0,0));
            full.columnGenerationSteps.set(0, (byte)0);
            method.invoke(null, new CallbackInfoReturnable<>("coverage", false, source), full, definition);
            assertEquals(CoverageColumns.State.UNKNOWN, source.coverage.cell(0,0));
        }
        method.invoke(null, new CallbackInfoReturnable<>("coverage", false, null), new Full(), definition);
    }
}
