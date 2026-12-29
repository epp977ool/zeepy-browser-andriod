// Zeepy Browser for Android, by Zeepy
// Turns the Chrome extensions in chrome-extensions/ (.zip, .crx or folders) into add-ons built into the app.
// Mozilla has not signed these, so being part of the app is the only way the engine will run them.
import fs from 'fs';
import os from 'os';
import path from 'path';
import { execFileSync } from 'child_process';
import { fileURLToPath } from 'url';

const here = path.dirname(fileURLToPath(import.meta.url));
const from = process.argv[2] || path.join(here, 'chrome-extensions');
const to = process.argv[3] || path.join(here, 'app/src/main/assets/addons');
// Parts of Chrome that phones do not have.
const NONE = new Set(['sidePanel', 'offscreen', 'debugger', 'tabGroups', 'tabCapture', 'desktopCapture', 'enterprise.deviceAttributes', 'enterprise.platformKeys', 'platformKeys', 'printing', 'printingMetrics', 'gcm', 'tts', 'ttsEngine', 'documentScan', 'fileBrowserHandler', 'fileSystemProvider', 'loginState', 'vpnProvider', 'wallpaper', 'processes', 'signedInDevices', 'system.cpu', 'system.display', 'system.memory', 'system.storage', 'power', 'readingList', 'favicon', 'background']);

const say = (s) => console.log(s);
fs.rmSync(to, { recursive: true, force: true });
fs.mkdirSync(to, { recursive: true });
const list = [];
const names = fs.existsSync(from) ? fs.readdirSync(from).filter((n) => !n.startsWith('.') && n !== 'README.md') : [];
for (const n of names) {
  const src = path.join(from, n);
  const folder = n.replace(/\.(zip|crx)$/i, '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || 'extension';
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'ext-'));
  try {
    if (fs.statSync(src).isDirectory()) fs.cpSync(src, tmp, { recursive: true });
    else {
      let b = fs.readFileSync(src);
      if (b.toString('latin1', 0, 4) === 'Cr24') b = b.subarray(b.readUInt32LE(4) === 3 ? 12 + b.readUInt32LE(8) : 16 + b.readUInt32LE(8) + b.readUInt32LE(12));
      const zip = path.join(os.tmpdir(), `${path.basename(tmp)}.zip`);
      fs.writeFileSync(zip, b);
      try { execFileSync('unzip', ['-q', '-o', zip, '-d', tmp]); } catch (e) { if (e.status !== 1) throw new Error('it is not a zip or crx file'); } // 1 is only a warning
      fs.rmSync(zip);
    }
    let root = tmp;
    if (!fs.existsSync(path.join(root, 'manifest.json'))) root = fs.readdirSync(tmp, { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => path.join(tmp, d.name)).find((d) => fs.existsSync(path.join(d, 'manifest.json')));
    if (!root) throw new Error('there is no manifest.json in it');
    const file = path.join(root, 'manifest.json');
    const m = JSON.parse(fs.readFileSync(file, 'utf8').replace(/^\uFEFF/, '').replace(/^\s*\/\/.*$/gm, ''));
    if (m.theme || m.app) throw new Error('Chrome themes and apps have no phone version');
    const notes = [];
    const id = (m.browser_specific_settings && m.browser_specific_settings.gecko && m.browser_specific_settings.gecko.id) || `${folder}@zeepy.addon`;
    m.browser_specific_settings = { gecko: { id } };
    for (const k of ['update_url', 'key', 'minimum_chrome_version', 'differential_fingerprint', 'oauth2', 'side_panel', 'externally_connectable', 'applications']) delete m[k];
    if (m.background && m.background.service_worker) {
      const sw = m.background.service_worker;
      const code = path.join(root, sw);
      if (fs.existsSync(code) && /\bimportScripts\s*\(/.test(fs.readFileSync(code, 'utf8'))) notes.push('its background code uses importScripts, which will not run');
      m.background = { scripts: [sw], ...(m.background.type ? { type: m.background.type } : {}) };
    }
    for (const k of ['permissions', 'optional_permissions']) {
      if (!Array.isArray(m[k])) continue;
      const gone = m[k].filter((p) => NONE.has(p));
      if (gone.length) notes.push(`it wants ${gone.join(', ')}, which phones do not have`);
      m[k] = m[k].filter((p) => !NONE.has(p));
    }
    fs.writeFileSync(file, JSON.stringify(m, null, 2));
    fs.rmSync(path.join(root, '_metadata'), { recursive: true, force: true }); // Chrome's own signature files
    if (list.some((x) => x.folder === folder || x.id === id)) throw new Error('another one here has the same name');
    fs.cpSync(root, path.join(to, folder), { recursive: true });
    list.push({ folder, id });
    say(`Added ${n}${notes.length ? `. Parts may not work: ${notes.join('; ')}` : ''}`);
  } catch (e) { say(`::warning::Skipped ${n}: ${e.message}`); }
  fs.rmSync(tmp, { recursive: true, force: true });
}
fs.writeFileSync(path.join(to, 'list.json'), JSON.stringify(list));
say(`${list.length} built in`);
