# video/edgepad-6

The Edgepad films for 6.0.0. `cuts.json` (scenes, words, cue beats, music bars) -> `build.py` (sound, timing, pages) ->
`ui/film.js` (the picture) -> `.github/workflows/motion-edgepad-6.yml` (render, mux, QA). Renderers of the phone and
laptop are `assets/video/ui/` plus `ui/screens6.js`. Name the cuts to render in `render.txt`. Nothing renders locally.
