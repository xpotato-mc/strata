// Three companions for each original habitat, in the same order as flora.mjs.
export const companions=[
 ["edelweiss","エーデルワイス","Edelweiss","star","e3e6ce"],
 ["alpine_gentian","アルペンリンドウ","Alpine Gentian","cup","3551d9"],
 ["mountain_avens","チョウノスケソウ","Mountain Avens","mat","fffae6"],
 ["marsh_marigold","リュウキンカ","Marsh Marigold","cup","ffcf28"],
 ["bog_rosemary","ヒメシャクナゲ","Bog Rosemary","bell","fa98bb"],
 ["bog_asphodel","キンコウカ","Bog Asphodel","spire","ffce33"],
 ["heather","ヒース","Heather","spray","c960af"],
 ["arctic_starflower","ツマトリソウ","Arctic Starflower","star","f7fcff"],
 ["twinflower","リンネソウ","Twinflower","bell","ee90ad"],
 ["bluebell","ブルーベル","Bluebell","bell","7770ee"],
 ["wood_anemone","ヤブイチゲ","Wood Anemone","star","faf1fe"],
 ["trillium","エンレイソウ","Trillium","tri","943249"],
 ["oxeye_daisy","フランスギク","Oxeye Daisy","daisy","fff8e9"],
 ["corn_poppy","ヒナゲシ","Corn Poppy","cup","ef3428"],
 ["lupine","ルピナス","Lupine","spire","9864dc"],
 ["royal_fern","ゼンマイ","Royal Fern","fern","80ac39"],
 ["skunk_cabbage","ミズバショウ","Asian Skunk Cabbage","spathe","fffbe4"],
 ["forget_me_not","ワスレナグサ","Forget-me-not","spray","64b2ff"],
 ["caladium","カラジウム","Caladium","leaf","e36585"],
 ["jewel_orchid","ジュエルオーキッド","Jewel Orchid","spire","fff5eb"],
 ["anthurium","アンスリウム","Anthurium","spathe","f33b37"],
 ["bird_of_paradise","ゴクラクチョウカ","Bird of Paradise","fan","ff7f23"],
 ["torch_ginger","トーチジンジャー","Torch Ginger","cone","e64776"],
 ["scarlet_sage","ベニバナサルビア","Scarlet Sage","spire","f93425"],
 ["elephant_grass","ゾウガヤ","Elephant Grass","grass","c2b259"],
 ["gloriosa","グロリオサ","Glory Lily","fan","e64427"],
 ["lion_ear","ライオンズイヤー","Lion’s Ear","tiers","fa872c"],
 ["aloe","アロエ","Aloe","rosette","fd6931"],
 ["desert_marigold","デザートマリーゴールド","Desert Marigold","daisy","ffbf20"],
 ["yucca","ユッカ","Yucca","rosette","f5edd1"],
 ["japanese_iris","カキツバタ","Japanese Iris","fan","704de0"],
 ["purple_loosestrife","エゾミソハギ","Purple Loosestrife","spire","d255ae"],
 ["bulrush","フトイ","Softstem Bulrush","grass","855634"],
 ["beach_pea","ハマエンドウ","Beach Pea","mat","af58d1"],
 ["beach_evening_primrose","ハマヨイグサ","Beach Evening Primrose","cup","ffe951"],
 ["beach_vitex","ハマゴウ","Beach Vitex","spray","9b80ef"],
 ["sea_holly","ヒゴタイサイコ","Sea Holly","cone","6694d2"],
 ["oysterleaf","ハマベンケイソウ","Oysterleaf","mat","656ecd"],
 ["scurvy_grass","スプーンワート","Scurvy Grass","spray","f5fbff"],
 ["glasswort","アッケシソウ","Glasswort","spire","ce4540"],
 ["sea_lavender","ハマサジ","Sea Lavender","spray","afa2df"],
 ["sea_aster","ウラギク","Sea Aster","daisy","cbafee"]
];
export function shade(hex,amount) {
 return hex.match(/../g).map(v=>Math.max(0,Math.min(255,parseInt(v,16)+amount)).toString(16).padStart(2,"0")).join("");
}
export function sprite(id,shape,hex) {
 const group=Math.floor(companions.findIndex(c=>c[0]===id)/3);
 const green=["689781","75a240","508040","65933c","72a536","599d44","287251","34964c","999434","699879","679640","6f9c43","688c88","8d983c"][group];
 return [id,shape,[shade(green,-55),green,shade(green,41),shade(hex,-55),hex,shade(hex,40),"ffd751","422434"].join(" ")];
}
export function bloom(id,put,line,tuft,leaf) {
 const shape=companions.find(c=>c[0]===id)[3];
 const wide=shape==="leaf"||shape==="spathe"||shape==="tri";
 const short=shape==="mat";
 const tall=["grass","spire","tiers","spray","bell"].includes(shape);
 const heads=wide?[[8,5]]:short?[[3,11],[8,9],[13,12]]:tall?[[3,6],[12,5],[8,1]]:[[4,7],[10,4]];
 for(const [x,y] of heads) {
   line(8,15,x,y,1); line(7,15,x,y+1,2);
   if(shape==="fern"||shape==="grass") {
     for(let j=y;j<14;j+=2) {
       const u=Math.round(x+(8-x)*(j-y)/(15-y));
       if(shape==="fern"){line(u-2,j-1,u,j,3);line(u,j,u+2,j-1,5);}
       else line(u,j,x+(j%3)-1,y,2);
     }
     put(x,y,5);put(x,y+1,4);continue;
   }
   if(shape==="rosette"||shape==="spire"||shape==="spray"||shape==="tiers") {
     for(let j=0;j<7;j++) {
       const u=x+(j%2?1:-1)*(shape==="spray"?2:1);
       if(shape==="tiers"&&j%3!==0)continue;
       line(x,y+j,u,y+j-1,j%2?4:5);put(u,y+j-1,6);
       if(shape==="tiers")line(x-2,y+j,x+2,y+j,5);
     }
   } else if(shape==="bell") {
     for(const [u,v] of [[x-1,y+1],[x+1,y+4]]) {
       line(x,v-1,u,v-1,2);line(u,v,u,v+1,5);put(u-1,v+1,4);put(u+1,v+1,6);
     }
   } else if(shape==="fan") {
     line(x-3,y-2,x,y+1,5);line(x+3,y-2,x,y+1,6);line(x,y-2,x,y+1,4);
     line(x-2,y+1,x+2,y+1,5);put(x,y,7);
   } else if(shape==="cone"||shape==="spathe"||shape==="leaf") {
     for(let j=-2;j<=2;j++){const w=2-Math.abs(j);line(x-w,y+j,x+w,y+j,j<0?6:5);}
     line(x,y,x+1,y+2,4);
     if(shape==="spathe")line(x,y,x,y-3,7);
   } else if(shape==="tri") {
     line(x,y,x,y-2,4);line(x,y,x-2,y+1,5);line(x,y,x+2,y+1,6);put(x,y,7);
   } else {
     const r=short?1:2;
     line(x-r,y,x+r,y,5);line(x,y-r,x,y+r,6);
     if(shape!=="star")for(const j of [-1,1])line(x+j,y-1,x+j,y+1,j===1?6:5);
     if(shape==="cup"){line(x-2,y-1,x+2,y-1,5);put(x,y+2,1);}
     put(x,y,id==="corn_poppy"?8:7);
   }
 }
 if(wide)for(const x of [3,8,12]) {
    for(let j=0;j<5;j++){let w=Math.min(2,j,4-j);line(x-w,9+j,x+w,9+j,2);}
    line(x,10,8,15,shape==="leaf"?5:3);
 } else if(short)for(const x of [2,6,10,13])leaf(x,14);
 else if(shape==="rosette"||shape==="grass"||id==="japanese_iris")tuft([[1,9],[4,7],[6,11],[10,9],[13,8],[15,11]]);
 else if(shape!=="fern"){leaf(5,13);leaf(11,12);leaf(8,14);}
}
