"""Synthesises every sound in the game. Run: python tools/make_audio.py (needs numpy, ffmpeg)."""
import re
import subprocess
from pathlib import Path

import numpy as np

SR = 44100
ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app/src/main/res/raw"
rng = np.random.default_rng(7)

# Harmonic amplitudes; summing sines keeps the chip waveforms free of aliasing.
SINE = {1: 1.0}
TRI = {k: 1 / k**2 for k in range(1, 12, 2)}
SQUARE = {k: 0.8 / k**1.25 for k in range(1, 14, 2)}
PULSE = {k: abs(np.sin(np.pi * k * 0.25)) / k**1.2 for k in range(1, 14)}
SAW = {k: 0.7 / k**1.3 for k in range(1, 16)}


def hz(midi):
    return 440 * 2 ** ((midi - 69) / 12)


def env(n, attack=0.003, decay=6.0, release=0.012):
    """Exponential decay over the note, with ramps so both ends are exactly silent."""
    e = np.exp(-decay * np.arange(n) / n)
    a, r = min(int(attack * SR), n // 2), min(int(release * SR), n // 2)
    e[:a] *= np.linspace(0, 1, a)
    e[n - r:] *= np.linspace(1, 0, r)
    return e


def tone(f0, dur, wave=TRI, f1=None, decay=6.0, attack=0.003, vib=0.0, release=0.012):
    """A note at f0 Hz, gliding exponentially to f1."""
    n = int(dur * SR)
    f = np.geomspace(f0, f1 or f0, n)
    if vib:
        f = f * (1 + vib * np.sin(2 * np.pi * 5.5 * np.arange(n) / SR))
    phase = 2 * np.pi * np.cumsum(f) / SR
    top = max(f0, f1 or f0)
    out = sum(a * np.sin(k * phase) for k, a in wave.items() if k * top < 14000)
    return out * env(n, attack, decay, release)


def noise(dur, cutoff, low=0, decay=6.0, attack=0.002):
    """Band-passed noise burst."""
    n = int(dur * SR)
    spec = np.fft.rfft(rng.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / SR)
    spec *= 1 / (1 + (f / cutoff) ** 4) * (f**2 / (f**2 + low**2 + 1e-9))
    x = np.fft.irfft(spec, n)
    return x / np.abs(x).max() * env(n, attack, decay)


def mix(*parts):
    """Parts are (start seconds, gain, samples)."""
    out = np.zeros(max(int(t * SR) + len(x) for t, _, x in parts))
    for t, g, x in parts:
        i = int(t * SR)
        out[i:i + len(x)] += g * x
    return out


def arp(notes, step, wave=PULSE, last=0.5):
    parts = []
    for i, m in enumerate(notes):
        d = last if i == len(notes) - 1 else step * 2.2
        parts += [(i * step, 1.0, tone(hz(m), d, wave, decay=4.5)),
                  (i * step + 0.07, 0.25, tone(hz(m + 12), d, SINE, decay=5))]
    return mix(*parts)


# name -> (peak level, samples). Constantly repeated sounds are the quietest.
SFX = {
    "SHOOT": (0.28, mix((0, 1, tone(620, 0.07, TRI, 300)), (0, 0.12, noise(0.03, 3000)))),
    "SWING": (0.35, mix((0, 1, noise(0.16, 1800, 400, 3, 0.04)), (0, 0.3, tone(300, 0.14, SINE, 130, attack=0.03)))),
    "ZAP": (0.40, mix((0, 1, tone(1300, 0.18, SQUARE, 160, vib=0.12)), (0, 0.6, noise(0.14, 5000, 900)))),
    "HIT": (0.25, mix((0, 1, tone(520, 0.05, TRI, 260)), (0, 0.35, noise(0.035, 2200)))),
    "KILL": (0.30, mix((0, 1, tone(700, 0.10, TRI, 170)), (0, 0.4, noise(0.08, 1600)))),
    "HURT": (0.60, mix((0, 1, tone(260, 0.24, SQUARE, 90, decay=4)), (0, 0.5, noise(0.12, 1500)))),
    "GEM": (0.28, mix((0, 1, tone(hz(81), 0.05, SINE)), (0.03, 0.9, tone(hz(88), 0.075, SINE)))),
    "COIN": (0.28, mix((0, 1, tone(hz(83), 0.045, TRI)), (0.035, 1, tone(hz(90), 0.08, TRI)))),
    "LEVEL": (0.60, arp([62, 66, 69, 74, 78, 81], 0.07)),
    "CHEST": (0.60, arp([57, 62, 64, 69, 74, 76, 81, 86], 0.085, last=0.7)),
    "EVOLVE": (0.65, mix((0, 1, arp([50, 57, 62, 65, 69, 74, 77, 81, 86], 0.08, SQUARE, 0.8)),
                         (0, 0.5, tone(hz(38), 1.4, SAW, hz(50), decay=1.5, attack=0.05)),
                         (0.64, 0.5, tone(hz(78), 0.85, TRI, vib=0.006, decay=3)))),
    "BOSS": (0.75, mix((0, 1, tone(hz(38), 1.7, SAW, hz(36), decay=2, attack=0.08, release=0.3)),
                       (0, 0.8, tone(hz(44), 1.7, SAW, hz(42), decay=2, attack=0.2, release=0.3)),
                       (0, 1, tone(90, 0.5, SINE, 35)), (0.55, 1, tone(90, 0.6, SINE, 32)),
                       (0, 0.3, noise(1.5, 500, decay=2, attack=0.3)))),
    "BOMB": (0.80, mix((0, 1, tone(150, 0.7, SINE, 32, decay=5)), (0, 0.9, noise(0.75, 900, decay=6)))),
    "HEAL": (0.45, mix(*[(i * 0.07, 1, tone(hz(m), 0.26, SINE, attack=0.01)) for i, m in enumerate([69, 73, 76])])),
    "CLICK": (0.35, tone(700, 0.045, TRI, 520)),
    "WIN": (0.65, mix((0, 1, arp([62, 62, 69, 74, 78, 81, 86], 0.11, PULSE, 0.75)),
                      *[(0.66, 0.5, tone(hz(m), 0.85, TRI, decay=3)) for m in (62, 66, 69)])),
    "LOSE": (0.60, mix(*[(i * 0.24, 1, tone(hz(m), 0.8 if i == 4 else 0.38, PULSE, decay=3, vib=0.004))
                         for i, m in enumerate([69, 65, 62, 58, 50])])),
}


class Loop:
    """A buffer whose note tails wrap round to the start, so it repeats without a seam."""

    def __init__(self, bpm, bars):
        self.beat = 60 / bpm
        self.buf = np.zeros(round(bars * 4 * self.beat * SR))

    def add(self, beat, x, gain):
        i = round(beat * self.beat * SR)
        for off in (0, len(self.buf)):  # second pass is the wrapped tail
            a, b = max(i - off, 0), min(i - off + len(x), len(self.buf))
            if b > a:
                self.buf[a:b] += gain * x[a - i + off:b - i + off]

    def echo(self, beats, gain):
        d = round(beats * self.beat * SR)
        self.buf += gain * np.roll(self.buf, d) + gain**2 * np.roll(self.buf, 2 * d)


MINOR, MAJOR = (0, 3, 7), (0, 4, 7)


def music_menu():
    pad, bell = Loop(64, 8), Loop(64, 8)
    s = pad.beat
    chords = [(50, MINOR), (46, MAJOR), (43, MINOR), (45, MAJOR), (50, MINOR), (53, MAJOR), (46, MAJOR), (45, MAJOR)]
    for bar, (root, kind) in enumerate(chords):
        for iv in kind:
            for cents in (0.997, 1.003):
                pad.add(bar * 4, tone(hz(root + iv) * cents, 4.6 * s, TRI, decay=0.8, attack=0.7, release=1.0), 0.12)
        pad.add(bar * 4, tone(hz(root - 12), 3.9 * s, SAW, decay=1.5, attack=0.05, release=0.3), 0.22)
        for i, deg in enumerate((0, 2, 1, 2)):
            bell.add(bar * 4 + i + 0.5, tone(hz(root + 24 + kind[deg]), 1.6 * s, SINE, decay=5), 0.09)
    # (beat, midi, beats)
    for b, m, d in [(0, 74, 3), (3, 72, 1), (4, 70, 3), (7, 69, 1), (8, 67, 2), (10, 70, 2), (12, 69, 4),
                    (16, 74, 2), (18, 77, 2), (20, 76, 1), (21, 72, 3), (24, 74, 2), (26, 70, 2), (28, 69, 2), (30, 73, 2)]:
        bell.add(b, tone(hz(m), d * 1.1 * s, TRI, decay=2.2, attack=0.03, vib=0.004, release=0.1), 0.2)
    bell.echo(0.75, 0.35)
    return pad.buf + bell.buf


def music_run():
    bars = 40  # A | A + lead | B | A + lead | B rising
    drums, synth, lead = Loop(140, bars), Loop(140, bars), Loop(140, bars)
    s = synth.beat
    a_ch = [(50, MINOR), (50, MINOR), (46, MAJOR), (48, MAJOR), (50, MINOR), (53, MAJOR), (43, MINOR), (45, MAJOR)]
    b_ch = [(46, MAJOR), (48, MAJOR), (50, MINOR), (50, MINOR), (46, MAJOR), (48, MAJOR), (45, MAJOR), (45, MAJOR)]
    a_lead = [(0, 74, 1.5), (1.5, 76, .5), (2, 77, 1), (3, 76, 1), (4, 74, 1), (5, 69, 2), (7, 72, 1),
              (8, 70, 1.5), (9.5, 72, .5), (10, 74, 2), (12, 76, 1.5), (13.5, 74, .5), (14, 72, 2),
              (16, 74, 1), (17, 77, 1), (18, 81, 2), (20, 79, 1), (21, 77, 1), (22, 72, 2),
              (24, 70, 1), (25, 74, 1), (26, 79, 1.5), (27.5, 77, .5), (28, 76, 2), (30, 73, 2)]
    b_lead = [(0, 77, 3), (3, 74, 1), (4, 76, 3), (7, 72, 1), (8, 81, 2), (10, 77, 1), (11, 76, 1), (12, 74, 4),
              (16, 74, 1), (17, 77, 1), (18, 82, 2), (20, 79, 1), (21, 76, 1), (22, 84, 2),
              (24, 81, 3), (27, 79, 1), (28, 76, 2), (30, 73, 2)]
    kick, snare = tone(150, 0.2, SINE, 42), mix((0, 1, noise(0.16, 6000, 700)), (0, 0.6, tone(210, 0.09, TRI, 140)))
    hat, crash = noise(0.045, 12000, 6000), noise(1.2, 9000, 3000, decay=5)
    for sec in range(5):
        is_b = sec in (2, 4)
        start = sec * 32
        drums.add(start, crash, 0.16)
        for bar, (root, kind) in enumerate(b_ch if is_b else a_ch):
            at = start + bar * 4
            for i in range(8):  # octave-jumping eighth-note bass
                low = root - 12 + (12 if i % 4 == 3 else 0)
                synth.add(at + i / 2, tone(hz(low), 0.48 * s, SAW, decay=2.5), 0.34)
            tones = [root + 12 + iv for iv in (*kind, 12)]
            order = (0, 1, 2, 3, 2, 1, 2, 3) if is_b else (0, 2, 1, 2, 3, 2, 1, 2)
            for i in range(16):
                synth.add(at + i / 4, tone(hz(tones[order[i % 8]]), 0.3 * s, PULSE, decay=4), 0.10 if i % 4 else 0.14)
            if is_b:
                for iv in kind:
                    synth.add(at, tone(hz(root + iv), 4 * s, TRI, decay=0.7, attack=0.04, release=0.08), 0.10)
            fill = bar == 7
            for b in (0, 1, 2, 3) if is_b else (0, 1.5, 2):
                drums.add(at + b, kick, 0.62)
            for b in (1, 3, 3.25, 3.5, 3.75) if fill else (1, 3):
                drums.add(at + b, snare, 0.30)
            for i in range(8):
                drums.add(at + i / 2, hat, 0.12 if i % 2 else 0.07)
        if sec:
            for b, m, d in b_lead if is_b else a_lead:
                lead.add(start + b, tone(hz(m), d * 0.95 * s, SQUARE, decay=1.6, attack=0.006, vib=0.004, release=0.03), 0.17)
                if sec == 4:  # last section adds a fifth-ish harmony an octave down
                    lead.add(start + b, tone(hz(m - 12), d * 0.95 * s, PULSE, decay=1.6, release=0.03), 0.09)
    lead.echo(0.75, 0.3)
    return drums.buf + synth.buf + lead.buf


def save(name, x, peak):
    x = x * (peak / np.abs(x).max())
    path = OUT / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", "4", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(path)],
                   input=x.astype("<f4").tobytes(), check=True)
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-"], capture_output=True, check=True)
    y = np.frombuffer(raw.stdout, "<f4")
    # ffmpeg's own decoder drops the last 128 samples; the file's final granule position is the real length.
    data = path.read_bytes()
    length = int.from_bytes(data[data.rfind(b"OggS") + 6:][:8], "little")
    assert length == len(x) and len(x) - len(y) <= 128, (name, len(x), length, len(y))
    assert np.abs(y).max() <= 10 ** (-1 / 20), (name, "too loud")
    return y


def main():
    names = re.search(r"enum class Sfx \{([^}]*)\}", (ROOT / "sim/src/main/kotlin/com/duskbrood/sim/Defs.kt").read_text("utf-8"))[1]
    assert {n.strip() for n in names.split(",") if n.strip()} == set(SFX), "SFX does not match the Sfx enum"
    OUT.mkdir(parents=True, exist_ok=True)
    for name, (peak, x) in SFX.items():
        y = save(f"sfx_{name.lower()}", x, peak)
        secs = len(x) / SR
        assert secs < (0.12 if name in ("SHOOT", "HIT", "KILL", "GEM", "COIN") else 2), (name, secs)
        assert max(abs(x[0]), abs(x[-1])) < 1e-6 and abs(y[0]) < 0.02, (name, "clicks")
        print(f"{name:7} {secs:.3f}s peak {np.abs(y).max():.2f}")
    for name, make, drive in (("music_menu", music_menu, 1.1), ("music_run", music_run, 2.0)):
        x = np.tanh(drive * make())
        y = save(name, x, 0.7)
        seam, typical = abs(x[0] - x[-1]) * 0.7 / np.abs(x).max(), np.quantile(np.abs(np.diff(y)), 0.99)
        assert seam <= typical, (name, "seam", seam, typical)
        print(f"{name} {len(x) / SR:.2f}s peak {np.abs(y).max():.2f} rms {y.std():.3f} seam {seam:.4f} (p99 step {typical:.4f})")


if __name__ == "__main__":
    main()
