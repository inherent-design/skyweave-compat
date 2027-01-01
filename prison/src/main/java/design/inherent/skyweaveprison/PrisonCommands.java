package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.state.NodeLedger;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.*;
import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Read the loaded world and its saved plan. No debug markers, tickets, or synthetic progress. */
final class PrisonCommands {
    private PrisonCommands() {}
    static boolean player(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer p && source.source==p
                && p.server.getPlayerList().getPlayer(p.getUUID())==p;
    }
    static boolean operator(CommandSourceStack source) {
        return player(source) && source.hasPermission(2) && source.getEntity() instanceof ServerPlayer p && p.hasPermissions(2);
    }
    static MutableComponent action(String label,String leaf) {
        return Component.literal("["+label+"]").withStyle(s->s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,"/skyweave prison "+leaf)));
    }
    static MutableComponent row(String label,Object value) {
        String text=String.valueOf(value);
        boolean wrap=label.length()+text.length()+4>52 || text.contains("\n") || label.contains("\n");
        return Component.literal("\n  "+label+(wrap ? "\n    " : "  ")).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(text.replace("\n","\n    ")).withStyle(ChatFormatting.WHITE));
    }
    static int help(CommandSourceStack source) {
        if (!player(source)) return send(source,Component.literal(source.hasPermission(2)
                ? "Prison guide\n  Courts  /skyweave prison guide courts <districtX> <districtZ> [housing]"
                : "Join the world as a player to check your crossing."));
        var message=Component.literal("Prison\n  ").append(action("Status","status")).append("  ").append(action("Visits","visits"));
        if(operator(source)) message.append("\n  ").append(action("Guide","guide")).append("  ").append(action("Inspect","inspect"))
                .append("\n  Enter  /prison enter\n  Nearby exit  /prison exit\n  Saved entry  /prison exit entry");
        return send(source,message);
    }
    static int guide(CommandSourceStack source) {
        if (!operator(source)) return help(source);
        return send(source,Component.literal("Prison guide\n  ").append(action("Nearby exits","guide exits"))
                .append("  ").append(action("Rooms here","guide rooms here"))
                .append("\n  Courts  /prison guide courts <districtX> <districtZ> [housing]"));
    }
    private static int send(CommandSourceStack source,Component message) {
        source.sendSuccess(()->message,false);return 1;
    }
    private static int refuse(CommandSourceStack source,String reason) {
        source.sendFailure(Component.literal(reason));return 0;
    }
    private static SpatialPrisonGenerator generator(ServerPlayer player) {
        if(player.serverLevel().dimension()!=PrisonContent.DIMENSION
                || !(player.serverLevel().getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g)
                || g.islands()==null)throw new IllegalArgumentException("Stand in a generated Prison court or passage.");
        return g;
    }
    private static BlockState read(ServerPlayer player,BlockPos pos) {
        var chunk=player.serverLevel().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null?null:chunk.getBlockState(pos);
    }
    // Conservatively stop at the first occupied voxel, including glass, bars, and unloaded boundaries.
    static BlockPos target(ServerPlayer player) {
        Vec3 eye=player.getEyePosition(),end=eye.add(player.getLookAngle().scale(Math.min(8,player.blockInteractionRange())));
        return BlockGetter.traverseBlocks(eye,end,player,(p,at)->{
            var state=read(p,at);
            return state!=null && state.isAir()?null:at.immutable();
        },p->null);
    }
    static BlockPos nearby(ServerPlayer player) {
        var feet=player.blockPosition();
        var state=read(player,feet);
        if(state==null)return null;
        if(state.is(PrisonContent.EXIT.get()))return feet;
        var aimed=target(player);
        var hit=aimed==null?null:read(player,aimed); if(hit!=null && aimed.closerThan(feet,3)
                && hit.is(PrisonContent.EXIT.get()))return aimed;
        return ExitStatus.nearby(feet,at->{
            var actual=read(player,at);
            if(actual==null)return ExitStatus.Cell.CLOSED;
            if(actual.is(PrisonContent.EXIT.get()))return ExitStatus.Cell.EXIT;
            return actual.isAir()?ExitStatus.Cell.OPEN:ExitStatus.Cell.CLOSED;
        });
    }
    private static IslandTravel.Contact contact(ServerPlayer player) {
        var g=generator(player);
        var pos=nearby(player);
        if(pos==null)throw new IllegalArgumentException("Stand beside one white exit or look directly at it.");
        var main=g.mainAt(pos);
        if(main==null || !g.islands().accepts(main))throw new IllegalArgumentException("This exit no longer matches the island plan.");
        return new IslandTravel.Contact(pos,main,new NodeLedger.Island(g.providerIdentity(),main.key()),true);
    }
    static int cross(ServerPlayer player) {
        try {
            var contact=contact(player);
            if(!contact.current(player,player.server.overworld())) {
                player.sendSystemMessage(Component.literal("Check your visit and exit discovery before crossing. ").append(action("Status","status")));
                return 0;
            }
            return PrisonServer.cross(player,contact,null)?1:0;
        } catch(IllegalArgumentException ex) {player.sendSystemMessage(Component.literal(ex.getMessage()));return 0;}
    }
    static int inspect(CommandSourceStack source,String kind) {
        try {
            var p=(ServerPlayer)source.getEntity();
            var g=generator(p);
            if(kind.equals("exit")) {
                var contact=contact(p);var main=contact.main();
                var history=PrisonData.get(p.server).ledger();
                return send(source,Component.literal("Island exit").append(row("Position",contact.position().toShortString()))
                        .append(row("Main island",main.key().destination().isEmpty() ? "skyweave:main/"+main.key().cellX()+"/"+main.key().cellZ() : Long.toHexString(main.key().seed())+".0.0"))
                        .append(row("Center",main.x()+" "+main.y()+" "+main.z()))
                        .append(row("Island visited",history.earned(p.getUUID(),contact.island(),NodeLedger.Fact.VISIT)?"Yes":"No"))
                        .append(row("Exit discovered",history.earned(p.getUUID(),contact.island(),NodeLedger.Fact.DISCOVERY)?"Yes":"No"))
                        .append("\n  ").append(action("Status","status")));
            }
            if(kind.equals("room") || kind.equals("connections")) {
                var feet=p.blockPosition();
                if(read(p,feet)==null)return refuse(source,"This area isn’t loaded.");
                var message=Component.literal(g.inspect(feet)).append(row("Observed feet",p.onGround()&&!p.isPassenger()
                        ?String.format(Locale.ROOT,"Y%.2f",p.getY()):"Unavailable"));
                if(kind.equals("connections")) {
                    for(var dir:Direction.Plane.HORIZONTAL) {
                        var pos=feet.relative(dir);var found=read(p,pos);
                        if(found==null){message.append(row(dir.getName(),"Neighbor unloaded"));continue;}
                        var expected=g.stateAt(pos.getX(),pos.getY(),pos.getZ());
                        message.append(row(dir.getName()+" expected",id(expected)))
                                .append(row("Found",id(found)).withStyle(found==expected?ChatFormatting.GRAY:ChatFormatting.GOLD));
                    }
                } else message.append("\n  ").append(action("Connections","inspect connections")).append("  ").append(action("Block","inspect block"));
                return send(source,message);
            }
            var at=target(p);
            if(at==null)return refuse(source,"Look directly at a block within reach.");
            var state=read(p,at);
            if(state==null)return refuse(source,"That block isn’t loaded.");
            var fitting=g.fittingAt(at);
            if(kind.equals("loot")) {
                if(fitting==null || !fitting.fixture().cache())return refuse(source,"No planned cache at this block.");
                var table=fitting.table();var display=Component.literal("Prison supplies");
                int separator=table.lastIndexOf('_');
                if(separator>table.indexOf('/') && table.substring(separator+1).matches("[0-3]"))
                    display.append(row("Tier",table.substring(separator+1))).append(row("Pool",table.substring(table.indexOf('/')+1,separator)));
                display.append(row("Table","skyweave_prison:"+table))
                        .append(row("Planned",fitting.pot()?"Pot":fitting.shulker()?"Shulker box":fitting.chest()?"Chest":"Barrel"))
                        .append(row("Found",id(state)));
                boolean converted=GeneratedActions.convertedBarrel(state)||GeneratedActions.convertedChest(state)
                        ||GeneratedActions.convertedPot(state)||GeneratedActions.convertedShulker(state);
                display.append(row("Provider",converted?"Lootr":"Conversion unconfirmed"))
                        .append(row("Claim",GeneratedActions.recorded(p.serverLevel(),at)?"Recorded":"Unconfirmed"));
                if(fitting.chest()||fitting.shulker())display.append(row("Space above",space(p,at.above())));
                return send(source,display.append(g.supplyDetails(at)));
            }
            var expected=g.stateAt(at.getX(),at.getY(),at.getZ());
            var display=Component.literal("Prison block").append(row("Position",at.toShortString()))
                    .append(row("Expected",id(expected))).append(row("Found",id(state)));
            for(var property:state.getProperties())
                display.append(row(property.getName(),state.getValue(property)));
            if(fitting!=null) {
                display.append(row("Fixture",fitting.fixture().name().toLowerCase(Locale.ROOT)));
                if((fitting.fixture()==PrisonSpatialPlan.Fixture.SINK || fitting.fixture()==PrisonSpatialPlan.Fixture.BASIN)
                        && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                    var front=state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
                    display.append(row("Usable side",front.getName())).append(row("Approach",space(p,at.relative(front))));
                }
                display.append(row("Use",fitting.fixture().workstation()?"Protected workstation":fitting.fixture().cache()?"Storage":"Decorative"));
            }
            return send(source,display);
        } catch(IllegalArgumentException|IllegalStateException ex) {return refuse(source,ex.getMessage());}
    }
    private static String space(ServerPlayer p,BlockPos at) {
        var state=read(p,at);return state==null?"Unavailable":state.isAir()?"Clear":"Occupied";
    }
    private static String id(BlockState state) {return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();}
    static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> doors(
            com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder,RoomDirectory.Level floor) {
        var source=ctx.getSource();
        if(source.hasPermission(2)) {
            var level=source.getServer().getLevel(PrisonContent.DIMENSION);
            if(level!=null && level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g) {
                var socket=g.knownSocket(ctx.getArgument("exit_x",Integer.class),ctx.getArgument("exit_y",Integer.class),
                        ctx.getArgument("exit_z",Integer.class));
                if(socket!=null && Arrays.asList(RoomDirectory.Level.available(socket)).contains(floor)) {
                    int size=Math.min(32,g.roomDoors(socket,floor).size());
                    for(int i=1;i<=size;i++)if(Integer.toString(i).startsWith(builder.getRemaining()))builder.suggest(i);
                }
            }
        }
        return builder.buildFuture();
    }
    static int roomsHere(CommandSourceStack source,RoomDirectory.Level floor) {
        try {
            var p=(ServerPlayer)source.getEntity();var g=generator(p);
            var socket=g.courtAt(p.blockPosition());
            if(socket==null)return refuse(source,"This spot doesn’t identify one court. Use the exit coordinates.");
            if(floor==null) {
                for(var candidate:RoomDirectory.Level.available(socket))
                    if(p.getBlockY()==17+g.profile.verticalOffset()+candidate.floor(socket))floor=candidate;
                if(floor==null)return refuse(source,"Choose a floor for this court.");
            }
            if(!Arrays.asList(RoomDirectory.Level.available(socket)).contains(floor))return refuse(source,"Choose a listed floor.");
            return send(source,PrisonServer.roomPage(socket,floor,g.roomDoors(socket,floor),g.profile.verticalOffset()));
        } catch(IllegalArgumentException|IllegalStateException ex){return refuse(source,ex.getMessage());}
    }
    static int exits(CommandSourceStack source,int radius) {
        try {
            var p=(ServerPlayer)source.getEntity();var g=generator(p);
            var routes=g.nearbyExits(p.blockPosition(),radius);
            if(routes.isEmpty())return refuse(source,"No planned exits in the nearby known courts.");
            var message=Component.literal("Nearby exits in known courts");
            for(var route:routes) {
                var at=route.exit();
                message.append(row("Exit",at.toShortString())).append(row(route.walk()?"Route length":"Straight line",route.distance()+" blocks"));
            }
            return send(source,message);
        } catch(IllegalArgumentException|IllegalStateException ex){return refuse(source,ex.getMessage());}
    }
}
