"""Graba el banco de difonos de una voz: lo que dice un modelo libre de Piper, pasado a tono constante con WORLD.

    python3 banco.py <carpeta del modelo> <locutor o -> <nombre> <periodo en muestras> <carpeta de salida>

Salen <nombre>.ogg (todos los difonos seguidos) y <nombre>.json (donde esta cada uno). El mod los une al vuelo.
Necesita: pip install onnx onnxruntime numpy pyworld scipy soundfile, y ffmpeg.
"""
import glob, json, os, random, subprocess, sys
import numpy as np, onnx, onnxruntime as ort, pyworld as pw
from scipy.io import wavfile

FS, HOP = 22050, 256
LENTO = float(os.environ.get("LENTO", 1.35))  # quien habla deprisa se graba mas despacio (daniela, con 1.9)
# Simbolo propio -> simbolos del modelo
IPA = {**{c: c for c in "aeioupbtdkfsxmnlj w".replace(" ", "")}, "I": "ɪ", "U": "ʊ", "B": "β", "D": "ð", "g": "ɡ", "G": "ɣ", "T": "θ",
       "C": "tʃ", "Y": "ʝ", "N": "ɲ", "J": "ŋ", "r": "ɾ", "R": "r"}
VOWELS = "aeiou"
CONS = "pbBtdDkgGfTsxCYmnNJlrR"
CODAS = "pbBtdDkgGfTsxmnJlrC"
SONOR = set("aeiouIUjwmnNJlrRBDGYbdg")
STOPS = set("pbtdkgC")


def wanted(seed):
    """Cada difono con la palabra inventada en la que se graba: # y @ son consonante y vocal de relleno, y ' la silaba fuerte."""
    out = {}
    for v in VOWELS:
        for c in CONS:
            out[c + v] = f"#@{c}'{v}#@"
            out[v + c] = f"#'{v}{c}@#@"
        for w in VOWELS:
            out[v + w] = f"#{v}'{w}#@"
        for g in "jw":
            out[g + v] = f"#@#{g}'{v}#@"
            out[v + g] = f"#{v}{g}'@#@"
        for g in "IU":
            out[v + g] = f"#'{v}{g}#@"
            out[g + v] = f"#'@{g}{v}#@"
        out["_" + v] = f"_'{v}#@"
        out[v + "_"] = f"#@#'{v}_"
    for c in CONS:
        out["_" + c] = f"_{c}'@#@"
        for g in "jw":
            out[c + g] = f"#@{c}{g}'@#@"
        for g in "IU":
            out[g + c] = f"#'@{g}{c}@#@"
        if c in CODAS:
            out[c + "_"] = f"#@#'@{c}_"
            for d in CONS:
                if d not in "r" or c in "pbBtdDkgGf":
                    out[c + d] = f"#'@{c}{d}@#@" if not (d in "lr" and c in "pbBtdDkgGf") else f"#@{c}{d}'@#@"
    for g in "IU":
        out[g + "_"] = f"#@#'@{g}_"
        out["_" + ("j" if g == "I" else "w")] = f"_{'j' if g == 'I' else 'w'}'@#@"
        for h in "jw":
            out[g + h] = f"#'@{g}{h}@#@"
    for c, d in ("jw", "wj"):
        out[c + d] = f"#@{c}{d}'@#@"
    dice = random.Random(seed)
    words = {}
    for pair, shape in out.items():
        at = shape.replace("'", "").index(pair) - shape.startswith("_")
        full = "".join(dice.choice("ptksmnlfTB") if c == "#" else dice.choice("aeoaeoiu") if c == "@" else c for c in shape.strip("_"))
        before = "" if shape[0] == "_" else dice.choice(["D'ixo ", "k'ome ", "s'olu ", "l'eTe ", "n'uBa ", "p'iDa ", "f'esta "])
        after = "" if shape[-1] == "_" else dice.choice([" m'ia", " p'elo", " s'uma", " l'exos", " T'ena", " k'osta", " n'iDo"])
        words[pair] = (before, full, after, max(0, at))
    return words


class Piper:
    def __init__(self, folder, speaker):
        path = glob.glob(folder + "/*.onnx")[0]
        self.cfg = json.load(open(path + ".json"))
        model = onnx.load(path)
        ceil = [n.output[0] for n in model.graph.node if n.op_type == "Ceil"][0]
        model.graph.output.append(onnx.helper.make_tensor_value_info(ceil, onnx.TensorProto.FLOAT, None))
        self.net = ort.InferenceSession(model.SerializeToString(), providers=["CPUExecutionProvider"])
        self.sid = None if speaker == "-" else self.cfg["speaker_id_map"][speaker]
        self.seseo = self.cfg["espeak"]["voice"] == "es-419"

    def say(self, marked):
        """Audio y tramos [simbolo, inicio, fin] en muestras."""
        ids, owner, table = [1, 0], [-1, -1], self.cfg["phoneme_id_map"]
        for i, s in enumerate(marked):
            if s in "' ,.?":
                for p in {"'": "ˈ"}.get(s, s):
                    ids += table[p] + [0]
                    owner += [-1 if s != "'" else i + 1, -1 if s != "'" else i + 1]
                continue
            for p in ("s" if s == "T" and self.seseo else IPA[s]):
                ids += table[p] + [0]
                owner += [i, i]
        ids.append(2)
        owner.append(-1)
        feed = {"input": np.array([ids], np.int64), "input_lengths": np.array([len(ids)], np.int64),
                "scales": np.array([0.25, LENTO, 0.0], np.float32)}
        if self.sid is not None:
            feed["sid"] = np.array([self.sid], np.int64)
        audio, lengths = self.net.run(None, feed)[:2]
        ends = np.cumsum(lengths.reshape(-1)) * HOP
        spans, last = [], 0
        for i, e in enumerate(ends):
            o = owner[i]
            if spans and spans[-1][0] == o:
                spans[-1][2] = e
            else:
                spans.append([o, last, e])
            last = e
        return audio.reshape(-1).astype(np.float64), [[marked[o], a, b] for o, a, b in spans if o >= 0], spans


def analyse(x):
    """Tono, timbre y aire cada 5 ms, y lo que se compara para saber que sonido es cada instante."""
    f0, t = pw.harvest(x, FS, f0_floor=65, f0_ceil=420, frame_period=5)
    f0 = pw.stonemask(x, f0, t, FS)
    sp = pw.cheaptrick(x, f0, t, FS)
    level = np.log(sp.mean(1) + 1e-12)
    mel = pw.code_spectral_envelope(sp, FS, 20)
    mel = mel - mel.mean(1, keepdims=True)
    quiet = (level < level.max() - 9)[:, None]
    mel = np.where(quiet, 0, mel)
    still = np.concatenate([mel, np.maximum(level, level.max() - 11)[:, None] * 1.5, (f0 > 0)[:, None] * 2.0], 1)
    move = np.gradient(still, axis=0) * 2
    return f0, t, sp, np.concatenate([still, move], 1)


STATES = {**{c: 3 for c in IPA}, **{c: 2 for c in STOPS}, "r": 1, "_": 1, "j": 2, "w": 2, "I": 2, "U": 2}


def align(words):
    """Aprende a que suena cada sonido y los coloca con precision: las marcas del modelo solo sirven para empezar."""
    model = {}
    for w in words:
        seq, n = w["seq"], len(w["feat"])
        # El modelo marca cada sonido cuando ya esta acabando: su principio es el final del de verdad
        path, last = [], 0
        ends = [max(0, int(w["spans"][0][1] / FS * 200) - 4)] + [int(a / FS * 200) + 2 for _, a, _ in w["spans"][1:]]
        for c, e in zip(seq, ends[:1] + ends[1:] + [int(w["spans"][-1][1] / FS * 200) + 16, n]):
            e = min(n, max(last, e))
            k = STATES[c]
            path += [(c, min(k - 1, i * k // max(1, e - last))) for i in range(e - last)]
            last = e
        w["path"] = (path + [(seq[-1], 0)] * n)[:n]
    for turn in range(14):
        sums = {}
        for w in words:
            for f, s in zip(w["feat"], w["path"]):
                m = sums.setdefault(s, [0, 0.0, 0.0])
                m[0] += 1
                m[1] = m[1] + f
                m[2] = m[2] + f * f
        every = [sum(m[i] for m in sums.values()) for i in range(3)]
        spread = every[2] / every[0] - (every[1] / every[0]) ** 2
        for s, (n, one, two) in sums.items():
            mean = one / n
            var = np.maximum((two - n * mean ** 2 + 10 * spread * 0.3) / (n + 10), spread * 0.03)
            model[s] = (mean, 1 / var, -0.5 * np.log(var).sum())
        total = 0
        for w in words:
            chain = [(c, k) for c in w["seq"] for k in range(STATES[c])]
            score = np.stack([model[s][2] - 0.5 * ((w["feat"] - model[s][0]) ** 2 * model[s][1]).sum(1) if s in model else np.full(len(w["feat"]), -500.0) for s in chain])
            n, t = score.shape
            best, back = np.full(n, -1e12), np.zeros((t, n), bool)
            best[0] = score[0, 0]
            for i in range(1, t):
                come = np.concatenate([[-1e12], best[:-1]])
                back[i] = come > best
                best = np.where(back[i], come, best) + score[:, i]
            total += best[-1]
            j, path = n - 1, []
            for i in range(t - 1, -1, -1):
                path.append(j)
                if back[i, j]:
                    j -= 1
            w["states"] = path[::-1]
            w["path"] = [chain[j] for j in w["states"]]
        print("  ajuste", turn, round(total / sum(len(w["feat"]) for w in words), 3))


def steady(w, period):
    """La misma voz a tono constante, con un pulso exacto cada `period` muestras."""
    f0, x, t = w["f0"], w["audio"], w["t"]
    frames = np.arange(len(f0))
    sonor = np.array([s[0] in SONOR for s in w["path"]])
    good = np.where(f0 > 0)[0]
    if len(good):
        f0 = np.where((f0 == 0) & sonor, np.interp(frames, good, f0[good]), f0)
    sp, ap = pw.cheaptrick(x, f0, t, FS), pw.d4c(x, f0, t, FS)
    ap[f0 == 0] = 1 - 1e-6
    return pw.synthesize(np.full(len(f0), FS / period), sp, ap, FS, 5)


def main():
    folder, speaker, name, period, dest = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]), sys.argv[5]
    piper, units, words, lengths = Piper(folder, speaker), {}, [], {}
    def record(text, pair="", core="", skip=0, place=0):
        audio, spans, _ = piper.say(text + ".")
        audio = np.concatenate([audio, np.zeros(FS // 10)])
        f0, t, _, feat = analyse(audio)
        words.append({"pair": pair, "core": core.replace("'", ""), "skip": skip, "place": skip + place, "audio": audio, "spans": spans, "f0": f0, "t": t, "feat": feat,
                      "seq": "_" + "".join(s[0] for s in spans) + "_"})

    for seed in (7, 8):
        for pair, (before, core, after, place) in wanted(seed).items():
            record(before + core + after, pair, core, len(before.strip().replace("'", "")) + 1, place)
    # Frases de verdad: no se recortan, pero ensenian a distinguir bien los sonidos
    for line in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "frases.txt"), encoding="utf-8"):
        record(line.strip().replace(",", ""))
    align(words)
    tick, choices = FS / 200, {}
    for w in words:
        if not w["pair"]:
            continue
        pair, y, skip = w["pair"], steady(w, period), w["skip"]
        # Primer y ultimo instante de cada sonido, y el hueco mudo de los golpes
        owner = [i for i, c in enumerate(w["seq"]) for _ in range(STATES[c])]
        state = [j for c in w["seq"] for j in range(STATES[c])]
        where = np.array([owner[j] for j in w["states"]])
        inner = np.array([state[j] for j in w["states"]])
        edge = [(int(np.argmax(where == i)) * tick, (len(where) - int(np.argmax(where[::-1] == i))) * tick) for i in range(len(w["seq"]))]
        centre = []
        for i, c in enumerate(w["seq"]):
            a, b = edge[i]
            if c in STOPS:
                first = np.where((where == i) & (inner == 0))[0]
                centre.append((first[0] + len(first) * 0.5) * tick)
            else:
                centre.append((a + b) / 2)
        for i in range(skip, skip + len(w["core"])):
            lengths.setdefault(w["seq"][i], []).append(edge[i][1] - edge[i][0])
        if pair[0] == "_":
            i = 1
            x0, mid, x1 = max(0, edge[1][0] - FS * 0.03), edge[1][0], centre[1]
        elif pair[1] == "_":
            i = len(w["seq"]) - 2
            x0, mid, x1 = centre[i], edge[i][1], min(len(y), edge[i][1] + FS * 0.03)
        else:
            i = w["place"]
            x0, mid, x1 = centre[i], edge[i][1], centre[i + 1]
        choices.setdefault(pair, []).append([y, x0, mid, x1, i, edge])
    usual = {s: float(np.median(v)) for s, v in lengths.items()}
    for pair, takes in choices.items():
        # De las dos tomas, la que tiene las duraciones mas normales
        odd = lambda k: sum(abs(np.log(max(1, k[5][k[4] + j][1] - k[5][k[4] + j][0]) / usual.get(c, 1))) for j, c in enumerate(pair if pair[0] != "_" else pair[1:]) if c != "_")
        units[pair] = min(takes, key=odd)[:4]
    # Donde cae el pulso dentro de cada periodo: se mira la energia plegada en las vocales
    fold = np.zeros(period)
    for pair, (y, x0, _, x1) in units.items():
        if pair[0] in VOWELS and pair[1] in VOWELS:
            part = y[:len(y) // period * period].reshape(-1, period)[int(x0) // period:int(x1) // period]
            fold += (part ** 2).sum(0)
    smooth = np.real(np.fft.ifft(np.fft.fft(fold) * np.fft.fft(np.hanning(period // 4), period)))
    phase = int((np.argmax(smooth) - period // 8) % period)
    print(name, "pulso en", phase, "de", period)
    # Recorte en periodos enteros e igualado de volumen en los empalmes
    cut, level = {}, {}
    rms = lambda v: float(np.sqrt(np.mean(v ** 2) + 1e-12))
    for pair, (y, x0, mid, x1) in units.items():
        k0, k1 = int(round((x0 - phase) / period)), int(round((x1 - phase) / period))
        k1 = max(k1, k0 + 2)
        a = phase + (k0 - 1) * period
        seg = np.zeros((k1 - k0 + 3) * period)
        lo, hi = max(0, a), min(len(y), a + len(seg))
        seg[lo - a:hi - a] = y[lo:hi]
        cut[pair] = [seg, min(k1 - k0, max(0, (mid - phase) / period - k0)), k1 - k0]
        level.setdefault(pair[0], []).append(rms(seg[:3 * period]))
        level.setdefault(pair[1], []).append(rms(seg[-3 * period:]))
    target = {p: float(np.median(v)) for p, v in level.items()}
    pieces, index, at = [], {}, 0
    for pair, (seg, mid, k) in cut.items():
        g0 = np.clip(target[pair[0]] / rms(seg[:3 * period]), 0.4, 2.5) if pair[0] not in "_" + "".join(STOPS) else 1
        g1 = np.clip(target[pair[1]] / rms(seg[-3 * period:]), 0.4, 2.5) if pair[1] not in "_" + "".join(STOPS) else 1
        seg = seg * np.linspace(g0, g1, len(seg))
        pieces.append(seg)
        # Periodo en el que empieza, periodos que dura y donde cambia de un sonido al otro
        index[pair] = [at + 1, k, round(float(mid), 2)]
        at += len(seg) // period
    bank = np.concatenate(pieces)
    bank *= 0.89 / np.abs(bank).max()
    os.makedirs(dest, exist_ok=True)
    wavfile.write(f"/tmp/{name}.wav", FS, (bank * 32767).astype(np.int16))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f"/tmp/{name}.wav", "-c:a", "libvorbis", "-q:a", "6", f"{dest}/{name}.ogg"], check=True)
    dur = {s: round(float(np.median(v)) / FS * 1000 / LENTO) for s, v in lengths.items()}
    json.dump({"muestras": FS, "periodo": period, "duraciones": dur, "difonos": index}, open(f"{dest}/{name}.json", "w"), separators=(",", ":"))
    print(name, len(index), "difonos,", round(len(bank) / FS), "s,", os.path.getsize(f"{dest}/{name}.ogg") // 1024, "KB", dur)


main()
