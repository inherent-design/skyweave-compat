/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.dh;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LineNumberNode;
import static org.junit.jupiter.api.Assertions.*;

class ParentMaterialContractTest {
    private static ClassNode original() throws Exception {
        try(var input=ParentMaterialContractTest.class.getClassLoader().getResourceAsStream(
                "com/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2.class")) {
            assertNotNull(input);var node=new ClassNode();new ClassReader(input).accept(node,0);return node;
        }
    }
    @Test void admitsTheReviewedNativeOperandContract() throws Exception {ParentMaterialContract.verify(original());}
    @Test void ignoresUnrelatedProviderMethods() throws Exception {
        var node=original();node.methods.stream().filter(m->m.name.equals("getPos")).findFirst().orElseThrow().instructions.insert(new InsnNode(Opcodes.NOP));
        ParentMaterialContract.verify(node);
    }
    @Test void ignoresDebugLineChanges() throws Exception {
        var node=original();var method=node.methods.stream().filter(m->m.name.equals("updateFromOneBelowDetailLevel")).findFirst().orElseThrow();
        var label=new LabelNode();method.instructions.insert(label);method.instructions.insert(label,new LineNumberNode(24680,label));
        ParentMaterialContract.verify(node);
    }
    @Test void changedOperandBodyNamesItsOwnOptOutAndRestart() throws Exception {
        var node=original();node.methods.stream().filter(m->m.name.equals("updateFromOneBelowDetailLevel")).findFirst().orElseThrow().instructions.insert(new InsnNode(Opcodes.NOP));
        var failure=assertThrows(IllegalStateException.class,()->ParentMaterialContract.verify(node));
        assertTrue(failure.getMessage().contains("SKYWEAVE_DH_PARENT_MATERIAL_BODY_CHANGED"));
        assertTrue(failure.getMessage().contains("distant_horizons.parent_material_updates=false"));
        assertTrue(failure.getMessage().contains("restart"));
    }
    @Test void missingPrivateTargetIsRefused() throws Exception {
        var node=original();node.methods.removeIf(m->m.name.equals("updateFromOneBelowDetailLevel"));
        assertThrows(IllegalStateException.class,()->ParentMaterialContract.verify(node));
    }
    @Test void changedSameLevelSaveBodyIsRefused() throws Exception {
        var node=original();node.methods.stream().filter(m->m.name.equals("updateFromSameDetailLevel")).findFirst().orElseThrow().instructions.insert(new InsnNode(Opcodes.NOP));
        assertThrows(IllegalStateException.class,()->ParentMaterialContract.verify(node));
    }
    @Test void missingSameLevelSaveTargetIsRefused() throws Exception {
        var node=original();node.methods.removeIf(m->m.name.equals("updateFromSameDetailLevel"));
        assertThrows(IllegalStateException.class,()->ParentMaterialContract.verify(node));
    }
}
