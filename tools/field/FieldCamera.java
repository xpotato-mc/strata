package dev.xpotato.mc.strata;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Only compiled in a disposable client checkout, never in the published mod. */
@EventBusSubscriber(modid="strata",value=Dist.CLIENT)
public final class FieldCamera {
    record Shot(String name,int x,int y,int z,float yaw,float pitch,int time) {}
    private static final int SEED=Integer.parseInt(System.getenv("FIELD_SEED"));
    private static final Shot[] SHOTS=switch(SEED) {
        case 55 -> new Shot[]{new Shot("traces",0,219,0,0,90,5000)};
        case 42 -> new Shot[]{
            new Shot("approach",-4,159,108,0,24,3000),
            new Shot("crest",-4,158,124,0,24,3000),
            new Shot("valley",-4,174,165,0,42,3000),
            new Shot("cape",1592,178,-7602,0,33,10500),
            new Shot("cape-sea",1610,87,-7460,165,-9,10500)};
        case -731 -> new Shot[]{
            new Shot("bay",5788,140,228,-90,20,11000),
            new Shot("harbour",5910,72,248,90,-6,11000),
            new Shot("gorge",2320,192,-1964,0,35,3200)};
        case 20261227 -> new Shot[]{
            new Shot("coast",-1716,103,-6816,180,5,11000),
            new Shot("upland",-2844,187,4416,90,33,3400)};
        default -> throw new IllegalArgumentException("unexpected seed");
    };
    private static long progress=System.nanoTime();
    private static int shot,frames;
    private static boolean started,moved;
    private static long since;
    private static String screen;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();
        if(System.nanoTime()-progress>420_000_000_000L) {
            System.out.println("FIELD timeout "+screen+" shot "+shot+" frames "+frames);
            mc.stop();
            return;
        }
        String name=mc.screen==null?"world":mc.screen.getClass().getSimpleName();
        if(!name.equals(screen)) { screen=name; System.out.println("FIELD screen "+name); }
        if(!started && mc.screen instanceof TitleScreen && mc.getOverlay()==null) {
            started=true;
            mc.options.hideGui=true;
            mc.options.pauseOnLostFocus=false;
            var rules=new GameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false,null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false,null);
            var settings=new LevelSettings("Strata field survey",GameType.SPECTATOR,false,
                    Difficulty.PEACEFUL,true,rules,WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("Field-"+SEED,settings,new WorldOptions(SEED,true,false),
                    reg->reg.registryOrThrow(Registries.WORLD_PRESET)
                            .get(ResourceLocation.parse("strata:continents")).createWorldDimensions(),mc.screen);
            return;
        }
        if(!started || mc.player==null || mc.level==null || mc.getSingleplayerServer()==null
                || mc.getOverlay()!=null || mc.screen!=null || moved || shot>=SHOTS.length) return;
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        Shot v=SHOTS[shot];
        moved=true;
        frames=0;
        since=0;
        server.execute(()->{
            var p=server.getPlayerList().getPlayer(id);
            if(p==null) return;
            server.overworld().setDayTime(v.time);
            if(SEED==55) {
                // Disposable test world. Only this fixture places a platform.
                var w=server.overworld();
                for(int x=-7;x<=7;x++) for(int z=-6;z<=6;z++) {
                    var b=z<0?net.minecraft.world.level.block.Blocks.SAND:
                        z<2?net.minecraft.world.level.block.Blocks.GRASS_BLOCK:net.minecraft.world.level.block.Blocks.SNOW_BLOCK;
                    if(z<0) w.setBlock(new net.minecraft.core.BlockPos(x,213,z),net.minecraft.world.level.block.Blocks.SANDSTONE.defaultBlockState(),3);
                    w.setBlock(new net.minecraft.core.BlockPos(x,214,z),b.defaultBlockState(),3);
                }
            }
            p.teleportTo(server.overworld(),v.x+.5,v.y,v.z+.5,v.yaw,v.pitch);
            System.out.println("FIELD moved "+v.name);
        });
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post event) throws java.io.IOException {
        var mc=Minecraft.getInstance();
        if(!moved || mc.player==null || mc.level==null || mc.screen!=null || mc.getOverlay()!=null) return;
        Shot v=SHOTS[shot];
        if(mc.player.distanceToSqr(v.x+.5,v.y,v.z+.5)>.04)return;
        // Relative chunk samples include the far river bank, even on slow software renderers.
        if(since==0) {
            if(SEED!=55) for(int dx=-10;dx<=10;dx+=2) for(int dz=-10;dz<=10;dz+=2) {
                if(dx*dx+dz*dz>100) continue;
                // ClientLevel.hasChunk may report true even before network delivery.
                var chunk=mc.level.getChunkSource().getChunk((v.x>>4)+dx,(v.z>>4)+dz,ChunkStatus.FULL,false);
                if(chunk==null || chunk.isEmpty()) return;
            }
            if(SEED==55) {
                var signs=TraceMarks.Sign.values();
                for(int i=0;i<signs.length;i++) {
                    var pos=new net.minecraft.core.BlockPos((i%6)*2-5,214,i/6*2-1);
                    if(!mc.level.isLoaded(pos) || !TraceMarks.soil(mc.level.getBlockState(pos))) return;
                    TraceView.place(pos,net.minecraft.core.Direction.UP,signs[i],0,false);
                }
                for(int i=0;i<5;i++) {
                    var pos=new net.minecraft.core.BlockPos(i*2-4,214,2);
                    TraceView.place(pos,net.minecraft.core.Direction.UP,signs[i],0,false);
                }
            }
            since=System.nanoTime();
            System.out.println("FIELD radius ready "+v.name);
        }
        if(++frames<45 || System.nanoTime()-since<12_000_000_000L) return;
        Path out=Files.createDirectories(Path.of("field"));
        try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(out.resolve(v.name+".png").toFile());
        }
        System.out.println("FIELD image "+v.name+" "+frames);
        moved=false;
        progress=System.nanoTime();
        if(++shot==SHOTS.length) {
            Files.writeString(out.resolve("complete.txt"),"seed "+SEED);
            mc.stop();
        }
    }
}
