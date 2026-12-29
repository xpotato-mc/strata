package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.xpotato.mc.strata.FieldAnimal.Species.*;

@GameTestHolder("strata")
@PrefixGameTestTemplate(false)
public final class BroodTests {
    @GameTest(templateNamespace="strata",template="channel")
    public static void brood(GameTestHelper h) {
        var w=h.getLevel();
        var p=new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO)).getMiddleBlockPosition(247);
        var before=w.getBlockState(p);
        var support=w.getBlockState(p.south());
        var rule=w.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
        boolean initial=rule.get();
        var hollow=(Hollow)Strata.HOLLOW.get();
        var empty=hollow.defaultBlockState().setValue(TreeDetail.FACE,Direction.NORTH);
        var box=new AABB(p).inflate(5);
        try {
            w.setBlock(p.south(),Blocks.OAK_LOG.defaultBlockState(),2);
            w.setBlock(p,empty,2);
            var parent=JAPANESE_TIT.type.get().create(w);
            parent.setPos(Vec3.atBottomCenterOf(p).add(0,.25,0));
            h.assertTrue(w.addFreshEntity(parent),"parent");
            rule.set(true,null);
            h.assertTrue(!Hollow.settle(w,parent,p,empty),"solo nesting");
            var mate=JAPANESE_TIT.type.get().create(w);
            mate.setPos(Vec3.atCenterOf(p.east(3)));
            h.assertTrue(w.addFreshEntity(mate),"mate");
            rule.set(false,null);
            h.assertTrue(!Hollow.settle(w,parent,p,empty),"disabled");
            rule.set(true,null);
            h.assertTrue(Hollow.settle(w,parent,p,empty),"pair");
            h.assertTrue(w.getBlockTicks().hasScheduledTick(p,hollow),"scheduled incubation");
            for(int step=7;step<=12;step++) {
                var state=w.getBlockState(p);
                h.assertTrue(state.getValue(Hollow.BROOD)==step,"step "+step);
                if(step==12) {
                    var old=w.getBlockState(p.north());
                    try {
                        w.setBlock(p.north(),Blocks.STONE.defaultBlockState(),2);
                        hollow.tick(state,w,p,w.random);
                        state=w.getBlockState(p);
                        h.assertTrue(state.getValue(Hollow.BROOD)==21,"blocked exit");
                    } finally {
                        w.setBlock(p.north(),old,2);
                    }
                }
                hollow.tick(state,w,p,w.random);
                var advanced=w.getBlockState(p);
                hollow.tick(state,w,p,w.random);
                h.assertTrue(w.getBlockState(p).equals(advanced),"stale callback");
            }
            var young=w.getEntitiesOfClass(FieldAnimal.class,box,a->a.youngTicks>0);
            h.assertTrue(young.size()==1 && w.getBlockState(p).getValue(Hollow.BROOD)==Hollow.REST,"one fledgling");
            var child=young.getFirst();
            var tag=new CompoundTag();
            h.assertTrue(child.save(tag) && EntityType.create(tag,w).orElseThrow() instanceof FieldAnimal copy
                    && copy.kind==JAPANESE_TIT && copy.youngTicks==24000 && copy.getScale()<.7f
                    && !Hollow.adult(copy),"juvenile restore");
            h.assertTrue(!Hollow.settle(w,parent,p,w.getBlockState(p)),"cooldown");
            var egg=empty.setValue(Hollow.BROOD,2);
            w.setBlock(p,egg,2);
            hollow.tick(egg,w,p,w.random);
            h.assertTrue(w.getBlockState(p).equals(empty),"wrong species");
            h.assertTrue(!Hollow.suitable(URAL_OWL,1.5f,Blocks.OAK_LOG)
                    && !Hollow.suitable(JAPANESE_TIT,.6f,Blocks.JUNGLE_LOG)
                    && Hollow.suitable(GREAT_SPOTTED_WOODPECKER,.25f,Blocks.SPRUCE_LOG),"range");
            w.setBlock(p,egg,2);
            w.setBlockAndUpdate(p.south(),Blocks.AIR.defaultBlockState());
            hollow.tick(egg,w,p,w.random);
            h.assertTrue(w.isEmptyBlock(p),"support");
            System.out.println("STRATA_BROOD_OK");
        } finally {
            rule.set(initial,null);
            for(var bird:w.getEntitiesOfClass(FieldAnimal.class,box)) bird.discard();
            w.setBlock(p.south(),support,2);
            w.setBlock(p,before,2);
        }
        h.succeed();
    }
}
