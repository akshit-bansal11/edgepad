"""CI only. One take per script, read straight through.

    python voice.py take <reel>          out/<reel>/voice.mp3, timing.json and timing.js, in the script's "voice" (Kokoro)

A short lead and a held tail go around the take. Needs kokoro, soundfile, numpy.
"""
import json
import pathlib
import re
import sys

import numpy as np
import soundfile as sf

HERE = pathlib.Path(__file__).parent
LEAD, TAIL, BPM = 0.25, 1.5, 108


def letters(s):
    return re.sub(r"[^a-z0-9]", "", s.lower())


# How she is told to say three words; the captions and timing keep the real spelling.
SAY = {"Edgepad": "/ˈɛʤpˌæd/", "Linux": "/lˈɪnəks/", "distro": "/dˈɪstɹoʊ/"}


def kokoro(text, voice):
    from kokoro import KPipeline

    pipe = KPipeline(lang_code="a", repo_id="hexgrad/Kokoro-82M")
    parts, words, at = [], [], 0.0
    for word in SAY:
        print(f"phonemes by default, {word}: {[r.phonemes for r in pipe(word, voice=voice)]}; told: {SAY[word]}")
        text = re.sub(rf"\b{word}\b", f"[{word}]({SAY[word]})", text)
    for chunk in pipe(text, voice=voice):
        audio = chunk.audio.numpy()
        for t in chunk.tokens or []:
            if t.start_ts is not None and t.end_ts is not None and letters(t.text):
                words.append((t.text, at + t.start_ts, at + t.end_ts))
        parts.append(audio)
        at += len(audio) / 24000
    return np.concatenate(parts), 24000, words


def script_lines(reel):
    script = json.loads((HERE / "scripts" / f"{reel}.json").read_text(encoding="utf-8"))
    return script, [(i, line) for i, ch in enumerate(script["chapters"]) for line in ch["lines"]]


def split(flat, words):
    """Each line's spoken words, matched by counting letters."""
    out, w, used, total = [], 0, 0, 0
    for _, text in flat:
        total += len(letters(text))
        first = w
        while w < len(words) and used < total:
            used += len(letters(words[w][0]))
            w += 1
        if w == first:
            raise SystemExit(f"voice: no spoken words matched the line {text!r}")
        out.append(words[first:w])
    return out


def take(reel):
    script, flat = script_lines(reel)
    audio, rate, words = kokoro(" ".join(t for _, t in flat), script["voice"])
    out = HERE / "out" / reel
    out.mkdir(parents=True, exist_ok=True)
    audio = np.concatenate([np.zeros(int(LEAD * rate), "float32"), audio, np.zeros(int(TAIL * rate), "float32")])
    sf.write(out / "voice.mp3", audio, rate, format="MP3")
    lines, chapters = [], []
    for (ci, text), spoken in zip(flat, split(flat, words)):
        # The line's own words, with their punctuation, each timed by the spoken word at the same letter count.
        ends, n = [], 0
        for w, s, e in spoken:
            n += len(letters(w))
            ends.append(n)
        toks, c = [], 0
        for tok in text.split():
            first = next((i for i, x in enumerate(ends) if x > c), len(spoken) - 1)
            c += len(letters(tok))
            last = next((i for i, x in enumerate(ends) if x >= c), len(spoken) - 1)
            toks.append([tok, round(spoken[first][1] + LEAD, 3), round(spoken[last][2] + LEAD, 3)])
        lines.append({"text": text, "start": toks[0][1], "end": toks[-1][2], "hold": 0, "words": toks})
        if len(chapters) == ci:
            chapters.append({"title": script["chapters"][ci]["title"], "start": toks[0][1] if ci else 0})
    data = json.dumps({"id": reel, "bpm": BPM, "duration": round(len(audio) / rate, 3), "chapters": chapters, "lines": lines}, indent=1)
    (out / "timing.json").write_text(data, encoding="utf-8")
    (out / "timing.js").write_text(f"window.TIMING = {data};\n", encoding="utf-8")


if __name__ == "__main__":
    take(sys.argv[2])
