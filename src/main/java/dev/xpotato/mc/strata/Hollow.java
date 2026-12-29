package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.xpotato.mc.strata.FieldAnimal.Species.*;

/** Only occupied entrances schedule work. Species IDs are save data, not enum ordinals. */
final class Hollow extends TreeDetail {
    static final IntegerProperty BROOD=IntegerProperty.create("brood",0,22);
    static final int REST=19, INTERVAL=200;
    Hollow() {
        super(Kind.HOLLOW);
        registerDefaultState(defaultBlockState().setValue(BROOD,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(BROOD);
    }
    static FieldAnimal.Species resident(int value) {
        if(value>REST && value<=22) value=(value-REST)*6;
        if(value<=0 || value>=REST) return null;
        return value<=6?GREAT_SPOTTED_WOODPECKER:value<=12?JAPANESE_TIT:URAL_OWL;
    }
    static int start(FieldAnimal.Species k) {
        return switch(k) {
            case GREAT_SPOTTED_WOODPECKER -> 1;
            case JAPANESE_TIT -> 7;
            case URAL_OWL -> 13;
            default -> 0;
        };
    }
    static boolean enabled(ServerLevel w,FieldAnimal.Species k) {
        return start(k)>0 && RiverNavigation.BREEDING.get() && k.enabled()
                && w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }
    static boolean suitable(FieldAnimal.Species k,float temperature,Block trunk) {
        if(Boughs.foliage(trunk)==null) return false;
        return switch(k) {
            case GREAT_SPOTTED_WOODPECKER -> temperature<1.2f;
            case JAPANESE_TIT -> temperature>=.15f && temperature<1.3f && trunk!=Blocks.JUNGLE_LOG;
            case URAL_OWL -> temperature<.9f && trunk!=Blocks.ACACIA_LOG && trunk!=Blocks.JUNGLE_LOG;
            default -> false;
        };
    }
    static boolean adult(FieldAnimal bird) {
        return bird.isAlive() && !bird.isPassenger() && !bird.isLeashed() && !bird.isNoAi() && bird.youngTicks==0;
    }
    static boolean attending(FieldAnimal b,BlockPos p) {
        return adult(b) && b.blockPosition().equals(p) && b.position().distanceToSqr(Vec3.atBottomCenterOf(p).add(0,.25,0))<.11;
    }
    static void ensureTick(ServerLevel w,BlockPos p,BlockState state) {
        int n=state.getValue(BROOD);
        if(n>0 && !w.getBlockTicks().hasScheduledTick(p,state.getBlock()))
            w.scheduleTick(p,state.getBlock(),n==REST?24000:INTERVAL);
    }
    @Override protected void onPlace(BlockState s,net.minecraft.world.level.Level level,BlockPos p,BlockState old,boolean moved) {
        super.onPlace(s,level,p,old,moved);
        if(level instanceof ServerLevel w) ensureTick(w,p,s);
    }
    static void change(ServerLevel w,BlockPos p,BlockState state,int next) {
        if(!w.getBlockState(p).equals(state) || !w.setBlock(p,state.setValue(BROOD,next),2)) return;
        ensureTick(w,p,state.setValue(BROOD,next));
    }
    static boolean settle(ServerLevel w,FieldAnimal bird,BlockPos p,BlockState s) {
        if(!attending(bird,p) || !enabled(w,bird.kind)) return false;
        int n=s.getValue(BROOD);
        if(n!=0) return resident(n)==bird.kind;
        var back=p.relative(s.getValue(FACE).getOpposite());
        if(!w.hasChunkAt(back) || !suitable(bird.kind,w.getBiome(p).value().getBaseTemperature(),w.getBlockState(back).getBlock())) return false;
        boolean mate=false;
        int count=0;
        for(var other:w.getEntitiesOfClass(FieldAnimal.class,new AABB(p).inflate(12),a->a.kind==bird.kind)) {
            if(++count>=6) return false;
            if(other!=bird && adult(other) && other.distanceToSqr(bird)<=64) mate=true;
        }
        if(!mate) return false;
        change(w,p,s,start(bird.kind));
        return true;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if(!w.getBlockState(p).equals(s)) return;
        int n=s.getValue(BROOD);
        if(n==0) return;
        var k=resident(n);
        if(k==null || !enabled(w,k) || w.getEntitiesOfClass(FieldAnimal.class,new AABB(p),
                a->a.kind==k && attending(a,p)).isEmpty()) {
            change(w,p,s,0);
            return;
        }
        if(n<REST && n%6!=0) {
            change(w,p,s,n+1);
            return;
        }
        var exit=p.relative(s.getValue(FACE));
        if(!w.hasChunkAt(exit) || !w.isEmptyBlock(exit) || !w.isEmptyBlock(exit.above())) {
            change(w,p,s,n>REST?REST:REST+n/6);
            return;
        }
        if(w.getEntitiesOfClass(FieldAnimal.class,new AABB(p).inflate(12),a->a.kind==k).size()>=6) {
            change(w,p,s,REST);
            return;
        }
        var child=k.type.get().create(w);
        if(child==null) { change(w,p,s,REST); return; }
        child.setPos(Vec3.atBottomCenterOf(exit).add(0,.45,0));
        child.fledge(24000);
        if(!w.noCollision(child) || !w.isUnobstructed(child)) {
            change(w,p,s,n>REST?REST:REST+n/6);
            return;
        }
        change(w,p,s,REST);
        if(w.getBlockState(p).is(this) && w.getBlockState(p).getValue(BROOD)==REST) w.addFreshEntity(child);
    }
}
