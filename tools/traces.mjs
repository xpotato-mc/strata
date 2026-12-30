// Exact 16px stamp masks. Sequence matches TraceMarks.Sign.
import {writeFileSync,readFileSync} from 'node:fs';
import {deflateSync} from 'node:zlib';
const data=Buffer.alloc(64*64*4),colors=[0x342521ce,0x6d4b35cf,0xc59a64e8,0xf6e2baff,0x8a643cdb,0xb8ae5df2];
let index=0;
function dot(x,y,c=0) {
 if(x<0||y<0||x>=16||y>=16) throw Error('outside cell');
 data.writeUInt32BE(colors[c],4*((16*(index>>2)+y)*64+16*(index%4)+x));
}
function stamp(x,y,rows) {
 rows.forEach((s,j)=>[...s].forEach((n,i)=>{if(n!='.') dot(i+x,j+y,Number(n))}));
}
for(const [x,y] of [[9,1],[2,9]]) stamp(x,y,['.0..0.','10..01','00..00','00..00','10..01','.1..1.']);
index++;
for(const [x,y] of [[7,1],[1,8]]) stamp(x,y,['..0.0..','..0.0..','0.....0','0.000.0','..000..','.00000.','.11.11.']);
index++;
stamp(3,1,['00....00','00....00','00....00','10....01','.1....1.','........','........','...00...','...10...','........','....00..','....01..']);
index++;
stamp(2,2,['..11.11.11..','.0........0.','00..0000..00','0.00000000.0','100000000001','100000000001','100000000001','100000000001','.1000000001.','..11000011..','....1111....']);
index++;
for(const [x,y] of [[8,1],[1,8]]) stamp(x,y,['...0...','0..0..0','.0.0.0.','..000..','...0...','...1...']);
index++;
for(let y=0;y<16;y++) for(let x=2;x<14;x++) {
 const v=(y*17+x*31+x*y*5)%23;
 if(v<8-Math.abs(8-x)) dot(x,y,v<2?2:4);
}
index++;
stamp(2,4,['...55....5..','..51...51...','.55..55.....','.....1...55.','..5.....551.','..15..5..1..','...15..51...','.....5......']);
index++;
stamp(3,4,['.2......3.','..23..32..','...232..2.','.2233232..','..4333222.','..22234...','.4..2..4..','...2......']);
index++;
stamp(3,2,['.......11','.....1311','....1331.','...13321.','..13321..','.13221...','.3321....','1321.....','.3.......','3........']);
index++;
for(let j=0;j<3;j++)for(let i=0;i<11;i++){let x=5+j*4-Math.floor(i*.45);dot(x,2+i,0);dot(x+1,2+i,2)}
index++;
stamp(1,2,['.33.........3.','.333.......33.','...33.....33..','....3....32...','.....3...3....','......323.....','.....233..33..','....23..3..33.','..333....3....','..33......333.','...........33.']);
const int=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n>>>0);return b};
function chunk(name,value) {
 let b=Buffer.concat([Buffer.from(name),value]),c=-1;
 for(let v of b){c^=v;for(let i=0;i<8;i++) c=c&1?(c>>>1)^0xedb88320:c>>>1}
 return Buffer.concat([int(value.length),b,int(~c)]);
}
const scan=Buffer.alloc(257*64);
for(let y=0;y<64;y++)data.copy(scan,y*257+1,y*256,y*256+256);
const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([int(64),int(64),Buffer.from([8,6,0,0,0])])),chunk('IDAT',deflateSync(scan)),chunk('IEND',Buffer.alloc(0))]);
const path='src/main/resources/assets/strata/textures/environment/traces.png';
if(process.argv.includes('--check')) {
 if(!readFileSync(path).equals(png))throw Error('stale trace atlas');
} else writeFileSync(path,png);
