# 임시 효과음 만들기: python3 tools/gen_sounds.py assets/sounds
# 같은 이름의 wav/ogg/mp3 로 바꿔 넣으면 그 소리가 나온다 (Sfx.java 참고).
import math, random, struct, wave, sys
SR = 22050
random.seed(7)
def write(name, samples):
    peak = max(1e-6, max(abs(x) for x in samples))
    k = 0.8 / peak
    with wave.open(f"{sys.argv[1]}/{name}.wav", "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x * k)) * 32767)) for x in samples))
def env(t, dur, a=0.005, r=None):
    r = r if r is not None else dur * 0.6
    if t < a: return t / a
    if t > dur - r: return max(0, (dur - t) / r)
    return 1
def tone(freqs, dur, kind="sine", glide=0, a=0.005, r=None, noise=0):
    out = []
    n = int(SR * dur)
    ph = [0.0] * len(freqs)
    for i in range(n):
        t = i / SR; v = 0
        for j, f in enumerate(freqs):
            ff = f * (1 + glide * t / dur)
            ph[j] += 2 * math.pi * ff / SR
            s = math.sin(ph[j])
            if kind == "square": s = 1 if s > 0 else -1
            if kind == "tri": s = 2 / math.pi * math.asin(math.sin(ph[j]))
            v += s / len(freqs)
        if noise: v = v * (1 - noise) + (random.random() * 2 - 1) * noise
        out.append(v * env(t, dur, a, r))
    return out
def seq(*parts):
    o = []
    for p in parts: o += p
    return o
def silence(d): return [0.0] * int(SR * d)
write("click", tone([900], 0.05, a=0.001, r=0.04))
write("explore", tone([520, 780], 0.18, kind="tri", glide=0.3, r=0.15))
write("build", seq(tone([140], 0.09, kind="square", r=0.07), tone([110], 0.12, kind="square", r=0.1)))
write("ravage", tone([90, 97], 0.45, kind="square", noise=0.45, glide=-0.4, r=0.35))
write("blight", tone([65, 69, 98], 0.7, glide=-0.2, r=0.5, noise=0.15))
write("destroy", seq(tone([660], 0.06, kind="tri"), tone([990], 0.12, kind="tri", r=0.1)))
write("fear", tone([440, 466], 0.5, glide=0.05, a=0.08, r=0.35))
write("terror", tone([110, 165, 220], 1.1, a=0.01, r=0.95))
write("presence", seq(tone([784], 0.08, kind="tri"), tone([1175], 0.18, kind="tri", r=0.15)))
write("move", tone([200], 0.25, noise=0.8, glide=2.0, a=0.05, r=0.15))
write("prevent", seq(tone([523], 0.08), tone([659], 0.08), tone([784], 0.16, r=0.12)))
write("warn", seq(tone([880], 0.12, kind="square", r=0.03), silence(0.06), tone([880], 0.12, kind="square", r=0.03)))
write("win", seq(*[tone([f, f * 2], 0.14, kind="tri", r=0.08) for f in (523, 659, 784)], tone([1047, 1319], 0.6, kind="tri", r=0.45)))
write("lose", seq(*[tone([f], 0.22, kind="tri", r=0.15) for f in (392, 349, 311)], tone([262, 196], 0.8, r=0.6)))
write("card_play", seq(tone([300], 0.10, noise=0.85, glide=1.5, a=0.03, r=0.05), tone([150], 0.09, kind="tri", noise=0.2, glide=-0.4, a=0.001, r=0.08)))
write("card_use", tone([420, 630], 0.32, kind="tri", glide=0.9, noise=0.35, a=0.04, r=0.2))
write("hit", tone([190], 0.12, kind="square", noise=0.4, glide=-0.5, a=0.001, r=0.1))
