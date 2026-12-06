#!/usr/bin/env python3
"""
Synthesises the alarm tracks bundled with Fajr Alarm.

Every sound is generated from scratch by this script (sine/FM/Karplus-Strong
synthesis, no samples), so all tracks are released under CC0 1.0 (public domain).
Re-run to regenerate or tweak:   python3 tools/make_sounds.py
Needs: numpy, scipy, ffmpeg (libvorbis).  Output: app/src/main/res/raw/snd_*.ogg
"""
import os
import subprocess
import tempfile

import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, lfilter

SR = 44100
rng = np.random.default_rng(7)
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


# ---------------------------------------------------------------- helpers
def T(d):
    return np.arange(int(SR * d)) / SR


def midi(n):
    return 440.0 * 2 ** ((n - 69) / 12)


def mix(buf, sig, start, gain=1.0):
    i = int(start * SR)
    if i >= len(buf):
        return
    n = min(len(sig), len(buf) - i)
    buf[i:i + n] += gain * sig[:n]


def bell(f, dur=3.0, partials=((1, 1.0), (2.76, .5), (5.4, .25), (8.93, .12)), tau=1.2):
    t = T(dur)
    s = np.zeros_like(t)
    for k, (r, a) in enumerate(partials):
        s += a * np.sin(2 * np.pi * f * r * t) * np.exp(-t / (tau / (1 + 0.6 * k)))
    return s * np.minimum(1, t / 0.003)


def fm(f, dur=2.5, ratio=3.5, idx=2.5, tau=0.9):
    t = T(dur)
    mod = idx * np.exp(-t / 0.35) * np.sin(2 * np.pi * f * ratio * t)
    return np.sin(2 * np.pi * f * t + mod) * np.exp(-t / tau) * np.minimum(1, t / 0.004)


def pad(freqs, dur, attack=1.0, release=1.0):
    t = T(dur)
    s = np.zeros_like(t)
    for f in freqs:
        for h, amp in ((1, 1), (2, .4), (3, .2), (4, .1)):
            for det in (-0.6, 0.6):
                s += amp * np.sin(2 * np.pi * (f * h + det * h * 0.3) * t + rng.uniform(0, 6.28))
    env = np.minimum(1, t / attack) * np.minimum(1, (dur - t) / release)
    return s * env / (len(freqs) * 6)


def chirp(f0, f1, dur, curve=1.0):
    t = T(dur)
    x = t / dur
    f = f0 + (f1 - f0) * x ** curve
    ph = 2 * np.pi * np.cumsum(f) / SR
    return (np.sin(ph) + 0.25 * np.sin(2 * ph)) * np.sin(np.pi * x) ** 2


def pluck(f, dur, decay=0.997):
    """Karplus-Strong plucked string."""
    n = int(SR * dur)
    N = int(SR / f)
    buf = rng.uniform(-1, 1, N)
    buf = (buf + np.roll(buf, 1)) / 2  # soften the attack
    out = np.empty(n)
    for i in range(n):
        j = i % N
        out[i] = buf[j]
        buf[j] = decay * 0.5 * (buf[j] + buf[(j + 1) % N])
    return out


def flute(f, dur, vib=0.004):
    t = T(dur)
    vibr = 1 + vib * np.sin(2 * np.pi * 5.2 * t) * np.minimum(1, t / 0.4)
    ph = 2 * np.pi * np.cumsum(f * vibr) / SR
    s = np.sin(ph) + 0.28 * np.sin(2 * ph) + 0.1 * np.sin(3 * ph)
    b, a = butter(2, [1200 / (SR / 2), 3500 / (SR / 2)], "band")
    s = s + 0.05 * lfilter(b, a, rng.standard_normal(len(t)))
    return s * np.minimum(1, t / 0.07) * np.minimum(1, (dur - t) / 0.15)


def beep(f, dur, harm=0.3):
    t = T(dur)
    s = np.sin(2 * np.pi * f * t) + harm * np.sin(2 * np.pi * 2 * f * t)
    return s * np.minimum(1, t / 0.008) * np.minimum(1, (dur - t) / 0.01)


def finish(name, x):
    x = x - x.mean()
    f_in, f_out = int(0.003 * SR), int(0.5 * SR)
    x[:f_in] *= np.linspace(0, 1, f_in)
    x[-f_out:] *= np.cos(np.linspace(0, np.pi / 2, f_out)) ** 2
    x *= 0.16 / np.sqrt(np.mean(x ** 2) + 1e-12)  # equal loudness across tracks
    pk = np.abs(x).max()
    if pk > 0.95:
        x *= 0.95 / pk
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as d:
        wav = os.path.join(d, "t.wav")
        wavfile.write(wav, SR, (x * 32767).astype(np.int16))
        dst = os.path.join(OUT, f"snd_{name}.ogg")
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav,
                        "-c:a", "libvorbis", "-q:a", "3", "-ac", "1", dst], check=True)
    print(f"{name:14s} {len(x) / SR:5.1f}s  {os.path.getsize(dst) // 1024:4d} KB")


# ---------------------------------------------------------------- tracks
def dawn_bells():
    L = 12.0
    b = np.zeros(int(SR * L))
    pent = [62, 64, 67, 69, 71, 74]  # D major pentatonic
    seq = pent + pent[::-1][1:-1] + pent
    for i, n in enumerate(seq):
        mix(b, bell(midi(n + 12), 3.5), 0.15 + i * 0.5)
    return b


def soft_chime():
    L = 11.0
    b = np.zeros(int(SR * L))
    for rep in range(3):
        for i, n in enumerate((84, 88, 91)):
            mix(b, fm(midi(n), 2.6), rep * 3.2 + i * 0.35)
    return b


def rising_light():
    L = 13.0
    b = np.zeros(int(SR * L))
    chords = [(50, 57, 61, 66), (55, 59, 62, 66), (57, 61, 64, 69), (62, 66, 69, 74)]
    for i, c in enumerate(chords):
        mix(b, pad([midi(n) for n in c], 4.2, 1.4, 1.6), i * 3.0, 0.6 + 0.2 * i)
    for i, n in enumerate((81, 85, 88, 93, 88, 85, 93, 97)):
        mix(b, bell(midi(n), 2.0, tau=0.9), 3.0 + i * 0.9, 0.12 + 0.02 * i)
    return b


def morning_birds():
    L = 11.0
    b = np.zeros(int(SR * L))
    phrases = [
        lambda: np.concatenate([np.concatenate([chirp(3200, 4600, .07), np.zeros(int(.05 * SR))]) for _ in range(5)]),
        lambda: np.concatenate([chirp(2500, 3900, .16, .6), np.zeros(int(.04 * SR)), chirp(3900, 2800, .12)]),
        lambda: np.concatenate([np.concatenate([chirp(5200, 3600, .05), np.zeros(int(.03 * SR))]) for _ in range(8)]),
        lambda: np.concatenate([chirp(2800, 3400, .1), chirp(3400, 4400, .08), chirp(4400, 3000, .14)]),
    ]
    t = 0.2
    while t < L - 2:
        mix(b, phrases[rng.integers(len(phrases))](), t, rng.uniform(.5, 1.0))
        t += rng.uniform(0.7, 1.5)
    return b


def kalimba():
    L = 13.0
    b = np.zeros(int(SR * L))
    pat = [72, 76, 79, 76, 84, 79, 76, 72, 74, 77, 81, 77, 86, 81, 77, 74]
    for i, n in enumerate(pat):
        s = bell(midi(n), 1.6, partials=((1, 1), (5.4, .16), (9.2, .05)), tau=0.75)
        mix(b, s, 0.1 + i * 0.6, 0.9)
    for i, n in enumerate(pat[:8]):
        mix(b, bell(midi(n + 12), 1.6, partials=((1, 1), (5.4, .16)), tau=0.75), 10.0 + i * 0.3, 0.25)
    return b


def crystal_glass():
    L = 11.0
    b = np.zeros(int(SR * L))
    for i, n in enumerate((91, 96, 100, 96, 91, 103, 100, 96)):
        mix(b, bell(midi(n), 3.0, partials=((1, 1), (2.32, .4), (4.25, .2), (6.63, .1)), tau=2.2), 0.2 + i * 1.1)
    return b


def marimba():
    L = 11.0
    b = np.zeros(int(SR * L))
    pat = [67, 71, 74, 79, 74, 71, 67, 71, 72, 76, 79, 84, 79, 76, 72, 76]
    for i, n in enumerate(pat):
        t = T(1.0)
        f = midi(n)
        s = (np.sin(2 * np.pi * f * t) * np.exp(-t / 0.35) + 0.35 * np.sin(2 * np.pi * 4 * f * t) * np.exp(-t / 0.07)
             + 0.1 * np.sin(2 * np.pi * 10 * f * t) * np.exp(-t / 0.03))
        mix(b, s * np.minimum(1, t / 0.002), 0.1 + i * 0.5)
    return b


def gentle_beep():
    L = 9.0
    b = np.zeros(int(SR * L))
    for rep in range(4):
        for i in range(3):
            mix(b, beep(880, 0.14), rep * 2.0 + i * 0.25)
    return b


def harp():
    L = 12.0
    b = np.zeros(int(SR * L))
    scale = [50, 54, 57, 62, 66, 69, 74, 78, 81, 86]
    order = scale + scale[::-1][1:]
    for i, n in enumerate(order):
        mix(b, pluck(midi(n), 3.0), 0.1 + i * 0.4, 0.8)
    return b


def sunrise_pulse():
    L = 13.0
    b = np.zeros(int(SR * L))
    t = T(L)
    drone = np.sin(2 * np.pi * midi(38) * t) + 0.6 * np.sin(2 * np.pi * midi(45) * t) + 0.3 * np.sin(2 * np.pi * midi(50) * t)
    drone *= (0.65 + 0.35 * np.sin(2 * np.pi * 0.5 * t)) * np.sin(np.pi * t / L) ** 2
    b += 0.5 * drone
    for i in range(16):
        mix(b, bell(midi(74 if i % 4 else 81), 1.2, tau=0.6), 0.5 + i * 0.75, 0.35 * np.sin(np.pi * i / 16) + 0.05)
    return b


def ney_hijaz():
    """Original melody on the Hijaz scale (D Eb F# G A Bb C)."""
    b = np.zeros(int(SR * 17.0))
    phrase1 = [(74, .5), (75, .5), (78, 1.2), (79, .6), (78, .4), (75, .5), (74, 1.8)]
    phrase2 = [(81, .5), (82, .5), (81, .5), (79, .6), (78, .9), (75, .5), (74, 2.2)]
    t = 0.3
    for ph in (phrase1, phrase2):
        for n, d in ph:
            mix(b, flute(midi(n), d + 0.1), t, 0.9)
            t += d + 0.08
        t += 0.8
    return b[:int(SR * (t + 1.0))]


def urgent_siren():
    L = 7.0
    b = np.zeros(int(SR * L))
    for rep in range(3):
        for i in range(4):
            mix(b, beep(1320 if i % 2 else 990, 0.13, 0.5), rep * 2.2 + i * 0.2)
    return b


def singing_bowl():
    L = 14.0
    b = np.zeros(int(SR * L))
    for k, st in enumerate((0.1, 4.7, 9.3)):
        t = T(5.5)
        f = 196.0 * (1 + 0.04 * k)
        s = np.zeros_like(t)
        for r, a, d in ((1, 1, 0), (1, 1, 1.7), (2.71, .5, 0), (2.71, .5, 2.3), (5.15, .2, 0)):
            s += a * np.sin(2 * np.pi * (f * r + d) * t)
        mix(b, s * np.exp(-t / 2.4) * np.minimum(1, t / 0.01), st)
    return b


def wind_chimes():
    L = 13.0
    b = np.zeros(int(SR * L))
    pent = [79, 81, 83, 86, 88, 91, 93]
    t = 0.2
    while t < L - 3.5:
        n = pent[rng.integers(len(pent))]
        mix(b, bell(midi(n), 3.2, tau=1.8), t, rng.uniform(.4, 1.0))
        t += rng.uniform(0.25, 0.9)
    return b


if __name__ == "__main__":
    for fn in (dawn_bells, soft_chime, rising_light, morning_birds, kalimba, crystal_glass, marimba, gentle_beep,
               harp, sunrise_pulse, ney_hijaz, urgent_siren, singing_bowl, wind_chimes):
        finish(fn.__name__, fn())
