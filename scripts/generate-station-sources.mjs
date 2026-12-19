#!/usr/bin/env node
/*
 * Generates the bundled station metadata registry from the public
 * ScrobbleRadio connector catalogue (https://github.com/jbwharris/scrobblerad.io,
 * MIT, Copyright (c) 2025 James Harris).
 *
 * Only exact stream-URL -> API endpoint associations with a documented JSON
 * field mapping are emitted. No artwork or audio is copied. The generated
 * file is committed so that the app build does not need Node or the clone.
 *
 * Usage:
 *   node scripts/generate-station-sources.mjs <path-to-scrobblerad-clone>
 */
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';

const clone = process.argv[2];
if (!clone) {
  console.error('usage: node scripts/generate-station-sources.mjs <scrobblerad-clone>');
  process.exit(2);
}
const root = path.resolve(clone);
const stationDir = path.join(root, 'js', 'stations');
const outFile = path.resolve('app/src/main/assets/metadata_sources.json');
const existing = JSON.parse(fs.readFileSync(outFile, 'utf8'));
const seenStreams = new Set();
for (const source of existing.sources) {
  for (const stream of source.streams || []) seenStreams.add(stream);
}
const seenIds = new Set(existing.sources.map((source) => source.id));
const safePath = /^[A-Za-z0-9_$.\-\[\]]{1,120}$/;
const safeUrl = (text) => {
  try {
    const url = new URL(text);
    if (url.protocol !== 'https:') return false;
    const host = url.hostname.toLowerCase();
    return host.includes('.') && !host.endsWith('.local') && !host.endsWith('.internal')
      && !host.endsWith('.lan');
  } catch (_) {
    return false;
  }
};
const inheritedKeys = ['artist', 'song', 'album', 'albumArt', 'timestamp', 'timezone',
  'offset', 'duration', 'filter', 'jsonString'];

let emitted = 0;
function walk(file, key, value, inherited, out) {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return;
  const merged = { ...inherited };
  for (const name of inheritedKeys) {
    if (value[name] !== undefined) merged[name] = value[name];
  }
  const hasApi = typeof value.apiUrl === 'string';
  const hasStream = typeof value.streamUrl === 'string';
  if (hasApi && hasStream) {
    emit(file, key, value, merged, out);
  } else if (hasApi && !hasStream && merged.streamUrl) {
    // A leaf inherits the stream URL of its parent.
    emit(file, key, value, merged, out);
  }
  for (const [childKey, child] of Object.entries(value)) {
    if (child && typeof child === 'object' && !Array.isArray(child)
        && (typeof child.apiUrl === 'string' || typeof child.streamUrl === 'string')) {
      walk(file, key ? `${key}.${childKey}` : childKey, child,
        { ...merged, streamUrl: merged.streamUrl || value.streamUrl }, out);
    }
  }
}

function emit(file, stationKey, value, merged, out) {
  const apiUrl = value.apiUrl;
  const streamUrl = value.streamUrl || merged.streamUrl;
  if (typeof apiUrl !== 'string' || typeof streamUrl !== 'string') return;
  if (value.pathRegex || value.orbPath || value.spinPath || value.nprPath
      || value.cadencePath || value.dataPath || value.proxyStream || value.alternateStreams) return;
  if (!safeUrl(apiUrl)) return;
  // Only exact HTTPS streams without credentials; http streams are left to the
  // normal discovery of the platform.
  if (!safeUrl(streamUrl)) return;
  if (!merged.artist || !merged.song
      || !safePath.test(String(merged.artist)) || !safePath.test(String(merged.song))) return;
  if (seenStreams.has(streamUrl)) return;
  const base = (stationKey || path.basename(file, '.js')).replace(/[^A-Za-z0-9_.-]/g, '-');
  let id = `scrobbleradio-${base}`;
  let suffix = 2;
  while (seenIds.has(id)) id = `scrobbleradio-${base}-${suffix++}`;
  seenIds.add(id);
  seenStreams.add(streamUrl);
  const config = {
    artistPath: String(merged.artist),
    titlePath: String(merged.song),
  };
  if (merged.album && safePath.test(String(merged.album))) config.albumPath = String(merged.album);
  if (merged.albumArt && safePath.test(String(merged.albumArt))) config.artworkPath = String(merged.albumArt);
  if (merged.timestamp && safePath.test(String(merged.timestamp))) config.timestampPath = String(merged.timestamp);
  if (merged.duration && safePath.test(String(merged.duration))) config.durationPath = String(merged.duration);
  if (merged.timezone) config.timezone = String(merged.timezone);
  if (typeof merged.offset === 'number' && Number.isFinite(merged.offset)) {
    config.offsetSeconds = merged.offset;
  }
  if (Array.isArray(merged.filter)) {
    config.filters = merged.filter.filter((item) => typeof item === 'string').slice(0, 40);
  }
  if (merged.jsonString) config.jsonString = true;
  out.push({
    id,
    kind: 'json-path',
    identity: id,
    endpoint: apiUrl,
    streams: [streamUrl],
    config,
    documentation: `https://github.com/jbwharris/scrobblerad.io/blob/main/js/stations/${path.basename(file)}`,
    note: 'Exact stream association and field mapping from the MIT-licensed ScrobbleRadio connector catalogue.',
  });
  emitted++;
}

const files = fs.readdirSync(stationDir).filter((name) => name.endsWith('.js')).sort();
for (const name of files) {
  const file = path.join(stationDir, name);
  const content = fs.readFileSync(file, 'utf8');
  let data;
  try {
    data = vm.runInNewContext(`${content}; stationData`, {}, { timeout: 500 });
  } catch (_) {
    continue;
  }
  if (!data || typeof data !== 'object') continue;
  for (const [key, value] of Object.entries(data)) {
    walk(file, key, value, {}, existing.sources);
  }
}
const output = JSON.stringify(existing, null, 2) + '\n';
fs.writeFileSync(outFile, output);
console.log(`Added ${emitted} exact station sources; total ${existing.sources.length}`);
