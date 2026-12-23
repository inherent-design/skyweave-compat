/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.HashSet;
import java.util.Set;

/** Live search budget only. A missing policy retains the original center samples. */
public record LandingPolicy(int additionalChunks,int reach) {
    public static final LandingPolicy CENTER=new LandingPolicy(0,0);

    public LandingPolicy {
        if (additionalChunks<0 || additionalChunks>3 || reach<0 || reach>96
                || reach%16!=0 || (reach==0 && additionalChunks!=0))
            throw new IllegalArgumentException("Expected 0..3 extra landing chunks and reach in 16-block steps through 96");
    }

    public static LandingPolicy parse(String json) {
        int chunks=-1,reach=-1;
        var fields=new HashSet<>(Set.of("schema","additional_chunks","reach"));
        try (var reader=new JsonReader(new StringReader(json))) {
            reader.beginObject();
            while (reader.hasNext()) {
                var key=reader.nextName();
                if (!fields.remove(key) || reader.peek()!=JsonToken.NUMBER)
                    throw new IllegalArgumentException("Unexpected landing field or type: "+key);
                int value=Integer.parseInt(reader.nextString());
                switch(key) {
                    case "schema" -> {
                        if (value!=1) throw new IllegalArgumentException("Unsupported landing schema");
                    }
                    case "additional_chunks" -> chunks=value;
                    case "reach" -> reach=value;
                }
            }
            reader.endObject();
            if (!fields.isEmpty() || reader.peek()!=JsonToken.END_DOCUMENT)
                throw new IllegalArgumentException("Expected one complete landing policy");
            return new LandingPolicy(chunks,reach);
        } catch (IOException malformed) {
            throw new IllegalArgumentException("Invalid landing policy",malformed);
        }
    }
}
