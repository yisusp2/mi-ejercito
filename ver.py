import io, json, urllib.request, zipfile, re
def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "yisusp2/mi-ejercito CI"})).read()
import urllib.parse
def modrinth(slug):
    q = urllib.parse.urlencode({"loaders": '["forge"]', "game_versions": '["1.20.1"]'})
    v = json.loads(get(f"https://api.modrinth.com/v2/project/{slug}/version?{q}"))[0]
    return next((f for f in v["files"] if f["primary"]), v["files"][0])["url"]
jars = {
 "refurbished_furniture": "https://cursemaven.com/curse/maven/refurbished-furniture-897116/7110922/refurbished-furniture-897116-7110922.jar",
 "mcwwindows": modrinth("macaws-windows"), "mcwfences": modrinth("macaws-fences-and-walls"), "mcwlights": modrinth("macaws-lights-and-lamps")}
wanted = """refurbished_furniture:oak_chair oak_table oak_desk oak_drawer oak_kitchen_cabinetry oak_kitchen_drawer oak_kitchen_sink oak_storage_cabinet light_fridge light_stove oak_toilet oak_bath red_sofa red_stool oak_crate oak_cutting_board oak_storage_jar television frying_pan plate
mcwwindows:oak_shutter oak_window2 oak_window oak_pane_window stone_brick_gothic stone_brick_arrow_slit oak_plank_parapet red_curtain oak_blinds
mcwfences:oak_hedge oak_picket_fence gothic_metal_fence modern_stone_brick_wall railing_stone_brick_wall
mcwlights:tavern_lantern wall_lantern tavern_wall_lantern golden_chandelier iron_small_chandelier golden_candle_holder iron_wall_candle_holder classic_street_lamp double_street_lamp white_lamp oak_tiki_torch white_ceiling_light"""
def load(z, ref):
    ns, path = ref.split(":") if ":" in ref else ("minecraft", ref)
    try: return json.loads(z.read(f"assets/{ns}/models/{path}.json"))
    except KeyError: return None
def bounds(z, ref, depth=0):
    m = load(z, ref)
    if m is None or depth > 6: return ["?" + ref]
    if "elements" in m:
        return [f"{[int(v) for v in e['from']]}-{[int(v) for v in e['to']]}" for e in m["elements"]][:14]
    if m.get("loader"): return ["loader " + m["loader"] + " " + json.dumps({k: v for k, v in m.items() if k not in ("textures", "display")})[:200]]
    return bounds(z, m["parent"], depth + 1) if "parent" in m else ["?"]
opened = {k: zipfile.ZipFile(io.BytesIO(get(v))) for k, v in jars.items()}
for line in wanted.split("\n"):
    ns, names = line.split(":")
    z = opened[ns]
    for name in names.split():
        try: data = json.loads(z.read(f"assets/{ns}/blockstates/{name}.json"))
        except KeyError: print("NO", ns, name); continue
        if "variants" in data:
            items = [(k, v) for k, v in data["variants"].items()]
            pick = [(k, v) for k, v in items if ("facing=north" in k or "facing" not in k) and not re.search("open=true|lit=true|powered=true|hinge=right|left=false,open=false,right=true", k)][:4]
        else:
            pick = [(json.dumps(p.get("when", {})), p["apply"]) for p in data["multipart"]][:5]
        for k, v in pick:
            v = v[0] if isinstance(v, list) else v
            print("B", ns, name, "|", k, "| y", v.get("y", 0), "|", v["model"].split("/")[-1], "|", " ".join(bounds(z, v["model"])))
