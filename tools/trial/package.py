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
assert world['dimensions']['minecraft:overworld']['generator']['layout']==37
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
sites.append(('mill','風車村',3568,101,657,-90,16))
sites.extend([('pyramid','砂漠のピラミッド',-2246,119,-2870,0,88),('desert','砂漠の村',-2995,161,-3017,0,88),('mansion','森の洋館',1851,158,1938,0,88),('outpost','前哨基地',1369,135,-743,0,88),('taiga','タイガの村',-12182,149,12860,0,88),('savanna','サバンナの村',1344,150,-933,0,88),('snowy','雪原の村',13848,140,-14615,0,88)])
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
    function('menu',['tellraw @s '+data(links),'tellraw @s '+data({'text':'T でチャットを開いて選択  /function strata_trial:menu で再表示','color':'gray'})])

with zipfile.ZipFile(sys.argv[1],'w',zipfile.ZIP_DEFLATED) as z:
    write_save(z,'Strata-Reef-a6/','Strata | Reef (alpha 6)',-3798231996145433414,
               [('coast','岩礁',-5610,81,-1384,0,48),('chamber','試練の間上空',-3130,74,-327,124,57)])
    write_save(z,'Strata-Trial-42-a6/','Strata | Terrain Trial 42 (alpha 6)',42,sites)
    write_save(z,'Strata-Field-37-a6/','Strata | Field 37 (alpha 6)',1331092576155797310,field)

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
