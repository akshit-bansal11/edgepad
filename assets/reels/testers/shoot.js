// Hands film.py the pictures: ?stills=name:what,... as PNG, ?video=30 as every frame in order, JPEG.
(async () => {
  const q = new URLSearchParams(location.search), canvas = document.getElementById('film-canvas');
  const send = async (path, type) => {
    const blob = await new Promise((ok) => canvas.toBlob(ok, type, 0.95));
    const res = await fetch(path, { method: 'POST', body: blob });
    if (!res.ok) throw new Error(`${path}: ${res.status}`);
  };
  try {
    canvas.width = 1080;
    canvas.height = 1920;
    await FILM.load(canvas);
    for (const item of (q.get('stills') || '').split(',').filter(Boolean)) {
      const [name, what] = item.split(':');
      FILM.still(canvas, what);
      await send(`/still/${name}`, 'image/png');
    }
    const fps = Number(q.get('video') || 0);
    for (let n = 0; fps && n < Math.round(FILM.duration * fps); n++) {
      // The last frame is the first, exactly.
      FILM.draw(n === Math.round(FILM.duration * fps) - 1 ? 0 : n / fps);
      await send('/frame', 'image/jpeg');
    }
    await fetch('/done', { method: 'POST' });
  } catch (e) {
    await fetch('/error', { method: 'POST', body: String((e && e.stack) || e) });
  }
})();
