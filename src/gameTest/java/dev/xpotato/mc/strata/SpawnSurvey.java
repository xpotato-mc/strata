package dev.xpotato.mc.strata;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;

import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// Runs alone in a disposable GameTestServer. Never register this in the ordinary suite.
@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class SpawnSurvey {
    private static final int WINDOW=1200, WARMUP=400;
    private static final boolean[] ENABLED={false,true,true,false};
    private final Map<String,Integer> caps=new HashMap<>();
    private final Map<String,Integer> peaks=new TreeMap<>();
    private final long[] durations=new long[WINDOW];
    private int samples,vanillaSum,addedSum,minChunks,maxChunks;
    private boolean sawVanilla,sawTarget;
    private MobCategory target;
    private net.minecraft.server.level.ServerPlayer observer;
    private int visibleSamples;
    private final java.util.Set<Integer> seen=new java.util.HashSet<>();

    @GameTest(templateNamespace="strata",template="channel",timeoutTicks=5400)
    public static void population(GameTestHelper h) {
        var w=h.getLevel();
        var server=w.getServer();
        h.assertTrue(server instanceof GameTestServer && w.getChunkSource().getGenerator() instanceof FlatLevelSource
                && server.getPlayerCount()==0,"isolated flat GameTest server required");
        var players=server.getPlayerList();
        players.setViewDistance(10);
        players.setSimulationDistance(10);
        var player=h.makeMockServerPlayerInLevel();
        player.teleportTo(808.5,w.getMinBuildHeight()+4,808.5);
        w.getChunkSource().move(player); // The mock connection sends no teleport acknowledgement.
        for(int x=42;x<=58;x++) for(int z=42;z<=58;z++) w.getChunk(x,z);
        String biome=System.getenv("STRATA_SPAWN_SURVEY");
        h.assertTrue(w.getBiome(player.blockPosition()).unwrapKey().orElseThrow().location().toString().equals("minecraft:"+biome),"expected "+biome);
        w.setDayTime(6000);
        w.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,server);
        w.getChunkSource().setSpawnSettings(false,true);
        var survey=new SpawnSurvey();
        if(biome.equals("jungle")) jungle(w);
        survey.target=biome.equals("forest") || biome.equals("jungle")?SpawnSettings.WOODLAND:GrasslandAnimal.CATEGORY;
        if(biome.equals("snowy_plains") || biome.equals("meadow")) survey.target=SpawnSettings.ALPINE;
        if(biome.equals("swamp") || biome.equals("mangrove_swamp")) {
            survey.target=SpawnSettings.REGIONAL;
            var water=net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
            for(int x=696;x<920;x++) if((x&15)<5) for(int z=696;z<920;z++)
                w.setBlock(new net.minecraft.core.BlockPos(x,w.getMinBuildHeight()+3,z),water,2);
        }
        if(biome.equals("dripstone_caves")) {
            cave(w);
            survey.observer=player;
            survey.target=SpawnSettings.AQUATIC;
        }
        SpawnSettings.caps.forEach((name,value)->survey.caps.put(name,value.getAsInt()));
        var rule=w.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
        rule.set(false,server);
        long start=h.getTick()+WARMUP;
        h.runAtTickTime(start,()->{
            h.assertTrue(w.isNaturalSpawningAllowed(player.chunkPosition())
                    && w.getChunkSource().chunkMap.getPlayersCloseForSpawning(player.chunkPosition()).contains(player),"player not tracked");
            System.out.println("STRATA_POPULATION_SETUP biome="+biome+" caps="+survey.caps);
            survey.begin(w,0);
            rule.set(true,server);
        });
        for(int i=1;i<=WINDOW*ENABLED.length;i++) {
            int tick=i;
            h.runAtTickTime(start+i,()->{
                int slot=(tick-1)%WINDOW;
                int phase=(tick-1)/WINDOW;
                var timings=server.getTickTimesNanos();
                survey.durations[slot]=timings[(server.getTickCount()-1)%timings.length];
                // Second enabled window follows the dry bank at four blocks per second.
                if(survey.observer!=null && phase==2) {
                    double z=808.5+Math.abs((slot+300)%1200-600)*.2-60;
                    player.teleportTo(808.5,w.getMinBuildHeight()+4,z);
                    w.getChunkSource().move(player);
                }
                if(tick%20==0) survey.sample(w);
                if(slot!=WINDOW-1) return;
                survey.report(h,phase);
                if(phase+1<ENABLED.length) survey.begin(w,phase+1);
                else {
                    rule.set(false,server);
                    SpawnSettings.caps.forEach((name,value)->value.set(survey.caps.get(name)));
                    players.remove(player);
                    h.assertTrue(survey.sawVanilla && survey.sawTarget,"missing natural spawns");
                    System.out.println("STRATA_SURVEY_OK");
                    h.succeed();
                }
            });
        }
    }

    // Synthetic habitat, not a claim about jungle density in generated terrain.
    private static void jungle(ServerLevel w) {
        var leaves=net.minecraft.world.level.block.Blocks.JUNGLE_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true);
        for(int x=43;x<=57;x++) for(int z=43;z<=57;z++) {
            if(x==50 && z==50) continue;
            for(int dx:new int[]{3,11}) for(int dz:new int[]{3,11}) {
                var base=new net.minecraft.core.BlockPos(x*16+dx,w.getMinBuildHeight()+4,z*16+dz);
                for(int y=0;y<5;y++) w.setBlock(base.above(y),net.minecraft.world.level.block.Blocks.JUNGLE_LOG.defaultBlockState(),2);
                for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) w.setBlock(base.offset(i,5,j),leaves,2);
                w.setBlock(base.offset(2,-1,0),net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(),2);
            }
        }
    }

    // Artificial dark gallery with alternating dry banks and two-layer pools.
    private static void cave(ServerLevel w) {
        var rock=net.minecraft.world.level.block.Blocks.DRIPSTONE_BLOCK.defaultBlockState();
        var water=net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        int y=w.getMinBuildHeight()+4;
        for(int x=696;x<920;x++) for(int z=696;z<920;z++) {
            var p=new net.minecraft.core.BlockPos(x,y,z);
            w.setBlock(p.above(5),rock,2);
            if((x&15)<7) {
                w.setBlock(p.below(3),rock,2);
                w.setBlock(p.below(2),water,2);
                w.setBlock(p.below(),water,2);
            } else w.setBlock(p.below(),rock,2);
        }
    }

    private void begin(ServerLevel w,int phase) {
        SpawnSettings.caps.forEach((name,value)->value.set(ENABLED[phase]?caps.get(name):0));
        var old=new java.util.ArrayList<Mob>();
        for(var e:w.getAllEntities()) if(e instanceof Mob mob && mob.getSpawnType()==MobSpawnType.NATURAL)
            old.add(mob);
        old.forEach(Mob::discard);
        peaks.clear();
        visibleSamples=0;
        seen.clear();
        samples=vanillaSum=addedSum=maxChunks=0;
        minChunks=Integer.MAX_VALUE;
    }

    private void sample(ServerLevel w) {
        var state=w.getChunkSource().getLastSpawnState();
        int chunks=state==null?0:state.getSpawnableChunkCount();
        if(samples==WINDOW/20-1 && state!=null) System.out.println("STRATA_POPULATION_COUNTS "+state.getMobCategoryCounts());
        minChunks=Math.min(minChunks,chunks);
        maxChunks=Math.max(maxChunks,chunks);
        int vanilla=0,added=0;
        boolean visible=false;
        var live=new TreeMap<String,Integer>();
        for(var e:w.getAllEntities()) {
            if(!(e instanceof Mob mob) || !mob.isAlive() || mob.getSpawnType()!=MobSpawnType.NATURAL) continue;
            var id=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
            if(id.getNamespace().equals("strata")) {
                added++;
                if(observer!=null && mob.distanceToSqr(observer)<=32*32 && observer.hasLineOfSight(mob)) {
                    visible=true;
                    seen.add(mob.getId());
                }
                if(mob.getType().getCategory()==target) sawTarget=true;
            } else if(id.getNamespace().equals("minecraft") && mob.getType().getCategory()==(observer==null?MobCategory.CREATURE:MobCategory.AMBIENT)) {
                vanilla++;
                sawVanilla=true;
            } else continue;
            live.merge(id.toString(),1,Integer::sum);
        }
        live.forEach((name,n)->peaks.merge(name,n,Math::max));
        if(visible) visibleSamples++;
        samples++;
        vanillaSum+=vanilla;
        addedSum+=added;
    }

    private void report(GameTestHelper h,int phase) {
        Arrays.sort(durations);
        if(observer!=null) System.out.println("STRATA_CAVE_SIGHT phase="+phase+" visible="+visibleSamples+"/"+samples+" distinct="+seen.size());
        System.out.printf(Locale.ROOT,"STRATA_POPULATION phase=%d enabled=%s samples=%d chunks=%d..%d vanilla=%.2f strata=%.2f mspt50=%.3f mspt95=%.3f peaks=%s%n",
                phase,ENABLED[phase],samples,minChunks,maxChunks,vanillaSum/(double)samples,addedSum/(double)samples,
                durations[WINDOW/2-1]/1e6,durations[WINDOW*95/100-1]/1e6,peaks);
        h.assertTrue(minChunks==289 && maxChunks==289 && durations[0]>0,"missing spawn or tick data");
        h.assertTrue(ENABLED[phase] || addedSum==0,"natural spawn at zero cap");
    }
}
