/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.dh;

import java.security.MessageDigest;
import java.util.HexFormat;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** Raw incoming-ID comparisons are private operand contracts, not public DH APIs. */
public final class ParentMaterialContract {
    private static final String METHOD="updateFromOneBelowDetailLevel";
    private static final String SAVE_METHOD="updateFromSameDetailLevel";
    private static final String REVIEWED_MERGES="d38901379d9746f8bb53d3535cc096edffd4452f59ba82e60d0f90525a4bb058";
    private static final String DESCRIPTOR="(Lcom/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2;[I)Z";
    private ParentMaterialContract() {}

    public static void verify(ClassNode target) {
        String actual=mergeFingerprint(target);
        if(!REVIEWED_MERGES.equals(actual))throw new IllegalStateException(
                "SKYWEAVE_DH_PARENT_MATERIAL_BODY_CHANGED: Distant Horizons parent-column implementation changed ("+actual+"). "
                +"Set distant_horizons.parent_material_updates=false and restart before attempting this provider update.");
    }

    public static String fingerprint(ClassNode target) {
        return fingerprint(target,java.util.List.of(METHOD));
    }

    public static String mergeFingerprint(ClassNode target) {
        return fingerprint(target,java.util.List.of(METHOD,SAVE_METHOD));
    }

    private static String fingerprint(ClassNode target,java.util.List<String> names) {
        var methods=names.stream().map(name->target.methods.stream()
                .filter(m->name.equals(m.name) && DESCRIPTOR.equals(m.desc)).toList()).toList();
        if(methods.stream().anyMatch(matches->matches.size()!=1))return "missing-or-ambiguous-parent-merge";
        // Isolate this method so unrelated provider changes remain admissible. A second
        // pass removes debug tables/frames and their unused constant-pool entries.
        var writer=new ClassWriter(0);
        writer.visit(Opcodes.V21,Opcodes.ACC_PUBLIC,"contract/ParentColumn",null,"java/lang/Object",null);
        methods.forEach(matches->matches.getFirst().accept(writer));writer.visitEnd();
        var normalized=new ClassWriter(0);
        new ClassReader(writer.toByteArray()).accept(normalized,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray()));}
        catch(java.security.NoSuchAlgorithmException failure) {throw new IllegalStateException("SHA-256 unavailable",failure);}
    }
}
