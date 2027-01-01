"""Comprueba que las voces se oyen y se entienden: pasa por un reconocedor de voz lo que ha sonado en el juego.

    python3 escucha.py <grabacion.wav> <registro del cliente> <carpeta de whisper>
"""
import re, sys, unicodedata
import numpy as np, scipy.signal as ss, sherpa_onnx, soundfile as sf

x, fs = sf.read(sys.argv[1], always_2d=True)
x = x.mean(1)
loud = np.abs(x) > 0.004
print("ESCUCHA grabacion de", round(len(x) / fs), "s a", fs, "Hz; con sonido", round(loud.reshape(-1)[:len(x) // fs * fs].reshape(-1, fs).any(1).sum()), "s; pico", round(float(np.abs(x).max()), 3))
# Trozos separados por silencios
step = fs // 50
energy = np.array([np.abs(x[i:i + step]).max() for i in range(0, len(x) - step, step)]) > 0.006
parts, start, quiet = [], None, 0
for i, e in enumerate(energy):
    if e:
        start = i if start is None else start
        quiet = 0
    elif start is not None:
        quiet += 1
        if quiet > 16 or i - start > 50 * 25:
            if i - quiet - start > 12:
                parts.append((max(0, start - 5) * step, (i - quiet + 8) * step))
            start = None
m = sys.argv[3] + "/small-"
r = sherpa_onnx.OfflineRecognizer.from_whisper(encoder=m + "encoder.int8.onnx", decoder=m + "decoder.int8.onnx", tokens=m + "tokens.txt", language="es", num_threads=4)
plain = lambda t: re.sub(r"[^a-z ]", " ", "".join(c for c in unicodedata.normalize("NFD", t.lower()) if not unicodedata.combining(c))).split()
heard = []
for a, b in parts:
    y = ss.resample_poly(x[a:b], 16000, fs).astype(np.float32)
    y = y / max(1e-3, np.abs(y).max()) * 0.7
    s = r.create_stream()
    s.accept_waveform(16000, np.concatenate([np.zeros(3000, np.float32), y, np.zeros(6000, np.float32)]))
    r.decode_stream(s)
    heard.append(s.result.text.strip())
    print("ESCUCHA", round(a / fs, 1), "s:", heard[-1])
said = [l.split(": ", 3)[-1].strip() for l in open(sys.argv[2], encoding="utf-8", errors="replace") if " VOZ " in l]
words, all_heard = [w for t in said for w in plain(t) if len(w) > 3], set(w for t in heard for w in plain(t))
hit = sum(w in all_heard for w in words)
print("ESCUCHA palabras de mas de tres letras dichas", len(words), "y reconocidas", hit, f"({100 * hit / max(1, len(words)):.0f}%)")
