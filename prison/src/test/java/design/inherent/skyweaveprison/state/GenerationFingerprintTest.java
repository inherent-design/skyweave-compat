package design.inherent.skyweaveprison.state;

import static org.junit.jupiter.api.Assertions.*;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class GenerationFingerprintTest {
    @Test void objectOrderDoesNotChangeSavedIdentityButRealInputsDo() {
        var a=JsonParser.parseString("{\"b\":{\"d\":2,\"c\":1},\"a\":[1,2]}");
        var b=JsonParser.parseString("{\"a\":[1,2],\"b\":{\"c\":1,\"d\":2}}");
        assertEquals(GenerationFingerprint.of(1527,a),GenerationFingerprint.of(1527,b));
        assertEquals("8d89588ebf40f4bd55e5f22185f8d2a935e5c9de2f637f7415273c9d88372c05",GenerationFingerprint.of(1527,a));
        assertNotEquals(GenerationFingerprint.of(1527,a),GenerationFingerprint.of(1528,b));
        assertNotEquals(GenerationFingerprint.of(1527,a,"owned-policy-a"),GenerationFingerprint.of(1527,a,"owned-policy-b"));
        assertNotEquals(GenerationFingerprint.of(1527,a),GenerationFingerprint.of(1527,JsonParser.parseString("{\"a\":[2,1],\"b\":{\"c\":1,\"d\":2}}")));
    }
}
