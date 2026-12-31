"""Create a clean Minecraft 1.21.1 tour. No saved chunks, accounts or player records."""
import gzip,json,struct,sys,zipfile
from pathlib import Path

def string(s):
    b=s.encode()
    return len(b).to_bytes(2,'big')+b
def compound(d):
    return b''.join(bytes([k])+string(name)+v for name,(k,v) in d.items())+b'\0'
def integer(i):return 3,struct.pack('>i',i)
def long(i):return 4,struct.pack('>q',i)
def data(d):return json.dumps(d,ensure_ascii=False,separators=(',',':'))

def tag(value):
    if isinstance(value,str): return 8,string(value)
    if isinstance(value,int): return integer(value)
    if isinstance(value,dict): return 10,compound({k:tag(v) for k,v in value.items()})
    raise ValueError(value)

preset=Path(__file__).resolve().parents[2]/'src/main/resources/data/strata/worldgen/world_preset/continents.json'
world=json.loads(preset.read_text(encoding='utf-8'))
assert world['dimensions']['minecraft:overworld']['generator']['layout']==45
yes,no=(1,bytes([1])),(1,bytes([0]))
d=dict(DataVersion=integer(3955),version=integer(19133),WasModded=yes,forgeLifecycle=tag('stable'),
       Version=(10,compound(dict(Id=integer(3955),Series=tag('main'),Snapshot=no,Name=tag('1.21.1')))),
       DragonFight=(10,compound(dict(NeedsStateScanning=yes,DragonKilled=no,PreviouslyKilled=no))),
       )
d.update(GameType=integer(3),Difficulty=(1,b'\0'),
         initialized=(1,b'\1'),allowCommands=(1,b'\1'),SpawnY=integer(88),
         DayTime=long(4100),Time=long(0),
         GameRules=(10,compound({k:(8,string(v)) for k,v in dict(doDaylightCycle='false',doWeatherCycle='false',spawnRadius='0',sendCommandFeedback='false').items()})))
sites=[('coast','村と海岸',-9645,146,-2953,-95,69),('bay','小湾',-24224,161,-3777,-19,60),
       ('river','中州',-26342,137,-2801,180,58),('lake','氷河湖',199033,179,-399056,125,26),('range','丘陵',4185,172,-10864,0,28)]
sites.append(('mill','風車村',-3153,78,-4562,0,16))
sites.extend([
    ('pyramid','砂漠のピラミッド',-4358,119,-2902,0,88),
    ('desert','砂漠の村',2048,161,-1015,0,88),
    ('mansion','森の洋館',514,158,5747,0,88),
    ('outpost','前哨基地',-487,180,553,0,88),
    ('taiga','タイガの村',-2998,170,3093,0,88),
    ('savanna','サバンナの村',-1448,170,596,0,88),
    ('snowy','雪原の村',-3063,140,5454,0,88)])
vanilla=[
    ('coast','イグルー',-1178,113,-3483,0,85),
    ('hut','湿地の小屋',1076,94,-8669,0,85),
    ('jungle','ジャングルの寺院',182,101,231,0,85),
    ('trail','旅路の遺跡',769,135,176,0,85),
    ('ancient','古代都市',143,-30,176,0,55),
    ('warm','暖かい海の海底遺跡',1379,64,-1442,0,88),
    ('cold','冷たい海の海底遺跡',2675,64,-2541,0,88),
    ('wreck','難破船',1452,64,-1457,0,88),
    ('beached','陸上の難破船',4132,93,-2509,0,88)]
field=[('coast','川岸',-1711,88,-346,0,77),('village','地域材の村',-1840,125,-468,100,55),
       ('isle','海柱跡',-761,83,-841,0,80),('oldsite','旧神殿地点',-322,20,-949,-18,30),('temple','海底神殿',400,0,674,0,24),
       ('hill','岩山',4450,123,-1900,-160,32),('mushroom','キノコ島',5584,149,-52368,0,78)]

def write_save(z,folder,title,seed,sites):
    tags=dict(d,LevelName=tag(title),SpawnX=integer(sites[0][2]),SpawnZ=integer(sites[0][4]),
              WorldGenSettings=(10,compound(dict(seed=long(seed),generate_features=yes,bonus_chest=no,
                                               dimensions=tag(world['dimensions'])))))
    level=gzip.compress(b'\x0a\0\0'+compound({'Data':(10,compound(tags))}),mtime=0)
    z.writestr(folder+'level.dat',level)
    def add(name,s):z.writestr(folder+'datapacks/strata_trial/'+name,s+'\n')
    add('pack.mcmeta',data({'pack':{'pack_format':48,'description':title}}))
    add('data/minecraft/tags/function/tick.json',data({'values':['strata_trial:welcome']}))
    def function(name,lines):add('data/strata_trial/function/'+name+'.mcfunction','\n'.join(lines))
    function('welcome',['execute as @a[tag=!strata_trial_ready] at @s run function strata_trial:start'])
    function('start',['tag @s add strata_trial_ready','function strata_trial:coast'])
    links=[{'text':'観察地点  ','color':'gold'}]
    for name,label,x,y,z0,yaw,pitch in sites:
        links.append({'text':' ['+label+']','color':'aqua','clickEvent':{'action':'run_command','value':'/function strata_trial:'+name}})
        function(name,['gamemode spectator @s',f'execute in minecraft:overworld run tp @s {x+.5} {y} {z0+.5} {yaw} {pitch}',
                       'title @s actionbar '+data({'text':label,'color':'gold'}),'function strata_trial:menu'])
    links.append({'text':' [流域推計]','color':'green','clickEvent':{'action':'run_command','value':'/strata watershed'}})
    links.append({'text':' [原点流域]','color':'green','clickEvent':{'action':'run_command','value':'/execute positioned 0 100 0 run strata watershed'}})
    if folder=='Strata-Basin-42-064a4/':
        links.insert(1,{'text':' [源流から乗船]','color':'yellow','clickEvent':{'action':'run_command','value':'/function strata_trial:boat'}})
        function('boat',['ride @s dismount','gamemode creative @s',
                         'execute in minecraft:overworld run tp @s 5376.5 69 1408.5 -140 10',
                         'execute at @s unless entity @e[type=minecraft:boat,tag=strata_launch,distance=..2] run summon minecraft:boat ~ ~ ~ {Type:"oak",Rotation:[-140f,0f],Tags:["strata_launch"]}',
                         'execute at @s run ride @s mount @e[type=minecraft:boat,tag=strata_launch,distance=..2,sort=nearest,limit=1]'])
    function('menu',['tellraw @s '+data(links),'tellraw @s '+data({'text':'T でチャットを開いて選択  /function strata_trial:menu で再表示','color':'gray'})])

with zipfile.ZipFile(sys.argv[1],'w',zipfile.ZIP_DEFLATED) as z:
    write_save(z,"Strata-Valleys-064a4/","Strata | Valleys (0.64 alpha 4)",4993134318917478869,
               [("coast","西の村付近",-311,70,158,0,25),("plain","平原の谷",143,115,-108,180,50),
                ("boat","ボートの報告地点",-75,74,-164,0,75),("road","東の村道跡",291,105,62,0,85)])
    write_save(z,"Strata-Headwaters-064a4/","Strata | Headwaters (0.64 alpha 4)",3153243115628326228,
               [("coast","ジャングルの合流点",-384,134,175,0,87),("seep","石清水",-443,73,128,90,15),
                ("spring","本流の源頭",-506,74,192,90,15),("savanna","サバンナの蛇行",-919,137,328,0,89),
                ("ice","雪のタイガ",-503,86,2575,-145,30),("snow","峡谷の上空",-497,125,2566,0,90),
                ("oxbow","三日月湖",-1200,106,204,0,90)])
    write_save(z,'Strata-Waterline-064a4/','Strata | Waterline (0.64 alpha 4)',-5080052278462367133,
               [('coast','報告地点1',-223,69,307,130,16),('first','上空1',-242,128,290,180,90),
                ('bend','報告地点2',-557,66,191,130,15),('second','上空2',-567,115,183,180,90),
                ('third','南側の段差跡',-541,105,224,180,90),
                ('taiga','タイガの合流点',1638,144,1996,0,90),
                ('ocean','海底露出の報告地点',1278,80,2132,-172,40),('bed','海底の確認',1283,57,2116,180,18)])
    write_save(z,'Strata-Inlet-064a4/','Strata | Inlet (0.64 alpha 4)',-7401689137358634793,
               [('coast','報告地点',4889,64,-132,0,38),('above','上空',4889,98,-132,0,88)])
    write_save(z,'Strata-Vanilla-42-064a4/','Strata | Vanilla Tour 42 (0.64 alpha 4)',42,vanilla)
    write_save(z,'Strata-Reef-064a4/','Strata | Reef (0.64 alpha 4)',-3798231996145433414,
               [('coast','岩礁',-5610,81,-1384,0,48),('chamber','試練の間上空',-3130,74,-327,124,57)])
    write_save(z,'Strata-Trial-42-064a4/','Strata | Terrain Trial 42 (0.64 alpha 4)',42,sites)
    write_save(z,'Strata-Field-42-064a4/','Strata | Field 42 (0.64 alpha 4)',1331092576155797310,field)

    write_save(z,'Strata-Basin-42-064a4/','Strata | Basin 42 (0.64 alpha 4)',42,
               [('coast','源流',5376,100,1408,-140,62),('sea','河口',7296,105,1792,0,78),
                ('farm','低地の農村',-3160,102,-4536,180,82),('mill','丘の農村',-2216,124,-4584,-90,82),
                ('watermill','水車の農村',-9077,71,1201,90,22),('wheel','南向き水車',8415,71,-1637,180,22),
                ('shaft','廃坑の積替場',5680,72,569,125,35),('bottom','立坑下',5673,34,562,0,12),
                ('adit','メサの斜坑',-26836,96,32779,150,32)])

# Optionally bundle the same clean save with the standalone release jar.
if len(sys.argv)==4:
    jar=Path(sys.argv[2])
    with zipfile.ZipFile(jar) as mod:
        if json.loads(mod.read('data/strata/worldgen/world_preset/continents.json'))!=world:
            raise ValueError('Preset mismatch')
    with zipfile.ZipFile(sys.argv[1]) as save, zipfile.ZipFile(sys.argv[3],'w',zipfile.ZIP_DEFLATED) as out:
        out.write(jar,'mods/'+jar.name)
        out.write(Path(__file__).with_name('README.md'),'README.md')
        for name in save.namelist():
            out.writestr('saves/'+name,save.read(name))
