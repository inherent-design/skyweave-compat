/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.List;

/** World anchors and unclipped field values. Fitted heights remain in the summaries. */
public final class PrisonRegions {
    private PrisonRegions() {}
    public record Region(int x,int z,int cellX,int cellZ,String character,int height,int cadence,
                         int markerY,boolean exitEligible,String origin,String group) {}
    public static List<Region> describe(CourtNetwork.District district,long seed,CourtPolicy policy) {
        int pitch=policy.shape().orElseThrow().program().regionPitch().orElseThrow();
        return district.complexes().stream().map(socket->{
            int x=socket.main().blockX(),z=socket.main().blockZ();
            var field=CourtRegion.sample(seed,x,z,pitch,policy.version());
            return new Region(x,z,field.cellX(),field.cellZ(),field.character(),field.height(),field.cadence(),
                    socket.exitY(),socket.main().exitEligible(),socket.main().origin(),socket.main().group());
        }).toList();
    }
}
