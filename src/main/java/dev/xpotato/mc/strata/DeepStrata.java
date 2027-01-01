package dev.xpotato.mc.strata;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Independent rock-hosted features. Anchor margins exceed every footprint, so
 * negative coordinates, chunk order and neighbour availability cannot clip a seam. */
final class DeepStrata {
    private DeepStrata() {}
    record Site(int x,int y,int z,boolean east,long key) {}
    private static long mix(long x) {
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return x^(x>>>31);
    }
    private static long field(long seed,int x,int z) {
        return mix(seed+0x632be59bd9b4e019L*x+0x9e3779b97f4a7c15L*z);
    }
    static Site site(long seed,int x,int z,boolean gallery) {
        int size=gallery?512:256;
        int a=Math.floorDiv(x,size),b=Math.floorDiv(z,size);
        long key=field(seed^(gallery?395901:706803),a,b);
        int span=size-112;
        return new Site(a*size+56+Math.floorMod(key,span),
                gallery?-410-Math.floorMod(key>>>33,438):-202-Math.floorMod(key>>>33,164),
                b*size+56+Math.floorMod(key>>>16,span),(key&0x400000000000L)!=0,key);
    }
    private static final Block[] ORES={Blocks.DEEPSLATE_IRON_ORE,Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.DEEPSLATE_IRON_ORE,Blocks.DEEPSLATE_REDSTONE_ORE,
            Blocks.DEEPSLATE_GOLD_ORE,Blocks.DEEPSLATE_LAPIS_ORE};
    static void generate(ChunkAccess chunk,long seed) {
        if(chunk.getMinBuildHeight()!=-1024 || chunk.getMaxBuildHeight()!=1024)return;
        int x=chunk.getPos().getMinBlockX(),z=chunk.getPos().getMinBlockZ();
        var pos=new BlockPos.MutableBlockPos();
        paint(chunk,pos,x,z,site(seed,x,z,false),false);
        var mine=site(seed,x,z,true);
        paint(chunk,pos,x,z,mine,true);
        galleries(chunk,pos,x,z,mine,seed);
        stockwork(chunk,pos,x,z,mother(seed,x,z),OreBelt.rich(seed,x>>4,z>>4));
        // Independent lodes follow dipping fractures. Work only at their intersections.
        long key=field(seed^951793,x>>7,z>>7);
        var vein=new Site((x&~127)+41+Math.floorMod(key,46),-225-Math.floorMod(key>>>22,720),
                (z&~127)+41+Math.floorMod(key>>>12,46),key<0,key);
        lode(chunk,pos,x,z,mine,2);
        lode(chunk,pos,x,z,vein,0);
    }
    private static void paint(ChunkAccess chunk,BlockPos.MutableBlockPos p,int x0,int z0,Site s,boolean mine) {
        int u0=s.east?x0-s.x:z0-s.z,v0=s.east?z0-s.z:x0-s.x;
        if(u0>49 || u0< -64 || v0>32 || v0< -47)return;
        int run=mine?34+(int)(s.key&15):26+(int)(s.key&15);
        double phase=(s.key>>>48)*.001;
        for(int u=Math.max(-run,u0);u<=Math.min(run,u0+15);u++) {
            double shift=mine?0:6*Math.sin(u*.12+phase);
            double radius=mine?0:(5+2.4*Math.cos(u*.21+phase))*Math.sqrt(1-u*u/(double)(run*run));
            for(int v=v0;v<v0+16;v++) {
                int x=s.x+(s.east?u:v),z=s.z+(s.east?v:u);
                if(mine) {
                    boolean room=Math.abs(u)<=5 && Math.abs(v)<=5;
                    boolean cross=Math.abs(u)<=1 && Math.abs(v)<=21;
                    if(!room && !cross && Math.abs(v)>1)continue;
                    boolean frame=!room && (Math.abs(v)<=1?u%6==0:v%6==0);
                    int roof=room?5:3;
                    for(int h=-1;h<=roof;h++) {
                        BlockState block=Blocks.CAVE_AIR.defaultBlockState();
                        if(h<0)block=Blocks.SPRUCE_PLANKS.defaultBlockState();
                        else if(h==0 && v==0)block=Blocks.RAIL.defaultBlockState().setValue(
                                RailBlock.SHAPE,s.east?RailShape.EAST_WEST:RailShape.NORTH_SOUTH);
                        else if(room && Math.abs(u)==4 && Math.abs(v)==4)
                            block=Blocks.SPRUCE_LOG.defaultBlockState();
                        else if(room && h==roof && Math.abs(u)==4 || frame && h==roof)
                            block=Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                                    (Math.abs(v)<=1 || room)==s.east?Direction.Axis.Z:Direction.Axis.X);
                        else if(frame && Math.min(Math.abs(u),Math.abs(v))==1)
                            block=Blocks.SPRUCE_LOG.defaultBlockState();
                        put(chunk,p.set(x,s.y+h,z),block);
                    }
                } else {
                    // One level for the entire lens. The continuous rock shell
                    // separates it from both galleries and the ocean floor.
                    double margin=radius-Math.abs(v-shift);
                    if(margin<=0)continue;
                    int depth=1+(int)(margin*.6),roof=1+(int)(margin*.74);
                    for(int h=1-depth;h<=roof;h++)put(chunk,p.set(x,s.y+h,z),
                            (h<=0?Blocks.WATER:Blocks.CAVE_AIR).defaultBlockState());
                }
            }
        }

    }
    private static void lode(ChunkAccess chunk,BlockPos.MutableBlockPos p,int x0,int z0,Site s,int margin) {
        int u0=s.east?x0-s.x:z0-s.z,v0=s.east?z0-s.z:x0-s.x;
        if(u0>37 || u0< -52 || v0>23 || v0< -38)return;
        int length=20+(int)(s.key&15);
        var ore=ORES[Math.floorMod(s.key>>>38,ORES.length)].defaultBlockState();
        double slope=margin==0?((s.key>>>9&31)-16)*.032:0;
        for(int u=Math.max(-length,u0);u<=Math.min(length,u0+15);u++){
            int center=margin+(int)Math.round(slope*u+2*Math.sin(u*.16));
            int y=s.y+Math.floorDiv(u,5);
            for(int v=Math.max(v0,center-1);v<=Math.min(v0+15,center+1);v++){
                int x=s.x+(s.east?u:v),z=s.z+(s.east?v:u);
                long grade=field(s.key,x,z);
                int h=y+(v-center)+((grade&1)==0?0:1);
                if((grade&14)>=(v==center?12:4))continue;
                put(chunk,p.set(x,h,z),ore);
                if((grade&288)==0)
                    put(chunk,p.set(x,h-1,z),ore);
            }
        }
    }
    private static void put(ChunkAccess chunk,BlockPos p,BlockState b) {
        if(chunk.getBlockState(p).is(Blocks.DEEPSLATE))chunk.setBlockState(p,b,false);
    }
    // A lens following a fracture, with a sheared secondary seam. Successive
    // 256-block districts keep enough margin for the entire body.
    static Site mother(long seed,int x,int z){
        int a=x>>8,b=z>>8;
        long k=field(seed^0x26adca31L,a,b);
        return new Site(a*256+66+Math.floorMod(k,124),-244-Math.floorMod(k>>>30,691),
                b*256+66+Math.floorMod(k>>>13,124),(k&16)!=0,k);
    }
    static int metal(Site s){
        int kind=(int)((s.key>>>41)%10);
        return kind<4?0:kind<8?1:2;
    }
    static final Block[] RAW={Blocks.RAW_IRON_BLOCK,Blocks.RAW_COPPER_BLOCK,Blocks.RAW_GOLD_BLOCK};
    static final Block[] METAL={Blocks.DEEPSLATE_IRON_ORE,Blocks.DEEPSLATE_COPPER_ORE,Blocks.DEEPSLATE_GOLD_ORE};
    private static void stockwork(ChunkAccess c,BlockPos.MutableBlockPos p,int x0,int z0,Site s,boolean rich){
        int u0=s.east?x0-s.x:z0-s.z,v0=s.east?z0-s.z:x0-s.x;
        if(u0>60||u0< -75||v0>32||v0< -47)return;
        int type=metal(s);
        int length=43+(int)((s.key>>>7)%18);
        var host=type==0?Blocks.TUFF:type==1?Blocks.GRANITE:Blocks.CALCITE;
        double dip=(s.key<0?-.31:.28);
        for(int u=Math.max(u0,-length);u<=Math.min(u0+15,length);u++){
            double axis=6*Math.sin(u*.084)+u*.12;
            int y=s.y+(int)Math.round(u*dip+2.3*Math.sin(u*.17));
            double taper=Math.sqrt(1-u*u/(double)(length*length));
            for(int arm=0;arm<2;arm++){
                if(arm==1 && (u<4 || u>length-6))continue;
                int mid=(int)Math.round(axis+arm*(u-4)*.29);
                double radius=taper*(arm==1?1.65:3.6+.85*Math.cos(u*.24));
                for(int v=Math.max(mid-5,v0);v<=Math.min(mid+5,v0+15);v++){
                    int x=s.x+(s.east?u:v),z=s.z+(s.east?v:u);
                    long bits=field(s.key,x,z);
                    int center=y+(v-mid)/2-arm*(u/5);
                    for(int h=-3;h<=3;h++){
                        long r=mix(bits+h*0x369dea0f31a53f85L);
                        double d=(v-mid)*(v-mid)+2.2*h*h+(r&7)*.46;
                        if(d>radius*radius)continue;
                        boolean core=d<radius*radius*.43;
                        int roll=(int)(r>>>32&255);
                        Block b=core && (roll<5 || u==0 && v==0 && h==0)?RAW[type]:
                                roll<(core?(rich?83:65):14)?METAL[type]:host;
                        if(b!=host || (r&16)==0)put(c,p.set(x,center+h,z),b.defaultBlockState());
                    }
                }
            }
        }
    }
    static BlockPos local(Site s,int u,int y,int v){
        return new BlockPos(s.x+(s.east?u:v),y,s.z+(s.east?v:u));
    }
    // The lift can continue above the water galleries only when it
    // clears the older perched aquifer, including the supporting wall.
    static int collar(long seed,Site s){
        var at=local(s,0,0,21);
        var lens=site(seed,at.getX(),at.getZ(),false);
        int dx=Math.abs(at.getX()-lens.x),dz=Math.abs(at.getZ()-lens.z);
        return (lens.east?dx:dz)<=46 && (lens.east?dz:dx)<=20?table(s)+4:-178;
    }
    static int table(Site s){return -388+(int)(s.key>>>24&3);}
    // A dry adit joins the two flooded chambers at a ledge one block
    // above the common head. No water or falling fluid in the ladder shaft.
    private static void galleries(ChunkAccess c,BlockPos.MutableBlockPos p,int x0,int z0,Site s,long seed){
        int u0=s.east?x0-s.x:z0-s.z,v0=s.east?z0-s.z:x0-s.x;
        if(u0>49||u0< -64||v0>51||v0< -4)return;
        int pool=table(s),top=collar(seed,s);
        for(int u=Math.max(u0,-49);u<=Math.min(49,u0+15);u++){
            double phase=(s.key>>>48)*.000096;
            double center=34+3.3*Math.sin(.13*u+phase)+1.8*Math.sin(.32*u-phase);
            double radius=2.6+1.1*Math.cos(.21*u);
            for(int v=Math.max(v0,11);v<=Math.min(51,v0+15);v++){
                int x=s.x+(s.east?u:v),z=s.z+(s.east?v:u);
                double cavern=Math.max(10-Math.hypot(u+32,v-35),12-Math.hypot(u-34,v-34));
                double span=Math.max(cavern,Math.min(radius-Math.abs(v-center),49-Math.abs(u)));
                // A side spring joins at the same head as the main gallery.
                if(v>=14 && v<=40)
                    span=Math.max(span,2.2-Math.abs(u-16-3*Math.sin((v-14)*.19+phase)));
                if(span>0){
                    int depth=1+(int)(span*.46),height=3+(int)(span*.69);
                    boolean light=cavern>3 && (field(s.key,x,z)&15)==0;
                    for(int h=1-depth;h<=(light?height-1:height);h++)put(c,p.set(x,pool+h,z),
                            (h<=0?Blocks.WATER:Blocks.CAVE_AIR).defaultBlockState());
                    if(light)
                        put(c,p.set(x,pool+height,z),Blocks.GLOW_LICHEN.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.UP,true));
                }
                if(Math.abs(u)<=2 && (v>=16 && v<=20 || v>=21 && v<=40 && u!=0 || v>=23 && v<=40))
                    for(int h=1;h<=4;h++)put(c,p.set(x,pool+h,z),Blocks.CAVE_AIR.defaultBlockState());
                if(u==0 && v==21){
                    var ladder=Blocks.LADDER.defaultBlockState().setValue(
                            net.minecraft.world.level.block.LadderBlock.FACING,s.east?Direction.NORTH:Direction.WEST);
                    for(int y=s.y;y<=top;y++){
                        var old=c.getBlockState(p.set(x,y,z));
                        if(old.is(Blocks.DEEPSLATE)||old.is(Blocks.CAVE_AIR))c.setBlockState(p,ladder,false);
                    }
                }
                if(top== -178 && Math.abs(u)<=4 && v>=12 && v<=20){
                    for(int y=top-4;y<=top;y++){
                        Block b=y==top-4?Blocks.SPRUCE_PLANKS:
                                Math.abs(u)==3 && (v==13||v==19)?Blocks.SPRUCE_LOG:
                                y==top && (u==2||u== -2)?Blocks.SPRUCE_PLANKS:
                                y==top-3 && v==13 && u==0?Blocks.CRAFTING_TABLE:Blocks.CAVE_AIR;
                        put(c,p.set(x,y,z),b.defaultBlockState());
                    }
                }
                if(Math.abs(u)<=3 && v>=12 && v<=20){
                    for(int y=s.y+76;y<pool-12;y+=76){
                        for(int h=-1;h<=3;h++){
                            var b=h<0?Blocks.SPRUCE_PLANKS:
                                    Math.abs(u)==3 && (v==13||v==19)?Blocks.SPRUCE_LOG:
                                    v==12 && u==0?Blocks.DEEPSLATE_IRON_ORE:
                                    h==2 && (field(s.key+y,x,z)&31)==0?Blocks.COBWEB:Blocks.CAVE_AIR;
                            put(c,p.set(x,y+h,z),b.defaultBlockState());
                        }
                    }
                }
            }
        }
    }
    static void supplies(net.minecraft.world.level.WorldGenLevel w,ChunkAccess c,long seed){
        int x=c.getPos().getMinBlockX(),z=c.getPos().getMinBlockZ();
        var site=site(seed,x,z,true);
        var p=local(site,3,site.y,-3);
        if((p.getX()>>4)!=c.getPos().x || (p.getZ()>>4)!=c.getPos().z ||
                !c.getBlockState(p).is(Blocks.CAVE_AIR) || !c.getBlockState(p.below()).is(Blocks.SPRUCE_PLANKS))return;
        if(w.setBlock(p,Blocks.BARREL.defaultBlockState(),2)
                && w.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel)
            barrel.setLootTable(net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT,site.key);
    }
}
