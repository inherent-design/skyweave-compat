/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static design.inherent.skyweavecompat.interaction.SharedUseAdmission.Outcome.*;

class SharedUseAdmissionTest {
    @Test void aCustomRequestAloneCannotAuthorizeAUseAction(){
        var state=new SharedUseAdmission();assertTrue(state.begin(1));assertFalse(state.complete(1));
        assertTrue(state.begin(2));state.observe(PASS);assertTrue(state.complete(2));
        assertFalse(state.complete(2));
    }
    @Test void consumingAndDeniedNativeResultsDominateEitherHandOrder(){
        for(var outcome:new SharedUseAdmission.Outcome[]{CONSUMED,DENIED}){
            var state=new SharedUseAdmission();state.begin(1);state.observe(PASS);state.observe(outcome);state.observe(PASS);assertFalse(state.complete(1));
            state.begin(2);state.observe(outcome);state.observe(PASS);assertFalse(state.complete(2));
        }
    }
    @Test void staleMessagesCannotFinishOrReviveAnotherPress(){
        var state=new SharedUseAdmission();assertTrue(state.begin(9));state.observe(PASS);
        assertFalse(state.begin(8));assertFalse(state.complete(8));assertTrue(state.complete(9));
        assertFalse(state.begin(9));assertFalse(state.complete(9));
    }
    @Test void replacementAndWorldRetirementDiscardPreviousAdmission(){
        var state=new SharedUseAdmission();state.begin(1);state.observe(PASS);state.begin(2);
        assertFalse(state.complete(1));assertFalse(state.complete(2));
        state.begin(3);state.observe(PASS);state.retire();assertFalse(state.complete(3));assertFalse(state.begin(3));
        state.observe(PASS);state.begin(4);assertFalse(state.complete(4));
    }
    @Test void invalidOrExhaustedIdsCannotWrapIntoAValidPress(){
        var state=new SharedUseAdmission();assertFalse(state.begin(0));assertFalse(state.begin(-1));
        assertTrue(state.begin(Long.MAX_VALUE));state.observe(PASS);assertTrue(state.complete(Long.MAX_VALUE));
        assertFalse(state.begin(Long.MIN_VALUE));assertFalse(state.begin(1));
    }
}
