// The only place that knows whether there is a Tauri app behind the page.
import { createSample } from './sample.js';

/**
 * Resolves to { state, page, rtl, strings, videos, captures, webcam, send(command), remember(page), host, start() }.
 * onUpdate hears every `{ key, value }`: a section of the state, or `strings`, `refused`, `video`,
 * `captures`, `webcam` or `finish`. onPicture hears each unit of video as an ArrayBuffer.
 */
export async function connect(onUpdate, onPicture) {
  const tauri = window.__TAURI__;
  if (!tauri) {
    const sample = await createSample(new URLSearchParams(location.search), onUpdate, onPicture);
    const done = () => Promise.resolve();
    return {
      state: sample.state, page: '', rtl: false, strings: {}, videos: [], captures: sample.state.camera.captures,
      send: sample.send, remember: () => {}, start: sample.start,
      webcam: sample.webcam,
      host: { taken: done, savePhoto: done, recordStart: done, recordWrite: done, recordEnd: done, show: done, fullScreen: done, webcamSetup: sample.webcamSetup, unsaved: done },
    };
  }
  const { invoke, Channel } = tauri.core;
  const updates = new Channel();
  updates.onmessage = onUpdate;
  const pictures = new Channel();
  pictures.onmessage = onPicture;
  const hello = await invoke('connect', { updates, pictures });
  return {
    ...hello,
    send: (command) => invoke('dispatch', { command }),
    remember: (page) => invoke('remember_page', { page }),
    start: () => {},
    host: {
      taken: (stream) => invoke('video_taken', { stream }),
      savePhoto: (bytes) => invoke('save_photo', bytes),
      recordStart: () => invoke('record_start'),
      recordWrite: (bytes) => invoke('record_write', bytes),
      recordEnd: () => invoke('record_end'),
      show: (id) => invoke('show_capture', { id }),
      fullScreen: (on) => invoke('full_screen', { on }),
      unsaved: (dirty) => invoke('set_unsaved', { unsaved: dirty }),
      webcamSetup: (remove) => invoke('webcam_setup', { remove }),
    },
  };
}
