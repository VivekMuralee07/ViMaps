// Renders ViMaps' generated styles (app/build/vimaps-preview/style_*.json, produced by
// StyleFactoryTest) with MapLibre GL JS in headless Chromium. The PNGs are used as the
// map backdrop for the Paparazzi screenshots of the real Compose UI.
//
// Usage: node render_map.js <previewDir>
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const dir = path.resolve(process.argv[2] || '../../app/build/vimaps-preview');
const W = 411, H = 914, DPR = 2.625; // Pixel 6 (1080 x 2400)
const lib = fs.readFileSync(require.resolve('maplibre-gl/dist/maplibre-gl.js'), 'utf8');
const css = fs.readFileSync(require.resolve('maplibre-gl/dist/maplibre-gl.css'), 'utf8');
const camera = JSON.parse(fs.readFileSync(path.join(dir, 'camera.json'), 'utf8'));

const shots = [
  { name: 'photo_3d', style: 'style_photo_3d.json', camera },
  { name: 'city_3d', style: 'style_city_3d.json', camera },
  { name: 'night_3d', style: 'style_night_3d.json', camera },
];
const routeFile = path.join(dir, 'route_silkboard_ecity.geojson');
if (fs.existsSync(routeFile)) {
  shots.push({ name: 'route_photo_3d', style: 'style_photo_3d.json', route: JSON.parse(fs.readFileSync(routeFile, 'utf8')) });
}

(async () => {
  const proxy = process.env.HTTPS_PROXY ? { server: process.env.HTTPS_PROXY } : undefined;
  const browser = await chromium.launch({ proxy, args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  for (const shot of shots) {
    const page = await browser.newPage({ viewport: { width: W, height: H }, deviceScaleFactor: DPR });
    page.on('console', (m) => { if (m.type() === 'error') console.log(`[${shot.name}] ${m.text().slice(0, 200)}`); });
    await page.setContent(`<html><head><style>${css} html,body,#map{margin:0;width:100%;height:100%;background:#070B1A}
      .maplibregl-ctrl-attrib{font:10px sans-serif;background:rgba(7,11,26,.55)!important;color:#cfd6f5}
      .maplibregl-ctrl-attrib a{color:#cfd6f5}</style></head><body><div id="map"></div></body></html>`);
    await page.addScriptTag({ content: lib });
    const style = JSON.parse(fs.readFileSync(path.join(dir, shot.style), 'utf8'));
    await page.evaluate(async ({ style, shot }) => {
      const opts = { container: 'map', style, attributionControl: { compact: false }, fadeDuration: 0, preserveDrawingBuffer: true, maxPitch: 75 };
      if (shot.camera) Object.assign(opts, { center: shot.camera.center, zoom: shot.camera.zoom, pitch: shot.camera.pitch, bearing: shot.camera.bearing });
      const map = new maplibregl.Map(opts);
      window.__map = map;
      await new Promise((r) => map.once('load', r));
      if (shot.route) {
        const r = shot.route;
        map.addSource('route', { type: 'geojson', data: r.route, lineMetrics: true });
        map.addSource('fly', { type: 'geojson', data: r.flyoverLines });
        map.addSource('fly3d', { type: 'geojson', data: r.flyoverDecks });
        map.addSource('below', { type: 'geojson', data: r.belowLines });
        map.addSource('pts', { type: 'geojson', data: r.points });
        const firstSymbol = map.getStyle().layers.find((l) => l.type === 'symbol')?.id;
        const w = (a, b) => ['interpolate', ['linear'], ['zoom'], 10, a, 18, b];
        map.addLayer({ id: 'glow', type: 'line', source: 'route', paint: { 'line-color': '#2EE6C5', 'line-width': w(10, 34), 'line-blur': 14, 'line-opacity': 0.45 }, layout: { 'line-cap': 'round', 'line-join': 'round' } }, firstSymbol);
        map.addLayer({ id: 'casing', type: 'line', source: 'route', paint: { 'line-color': '#06172B', 'line-width': w(6, 20), 'line-opacity': 0.85 }, layout: { 'line-cap': 'round', 'line-join': 'round' } }, firstSymbol);
        map.addLayer({ id: 'line', type: 'line', source: 'route', paint: { 'line-width': w(3.5, 13),
          'line-gradient': ['interpolate', ['linear'], ['line-progress'], 0, '#2EE6C5', 0.5, '#3BA7FF', 1, '#8F6BFF'] }, layout: { 'line-cap': 'round', 'line-join': 'round' } }, firstSymbol);
        map.addLayer({ id: 'below', type: 'line', source: 'below', paint: { 'line-color': '#FF5C8A', 'line-width': 5, 'line-dasharray': [1.2, 1.2] } });
        map.addLayer({ id: 'fly', type: 'line', source: 'fly', paint: { 'line-color': '#FFB020', 'line-width': w(5, 16) }, layout: { 'line-cap': 'round' } });
        map.addLayer({ id: 'fly3d', type: 'fill-extrusion', source: 'fly3d', paint: { 'fill-extrusion-color': '#FFB020', 'fill-extrusion-base': 7, 'fill-extrusion-height': 9.5, 'fill-extrusion-opacity': 0.85 } });
        map.addLayer({ id: 'pts', type: 'circle', source: 'pts', paint: { 'circle-radius': 8, 'circle-color': ['get', 'color'], 'circle-stroke-color': '#fff', 'circle-stroke-width': 3 } });
        const b = new maplibregl.LngLatBounds();
        r.route.geometry.coordinates.forEach((c) => b.extend(c));
        map.fitBounds(b, { padding: { top: 90, bottom: 560, left: 70, right: 70 }, pitch: 40, bearing: 0, duration: 0 });
      }
      await new Promise((r) => map.once('idle', r));
    }, { style, shot });
    await page.waitForTimeout(2500);
    await page.evaluate(() => new Promise((r) => { const m = window.__map; if (m.loaded()) r(); else m.once('idle', r); }));
    const out = path.join(dir, `map_${shot.name}.png`);
    await page.screenshot({ path: out });
    console.log('wrote', out);
    await page.close();
  }
  await browser.close();
})();
