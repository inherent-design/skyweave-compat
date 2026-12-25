/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.dh;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.seibel.distanthorizons.api.enums.config.EDhApiWorldCompressionMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import com.seibel.distanthorizons.core.wrapperInterfaces.IWrapperFactory;
import com.seibel.distanthorizons.core.wrapperInterfaces.block.IBlockStateWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IMinecraftSharedWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IBiomeWrapper;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;

/** Actual pinned parent merge with distinct native ID maps; no game, database or renderer. */
public final class DhParentMaterialProbe {
    private static final IBiomeWrapper BIOME=wrapper(IBiomeWrapper.class,"minecraft:plains");
    private static final IBlockStateWrapper RED=wrapper(IBlockStateWrapper.class,"minecraft:red_stained_glass");
    private static final IBlockStateWrapper BLUE=wrapper(IBlockStateWrapper.class,"minecraft:blue_stained_glass");
    private static final IBiomeWrapper OTHER_BIOME=wrapper(IBiomeWrapper.class,"minecraft:swamp");

    public static void main(String[] args) throws Throwable {
        if(args.length>1 && args[1].equals("patched")) {
            var loader=new DhInitializationProbeLoader("dh-parent-material-test.mixins.json",DhParentMaterialProbe.class.getName());
            var childArgs=args.clone();childArgs[1]="transformed";
            try {loader.loadClass(DhParentMaterialProbe.class.getName()).getMethod("main",String[].class).invoke(null,(Object)childArgs);}
            catch(java.lang.reflect.InvocationTargetException failure) {throw failure.getCause();}
            return;
        }
        var injector=SingletonInjector.INSTANCE;
        injector.bind(IMinecraftSharedWrapper.class,wrapper(IMinecraftSharedWrapper.class,"component platform"));
        injector.bind(IWrapperFactory.class,wrapper(IWrapperFactory.class,"component factory"));
        Config.Common.LodBuilding.worldCompression.setWithoutSaving(EDhApiWorldCompressionMode.MERGE_SAME_BLOCKS);
        if(Config.Common.LodBuilding.worldCompression.get()!=EDhApiWorldCompressionMode.MERGE_SAME_BLOCKS)
            throw new AssertionError("Native compression fixture did not apply");
        boolean repaired=args.length>1 && args[1].equals("transformed");
        var report=new JsonObject();var cases=new JsonArray();
        for(boolean sameLevel:new boolean[]{false,true}) {
            String prefix=sameLevel?"same-level: ":"parent: ";
            cases.add(exercise(prefix+"equal raw ID, changed block",BLUE,BIOME,1,(byte)15,false,false,true,repaired,sameLevel));
            cases.add(exercise(prefix+"identical material and IDs",RED,BIOME,1,(byte)15,false,false,false,repaired,sameLevel));
            cases.add(exercise(prefix+"different raw ID, unchanged material",RED,BIOME,1,(byte)15,true,true,false,repaired,sameLevel));
            cases.add(exercise(prefix+"different raw ID, changed block",BLUE,BIOME,1,(byte)15,true,true,true,repaired,sameLevel));
            cases.add(exercise(prefix+"biome-only mapping change",RED,OTHER_BIOME,1,(byte)15,false,false,true,repaired,sameLevel));
            cases.add(exercise(prefix+"height-only change",RED,BIOME,2,(byte)15,false,true,true,repaired,sameLevel));
            cases.add(exercise(prefix+"light-only change",RED,BIOME,1,(byte)14,false,true,true,repaired,sameLevel));
        }
        for(boolean sameLevel:new boolean[]{false,true})try(var parent=FullDataSourceV2.createEmpty(DhSectionPos.encode(sameLevel?(byte)6:(byte)7,0,sameLevel?2:1));var red=child(RED,BIOME,1,(byte)15,false);
                var empty=FullDataSourceV2.createEmpty(DhSectionPos.encode((byte)6,0,2))) {
            if(!parent.updateFromDataSource(red) || parent.updateFromDataSource(empty) || !material(parent).equals("minecraft:red_stained_glass"))
                throw new AssertionError("Empty source changed useful parent data");
            var row=new JsonObject();row.addProperty("name",(sameLevel?"same-level: ":"parent: ")+"empty source preserves destination");row.addProperty("pass",true);cases.add(row);
        }
        report.addProperty("scope","Actual native parent merge; controlled wrappers, full64x64 glass columns, MERGE_SAME_BLOCKS. No database/GPU/world or other compression-variant acceptance.");
        report.addProperty("repaired",repaired);report.add("cases",cases);report.addProperty("pass",true);
        try(var input=DhParentMaterialProbe.class.getClassLoader().getResourceAsStream(
                "com/seibel/distanthorizons/core/dataObjects/fullData/sources/FullDataSourceV2.class")) {
            var node=new org.objectweb.asm.tree.ClassNode();new org.objectweb.asm.ClassReader(input).accept(node,0);
            report.addProperty("originalNativeMethodFingerprint",ParentMaterialContract.fingerprint(node));
            report.addProperty("originalNativeMergeFingerprint",ParentMaterialContract.mergeFingerprint(node));
        }
        Path output=Path.of(args[0]);Files.createDirectories(output.toAbsolutePath().getParent());
        Files.writeString(output,report.toString()+"\n");System.out.println("DH_PARENT_MATERIAL "+report);
    }

    private static JsonObject exercise(String name,IBlockStateWrapper block,IBiomeWrapper biome,int height,byte skyLight,
            boolean padMapping,boolean originalChanged,boolean repairedChanged,boolean repaired,boolean sameLevel) throws Exception {
        try(var parent=FullDataSourceV2.createEmpty(DhSectionPos.encode(sameLevel?(byte)6:(byte)7,0,sameLevel?2:1));
                var red=child(RED,BIOME,1,(byte)15,false);var input=child(block,biome,height,skyLight,padMapping)) {
            if(!parent.updateFromDataSource(red))throw new AssertionError("Initial useful parent merge was refused");
            boolean changed=parent.updateFromDataSource(input);var column=parent.getColumnAtRelPos(0,0);
            long actual=column.getLong(0),source=input.getColumnAtRelPos(0,0).getLong(0);
            int id=FullDataPointUtil.getId(actual);
            if(changed!=(repaired?repairedChanged:originalChanged) || !material(parent).equals(block.getSerialString())
                    || !parent.mapping.getBiomeWrapper(id).getSerialString().equals(biome.getSerialString())
                    || actual!=FullDataPointUtil.setId(source,id))
                throw new AssertionError(name+": changed="+changed+", material="+material(parent)+", actual="+actual+", source="+source);
            var row=new JsonObject();row.addProperty("name",name);row.addProperty("nativeReportedChanged",changed);
            row.addProperty("block",material(parent));row.addProperty("biome",biome.getSerialString());
            row.addProperty("allNonIdBitsPreserved",true);row.addProperty("pass",true);return row;
        }
    }

    private static FullDataSourceV2 child(IBlockStateWrapper block,IBiomeWrapper biome,int height,byte skyLight,boolean padMapping) throws Exception {
        var source=FullDataSourceV2.createEmpty(DhSectionPos.encode((byte)6,0,2));
        if(padMapping)source.mapping.addIfNotPresentAndGetId(BIOME,block==RED?BLUE:RED);
        int id=source.mapping.addIfNotPresentAndGetId(biome,block);
        long value=FullDataPointUtil.encode(id,height,324,skyLight,(byte)0);
        for(int x=0;x<64;x++)for(int z=0;z<64;z++)source.setSingleColumn(new LongArrayList(new long[]{value}),x,z,
                EDhApiWorldGenerationStep.FEATURES,EDhApiWorldCompressionMode.MERGE_SAME_BLOCKS);
        return source;
    }

    private static String material(FullDataSourceV2 source) {
        return source.mapping.getBlockStateWrapper(FullDataPointUtil.getId(source.getColumnAtRelPos(0,0).getLong(0))).getSerialString();
    }

    private static <T> T wrapper(Class<T> type,String name) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->switch(method.getName()) {
            case "getDelayedSetupComplete","isServerThreadHealthy","isDedicatedServer"->true;
            case "getInstallationDirectory"->new java.io.File(".");
            case "getSerialString","toString"->name;
            case "hashCode"->name.hashCode();
            case "equals"->proxy==args[0];
            default->method.getReturnType()==boolean.class?false:method.getReturnType()==int.class?0:null;
        }));
    }
}
