package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import static net.minecraft.world.level.block.Blocks.*;

final class Quay extends StructurePiece {
    enum Plan { LEGACY, FISHING, TRADE, CITY, FARM, HIGHLAND, CAPITAL, MINING, MINING_CITY;
        int width() { return this==CAPITAL?32:(this==CITY||this==MINING_CITY)?23:12; }
        int front() { return this==CAPITAL?24:this==CITY?20:14; }
    }
    final Plan plan;
    final boolean improved,dividedFields,watermill;
    final BlockPos origin;
    final Direction out;
    Quay(BlockPos p,Direction d) { this(p,d,Plan.FISHING); }
    Quay(BlockPos p,Direction d,Plan plan) { this(p,d,plan,false); }
    Quay(BlockPos p,Direction d,Plan plan,boolean improved) { this(p,d,plan,improved,false); }
    Quay(BlockPos p,Direction d,Plan plan,boolean improved,boolean fields) { this(p,d,plan,improved,fields,false); }
    Quay(BlockPos p,Direction d,Plan plan,boolean improved,boolean fields,boolean wheel) {
        super(Harbour.PIECE.get(),0,BoundingBox.fromCorners(
                p.relative(d,plan==Plan.CAPITAL?-55:-22).relative(d.getClockWise(),-plan.width()).below(18),
                p.relative(d,plan.front()).relative(d.getClockWise(),plan.width()).above(plan.width()>12 || plan==Plan.FARM?15:9)));
        watermill=wheel && plan==Plan.FARM; origin=p; out=d; this.plan=plan; this.improved=improved; dividedFields=fields && plan==Plan.FARM;
    }
    Quay(StructurePieceSerializationContext ctx,CompoundTag n) {
        super(Harbour.PIECE.get(),n);
        watermill=n.getBoolean("Watermill");
        dividedFields=n.getBoolean("DividedFields");
        improved=n.getBoolean("Improved");
        plan=n.contains("Plan")?Plan.valueOf(n.getString("Plan")):Plan.LEGACY;
        origin=BlockPos.of(n.getLong("QuayOrigin"));
        out=Direction.from2DDataValue(n.getInt("Seaward"));
    }
    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag n) {
        n.putBoolean("Watermill",watermill);
        n.putBoolean("DividedFields",dividedFields);
        n.putBoolean("Improved",improved);
        n.putString("Plan",plan.name());
        n.putLong("QuayOrigin",origin.asLong());
        n.putInt("Seaward",out.get2DDataValue());
    }
    BlockPos at(int u,int y,int v) { return origin.relative(out,v).relative(out.getClockWise(),u).above(y); }

    // Evaluate the entire rotated footprint, including the mill yard and pier.
    // This runs only after the coarse slope and biome checks have passed.
    boolean obstructs(net.minecraft.world.level.biome.Climate.Sampler sampler,int layout) {
        var box=getBoundingBox();
        for(int a=box.minX()&~15;a<=box.maxX();a+=16) for(int b=box.minZ()&~15;b<=box.maxZ();b+=16) {
            var window=Mainstem.window(sampler,a,b,true,layout);
            if(window.rivers().isEmpty()) continue;
            for(int x=Math.max(a,box.minX());x<=Math.min(a+15,box.maxX());x++)
                for(int z=Math.max(b,box.minZ());z<=Math.min(b+15,box.maxZ());z++) {
                    var c=window.cross(x,z,layout>=43);
                    if(c!=null && c.offset()<c.radius()+1) return true;
                }
        }
        return false;
    }

    @Override public void postProcess(WorldGenLevel w,StructureManager manager,ChunkGenerator gen,RandomSource random,
            BoundingBox clip,ChunkPos chunk,BlockPos ref) {
        var site=new Site(w,clip);
        site.build();
    }
    // A piece is shared by parallel decorating chunks. All mutable work is local to this call.
    final class Site {
        final WorldGenLevel w;
        final BoundingBox clip;
        Site(WorldGenLevel w,BoundingBox clip) { this.w=w; this.clip=clip; }
        void put(int u,int y,int v,BlockState state) {
            var p=at(u,y,v);
            if(clip.isInside(p)) w.setBlock(p,state,2);
        }
        void put(int u,int y,int v,Block b) { put(u,y,v,b.defaultBlockState()); }
        void footing(int u,int v,Block material) {
            if(!clip.isInside(at(u,0,v))) return;
            for(int y=-1;y>=-18;y--) {
                var p=at(u,y,v);
                if(w.getBlockState(p).blocksMotion()) break;
                put(u,y,v,material);
            }
        }
        void deck(int u,int v,Block b) {
            put(u,0,v,b);
            for(int y=1;y<=3;y++) put(u,y,v,AIR);
        }
        void house(int x,int z,boolean store) {
            if(!clip.intersects(BoundingBox.fromCorners(at(x-5,-18,z-4),at(x+5,8,z+4)))) return;
            boolean brick=plan==Plan.CAPITAL && z<=-25 && x<0;
            boolean cedar=plan==Plan.CAPITAL && z<=-25 && x>0;
            Block timber=store?DARK_OAK_PLANKS:cedar?ACACIA_PLANKS:SPRUCE_PLANKS;
            Block stairs=store?DEEPSLATE_TILE_STAIRS:brick?BRICK_STAIRS:cedar?ACACIA_STAIRS:SPRUCE_STAIRS;
            for(int u=-3;u<=3;u++) for(int v=-3;v<=3;v++) {
                int a=x+u,b=z+v;
                footing(a,b,COBBLESTONE);
                deck(a,b,OAK_PLANKS);
                boolean edge=Math.abs(u)==3 || Math.abs(v)==3;
                for(int y=1;y<=4;y++) {
                    Block wall=Math.abs(u)==3 && Math.abs(v)==3?STRIPPED_SPRUCE_LOG:
                         y==2 && (Math.abs(u)==1 || Math.abs(v)==1)?GLASS:
                         y==1?COBBLESTONE:y==4?timber:brick?BRICKS:cedar?SMOOTH_SANDSTONE:WHITE_TERRACOTTA;
                    put(a,y,b,edge?wall:AIR);
                }
                put(a,5,b,timber);
            }
            for(int v=-4;v<=4;v++) for(int u=-4;u<=4;u++) {
                int h=8-Math.abs(u);
                if(Math.abs(v)==3) for(int y=6;y<h;y++) put(x+u,y,z+v,timber);
                if(u==0) put(x+u,h,z+v,timber);
                else put(x+u,h,z+v,stairs
                        .defaultBlockState().setValue(StairBlock.FACING,u<0?out.getClockWise():out.getCounterClockWise()));
            }
            // Every front faces a longitudinal lane. The outer streets lead to a cross street.
            int side=x<0?1:-1;
            var door=SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,side>0?out.getClockWise():out.getCounterClockWise());
            put(x+3*side,1,z,door);
            put(x+3*side,2,z,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            for(int i=4;i<=5;i++) for(int v=z-3;v<=z+4;v++) {
                int lane=x+i*side;
                footing(lane,v,COBBLESTONE);
                deck(lane,v,STONE_BRICKS);
            }
            put(x,4,z,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            put(x+2,1,z-2,BARREL);
            if(store) {
                put(x+2,2,z-2,BARREL);
                put(x-2,1,z-2,HAY_BLOCK);
                put(x-2,1,z-1,CRAFTING_TABLE);
                return;
            }
            var bed=BLUE_BED.defaultBlockState().setValue(BedBlock.FACING,out.getCounterClockWise());
            put(x,1,z-2,bed);
            put(x-1,1,z-2,bed.setValue(BedBlock.PART,BedPart.HEAD));
            var p=at(x,1,z);
            if(clip.isInside(p)) {
                var villager=EntityType.VILLAGER.create(w.getLevel());
                if(villager!=null) {
                    villager.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
                    villager.finalizeSpawn(w,w.getCurrentDifficultyAt(p),MobSpawnType.STRUCTURE,null);
                    villager.setPersistenceRequired();
                    w.addFreshEntityWithPassengers(villager);
                }
            }
        }
        void build() {
            for(int v=-19;v<=0;v++) for(int u=-11;u<=11;u++) {
                if(Math.abs(u)>1 && !(v>=-3 || v>=-14 && v<=-11)) continue;
                footing(u,v,COBBLESTONE);
                deck(u,v,STONE_BRICKS);
            }
            if(plan!=Plan.FARM && plan!=Plan.HIGHLAND && plan!=Plan.MINING && plan!=Plan.MINING_CITY) for(int v=1;v<=14;v++) {
                int width=v>=12?5:1;
                for(int u=-width;u<=width;u++) {
                    deck(u,v,SPRUCE_PLANKS);
                    if(Math.abs(u)==width && (v%4==0 || v==14)) {
                        footing(u,v,SPRUCE_LOG);
                        put(u,0,v,SPRUCE_LOG);
                        put(u,1,v,SPRUCE_FENCE);
                        if(v==14 || v==8) put(u,2,v,LANTERN);
                    }
                }
            }
            house(-6,-18,false);
            house(6,-18,false);
            house(-6,-7,false);
            house(6,-7,true);
            put(-3,1,-1,BELL);
            put(3,1,-1,BARREL);
            switch(plan) {
                case MINING -> mineYard();
                case MINING_CITY -> { mineYard(); mineDistrict(); }
                case FARM, HIGHLAND -> {
                    yard();
                    if(plan==Plan.FARM) plant();
                }
                case FISHING, TRADE, CITY, CAPITAL -> {
                    put(-6,1,-2,Fittings.NET_RACK.face(out));
                    put(-7,1,-2,Fittings.NET_RACK.face(out));
                    if(plan!=Plan.FISHING) market();
                    if(plan==Plan.CITY || plan==Plan.CAPITAL) district();
                    if(plan==Plan.CAPITAL) capital();
                }
                case LEGACY -> { }
            }
        }
        void well() {
            for(int u=2;u<=4;u++) for(int v=3;v<=5;v++) {
                put(u,0,v,STONE_BRICKS);
                put(u,1,v,u==3 && v==4?WATER:COBBLESTONE);
                if(u!=3 && v!=4) for(int y=2;y<=3;y++) put(u,y,v,SPRUCE_FENCE);
                put(u,4,v,SPRUCE_SLAB);
            }
            put(3,4,4,SPRUCE_PLANKS);
            put(3,3,4,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        }
        void mineYard() {
            for(int u=-10;u<=10;u++) for(int v=1;v<=12;v++) {
                footing(u,v,COBBLESTONE);
                deck(u,v,Math.abs(u)<=1?(improved?POLISHED_GRANITE:DIRT_PATH):ANDESITE);
            }
            for(int v=2;v<=11;v++) {
                put(-6,1,v,RAIL.defaultBlockState().setValue(RailBlock.SHAPE,
                        out.getAxis()==Direction.Axis.X?RailShape.EAST_WEST:RailShape.NORTH_SOUTH));
                if(v%4==0) for(int u=-9;u<=-8;u++) put(u,1,v,TUFF);
            }
            // Capped headframe. No shaft through terrain, no ore or loot injection.
            for(int u:new int[]{4,8}) for(int v:new int[]{5,9}) for(int y=1;y<=6;y++)
                put(u,y,v,STRIPPED_SPRUCE_LOG);
            for(int u=3;u<=9;u++) for(int v=4;v<=10;v++) put(u,7,v,SPRUCE_PLANKS);
            for(int u=4;u<=8;u++) put(u,6,7,DARK_OAK_PLANKS);
            for(int y=2;y<=5;y++) put(6,y,7,CHAIN);
            put(6,1,7,IRON_TRAPDOOR);
            put(6,6,6,Fittings.WOODEN_GEAR.face(out.getOpposite()));
            put(4,1,2,STONECUTTER);
            put(6,1,2,BLAST_FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING,out.getOpposite()));
            put(8,1,2,GRINDSTONE);
        }
        void waterMill() {
            // Independent lined race. No trench through the river bank or the navigation lane.
            for(int v=1;v<=12;v++) {
                for(int x=9;x<=11;x++) {
                    put(x,-1,v,STONE_BRICKS);
                    put(x,0,v,COBBLESTONE);
                    for(int y=1;y<=5;y++) put(x,y,v,AIR);
                }
                if(v>=3 && v<=10) {
                    put(10,0,v,WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,v-3));
                }
            }
            for(int v:new int[]{2,11}) for(int x=9;x<=11;x++) put(x,1,v,SPRUCE_SLAB);
            for(int u=5;u<=9;u++) for(int v=5;v<=9;v++) {
                put(u,0,v,STONE_BRICKS);
                boolean edge=u==5 || u==9 || v==5 || v==9;
                for(int y=1;y<=3;y++) {
                    Block b=AIR;
                    if(edge && !(u==6 && v==5 && y<=2))
                        b=(u==5 || u==9) && (v==5 || v==9)?STRIPPED_SPRUCE_LOG:
                                y==2 && (u==7 || v==7)?GLASS:SPRUCE_PLANKS;
                    put(u,y,v,b);
                }
            }
            for(int u=4;u<=9;u++) for(int v=4;v<=10;v++) {
                if(u==4 && v<=5) continue;
                int height=4+Math.min(9-u,u-4);
                for(int y=4;y<height;y++) put(u,y,v,v==5 || v==9?SPRUCE_PLANKS:AIR);
                put(u,height,v,DARK_OAK_SLAB);
            }
            var side=out.getClockWise();
            put(7,1,7,Fittings.MILLSTONE.face(out.getOpposite()));
            put(7,2,7,Fittings.WOODEN_GEAR.face(side));
            put(8,2,7,STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,side.getAxis()));
            put(9,2,7,MillHub.block.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,side)
                    .setValue(MillHub.WATER,true));
            for(int v=1;v<=4;v++) put(6,0,v,STONE_BRICKS);
        }
        // Neighbour survival checks during construction see unlit chunks.
        // Finish the ground first, then plant on validated farmland without causing
        // further shape updates. Normal crop ticks resume after world generation.
        void plant() {
            for(int u=-9;u<=-3;u++) for(int v=2;v<=11;v++) {
                if(u==-6 || dividedFields && v==6) continue;
                var p=at(u,1,v);
                if(!clip.isInside(p) || !w.isEmptyBlock(p) || !w.getBlockState(p.below()).is(FARMLAND)) continue;
                Block crop=dividedFields && v<6?(u<-6?CARROTS:POTATOES):WHEAT;
                w.setBlock(p,crop.defaultBlockState().setValue(CropBlock.AGE,3),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        void yard() {
            boolean farm=plan==Plan.FARM;
            for(int u=-10;u<=10;u++) for(int v=1;v<=12;v++) {
                footing(u,v,COBBLESTONE);
                deck(u,v,Math.abs(u)<=1?(improved && !farm?POLISHED_ANDESITE:DIRT_PATH):GRASS_BLOCK);
                if(dividedFields && v==6 && u>=-9 && u<=-2) {
                    // A flush crossing links both banks to the street and keeps the canal wet.
                    put(u,0,v,u==-6?OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP)
                            .setValue(SlabBlock.WATERLOGGED,true):DIRT_PATH.defaultBlockState());
                } else if(u<-2 && u>-10 && v>1 && v<12) {
                    if(farm) {
                        if(u==-6) put(u,0,v,WATER);
                        else {
                            put(u,0,v,FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
                        }
                    } else if(v%3==0) {
                        put(u,1,v,SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,out.getClockWise().getAxis()));
                    }
                }
            }
            put(-4,1,1,farm?COMPOSTER:STONECUTTER);
            if(!farm) put(6,1,2,Fittings.MILLSTONE.face(out));
            put(8,3,-3,Fittings.WOODEN_GEAR.face(out));
            if(farm) {
                if(improved) well();
                if(watermill) { waterMill(); return; }
                // Octagonal stone foot, timber-framed mill and stepped cap.
                for(int u=-2;u<=2;u++) for(int v=-2;v<=2;v++) {
                    if(Math.abs(u)+Math.abs(v)>3) continue;
                    int x=7+u,z=7+v;
                    put(x,0,z,STONE_BRICKS);
                    for(int y=1;y<=10;y++) {
                        int r=y<=4 || y==10?2:1;
                        boolean wall=Math.max(Math.abs(u),Math.abs(v))==r;
                        Block block=AIR;
                        if(y==4 || y==10) block=DARK_OAK_PLANKS;
                        else if(wall) {
                            if(y<=2) block=STONE_BRICKS;
                            else if(u*v!=0) block=STRIPPED_SPRUCE_LOG;
                            else block=y==7?GLASS:WHITE_TERRACOTTA;
                        }
                        if(u==0 && v==-2 && y<=2) block=AIR;
                        put(x,y,z,block);
                    }
                    if(Math.max(Math.abs(u),Math.abs(v))<=1) put(x,11,z,DEEPSLATE_TILES);
                }
                put(7,12,7,DEEPSLATE_TILE_SLAB);
                for(int v=1;v<=4;v++) put(7,0,v,STONE_BRICKS);
                put(7,8,8,STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,out.getAxis()));
                put(7,8,7,Fittings.WOODEN_GEAR.face(out));
                for(int y=2;y<=7;y++) put(7,y,7,CHAIN);
                put(7,1,7,Fittings.MILLSTONE.face(out.getOpposite()));
                put(6,3,6,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                put(7,8,9,MillHub.block.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,out));
                for(int u=2;u<=12;u++) for(int y=3;y<=13;y++)
                    if((u-7)*(u-7)+(y-8)*(y-8)<=30) put(u,y,10,AIR);
            } else {
                for(int v=4;v<=10;v++) put(6,0,v,WATER);
                if(improved) {
                    for(int u=4;u<=8;u++) put(u,1,5,SPRUCE_SLAB);
                    put(6,1,5,SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
                    for(int u=-10;u<=10;u++) put(u,0,12,STONE_BRICKS);
                }
                for(int v=6;v<=8;v++) put(7,1,v,SPRUCE_PLANKS);
                put(6,1,7,Fittings.MILL_WHEEL.face(out.getCounterClockWise()));
                put(8,1,7,Fittings.WOODEN_GEAR.face(out.getClockWise()));
            }
        }
        void market() {
            for(int u=5;u<=10;u++) {
                for(int v=-2;v<=0;v++) put(u,4,v,(u%2==0?RED_WOOL:WHITE_WOOL));
                if(u==5 || u==10) for(int y=1;y<=3;y++) put(u,y,-1,SPRUCE_FENCE);
                else put(u,1,-1,u==6?BARREL:SPRUCE_SLAB);
            }
        }
        void capital() {
            for(int v=-51;v<=-18;v++) for(int u=-1;u<=1;u++) {
                footing(u,v,COBBLESTONE);
                deck(u,v,STONE_BRICKS);
            }
            for(int z=-29;z>=-51;z-=11) {
                for(int u=-31;u<=31;u++) {
                    footing(u,z+4,COBBLESTONE);
                    deck(u,z+4,STONE_BRICKS);
                }
                for(int x:new int[]{-28,-17,-6,6,17,28}) house(x,z,z==-29 && Math.abs(x)==28);
            }
            for(int sign:new int[]{-1,1}) {
                for(int v=-20;v<=0;v++) for(int u=23;u<=31;u++) {
                    footing(sign*u,v,COBBLESTONE);
                    deck(sign*u,v,SPRUCE_PLANKS);
                }
                // Leave the centre and both approach lanes open.
                for(int v=1;v<=24;v++) for(int u=29;u<=31;u++) {
                    footing(sign*u,v,COBBLESTONE);
                    deck(sign*u,v,STONE_BRICKS);
                    if(u==31) put(sign*u,1,v,STONE_BRICK_WALL);
                    if(u==31 && v%8==0) put(sign*u,2,v,LANTERN);
                }
            }
            // A keel under construction and paired ribs in the east yard.
            for(int v=-17;v<=-5;v++) {
                put(27,1,v,DARK_OAK_PLANKS);
                if(v%2==0) for(int sign:new int[]{-1,1}) for(int i=1;i<=3;i++)
                    put(27+i*sign,i,v,STRIPPED_OAK_LOG);
            }
            for(int v=-17;v<=-5;v+=4) for(int u=25;u<=29;u++) {
                put(-u,1,v,u==25?BARREL:OAK_LOG);
                if(u>25 && u<29) put(-u,2,v,OAK_LOG);
            }
        }
        void neighbourhood(int sign) {
                for(int u=12;u<=22;u++) for(int v=-14;v<=0;v++) {
                    if(v<-3 && v>-14) continue;
                    footing(sign*u,v,STONE_BRICKS);
                    deck(sign*u,v,STONE_BRICKS);
                }
                house(sign*17,-18,false);
                house(sign*17,-7,true);
        }
        void mineDistrict() {
            for(int sign:new int[]{-1,1}) {
                neighbourhood(sign);
                for(int u=11;u<=21;u++) for(int v=1;v<=11;v++) {
                    footing(sign*u,v,COBBLESTONE);
                    deck(sign*u,v,u==12?POLISHED_GRANITE:STONE_BRICKS);
                }
                for(int u:new int[]{15,20}) for(int v:new int[]{3,9}) for(int y=1;y<=4;y++)
                    put(sign*u,y,v,Joinery.sets.get("sugi").get(Joinery.Shape.STRIPPED_WOOD).get());
                for(int u=14;u<=21;u++) for(int v=2;v<=10;v++)
                    put(sign*u,5,v,DEEPSLATE_TILE_SLAB);
                for(int v=4;v<=8;v++) {
                    put(sign*19,1,v,sign<0?SPRUCE_LOG:BRICKS);
                    if(v%2==0) put(sign*18,1,v,sign<0?BARREL:FURNACE);
                }
                put(sign*16,1,5,sign<0?CRAFTING_TABLE:SMITHING_TABLE);
                put(sign*16,1,7,sign<0?STONECUTTER:BLAST_FURNACE);
            }
        }
        void district() {
            for(int sign:new int[]{-1,1}) {
                neighbourhood(sign);
                for(int v=1;v<=20;v++) for(int u=15;u<=17;u++) {
                    deck(sign*u,v,SPRUCE_PLANKS);
                    if(v%4==0 && u!=16) footing(sign*u,v,SPRUCE_LOG);
                }
            }
            for(int y=1;y<=11;y++) for(int u=-1;u<=1;u++) for(int v=-2;v<=0;v++)
                put(-21+u,y,v,y==10?GLASS:y%5==0?RED_TERRACOTTA:WHITE_TERRACOTTA);
            put(-21,10,-1,LANTERN);
            put(-21,12,-1,RED_TERRACOTTA);
        }
    }
}
