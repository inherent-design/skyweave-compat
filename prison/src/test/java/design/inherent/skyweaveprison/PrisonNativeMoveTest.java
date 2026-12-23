package design.inherent.skyweaveprison;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PrisonNativeMoveTest {
    @Test void nativeOutcomeAndCallbackCauseRemainDistinct() {
        assertEquals(new PrisonNativeMove.Result(true,null),PrisonNativeMove.run(()->true));
        assertEquals(new PrisonNativeMove.Result(false,null),PrisonNativeMove.run(()->false));
        var cause=new IllegalStateException("callback after movement");
        var result=PrisonNativeMove.run(()->{throw cause;});
        assertFalse(result.accepted());assertSame(cause,result.failure());
    }
    @Test void fatalAndScopeIntegrityFailuresDoNotBecomeOrdinaryNativeRefusals() {
        var fatal=new LinkageError("native linkage");
        assertSame(fatal,assertThrows(LinkageError.class,()->PrisonNativeMove.run(()->{throw fatal;})));
        var close=new IllegalStateException("scope changed");
        class Scope implements AutoCloseable { public void close(){throw close;} }
        assertSame(close,assertThrows(IllegalStateException.class,()->{
            try(var ignored=new Scope()) { assertTrue(PrisonNativeMove.run(()->true).accepted()); }
        }));
    }
}
