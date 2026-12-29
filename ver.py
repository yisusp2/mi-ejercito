import io, json, urllib.parse, urllib.request, zipfile, re, collections
def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "yisusp2/mi-ejercito CI"}))
query = urllib.parse.urlencode({"loaders": '["forge"]', "game_versions": '["1.20.1"]'})
pending, seen = ["framework"], set()
while pending:
    project = pending.pop(0)
    try:
        info = json.load(get("https://api.modrinth.com/v2/project/" + project))
    except Exception as e:
        print("FALTA", project, e); continue
    if info["id"] in seen: continue
    seen.add(info["id"])
    version = json.load(get(f"https://api.modrinth.com/v2/project/{info['id']}/version?{query}"))[0]
    file = next((f for f in version["files"] if f["primary"]), version["files"][0])
    print("MOD", info["slug"], file["filename"], "licencia", info["license"]["id"])
    pending += [d["project_id"] for d in version["dependencies"] if d["dependency_type"] == "required" and d["project_id"]]
    z = zipfile.ZipFile(io.BytesIO(get(file["url"]).read()))
    states = {}
    for n in z.namelist():
        m = re.match(r"assets/([^/]+)/blockstates/(.+)\.json$", n)
        if not m: continue
        data = json.loads(z.read(n))
        props = collections.defaultdict(set)
        keys = list(data.get("variants", {}))
        for part in data.get("multipart", []):
            when = part.get("when", {})
            for w in when.get("OR", when.get("AND", [when])):
                keys.append(",".join(f"{k}={v}" for k, v in w.items()))
        for key in keys:
            for kv in key.split(","):
                if "=" in kv:
                    k, v = kv.split("=", 1)
                    props[k].update(str(v).split("|"))
        states[m.group(1) + ":" + m.group(2)] = " ".join(f"{k}={'/'.join(sorted(v))}" for k, v in sorted(props.items()))
    # Se agrupan las variantes de color o madera para que el listado sea corto
    groups = collections.defaultdict(list)
    for block, p in sorted(states.items()):
        groups[p].append(block)
    for p, blocks in groups.items():
        print("GRUPO", p or "(sin propiedades)")
        print("  ", " ".join(b.split(":")[1] for b in blocks), "| ns", blocks[0].split(":")[0])

extra = "https://cursemaven.com/curse/maven/refurbished-furniture-897116/7110922/refurbished-furniture-897116-7110922.jar"
data_bytes = get(extra).read()
z = zipfile.ZipFile(io.BytesIO(data_bytes))
print("MOD refurbished", len(data_bytes), [l for l in z.read("META-INF/mods.toml").decode().splitlines() if "modId" in l or "version" in l.lower()][:14])
states = {}
for n in z.namelist():
    m = re.match(r"assets/([^/]+)/blockstates/(.+)\.json$", n)
    if not m: continue
    data = json.loads(z.read(n))
    props = collections.defaultdict(set)
    keys = list(data.get("variants", {}))
    for part in data.get("multipart", []):
        when = part.get("when", {})
        for w in when.get("OR", when.get("AND", [when])):
            keys.append(",".join(f"{k}={v}" for k, v in w.items()))
    for key in keys:
        for kv in key.split(","):
            if "=" in kv:
                k, v = kv.split("=", 1)
                props[k].update(str(v).split("|"))
    states[m.group(1) + ":" + m.group(2)] = " ".join(f"{k}={'/'.join(sorted(v))}" for k, v in sorted(props.items()))
groups = collections.defaultdict(list)
for block, p in sorted(states.items()):
    groups[p].append(block)
for p, blocks in groups.items():
    print("GRUPO", p or "(sin propiedades)")
    print("  ", " ".join(b.split(":")[1] for b in blocks), "| ns", blocks[0].split(":")[0])
