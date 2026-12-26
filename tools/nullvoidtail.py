"""0.151: the end of sounds/null_void_film.ogg (the user's own sound of the film in Null's domain): it broke off at once; now it rings out in a large dark space.

    python nullvoidtail.py <his sound, 44100 Hz 16 bit stereo wav> <out.wav>

All of his sound but its last 25 ms is left as it is; what is added is made of its own last second and a half: the end carried on for a moment, mirrored and
sinking, and the echo of a hall that gets darker as it dies (about two and a half seconds). Then: ffmpeg -i out.wav -c:a libvorbis -q:a 6 null_void_film.ogg"""
import sys
import struct
import wave
import numpy as np

SR = 44100


def read(path):
    b = open(path, "rb").read()
    ch, sr = struct.unpack("<HI", b[b.find(b"fmt ") + 10:b.find(b"fmt ") + 16])
    assert (ch, sr) == (2, SR), (ch, sr)
    d = b[b.find(b"data") + 8:]
    return np.frombuffer(d[:len(d) // 4 * 4], "<i2").reshape(-1, 2) / 32768


def dark(x, cut):
    """Low pass, without phase, gentle."""
    f = np.fft.rfft(x, axis=0)
    w = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(f / (1 + (w / cut) ** 2)[:, None], len(x), axis=0)


def main():
    x = read(sys.argv[1])
    n, tail = len(x), int(2.6 * SR)
    t = np.arange(tail) / SR
    # the hall: noise that dies, its high part sooner
    r = np.random.default_rng(151)
    noise = r.standard_normal((tail, 2))
    hall = sum(dark(noise, cut) * np.exp(-6.9 * t / long)[:, None] * g for cut, long, g in ((7000, 1.0, 0.35), (2200, 2.4, 0.8), (600, 3.8, 1.6)))
    hall *= np.minimum(1, t / 0.02)[:, None]
    dry = x[-int(1.5 * SR):] * np.linspace(0, 1, int(1.5 * SR))[:, None] ** 2
    size = len(dry) + tail
    wet = np.fft.irfft(np.fft.rfft(dry, size, axis=0) * np.fft.rfft(hall, size, axis=0), size, axis=0)
    out = np.zeros((n + tail, 2))
    out[:n] = x
    k = int(0.025 * SR)
    end = np.cos(np.linspace(0, np.pi / 2, k))[:, None]
    out[n - k:n] *= end
    # carried on: its last part backwards, sinking
    m = int(0.6 * SR)
    go = dark(np.concatenate([x[-m:][::-1], np.zeros((SR, 2))]), 1800)[:m] * (np.exp(-np.arange(m) / SR * 7.5) * np.linspace(1, 0, m))[:, None]
    go[:k] *= np.sin(np.linspace(0, np.pi / 2, k))[:, None]
    out[n - k:n - k + m] += go
    # the hall comes in under the last quarter of a second, as loud after the end as the sound was before it
    loud = lambda a: np.sqrt((a ** 2).mean())
    at = len(dry)
    wet *= 0.75 * loud(x[-int(0.3 * SR):]) / loud(wet[at:at + int(0.15 * SR)])
    q = int(0.12 * SR)
    ring = wet[at - q:at + tail].copy()
    ring[:q] *= np.linspace(0, 1, q)[:, None] ** 2
    ring *= np.minimum(1, np.linspace(6, 0, len(ring)))[:, None]
    out[n - q:n + tail] += ring
    top = np.abs(out[n - q:]).max()
    print("peak of the end %.2f" % top, "loudness every 0.2 s:", np.round([loud(out[i:i + SR // 5]) for i in range(n - SR, len(out) - SR // 5, SR // 5)], 4))
    with wave.open(sys.argv[2], "wb") as w:
        w.setnchannels(2), w.setsampwidth(2), w.setframerate(SR)
        w.writeframes((np.clip(out, -1, 1) * 32767).astype("<i2").tobytes())


if __name__ == "__main__":
    main()
