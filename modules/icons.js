const paths={
  Home:'<path d="m4 10 8-6 8 6v9a1 1 0 0 1-1 1h-5v-6h-4v6H5a1 1 0 0 1-1-1z"/><path d="m9 10 3-2 3 2"/>',
  Wishes:'<path d="m12 2 2.3 6.3L21 11l-6.7 2.7L12 20l-2.3-6.3L3 11l6.7-2.7z"/><path d="m19 15 .9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9z"/>',
  Extract:'<path d="M8 16 5 19a3 3 0 0 1-4-4l5-5a3 3 0 0 1 4 0" transform="translate(3 -1)"/><path d="m16 8 3-3a3 3 0 0 1 4 4l-5 5a3 3 0 0 1-4 0" transform="translate(-2 1)"/><path d="m9 15 6-6"/>',
  Builds:'<path d="M12 3 20 8v8l-8 5-8-5V8z"/><path d="m12 3 0 18M4 8l8 5 8-5"/><circle cx="12" cy="13" r="2"/>',
  Planner:'<path d="M7 3h10l3 3v15H4V3z"/><path d="M8 3v5h8V3M8 12h8M8 16h6"/><path d="m15 16 1.5 1.5L20 14"/>'
};
export function navSvg(name){return `<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${paths[name]||paths.Home}</svg>`}
export function gemSvg(){return `<svg viewBox="0 0 48 48" aria-hidden="true"><defs><linearGradient id="gem" x1=".1" y1="0" x2=".9" y2="1"><stop stop-color="#a7dcff"/><stop offset=".48" stop-color="#6b8df0"/><stop offset="1" stop-color="#d9bcff"/></linearGradient></defs><path d="M14 4h20l11 13-21 27L3 17z" fill="url(#gem)" stroke="#e8f1ff" stroke-width="1.3"/><path d="M14 4 10 17l14 27 14-27-4-13M3 17h42M14 4l10 13L34 4" fill="none" stroke="#eff7ff" stroke-opacity=".65" stroke-width="1.3"/><path d="m24 9 1.5 4.3 4.5 1.7-4.5 1.7L24 21l-1.5-4.3-4.5-1.7 4.5-1.7z" fill="#fff7d8"/></svg>`}
export function resinSvg(){return `<svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2s7 7.2 7 12a7 7 0 1 1-14 0c0-4.8 7-12 7-12Z"/><path d="M9 16a3 3 0 0 0 3 3"/></svg>`}
