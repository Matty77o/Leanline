"""Synthesise water being poured into a glass (original sound, no third-party audio).

- Stream: noise through a resonant band-pass whose centre rises as the glass fills
  (the air column above the water gets shorter, so its pitch goes up).
- Bubbles: hundreds of tiny damped sine "plinks" whose pitch rises during each bubble
  (Minnaert resonance), denser and higher as the pour goes on.
- A soft start, steady pour, and a quick tail-off as the pour stops.
"""
import sys
import numpy as np
from scipy.signal import butter, sosfilt
from scipy.io import wavfile

SR = 44100
DUR = 2.6
rng = np.random.default_rng(7)
n = int(SR * DUR)
t = np.arange(n) / SR

# Overall envelope: 80 ms attack, pour, 350 ms tail-off ending around 2.3 s
env = np.clip(t / 0.08, 0, 1) * np.clip((2.3 - t) / 0.35, 0, 1)
fill = np.clip(t / 2.2, 0, 1)  # 0 = empty glass, 1 = nearly full

# 1) Stream: band-passed noise in short blocks with a rising centre frequency
noise = rng.standard_normal(n)
stream = np.zeros(n)
block = 1024
for start in range(0, n, block // 2):
    end = min(n, start + block)
    seg = noise[start:end] * np.hanning(end - start)
    fc = 500 + 1700 * fill[start] ** 1.3
    sos = butter(2, [fc * 0.7, fc * 1.4], btype="band", fs=SR, output="sos")
    stream[start:end] += sosfilt(sos, seg)
hiss = sosfilt(butter(2, 3000, btype="high", fs=SR, output="sos"), noise) * 0.025
stream = (stream * 0.22 + hiss) * env

# 2) Bubbles
bubbles = np.zeros(n)
for _ in range(520):
    t0 = rng.uniform(0.03, 2.25)
    i0 = int(t0 * SR)
    f_now = np.interp(t0, [0, 2.2], [650, 1900])
    f0 = f_now * rng.uniform(0.6, 1.8)
    tau = rng.uniform(0.004, 0.018)
    length = int(SR * tau * 6)
    if i0 + length >= n:
        continue
    tb = np.arange(length) / SR
    freq = f0 * (1 + 2.2 * tb / (tau * 6))  # pitch rises as the bubble shrinks
    phase = 2 * np.pi * np.cumsum(freq) / SR
    amp = rng.uniform(0.15, 1.0) ** 2
    bubbles[i0:i0 + length] += amp * np.sin(phase) * np.exp(-tb / tau)
bubbles *= 0.11 * env

# 3) Small room reflection so it sounds like a kitchen, not a vacuum
mix = stream + bubbles
for delay, gain in [(0.011, 0.25), (0.023, 0.15), (0.041, 0.08)]:
    d = int(delay * SR)
    mix[d:] += gain * mix[:-d]

mix = sosfilt(butter(2, 120, btype="high", fs=SR, output="sos"), mix)
mix = mix / np.max(np.abs(mix)) * 0.85
fade = int(0.05 * SR)
mix[-fade:] *= np.linspace(1, 0, fade)
wavfile.write(sys.argv[1], SR, (mix * 32767).astype(np.int16))
