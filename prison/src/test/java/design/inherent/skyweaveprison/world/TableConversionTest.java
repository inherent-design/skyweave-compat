/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import org.junit.jupiter.api.Test;
import static design.inherent.skyweaveprison.world.TableConversion.*;
import static design.inherent.skyweaveprison.world.TableConversion.Block.*;
import static org.junit.jupiter.api.Assertions.*;

class TableConversionTest {
    @Test void requireTheProviderInThisDispatchEvenUnderReentrantUse() {
        var dispatch=new StackTraceElement("net.neoforged.neoforge.common.CommonHooks","onRightClickBlock",null,-1);
        var handler=new StackTraceElement("fuzs.visualworkbench.handler.Example","convert",null,-1);
        var other=new StackTraceElement("fuzs.visualworkbenchextra.Example","convert",null,-1);
        assertTrue(providerDispatch(java.util.List.of(handler,dispatch).iterator()));
        assertFalse(providerDispatch(java.util.List.of(other,dispatch).iterator()));
        assertFalse(providerDispatch(java.util.List.of(dispatch,handler,dispatch).iterator()));
        assertFalse(providerDispatch(java.util.List.of(handler).iterator()));
        assertFalse(providerDispatch(java.util.List.of(dispatch).iterator()));
    }

    @Test void revocationRemovesOnlyTheOriginalAndCannotRestoreAnAbsentPosition() {
        long table=net.minecraft.core.BlockPos.asLong(-173,85,-166);
        long panel=net.minecraft.core.BlockPos.asLong(-183,85,-172);
        long cache=net.minecraft.core.BlockPos.asLong(-186,85,-172);
        var original=java.util.List.of(panel,table,cache);
        var revoked=GeneratedActions.Claims.without(original,table);
        assertEquals(java.util.List.of(panel,cache),revoked);
        assertEquals(revoked,GeneratedActions.Claims.without(revoked,table));
        assertEquals(3,original.size());
        assertThrows(UnsupportedOperationException.class,()->revoked.add(table));
    }

    @Test void everyIntermediateStateRefusesIncompleteAuthority() {
        for (var stage:TableConversion.values()) {
            boolean installed=stage==DIRECT || stage==REBUILT;
            assertEquals(installed || stage==REMOVED,stage.pending());
            for (int bits=0;bits<8;bits++)
                assertEquals(installed && bits==7,stage.complete((bits&1)!=0,(bits&2)!=0,(bits&4)!=0));
        }
    }

    @Test void onlyAnExactNativeTransitionCanStayProvisional() {
        for (var stage:TableConversion.values()) for (var from:Block.values()) for (var to:Block.values()) {
            var expected=REJECTED;
            if (stage==ORIGINAL && from==VANILLA && to==AIR) expected=REMOVED;
            if (stage==ORIGINAL && from==VANILLA && to==PROVIDER) expected=DIRECT;
            if (stage==REMOVED && from==AIR && to==PROVIDER) expected=REBUILT;
            assertEquals(expected,stage.write(from,to,true));
            assertEquals(FOREIGN,stage.write(from,to,false));
        }
    }

    @Test void neverRecoverAuthorityAfterAnyUnrelatedWriteOrAnExtraReplacement() {
        for (int flags=0;flags<8;flags++) {
            var first=ORIGINAL.write(VANILLA,AIR,(flags&1)!=0);
            assertFalse(first.complete(true,true,true));
            var second=first.write(AIR,PROVIDER,(flags&2)!=0);
            assertEquals((flags&3)==3,second.complete(true,true,true));
            for (var replacement:Block.values()) {
                var third=second.write(PROVIDER,replacement,(flags&4)!=0);
                assertFalse(third.pending());
                assertFalse(third.complete(true,true,true));
            }
        }
        assertFalse(ORIGINAL.write(VANILLA,OTHER,true).write(OTHER,PROVIDER,true).complete(true,true,true));
        assertFalse(ORIGINAL.write(VANILLA,AIR,true).write(AIR,VANILLA,true)
                .write(VANILLA,PROVIDER,true).complete(true,true,true));
    }
}
