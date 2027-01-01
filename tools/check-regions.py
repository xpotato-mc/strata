"""Validate data paths for optional regions and passive village blocks."""
from pathlib import Path
import json
from struct import unpack
import sys
from zipfile import ZipFile

base = Path(__file__).resolve().parents[1] / "src/main/resources"
jar = ZipFile(sys.argv[1]) if len(sys.argv) > 1 else None

def read(path):
    return jar.read(path) if jar else (base/path).read_bytes()

def data(path):
    return json.loads(read(path+".json"))

def texture(path):
    assert unpack(">II",read("assets/strata/textures/"+path+".png")[16:24]) == (16,16)

assets = "assets/strata/"
prefix = "data/strata/"
langs = [data(assets+"lang/"+lang) for lang in ("en_us","ja_jp")]
source = data(prefix+"worldgen/world_preset/continents")["dimensions"]["minecraft:overworld"]["generator"]
assert source["layout"] == 45
expected = data(prefix+"worldgen/world_preset/continents")
generator = expected["dimensions"]["minecraft:overworld"]["generator"]
del generator["layout"]
generator["type"] = "strata:watershed_continents"
assert data(prefix+"worldgen/world_preset/watershed_continents") == expected
expected["dimensions"]["minecraft:overworld"]["type"]="strata:tall"
generator["type"]="strata:tall_watershed"
assert data(prefix+"worldgen/world_preset/tall_watershed")==expected
tall=data(prefix+"dimension_type/tall")
assert (tall["min_y"],tall["height"],tall["logical_height"])==(-1024,2048,2048)
normal = data("data/minecraft/tags/worldgen/world_preset/normal")
assert not normal.get("replace",False)
for name in ("continents","watershed_continents","tall_watershed","river_lab_v17"):
    assert normal["values"]==["strata:tall_watershed"]
    assert all(lang["generator.strata."+name] for lang in langs)
caves = source["biome_source"]["caves"]
assert set(caves)=={"limestone","crystal","lake","volcanic","fungal"}
assert set(caves.values())==set(data("data/c/tags/worldgen/biome/is_underground")["values"])
assert set(caves.values())<=set(data("data/minecraft/tags/worldgen/biome/is_overworld")["values"])
for key in caves.values():
    name=key.split(":")[1]
    biome=data(prefix+"worldgen/biome/"+name)
    assert len(biome["features"])==11 and "minecraft:ore_iron_middle" in biome["features"][6]
    assert all(lang["biome.strata."+name] for lang in langs)
for key in source["biome_source"]["regions"].values():
    name = key.split(":")[1]
    assert len(data(prefix+"worldgen/biome/"+name)["features"]) == 11
    assert all(lang["biome.strata."+name] for lang in langs)
for rock in ("skarn","bedded_limestone","volcanic_breccia"):
    texture("block/"+rock)
    assert "strata:"+rock in data("data/minecraft/tags/block/stone_ore_replaceables")["values"]
    assert data(prefix+"loot_table/blocks/"+rock)["pools"][0]["entries"][0]["name"]=="strata:"+rock
    assert all(lang["block.strata."+rock] for lang in langs)
texture("block/spring_sinter")
assert "strata:spring_sinter" in data("data/minecraft/tags/block/mineable/pickaxe")["values"]
assert "strata:spring_sinter" not in data("data/minecraft/tags/block/stone_ore_replaceables")["values"]
assert data(prefix+"loot_table/blocks/spring_sinter")["pools"][0]["entries"][0]["name"]=="strata:spring_sinter"
assert data(assets+"blockstates/spring_sinter")["variants"][""]["model"]=="strata:block/spring_sinter"
assert data(assets+"models/item/spring_sinter")["parent"]=="strata:block/spring_sinter"
assert data(assets+"models/block/spring_sinter")["textures"]["all"]=="strata:block/spring_sinter"
assert all(lang["block.strata.spring_sinter"] for lang in langs)
for site in ("village_taiga","trail_ruins","mineshaft"):
    tag=data("data/minecraft/tags/worldgen/biome/has_structure/"+site)
    assert tag == {"replace":False,"values":["strata:montane_forest"]}
for animal in ("fiddler_crab","mudskipper","red_squirrel","hedgehog", "field_grasshopper", "tree_frog", "marsh_cricket", "rock_ptarmigan", "alpine_grasshopper", "stoat", "lemming", "fennec", "desert_locust", "cave_salamander", "cave_cricket","wild_boar","raccoon_dog","large_japanese_field_mouse","rhinoceros_beetle","sawtooth_stag_beetle","sika_deer","japanese_serow","sea_urchin","vent_crab","great_spotted_woodpecker","japanese_tit","ural_owl","brown_dipper","black_tailed_gull","mallard","red_crowned_crane","common_kingfisher","grey_heron","eurasian_otter","dragonfly","firefly"):
    texture("entity/"+animal)
    assert data(prefix+"neoforge/biome_modifier/"+animal)["spawners"][0]["type"] == "strata:"+animal
    assert data(assets+"models/item/"+animal+"_spawn_egg")
    assert all(lang["entity.strata."+animal] and lang["item.strata."+animal+"_spawn_egg"] for lang in langs)
for name in ("reed","sea_aster","glasswort","sea_lavender"):
    texture("block/"+name)
    assert data(assets+"models/block/"+name)["textures"]["cross"] == "strata:block/"+name
families = [key[len("block.strata."):-len("_sapling")] for key in langs[0]
            if key.startswith("block.strata.") and key.endswith("_sapling")]
assert len(families)==14
for tree in families:
    for part in ("stairs","slab","fence","fence_gate","door","trapdoor","stripped","wood","stripped_wood","button","pressure_plate","mosaic","mosaic_stairs","mosaic_slab"):
        name="stripped_"+tree+("_log" if part=="stripped" else "_wood") if part.startswith("stripped") else tree+"_"+part
        assert all(lang["block.strata."+name] for lang in langs)
        assert data(assets+"models/item/"+name)
        assert data(prefix+"loot_table/blocks/"+name)["pools"][0]["entries"][0]["name"]=="strata:"+name
        state=data(assets+"blockstates/"+name)
        counts={"button":24,"pressure_plate":2,"mosaic":1,"mosaic_slab":3,"mosaic_stairs":40,"wood":3,"stripped_wood":3}
        if part in counts:
            assert len(state["variants"])==counts[part]
        models=state["variants"].values() if "variants" in state else [v["apply"] for v in state["multipart"]]
        for model in models:
            assert data(assets+"models/"+model["model"].split(":")[1])
        recipe=data(prefix+"recipe/"+name+("_planks" if part=="stripped" else ""))
        assert recipe["result"]["id"]=="strata:"+(tree+"_planks" if part=="stripped" else name)
    for suffix in ("door_top","door_bottom","trapdoor","mosaic"):
        texture("block/"+tree+"_"+suffix)
    texture("item/"+tree+"_door")
    texture("block/stripped_"+tree+"_log")
for name in ("millstone","wooden_gear","wind_sail","mill_wheel","net_rack"):
    recipe = data(prefix+"recipe/"+name)
    assert recipe["result"]["id"] == "strata:"+name
    assert all(list(x.values())[0].startswith("minecraft:") for x in recipe["key"].values())
    assert all(lang["block.strata."+name] for lang in langs)
    assert len(data(assets+"blockstates/"+name)["variants"]) == 4
    model = data(assets+"models/block/"+name)
    for part in model["elements"]:
        assert all(0<=x<y<=16 for x,y in zip(part["from"],part["to"]))
        assert all(f["texture"][1:] in model["textures"] for f in part["faces"].values())
    assert data(prefix+"loot_table/blocks/"+name)["pools"][0]["entries"][0]["name"] == "strata:"+name
if jar:
    for cls in ("Region","Wildlife","WildlifeRenderer","Fittings","Hamlet","Underground"):
        assert "dev/xpotato/mc/strata/"+cls+".class" in jar.namelist()
    assert not any(n.endswith("Tests.class") for n in jar.namelist())

for tree in families:
    for part in ("bookshelf","lattice","beam","pillar","panel","sign","hanging_sign"):
        name=tree+"_"+part
        key="strata:"+name
        assert data(prefix+"recipe/"+name)["result"]["id"]==key
        assert data(prefix+"loot_table/blocks/"+name)["pools"]
        assert all(lang["block.strata."+name] for lang in langs)
        assert data(assets+"models/item/"+name)
        state=data(assets+"blockstates/"+name)
        if part.endswith("sign"):
            if part=="hanging_sign":
                texture("gui/hanging_signs/"+tree)
                stripped="stripped_"+tree+"_log"
                assert data(assets+"models/item/"+stripped)
                assert data(prefix+"recipe/"+name)["key"]["W"]=={"item":"strata:"+stripped}
            texture("item/"+name)
            path=("hanging/" if part=="hanging_sign" else "")+tree
            assert unpack(">II",read(assets+"textures/entity/signs/"+path+".png")[16:24])==(64,32)
            assert data(assets+"blockstates/"+tree+"_wall_"+part)==state
            assert key in data("data/minecraft/tags/item/"+part+"s")["values"]
        elif part=="lattice":
            assert len(state["multipart"])==5
            assert data(assets+"models/block/"+name+"_arm")["elements"]
        else:
            texture("block/"+name)
            assert len(state["variants"])==(1 if part=="bookshelf" else 3)
# Keep tag coverage, recipes and render states in sync with the four registered stone families.
for raw in ("bedded_limestone","volcanic_breccia","skarn","spring_sinter"):
    polished="polished_"+raw
    shapes={polished:1,raw+"_bricks":1,"chiseled_"+raw:1,raw+"_pillar":3}
    for stem in (raw,polished,raw+"_brick"):
        shapes.update({stem+"_stairs":40,stem+"_slab":3,stem+"_wall":9})
    for name,size in shapes.items():
        item="strata:"+name
        assert all(lang["block.strata."+name] for lang in langs)
        assert item in data("data/minecraft/tags/block/mineable/pickaxe")["values"]
        for tag in ("base_stone_overworld","stone_ore_replaceables"):
            assert item not in data("data/minecraft/tags/block/"+tag)["values"]
        state=data(assets+"blockstates/"+name)
        models=list(state["variants"].values()) if "variants" in state else [v["apply"] for v in state["multipart"]]
        assert len(models)==size
        models.append({"model":data(assets+"models/item/"+name)["parent"]})
        for model in models:
            m=data(assets+"models/"+model["model"].split(":")[1])
            for tex in m["textures"].values():
                texture(tex.split(":")[1])
        craft=data(prefix+"recipe/"+name)
        cut=data(prefix+"recipe/"+name+"_from_stonecutting")
        assert craft["result"]["id"]==item
        assert cut["ingredient"]=={"item":"strata:"+raw}
        assert cut["result"]=={"id":item,"count":2 if name.endswith("_slab") else 1}
        loot=data(prefix+"loot_table/blocks/"+name)["pools"][0]["entries"][0]
        assert loot["name"]==item
        if name.endswith("_slab"):
            assert loot["functions"][0]["count"]==2
        if size<=3 and not name.endswith("_slab"):
            texture("block/"+name)
for animal in ("lanternfish","pacific_viperfish","grenadier","blue_shark","red_stingray","moon_jelly","hawksbill","ayu","japanese_eel","flathead_mullet","yellowfin_goby","brackish_clam","japanese_sardine"):
    texture("entity/"+animal)
    texture("item/"+animal+"_bucket")
    for lang in langs:
        for key in ("entity.strata."+animal,"item.strata."+animal+"_bucket","item.strata."+animal+"_spawn_egg"):
            assert lang[key],key
if jar:
    jar.close()
print("Strata region, carpentry and masonry resources OK")
