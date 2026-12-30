package dev.xpotato.mc.strata;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import static dev.xpotato.mc.strata.TraceMarks.*;

@EventBusSubscriber(modid="strata",value=Dist.CLIENT)
public final class TraceView {
    private static final TraceMarks ledger=new TraceMarks();
    private static final RenderType layer=RenderType.entityTranslucent(ResourceLocation.parse("strata:textures/environment/traces.png"),false);
    private static ClientLevel world;
    private static long clock;
    private static int cursor;

    @SubscribeEvent public static void unload(LevelEvent.Unload e) {
        if(e.getLevel()==world) reset(null);
    }
    private static void reset(ClientLevel next) {
        ledger.entries.clear();
        world=next;
        cursor=0;
        clock=0;
    }
    static void place(BlockPos pos,Direction face,Sign sign,int rotation,boolean small) {
        float height=surface(world,pos,face);
        if(height<0) return;
        var mark=new Mark(sign,world.getBlockState(pos),height,rotation,clock,clock+duration.getAsInt(),small);
        ledger.put(new Key(pos.immutable(),face),mark,limit.getAsInt());
    }
    @SubscribeEvent public static void sample(EntityTickEvent.Post e) {
        var a=e.getEntity();
        if(!(a instanceof LandAnimal || a instanceof FieldAnimal) || a.level()!=world
                || (a.tickCount+a.getId())%5!=0 || !live.get() || limit.getAsInt()==0
                || !a.isAlive() || a.isInvisible() || a.isPassenger() || a.hasCustomName() || a.isInWater()) return;
        var camera=Minecraft.getInstance().getCameraEntity();
        int radius=range.getAsInt();
        if(camera==null || camera.distanceToSqr(a)>radius*radius) return;
        if(a instanceof LandAnimal m && m.remains()!=null) place(m.remains(),Direction.UP,Sign.BONES,0,false);
        var p=BlockPos.containing(a.getX(),a.getY()-.001,a.getZ());
        if(!loaded(world,p)) return;
        if(world.getBlockState(p.above()).is(Blocks.SNOW)) p=p.above();
        double dx=a.getX()-a.xOld,dz=a.getZ()-a.zOld;
        boolean walking=dx*dx+dz*dz>.0004;
        int dir=angle(dx,dz);
        boolean periodic=(a.tickCount+a.getId())%80==0;
        if(a instanceof FieldAnimal bird) {
            if(bird.kind.insect() || !bird.kind.flies() || bird.flying()) return;
            if(walking && a.onGround()) place(p,Direction.UP,Sign.BIRD,dir,false);
            else if(periodic) {
                for(int k=0;k<10;k++) {
                    var below=p.below(k);
                    if(soil(world.getBlockState(below))) { place(below,Direction.UP,Sign.FEATHER,a.getId()&7,false); break; }
                }
            }
            return;
        }
        LandAnimal m=(LandAnimal)a;
        if(m.isLeashed() || (!m.onGround() && Math.abs(m.getY()-p.getY()-1)>.15)) return;
        if(m.remains()!=null) return;
        if(m.activity()==LandAnimal.Activity.FEED) {
            place(p,Direction.UP,Sign.BROWSE,a.getId()&7,false);
        } else if(m.activity()==LandAnimal.Activity.REST || m.activity()==LandAnimal.Activity.SLEEP) {
            if((a.tickCount+a.getId())%40==0) place(p,Direction.UP,Sign.FUR,a.getId()&7,false);
        } else if(walking) {
            place(p,Direction.UP,print(m),dir,m.isBaby());
        }
        if(periodic && m instanceof LargeAnimal g && g.kind==LargeAnimal.Species.BROWN_BEAR) {
            for(var d:Direction.Plane.HORIZONTAL) {
                var trunk=p.above(2).relative(d);
                if(surface(world,trunk,d.getOpposite())>0) {
                    place(trunk,d.getOpposite(),Sign.CLAW,0,false);
                    break;
                }
            }
        }
    }

    // Client only receives MOTION_BLOCKING; do not prime a new heightmap for the whole chunk.
    private static int ground(int x,int z) {
        int top=world.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z)-1;
        var probe=new BlockPos.MutableBlockPos();
        if(world.getBlockState(probe.set(x,top+1,z)).is(Blocks.SNOW)) return top+1;
        for(int i=0;i<16;i++) {
            var state=world.getBlockState(probe.set(x,top-i,z));
            if(!state.isAir() && !state.is(net.minecraft.tags.BlockTags.LEAVES)) return top-i;
        }
        return top;
    }
    // Inspect one deterministic 8x8 cell per tick, using client heightmaps only.
    private static void trail(BlockPos eye) {
        int radius=(range.getAsInt()+4)/8;
        int width=2*radius+1;
        int i=cursor%(width*width);
        cursor=(i+1)%(width*width);
        int cx=Math.floorDiv(eye.getX(),8)+i%width-radius,cz=Math.floorDiv(eye.getZ(),8)+i/width-radius;
        int h=trailHash(cx,cz);
        if((h&7)!=0) return;
        int x=cx*8+4,z=cz*8+4;
        if(!loaded(world,new BlockPos(x,0,z))) return;
        int y=ground(x,z);
        var p=new BlockPos(x,y,z);
        if(!p.closerThan(eye,range.getAsInt()) || !soil(world.getBlockState(p))) return;
        var id=world.getBiome(p).unwrapKey();
        if(id.isEmpty()) return;
        var ids=SpawnSettings.trailSpecies.get(id.get().location().toString());
        if(ids==null) return;
        boolean enabled=false;
        for(String key:ids) {
            var profile=SpawnSettings.species.get(key);
            if(profile!=null && profile.selection.getAsInt()!=0) { enabled=true; break; }
        }
        if(!enabled) return;
        var d=Direction.from2DDataValue(h>>>4&3);
        for(int n=-3;n<=3;n++) {
            var q=p.relative(d,n);
            if(!loaded(world,q)) continue;
            int top=ground(q.getX(),q.getZ());
            if(Math.abs(top-y)<=1) place(q.atY(top),Direction.UP,Sign.TRAIL,angle(d.getStepX(),d.getStepZ()),false);
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(world!=mc.level) reset(mc.level);
        if(world==null || mc.isPaused() || mc.getCameraEntity()==null) return;
        clock++;
        int max=limit.getAsInt();
        ledger.trim(max);
        if(max==0) return;
        var eye=mc.getCameraEntity().blockPosition();
        if(clock%10==0) {
            boolean terrain=regional.get(),observed=live.get();
            ledger.entries.entrySet().removeIf(entry->{
                var k=entry.getKey();
                var m=entry.getValue();
                var p=k.pos();
                return clock>=m.end() || !(m.sign()==Sign.TRAIL?terrain:observed)
                        || !p.closerThan(eye,range.getAsInt()+8) || !loaded(world,p)
                        || world.getBlockState(p)!=m.state() || surface(world,p,k.face())!=m.height();
            });
        }
        if(regional.get()) trail(eye);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || world==null || ledger.entries.isEmpty()) return;
        var camera=event.getCamera().getPosition();
        int radius=range.getAsInt();
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out=null;
        var pose=event.getPoseStack().last();
        for(var entry:ledger.entries.entrySet()) {
            var k=entry.getKey();
            var p=k.pos();
            if(p.distToCenterSqr(camera)>radius*radius || !loaded(world,p)) continue;
            var m=entry.getValue();
            var face=k.face();
            var lit=p.relative(face);
            if(!loaded(world,lit)) continue;
            if(out==null) out=buffers.getBuffer(layer);
            int light=LevelRenderer.getLightColor(world,lit);
            boolean flat=face==Direction.UP;
            float x=(float)(p.getX()+.5-camera.x)+face.getStepX()*.502f;
            float y=(float)(p.getY()-camera.y)+(flat?m.height()+.002f:.5f);
            float z=(float)(p.getZ()+.5-camera.z)+face.getStepZ()*.502f;
            float size=m.small()?.31f:(m.rotation()&1)==0?.49f:.35f;
            float sin=(float)Math.sin(m.rotation()*Math.PI/4)*size,cos=(float)Math.cos(m.rotation()*Math.PI/4)*size;
            int index=m.sign().ordinal(),alpha=m.alpha(clock);
            for(int i=0;i<4;i++) {
                int u=i>=2?1:0,v=i==1 || i==2?1:0;
                float a=2*u-1,b=2*v-1;
                float vx=flat?x+a*cos-b*sin:x+a*size*face.getStepZ();
                float vy=flat?y:y-b*size;
                float vz=flat?z+a*sin+b*cos:z-a*size*face.getStepX();
                out.addVertex(pose.pose(),vx,vy,vz).setColor(255,255,255,alpha)
                        .setUv(((index%4)*16+.5f+15*u)/64,((index/4)*16+.5f+15*v)/64)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(pose,face.getStepX(),face.getStepY(),face.getStepZ());
            }
        }
        if(out!=null) buffers.endBatch(layer);
    }
}
