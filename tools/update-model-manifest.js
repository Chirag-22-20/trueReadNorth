#!/usr/bin/env node
/*
 * Publish a new model version for the TrueRead Engine.
 *
 *   node tools/update-model-manifest.js <modelId> <path/to/new.onnx> [--url https://...]
 *   node tools/update-model-manifest.js --print
 *
 * - Computes size + SHA-256 of the new file (no hand-typed hashes).
 * - Raises that model's version by 1 and the modelSetVersion by 1.
 * - Refuses if the file is identical to what is already published (would not change anything).
 * - Rewrites firebase-model-manifest.json and prints the one-line JSON to paste into
 *   Firebase Remote Config -> parameter "model_manifest".
 *
 * Upload the .onnx to its downloadUrl BEFORE publishing in Firebase. The server must answer
 * HTTP Range requests (206) — the Engine downloads in 2 MB chunks.
 */
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const MANIFEST = path.join(__dirname, '..', 'firebase-model-manifest.json');
const manifest = JSON.parse(fs.readFileSync(MANIFEST, 'utf8'));
const args = process.argv.slice(2);

function print() {
  console.log('\nPaste this as the value of Firebase Remote Config parameter "model_manifest":\n');
  console.log(JSON.stringify(manifest));
  console.log('\nVersions: ' + manifest.models.map(m => `${m.modelId}=v${m.version}`).join(', '));
}

if (args[0] === '--print') { print(); process.exit(0); }

const [modelId, file] = args;
const urlIdx = args.indexOf('--url');
if (!modelId || !file) {
  console.error('usage: node tools/update-model-manifest.js <modelId> <file.onnx> [--url https://...]');
  console.error('models: ' + manifest.models.map(m => m.modelId).join(', '));
  process.exit(1);
}
const entry = manifest.models.find(m => m.modelId === modelId);
if (!entry) { console.error(`unknown modelId "${modelId}"`); process.exit(1); }

const bytes = fs.readFileSync(file);
const sha256 = crypto.createHash('sha256').update(bytes).digest('hex');
if (sha256 === entry.sha256) {
  console.error(`${modelId}: this file is identical to the published v${entry.version}; nothing to update.`);
  process.exit(1);
}
if (urlIdx >= 0) {
  const url = args[urlIdx + 1] || '';
  if (!url.startsWith('https://')) { console.error('--url must be https'); process.exit(1); }
  entry.downloadUrl = url;
}
const old = entry.version;
entry.version = old + 1;
entry.size = bytes.length;
entry.sha256 = sha256;
manifest.modelSetVersion = (manifest.modelSetVersion || 1) + 1;
fs.writeFileSync(MANIFEST, JSON.stringify(manifest, null, 2) + '\n');

console.log(`${modelId}: v${old} -> v${entry.version}, size=${entry.size}, sha256=${sha256}`);
if (modelId.startsWith('analog-ocr-') && modelId !== 'analog-ocr-short') {
  console.warn('NOTE: the Engine currently runs analog-ocr-short for all three analog OCR stages; ' +
    'updating medium/long alone has no effect on readings.');
}
print();
