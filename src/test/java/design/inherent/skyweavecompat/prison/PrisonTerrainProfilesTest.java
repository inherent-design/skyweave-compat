/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.prison;


import design.inherent.skyweavecompat.terrain.InteriorField;
import design.inherent.skyweavecompat.terrain.TerrainStage;
import design.inherent.skyweaveprison.world.MainIslands;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.sathrek.sky_archipelago.worldgen.generator.field.IslandShapeArchetype;
import org.sathrek.sky_archipelago.worldgen.generator.field.TerrainColumn;
import org.sathrek.sky_archipelago.worldgen.generator.field.WaterArchetypeColumnProfile;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.ColumnData;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.ColumnProfile;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandDescriptor;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandFamily;
import org.sathrek.sky_archipelago.worldgen.generator.river.RiverColumnPlan;
import static design.inherent.skyweavecompat.prison.PrisonTerrainProfiles.dryExterior;
import static org.junit.jupiter.api.Assertions.*;

class PrisonTerrainProfilesTest {
    private static final MainIslands.Main MAIN=new MainIslands.Main(new MainIslands.Key(-1,-1,42),
            -1115,34,-1361,-1200,30,-1460,-1000,45,-1200);
    private static final WaterArchetypeColumnProfile LAND=WaterArchetypeColumnProfile.OUTSIDE;
    private static final RiverColumnPlan NONE=ColumnData.EMPTY.river();

    private static IslandDescriptor host(int x,int z,long seed) {
        return new IslandDescriptor(IslandFamily.ANCHOR_PLATEAU,x,34,z,64,64,64,0,
                IslandShapeArchetype.CLASSIC,28,100,48,0,0,24,24,.4,seed);
    }

    private static ColumnData column(IslandDescriptor host,int top,WaterArchetypeColumnProfile water,
                                     RiverColumnPlan river) {
        var p=ColumnData.EMPTY.profile();
        var profile=new ColumnProfile(10,top,p.topCap(),p.cliffBand(),p.undersideFringe(),
                p.vegetationHangZone(),host.family());
        return new ColumnData(List.of(new TerrainColumn(10,top)),profile,host,water,river,List.of());
    }

    @Test void openingUsesOnlyOneExteriorReadAndRecoversAfterFailure() {
        var calls=new ArrayList<MainIslands.PreviewStep>();

        var failure=new IllegalStateException("failed provider");
        var terrain=(InteriorField)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{InteriorField.class},(proxy,method,args)->{
                    assertEquals("skyweave$planningColumn",method.getName());
                    assertArrayEquals(new Object[]{-1051,-1297,null,TerrainStage.EXTERIOR},args);
                    assertTrue(calls.size()==1 || calls.size()==2);
                    if (calls.size()==1) throw failure;
                    return column(host(MAIN.x(),MAIN.z(),42),35,LAND,NONE);
                });

            assertSame(failure,assertThrows(IllegalStateException.class,
                    ()->PrisonTerrainProfiles.opening(terrain,null,MAIN,-1051,-1297,calls::add)));
            assertTrue(PrisonTerrainProfiles.opening(terrain,null,MAIN,-1051,-1297,calls::add));
        assertEquals(List.of(MainIslands.PreviewStep.EXTERIOR,MainIslands.PreviewStep.EXTERIOR),calls);

    }

    @Test void openingRequiresTheSameAcceptedAnchorAndAnInBoundsSurface() {
        int x=MAIN.x(),z=MAIN.z();
        var main=host(x,z,42);
        assertFalse(dryExterior(MAIN,ColumnData.EMPTY));
        for (var other:List.of(host(x,z,43),host(x+1,z,42),host(x,z-1,42)))
            assertFalse(dryExterior(MAIN,column(other,35,LAND,NONE)));
        for (int y:new int[]{29,30,45,46})
            assertEquals(y>=30 && y<=45,dryExterior(MAIN,column(main,y,LAND,NONE)));
    }

    @Test void exposedRockAndKnownFloodingRankDifferently() {
        var main=host(MAIN.x(),MAIN.z(),42);
        var ocean=new WaterArchetypeColumnProfile(WaterArchetypeColumnProfile.Region.WATER,
                WaterArchetypeColumnProfile.SurfaceRole.UNDERWATER_FLOOR,WaterArchetypeColumnProfile.BiomeProjection.SOURCE,
                34,36,32,0,true);
        assertTrue(ocean.water());
        assertFalse(dryExterior(MAIN,column(main,34,ocean,NONE)));
        assertTrue(dryExterior(MAIN,column(main,ocean.fluidSurfaceY(),ocean,NONE)));
        var lake=RiverColumnPlan.lake(40,34,36,0,0,0,0);
        assertFalse(dryExterior(MAIN,column(main,34,LAND,lake)));
        assertTrue(dryExterior(MAIN,column(main,36,LAND,lake)));
    }
}
