#!/usr/bin/env python3
"""Generates the game's sound effects as small 16-bit WAV files.

Everything is synthesised from scratch (no samples), so the audio is tiny and
can be retuned by editing the numbers below.

Run:  python3 tools/make_sound.py
"""
import math
import random
import struct
import wave

RATE = 22050


def write(name, samples):
    path = "assets/audio/" + name
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        frames = b"".join(struct.pack("<h", max(-32767, min(32767, int(s * 32767)))) for s in samples)
        w.writeframes(frames)


def envelope(t, length, attack=0.01, release=0.15):
    a = min(1.0, t / attack) if attack > 0 else 1.0
    r = min(1.0, (length - t) / release) if release > 0 else 1.0
    return max(0.0, min(a, r))


def engine():
    """Low putter that loops seamlessly."""
    dur = 0.5
    out = []
    for i in range(int(RATE * dur)):
        t = i / RATE
        f = 70 + 6 * math.sin(2 * math.pi * t * 8)
        s = 0.5 * math.sin(2 * math.pi * f * t)
        s += 0.25 * math.sin(2 * math.pi * f * 2 * t)
        s += 0.12 * math.sin(2 * math.pi * f * 3.02 * t)
        s *= 0.55
        out.append(s)
    return out


def step():
    dur = 0.12
    rnd = random.Random(7)
    out = []
    for i in range(int(RATE * dur)):
        t = i / RATE
        s = (rnd.random() * 2 - 1) * envelope(t, dur, 0.002, 0.09) * 0.35
        s += math.sin(2 * math.pi * 120 * t) * envelope(t, dur, 0.002, 0.07) * 0.25
        out.append(s)
    return out


def horn():
    dur = 0.35
    out = []
    for i in range(int(RATE * dur)):
        t = i / RATE
        e = envelope(t, dur, 0.01, 0.12)
        s = 0.5 * math.sin(2 * math.pi * 415 * t) + 0.5 * math.sin(2 * math.pi * 523 * t)
        out.append(s * 0.45 * e)
    return out


def click():
    dur = 0.07
    out = []
    for i in range(int(RATE * dur)):
        t = i / RATE
        s = math.sin(2 * math.pi * 1400 * t) * envelope(t, dur, 0.001, 0.05)
        out.append(s * 0.25)
    return out


def crash():
    dur = 0.4
    rnd = random.Random(11)
    out = []
    for i in range(int(RATE * dur)):
        t = i / RATE
        s = (rnd.random() * 2 - 1) * envelope(t, dur, 0.001, 0.35) * 0.5
        s += math.sin(2 * math.pi * 90 * t) * envelope(t, dur, 0.001, 0.3) * 0.4
        out.append(s)
    return out


def ambient():
    dur = 4.0
    rnd = random.Random(3)
    out = []
    low = 0.0
    for i in range(int(RATE * dur)):
        t = i / RATE
        low = low * 0.995 + (rnd.random() * 2 - 1) * 0.005
        s = low * 1.2 + 0.02 * math.sin(2 * math.pi * 0.5 * t)
        fade = min(1.0, t / 0.3, (dur - t) / 0.3)
        out.append(s * 0.5 * fade)
    return out


def siren():
    """Two-tone police siren, one wail cycle that loops cleanly."""
    dur = 1.6
    out = []
    for i in range(int(RATE * dur)):
        t = i / RATE
        # 0..0.8s high tone, 0.8..1.6s low tone, with a soft glide between
        if t < 0.8:
            f = 760.0
        else:
            f = 560.0
        glide = min(1.0, min(t % 0.8, 0.8 - (t % 0.8)) / 0.06)
        amp = 0.30 * (0.55 + 0.45 * glide)
        s = math.sin(2 * math.pi * f * t) * amp
        s += math.sin(2 * math.pi * f * 2 * t) * amp * 0.18
        out.append(s)
    return out


def main():
    import os
    os.makedirs("assets/audio", exist_ok=True)
    write("engine.wav", engine())
    write("step.wav", step())
    write("horn.wav", horn())
    write("click.wav", click())
    write("crash.wav", crash())
    write("ambient.wav", ambient())
    write("siren.wav", siren())
    print("wrote 7 sounds to assets/audio")


if __name__ == "__main__":
    main()
