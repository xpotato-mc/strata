// Original sprites on a 16 x 16 grid. Index zero is transparent.
import {companions,sprite,bloom} from "./botany.mjs";
const species=[
  ["reed","ヨシ","Common Reed","405524 899743 bec36b 936536 c29857 f2deb2"],
  ["komakusa","コマクサ","Komakusa","285257 568880 90b5a7 af3160 f57399 ffd4de"],
  ["cottongrass","ワタスゲ","Cottongrass","425337 789040 b0ba57 a6adb2 e3ebea fffef4"],
  ["lingonberry","コケモモ","Lingonberry","19392d 376537 73a348 8f1928 e13942 ff9e79"],
  ["wood_violet","スミレ","Wood Violet","263e30 49713b 93b745 56339d 9164eb e9bcff"],
  ["yarrow","セイヨウノコギリソウ","Yarrow","3e5931 779438 a6be5a d19d3e ffe9b6 fffff5"],
  ["ostrich_fern","クサソテツ","Ostrich Fern","203a21 37642c 69913c 98b743 c3d76c e4ed80"],
  ["birds_nest_fern","オオタニワタリ","Bird’s Nest Fern","133c2d 1b6546 319052 69b94e 96d848 bbe975"],
  ["heliconia","ヘリコニア","Heliconia","123927 226440 589737 b01c29 f3481b ffa622"],
  ["red_oat_grass","レッドオートグラス","Red Oat Grass","655035 95753b c6a34b 943428 d36133 f1ad48"],
  ["agave","リュウゼツラン","Agave","183f40 32605b 4c8574 82b49a 98c99c e9db9c"],
  ["cattail","ガマ","Cattail","36491e 6d852c a2a93c 512b20 904629 c78039"],
  ["beach_morning_glory","ハマヒルガオ","Beach Morning Glory","264134 497833 8db042 c05996 fba3c9 fff4da"],
  ["sea_thrift","ハマカンザシ","Sea Thrift","28433a 4c7654 8fa955 ac305d e96794 ffb5c1"]
];
for(const [id,ja,en,shape,color] of companions) species.push([id,ja,en,sprite(id,shape,color)[2]]);
export function flora({pixels,json,ns,a,d,m}) {
 const names={ja_jp:{},en_us:{}};
 for(const [id,ja,en,palette] of species) {
    const image=new Uint8Array(256);
    function put(x,y,c) {
      if(x>=0 && x<16 && y>=0 && y<16) image[16*y+x]=c;
    }
    function line(x,y,u,v,c) {
      const n=Math.max(Math.abs(x-u),Math.abs(y-v),1);
      for(let i=0;i<=n;i++)put(Math.round(x+(u-x)*i/n),Math.round(y+(v-y)*i/n),c);
    }
    function tuft(tips) {
      for(const [x,y] of tips) {
        const base=x<8?6:9;
        line(base,15,x,y,1);line(base+1,15,x,y,2);put(x,y,3);
      }
    }
    function leaf(x,y) {
      line(7,15,x,y,1);
      for(const [dx,dy,c] of [[-1,0,2],[0,1,1],[1,0,2],[0,0,2],[0,-1,3],[-1,-1,3]]) put(x+dx,y+dy,c);
    }
    function flower(x,y) {
      line(x,15,x,y,2);
      for(const [dx,dy,c] of [[0,1,4],[-1,0,5],[1,0,5],[0,-1,6],[0,0,6]]) put(x+dx,y+dy,c);
    }
    if(companions.some(c=>c[0]===id)) bloom(id,put,line,tuft,leaf);
    else switch(id) {
      case "reed":
        tuft([[1,8],[5,6],[10,5],[14,7],[12,11]]);
        for(const [x,y] of [[5,1],[9,3],[12,0]]) {
          line(x-1,15,x,y,2);
          for(let i=0;i<4;i++) {put(x,y+i,6-i%2);put(x+1,y+i+1,5-i%2);}
        }
        break;
      case "agave": case "birds_nest_fern": {
        const agave=id==="agave";
        for(const [x,y] of [[7,1],[3,4],[13,3],[0,8],[15,9],[5,6],[11,6],[9,4],[2,11],[14,12],[7,9]]) {
          const t=agave?y+2:y,s=x<8?1:-1;
          for(let j=15;j>=t;j--) {
            const f=(15-j)/(15-t),u=Math.round(8+(x-8)*f+(agave?0:Math.sin(Math.PI*f)*s*2));
            put(u,j,1);if(j>t){put(u+s,j,3);put(u+2*s,j,agave?4:5);}
          }
          put(x,t,agave?6:4);
        }
        break;
      }
      case "ostrich_fern":
        for(const [x,y] of [[1,6],[13,3],[6,1],[4,9],[15,9],[9,6]]) {
          line(8,15,x,y,2);
          for(let j=y+1;j<14;j+=2) {
            const v=Math.round(x+(8-x)*(j-y)/(15-y));
            line(v-2,j-1,v,j,3);line(v,j,v+2,j-1,4);put(v,j,2);
          }
          put(x,y,5);
        }
        break;
      case "heliconia":
        tuft([[1,5],[5,7],[14,3],[12,8],[15,11],[2,12]]);
        line(7,15,8,1,2);
        for(let i=0;i<5;i++){
          const s=i%2===0?1:-1,y=3+2*i;
          line(8,y,8+3*s,y-2,5);line(8,y+1,8+2*s,y,4);put(8+3*s,y-2,6);
        }
        break;
      case "cattail": case "red_oat_grass":
        tuft([[1,8],[4,7],[3,11],[12,6],[15,9],[6,5],[10,10]]);
        for(const [x,y] of [[4,4],[9,1],[13,5]]) {
          line(8,15,x,y+4,2);
          if(id==="cattail"){line(x,y,x,y+4,4);line(x-1,y,x-1,y+3,5);put(x,y-1,6);}
          else for(let j=0;j<6;j++) {put(x,y+j,4);put(x+j%2*2-1,y+j,5+j%2);}
        }
        break;
      case "lingonberry":
        for(const x of [2,6,10,13]) {leaf(x,13);leaf(x,9+x%3);leaf(x+1,7+x%4);}
        for(const [x,y] of [[4,10],[8,8],[12,11],[6,12]]) {
          put(x,y,5);put(x+1,y,6);put(x,y+1,4);put(x+1,y+1,5);
        }
        break;
      case "yarrow":
        for(const [x,y] of [[4,5],[9,2],[12,7]]) {
          line(8,15,x,y,2);
          for(let j=0;j<4;j++) line(x-2+j,y+(j%2),x-2+j,y-1,5+j%2);
          put(x,y,4);
        }
        tuft([[1,10],[4,11],[11,9],[14,12]]);
        break;
      case "komakusa":
        for(const [x,y] of [[4,6],[8,3],[12,5]]) {
          line(7,15,x,y,2);line(x-1,y,x+1,y,5);
          line(x-1,y+1,x-1,y+3,4);line(x+1,y+1,x+1,y+2,5);put(x,y+3,6);
        }
        tuft([[2,12],[5,10],[13,11],[10,12]]);
        break;
      case "beach_morning_glory":
        for(const x of [1,4,7,10,14])leaf(x,12+x%3);
        for(const [x,y] of [[4,10],[11,8]]) {
          flower(x,y);line(x-2,y-1,x+2,y-1,5);line(x-1,y-2,x+1,y-2,6);put(x,y,6);
        }
        break;
      default:
        for(const [x,y] of [[3,6],[8,2],[12,5]]) {
          flower(x,y);
          if(id==="wood_violet"){put(x,y,3);put(x-1,y-1,5);put(x+1,y-1,5);}
          else {put(x-1,y-1,6);put(x+1,y-1,5);if(id==="cottongrass")put(x,y-2,6);}
        }
        if(id==="wood_violet")for(const x of [3,6,10,13])leaf(x,11+x%3);
        else tuft([[1,10],[6,8],[10,11],[14,9]]);
    }
    pixels("block/"+id,palette,(x,y)=>image[16*y+x]);
    const model=m+id;
    json(a+"blockstates/"+id,{variants:{"":{model}}});
    json(a+"models/block/"+id,{parent:"minecraft:block/cross",render_type:"minecraft:cutout",textures:{cross:model}});
    json(a+"models/item/"+id,{parent:"minecraft:item/generated",textures:{layer0:model}});
    json(d+"loot_table/blocks/"+id,{type:"minecraft:block",pools:[{rolls:1,entries:[{type:"minecraft:item",name:ns+id}],conditions:[{condition:"minecraft:survives_explosion"}]}]});
    names.ja_jp["block.strata."+id]=ja;
    names.en_us["block.strata."+id]=en;
 }
 const tags={
   alpine_flora:["stony_peaks","jagged_peaks","snowy_slopes","grove","meadow"],
   coastal_flora:["beach","snowy_beach","stony_shore"],
   savanna_flora:["savanna","savanna_plateau","windswept_savanna"],
   tropical_flora:["jungle","bamboo_jungle","sparse_jungle","mangrove_swamp"],
   marsh_flora:["swamp","mangrove_swamp"]
 };
 for(const [id,biomes] of Object.entries(tags))json(d+"tags/worldgen/biome/"+id,{values:biomes.map(b=>"minecraft:"+b)});
 const land="plains sunflower_plains snowy_plains forest flower_forest birch_forest old_growth_birch_forest dark_forest taiga old_growth_pine_taiga old_growth_spruce_taiga snowy_taiga cherry_grove windswept_forest windswept_hills windswept_gravelly_hills desert badlands wooded_badlands eroded_badlands river frozen_river";
 json(d+"tags/worldgen/biome/has_wild_plants",{values:["strata:mist_gorge","strata:salt_marsh","strata:river_delta","strata:autumn_woods","strata:montane_forest","strata:upland_lake","strata:mountain_stream",...land.split(" ").map(b=>"minecraft:"+b),...Object.keys(tags).map(t=>"#"+ns+t)]});
 json(d+"worldgen/configured_feature/wild_plants",{type:ns+"wild_plants",config:{}});
 json(d+"worldgen/placed_feature/wild_plants",{feature:ns+"wild_plants",placement:[]});
 json(d+"neoforge/biome_modifier/wild_plants",{type:"neoforge:add_features",biomes:"#strata:has_wild_plants",features:ns+"wild_plants",step:"vegetal_decoration"});
 return {names,compost:Object.fromEntries(species.map(([id])=>[ns+id,{chance:.3}]))};
}
