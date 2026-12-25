// The only place that knows whether there is a Tauri app behind the page.
import { createSample } from './sample.js';

/** Resolves to { state, page, send(command), remember(page) }; onUpdate hears every change. */
export async function connect(onUpdate) {
  const tauri = window.__TAURI__;
  if (!tauri) {
    const sample = await createSample(new URLSearchParams(location.search).get('state'), onUpdate);
    return { state: sample.state, page: '', send: sample.send, remember: () => {} };
  }
  const { invoke, Channel } = tauri.core;
  const updates = new Channel();
  updates.onmessage = onUpdate;
  const hello = await invoke('connect', { updates });
  return {
    state: hello.state,
    page: hello.page,
    send: (command) => invoke('dispatch', { command }),
    remember: (page) => invoke('remember_page', { page }),
  };
}
