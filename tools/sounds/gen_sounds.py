#!/usr/bin/env python3
"""Синтез звуков триножника: «улла», шаг, пар, луч, удар, скрип.

Всё считается с нуля (аддитивный и формантный синтез, шум, фильтры),
сэмплов нет — звуки свободны от чужих лицензий (CC0, см. CREDITS.md).
Запуск: python3 tools/sounds/gen_sounds.py — пишет .ogg в ресурсы мода.
Нужен oggenc (brew install vorbis-tools): штатный vorbis в ffmpeg пишет
только стерео, а позиционный звук Minecraft — моно.
"""
import math
import os
import random
import struct
import subprocess
import sys
import tempfile
import wave

RATE = 44100
OUT = os.path.join(os.path.dirname(__file__), '..', '..',
                   'src', 'main', 'resources', 'assets', 'wotw', 'sounds')
TAU = 2.0 * math.pi

# Форманты гласных (частота, ширина, вес)
VOWEL_U = ((320, 80, 1.0), (800, 100, 0.35), (2300, 160, 0.08))
VOWEL_A = ((750, 110, 1.0), (1150, 120, 0.6), (2500, 180, 0.15))
VOWEL_O = ((500, 90, 1.0), (900, 110, 0.45), (2400, 170, 0.1))


def seconds(n):
    return int(n * RATE)


def lerp(a, b, t):
    return a + (b - a) * t


def smooth(t):
    t = min(1.0, max(0.0, t))
    return t * t * (3.0 - 2.0 * t)


def formant_gain(freq, vowel):
    g = 0.0
    for f, w, a in vowel:
        d = (freq - f) / w
        g += a / (1.0 + d * d)
    return g


def mix_vowel(a, b, t):
    return tuple((lerp(fa, fb, t), lerp(wa, wb, t), lerp(ga, gb, t))
                 for (fa, wa, ga), (fb, wb, gb) in zip(a, b))


def voice(length, f0_at, vowel_at, amp_at, harmonics=36, seed=0):
    """Голос: гармоники f0 с весами по формантам, лёгкая неровность фазы."""
    rnd = random.Random(seed)
    jitter = [rnd.uniform(0.0, TAU) for _ in range(harmonics)]
    out = [0.0] * length
    phase = 0.0
    gains = [0.0] * harmonics
    for i in range(length):
        t = i / length
        f0 = f0_at(t)
        phase += TAU * f0 / RATE
        if i % 64 == 0:
            vowel = vowel_at(t)
            for h in range(harmonics):
                fh = f0 * (h + 1)
                gains[h] = formant_gain(fh, vowel) / (h + 1) ** 0.3 if fh < RATE * 0.45 else 0.0
        s = 0.0
        for h in range(harmonics):
            if gains[h]:
                s += gains[h] * math.sin(phase * (h + 1) + jitter[h])
        out[i] = s * amp_at(t)
    return out


def noise(length, seed):
    rnd = random.Random(seed)
    return [rnd.uniform(-1.0, 1.0) for _ in range(length)]


def biquad(x, kind, freq, q):
    """Фильтр RBJ: lowpass, highpass, bandpass. freq может быть функцией t."""
    out = [0.0] * len(x)
    x1 = x2 = y1 = y2 = 0.0
    n = len(x)
    coeffs = None
    for i in range(n):
        if coeffs is None or (callable(freq) and i % 32 == 0):
            f = freq(i / n) if callable(freq) else freq
            w = TAU * min(f, RATE * 0.45) / RATE
            alpha = math.sin(w) / (2.0 * q)
            c = math.cos(w)
            if kind == 'lowpass':
                b0, b1, b2 = (1 - c) / 2, 1 - c, (1 - c) / 2
            elif kind == 'highpass':
                b0, b1, b2 = (1 + c) / 2, -(1 + c), (1 + c) / 2
            else:
                b0, b1, b2 = alpha, 0.0, -alpha
            a0, a1, a2 = 1 + alpha, -2 * c, 1 - alpha
            coeffs = (b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        b0, b1, b2, a1, a2 = coeffs
        y = b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2, x1, y2, y1 = x1, x[i], y1, y
        out[i] = y
    return out


def reverb(x, wet, size=1.0, tail=1.5):
    """Схема Шрёдера: четыре гребенчатых и два всепропускающих фильтра."""
    n = len(x) + seconds(tail)
    dry = x + [0.0] * (n - len(x))
    acc = [0.0] * n
    for delay_ms, fb in ((29.7, 0.80), (37.1, 0.78), (41.1, 0.76), (43.7, 0.74)):
        d = int(delay_ms * size * RATE / 1000)
        buf = [0.0] * n
        for i in range(n):
            y = dry[i] + (fb * buf[i - d] if i >= d else 0.0)
            buf[i] = y
            acc[i] += y * 0.25
    for delay_ms, g in ((5.0, 0.7), (1.7, 0.7)):
        d = int(delay_ms * size * RATE / 1000)
        buf = [0.0] * n
        prev_in = [0.0] * n
        for i in range(n):
            xin = acc[i]
            prev_in[i] = xin
            y = -g * xin + (prev_in[i - d] if i >= d else 0.0) + (g * buf[i - d] if i >= d else 0.0)
            buf[i] = y
        acc = buf
    return [dry[i] * (1.0 - wet) + acc[i] * wet for i in range(n)]


def add(dst, src, offset=0, gain=1.0):
    need = offset + len(src)
    if need > len(dst):
        dst.extend([0.0] * (need - len(dst)))
    for i, s in enumerate(src):
        dst[offset + i] += s * gain
    return dst


def envelope(length, attack, decay):
    """Экспоненциальный спад с атакой; attack и decay в секундах."""
    a = max(1, seconds(attack))
    k = 1.0 / max(1e-4, decay * RATE)
    return [(i / a if i < a else 1.0) * math.exp(-(i - a) * k if i >= a else 0.0) for i in range(length)]


def mul(x, env):
    return [a * b for a, b in zip(x, env)]


def metal(length, base, seed, decay=0.9, partials=(1.0, 2.32, 3.86, 5.41, 7.12, 9.3)):
    """Металлический звон: неравномерные обертоны со своими спадами."""
    rnd = random.Random(seed)
    out = [0.0] * length
    for k, p in enumerate(partials):
        f = base * p * rnd.uniform(0.98, 1.02)
        amp = 1.0 / (k + 1) ** 0.8
        d = decay / (1.0 + 0.45 * k)
        ph = rnd.uniform(0.0, TAU)
        beat = rnd.uniform(0.5, 2.5)
        for i in range(length):
            t = i / RATE
            out[i] += amp * math.sin(TAU * f * t + ph) * math.exp(-t / d) * (1.0 + 0.15 * math.sin(TAU * beat * t))
    return out


def normalize(x, peak=0.9):
    m = max(1e-9, max(abs(s) for s in x))
    return [s * peak / m for s in x]


def fade(x, fade_in=0.005, fade_out=0.05):
    n = len(x)
    fi, fo = seconds(fade_in), seconds(fade_out)
    for i in range(min(fi, n)):
        x[i] *= i / fi
    for i in range(min(fo, n)):
        x[n - 1 - i] *= i / fo
    return x


def write(name, samples):
    path = os.path.join(OUT, name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as tmp:
        wav_path = tmp.name
    with wave.open(wav_path, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h', int(max(-1.0, min(1.0, s)) * 32767)) for s in samples))
    subprocess.run(['oggenc', '--quiet', '-q', '5', '-o', path, wav_path], check=True)
    os.remove(wav_path)
    print(f'{name}.ogg  {len(samples) / RATE:.2f} c')


def ulla(seed):
    """«Улла»: протяжный двусложный вой — «у» с подъёмом, затем долгое «ла» вниз."""
    rnd = random.Random(seed)
    base = rnd.uniform(150.0, 185.0)
    split = rnd.uniform(0.32, 0.4)
    length = seconds(rnd.uniform(3.2, 3.8))

    def f0(t):
        vib = 1.0 + 0.012 * math.sin(TAU * 5.2 * t * 3.5) * smooth(t * 3)
        if t < split:
            return base * lerp(0.92, 1.06, smooth(t / split)) * vib
        u = (t - split) / (1.0 - split)
        return base * lerp(1.32, 0.78, u ** 0.8) * vib

    def vowel(t):
        if t < split - 0.04:
            return VOWEL_U
        return mix_vowel(VOWEL_U, VOWEL_A, smooth((t - split + 0.04) / 0.1))

    def amp(t):
        gap = 1.0 - 0.75 * math.exp(-((t - split) / 0.02) ** 2)
        return smooth(t / 0.06) * smooth((1.0 - t) / 0.35) * gap

    a = voice(length, f0, vowel, amp, seed=seed)
    b = voice(length, lambda t: f0(t) * 1.006, vowel, amp, seed=seed + 1)
    sub = voice(length, lambda t: f0(t) * 0.5, vowel, lambda t: amp(t) * 0.25, harmonics=12, seed=seed + 2)
    mixed = [x + y * 0.8 + z for x, y, z in zip(a, b, sub)]
    return fade(normalize(reverb(normalize(mixed), 0.45, size=1.6, tail=2.0)), fade_out=0.3)


def ulla_death(seed):
    """Предсмертный вой: «а» сползает в «у», тон падает, вибрато замедляется и рвётся."""
    length = seconds(6.5)

    def f0(t):
        vib = 1.0 + (0.01 + 0.05 * t * t) * math.sin(TAU * lerp(5.5, 1.5, t) * t * 6.5)
        return lerp(240.0, 55.0, t ** 1.4) * vib

    def amp(t):
        flutter = 1.0 - 0.5 * smooth((t - 0.6) / 0.3) * (0.5 + 0.5 * math.sin(TAU * 7.0 * t))
        return smooth(t / 0.04) * smooth((1.0 - t) / 0.4) * flutter

    def vowel(t):
        return mix_vowel(VOWEL_A, VOWEL_U, smooth(t / 0.8))

    a = voice(length, f0, vowel, amp, seed=seed)
    b = voice(length, lambda t: f0(t) * 0.992, vowel, amp, seed=seed + 1)
    grind = mul(biquad(noise(length, seed), 'bandpass', lambda t: lerp(900, 200, t), 2.0),
                [smooth((i / length - 0.5) / 0.3) * 0.6 for i in range(length)])
    mixed = [x + y * 0.8 + z for x, y, z in zip(normalize(a), normalize(b), normalize(grind, 0.35))]
    return fade(normalize(reverb(mixed, 0.5, size=1.8, tail=2.5)), fade_out=0.5)


def step(seed):
    """Шаг: глухой удар о землю и звонкий металлический отзвук ноги."""
    rnd = random.Random(seed)
    length = seconds(1.8)
    thump = [0.0] * length
    ph = 0.0
    for i in range(length):
        t = i / RATE
        ph += TAU * (38.0 + 50.0 * math.exp(-t / 0.05)) / RATE
        thump[i] = math.sin(ph) * math.exp(-t / 0.22)
    crack = mul(biquad(noise(length, seed), 'lowpass', 1400.0, 0.8), envelope(length, 0.002, 0.05))
    ring = metal(length, rnd.uniform(140.0, 190.0), seed, decay=rnd.uniform(0.7, 1.0))
    rattle = mul(biquad(noise(length, seed + 7), 'bandpass', 3200.0, 3.0), envelope(length, 0.01, 0.12))
    out = [a * 1.0 + b * 0.5 + c * 0.32 + d * 0.15 for a, b, c, d in zip(thump, crack, normalize(ring), rattle)]
    out = fade(out, fade_out=0.6)
    return fade(normalize(reverb(out, 0.2, size=1.2, tail=0.8)), fade_out=0.2)


def steam(seed):
    """Шипение пара из сустава: резкий выброс и затихающий шелест."""
    rnd = random.Random(seed)
    length = seconds(rnd.uniform(0.7, 1.0))
    centre = rnd.uniform(2500.0, 4000.0)
    hiss = biquad(noise(length, seed), 'bandpass', lambda t: centre * lerp(1.3, 0.8, t), 0.7)
    hiss = biquad(hiss, 'highpass', 900.0, 0.7)
    env = [smooth(i / seconds(0.03)) * math.exp(-i / seconds(0.35)) for i in range(length)]
    return fade(normalize(mul(hiss, env), 0.8), fade_out=0.1)


def heat_ray_charge(seed):
    """Зарядка луча: нарастающий вой с треском, 0,6 с."""
    length = seconds(0.65)
    out = [0.0] * length
    ph = 0.0
    for i in range(length):
        t = i / length
        f = lerp(180.0, 1400.0, t ** 1.6)
        ph += TAU * f / RATE
        s = math.sin(ph) + 0.4 * math.sin(2 * ph) + 0.2 * math.sin(3.01 * ph)
        out[i] = s * smooth(t / 0.2) * (0.6 + 0.4 * t)
    crackle = mul(biquad(noise(length, seed), 'highpass', 2500.0, 0.7),
                  [(1.0 if random.Random(seed + i // 300).random() < 0.3 else 0.1) * (i / length)
                   for i in range(length)])
    mixed = [a + b * 0.35 for a, b in zip(normalize(out), crackle)]
    return fade(normalize(mixed, 0.85), fade_out=0.04)


def heat_ray_loop(seed):
    """Гудение работающего луча; длина кратна периодам всех тонов, петля без щелчка."""
    loop = 2.0
    length = seconds(loop)
    out = [0.0] * length
    for f, a in ((60.0, 0.5), (120.0, 0.7), (180.0, 0.35), (240.0, 0.2), (930.0, 0.12), (1395.0, 0.06)):
        wobble = 2.0
        for i in range(length):
            t = i / RATE
            out[i] += a * math.sin(TAU * f * t + 0.3 * math.sin(TAU * wobble * t))
    buzz = biquad(noise(length, seed), 'bandpass', 1800.0, 1.5)
    # Шум делается петлёй: конец перетекает в начало
    xf = seconds(0.2)
    for i in range(xf):
        w = i / xf
        buzz[i] = buzz[i] * w + buzz[length - xf + i] * (1.0 - w)
    mixed = [a + b * 0.25 for a, b in zip(normalize(out), normalize(buzz))]
    return normalize(mixed, 0.8)


def hurt(seed):
    """Удар по корпусу: высокий звон и дребезг."""
    rnd = random.Random(seed)
    length = seconds(1.0)
    ring = metal(length, rnd.uniform(320.0, 420.0), seed, decay=0.5)
    hit = mul(biquad(noise(length, seed), 'bandpass', 2000.0, 1.0), envelope(length, 0.001, 0.04))
    out = [a + b * 0.6 for a, b in zip(normalize(ring), hit)]
    return fade(normalize(reverb(out, 0.15, tail=0.5)), fade_out=0.15)


def ambient(seed):
    """Скрип гидравлики: низкий пилообразный тон с плавающей высотой через резонанс."""
    rnd = random.Random(seed)
    length = seconds(rnd.uniform(2.2, 2.8))
    base = rnd.uniform(48.0, 62.0)
    saw = [0.0] * length
    ph = 0.0
    for i in range(length):
        t = i / length
        ph += (base * (1.0 + 0.25 * math.sin(TAU * 0.7 * t + seed) + 0.08 * rnd.uniform(-1, 1))) / RATE
        saw[i] = 2.0 * (ph % 1.0) - 1.0
    groan = biquad(saw, 'bandpass', lambda t: lerp(300.0, 700.0, 0.5 + 0.5 * math.sin(TAU * 1.3 * t)), 4.0)
    env = [smooth(i / length / 0.2) * smooth((1.0 - i / length) / 0.3) for i in range(length)]
    hiss = biquad(noise(length, seed), 'highpass', 3000.0, 0.7)
    out = [a * e + b * 0.05 * e for a, b, e in zip(normalize(groan), hiss, env)]
    return fade(normalize(reverb(out, 0.3, size=1.4, tail=1.0), 0.7), fade_out=0.3)


def gun_fire(seed):
    """Выстрел полевой пушки: резкий хлопок, низкий удар и долгий раскатистый гул."""
    rnd = random.Random(seed)
    length = seconds(3.0)
    boom = [0.0] * length
    ph = 0.0
    for i in range(length):
        t = i / RATE
        ph += TAU * (32.0 + 70.0 * math.exp(-t / 0.04)) / RATE
        boom[i] = math.sin(ph) * math.exp(-t / 0.35)
    crack = mul(biquad(noise(length, seed), 'highpass', 900.0, 0.7), envelope(length, 0.0005, 0.012))
    blast = mul(biquad(noise(length, seed + 1), 'lowpass', 1800.0, 0.7), envelope(length, 0.002, 0.09))
    rumble = mul(biquad(noise(length, seed + 2), 'lowpass', lambda t: lerp(400.0, 120.0, t), 0.7),
                 [smooth(i / seconds(0.05)) * math.exp(-i / seconds(rnd.uniform(0.8, 1.1))) for i in range(length)])
    out = [a * 1.0 + b * 0.7 + c * 0.6 + d * 0.5 for a, b, c, d in zip(boom, normalize(crack), normalize(blast),
                                                                     normalize(rumble))]
    out = fade(out, fade_out=0.6)
    return fade(normalize(reverb(out, 0.35, size=2.0, tail=1.5)), fade_out=0.4)


def gun_load(seed):
    """Заряжание: досылка снаряда и лязг затвора."""
    length = seconds(0.9)
    out = [0.0] * length
    slide = mul(biquad(noise(length, seed), 'bandpass', 1500.0, 1.2),
                [smooth(i / seconds(0.05)) * smooth((seconds(0.25) - i) / seconds(0.05)) for i in range(length)])
    add(out, slide, 0, 0.25)
    for at, base in ((0.22, 420.0), (0.55, 300.0)):
        clank = metal(seconds(0.35), base, seed + int(at * 100), decay=0.12)
        hit = mul(biquad(noise(seconds(0.35), seed + 9), 'bandpass', 2500.0, 1.0),
                  envelope(seconds(0.35), 0.001, 0.02))
        add(out, [a + b * 0.8 for a, b in zip(normalize(clank), hit)], seconds(at), 0.9)
    return fade(normalize(out[:length], 0.8), fade_out=0.05)


SOUNDS = {
    **{f'tripod/ulla{i}': (lambda i=i: ulla(100 + i)) for i in range(1, 4)},
    'tripod/ulla_death': lambda: ulla_death(200),
    **{f'tripod/step{i}': (lambda i=i: step(300 + i)) for i in range(1, 5)},
    **{f'tripod/steam{i}': (lambda i=i: steam(400 + i)) for i in range(1, 4)},
    **{f'tripod/hurt{i}': (lambda i=i: hurt(500 + i)) for i in range(1, 3)},
    **{f'tripod/ambient{i}': (lambda i=i: ambient(600 + i)) for i in range(1, 3)},
    'heat_ray/charge': lambda: heat_ray_charge(700),
    'heat_ray/loop': lambda: heat_ray_loop(800),
    **{f'field_gun/fire{i}': (lambda i=i: gun_fire(900 + i)) for i in range(1, 3)},
    'field_gun/load': lambda: gun_load(950),
}


def main(names):
    for name, make in SOUNDS.items():
        if not names or any(name.startswith(n) for n in names):
            write(name, make())


if __name__ == '__main__':
    main(sys.argv[1:])
