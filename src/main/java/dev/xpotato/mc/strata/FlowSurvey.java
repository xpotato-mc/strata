package dev.xpotato.mc.strata;

import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

final class FlowSurvey {
    private static FlowSurvey active;
    private final CommandSourceStack source;
    private final Catchment basin;
    private int row;
    private FlowSurvey(CommandSourceStack source) {
        this.source=source;
        var pos=source.getPosition();
        basin=new Catchment(129,(int)Math.floor(pos.x),(int)Math.floor(pos.z));
    }
    static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("strata").requires(s->s.hasPermission(2))
                .then(Commands.literal("watershed").executes(ctx->{
                    var s=ctx.getSource();
                    if(!(s.getLevel().getChunkSource().getGenerator() instanceof Continents c) || c.layout<36) {
                        s.sendFailure(Component.literal("Strata の生成規則36以降のワールドで実行してください。"));
                        return 0;
                    }
                    if(active!=null) { s.sendFailure(Component.literal("流域を推計中です。")); return 0; }
                    active=new FlowSurvey(s);
                    s.sendSystemMessage(Component.literal("周囲約8 km四方の代表流域を推計中。実際の河道とは異なる場合があります。"));
                    return 1;
                })));
    }
    static void stop(ServerStoppedEvent event) { active=null; }
    static void tick(ServerTickEvent.Post event) {
        var job=active;
        if(job==null) return;
        if(job.row<job.basin.n) {
            job.basin.sample(job.source.getLevel().getChunkSource().randomState().sampler(),job.row++);
            return;
        }
        active=null;
        var server=event.getServer();
        java.util.concurrent.CompletableFuture.supplyAsync(()->{
            job.basin.solve();
            return job.basin.summary();
        },net.minecraft.Util.backgroundExecutor()).thenAcceptAsync(result->{
            if(server.isRunning()) job.source.sendSystemMessage(Component.literal(result));
        },server);
    }
}
