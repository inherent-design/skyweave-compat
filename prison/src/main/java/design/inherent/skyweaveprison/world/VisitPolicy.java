/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashSet;
import java.util.Set;

/** Live detector inputs, deliberately absent from generator and ledger identity. */
public record VisitPolicy(boolean enabled, int horizontal, int above) {
    public static final VisitPolicy OFF = new VisitPolicy(false,0,0);

    public VisitPolicy {
        if (horizontal<0 || horizontal>128 || above<0 || above>128)
            throw new IllegalArgumentException("Visit margins must be in 0..128");
    }

    public static VisitPolicy parse(String json) {
        var remaining=new HashSet<>(Set.of("schema","enabled","horizontal_margin","above_margin"));
        boolean enabled=false;
        int horizontal=-1,above=-1;
        try (var input=new JsonReader(new StringReader(json))) {
            input.beginObject();
            while (input.hasNext()) {
                String key=input.nextName();
                if (!remaining.remove(key)) throw new IllegalArgumentException("Unexpected or repeated field "+key);
                if (key.equals("enabled")) {
                    if (input.peek()!=JsonToken.BOOLEAN) throw new IllegalArgumentException("Expected a boolean");
                    enabled=input.nextBoolean();
                    continue;
                }
                if (input.peek()!=JsonToken.NUMBER) throw new IllegalArgumentException("Expected integer "+key);
                int value=Integer.parseInt(input.nextString());
                switch (key) {
                    case "schema" -> {
                        if (value!=1) throw new IllegalArgumentException("Unknown visit policy schema");
                    }
                    case "horizontal_margin" -> horizontal=value;
                    case "above_margin" -> above=value;
                }
            }
            input.endObject();
            if (!remaining.isEmpty() || input.peek()!=JsonToken.END_DOCUMENT)
                throw new IllegalArgumentException("Expected one complete Prison visit policy");
            return new VisitPolicy(enabled,horizontal,above);
        } catch (IOException malformed) {
            throw new IllegalArgumentException("Malformed Prison visit policy",malformed);
        }
    }
}
