// The voice message format of the game (VoiceNote.java): 16 kHz mono IMA ADPCM.
// Four bytes of sample count, then two samples a byte.
export const RATE = 16000;
export const MAX_MS = 60_000;

const INDEX = [-1, -1, -1, -1, 2, 4, 6, 8];
const STEP = [
  7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157,
  173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707,
  1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635,
  13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
];

// One code, applied the same way when writing and when reading.
function advance(state, code) {
  const step = STEP[state.index];
  let change = step >> 3;
  if (code & 4) change += step;
  if (code & 2) change += step >> 1;
  if (code & 1) change += step >> 2;
  state.value = Math.max(-32768, Math.min(32767, state.value + (code & 8 ? -change : change)));
  state.index = Math.max(0, Math.min(STEP.length - 1, state.index + INDEX[code & 7]));
}

/** 16-bit samples at [RATE] to a voice message. */
export function encodeVoice(samples) {
  const count = samples.length;
  const out = new Uint8Array(4 + ((count + 1) >> 1));
  new DataView(out.buffer).setUint32(0, count, true);
  const state = { value: 0, index: 0 };
  for (let i = 0; i < count; i++) {
    const step = STEP[state.index];
    let diff = samples[i] - state.value;
    let code = 0;
    if (diff < 0) { code = 8; diff = -diff; }
    code |= Math.min(7, Math.trunc((diff * 4) / step));
    advance(state, code);
    out[4 + (i >> 1)] |= i % 2 === 0 ? code : code << 4;
  }
  return out;
}

export function decodeVoice(note) {
  if (note.length < 4) return new Int16Array(0);
  const declared = new DataView(note.buffer, note.byteOffset).getInt32(0, true);
  const count = Math.max(0, Math.min(declared, (note.length - 4) * 2));
  const samples = new Int16Array(count);
  const state = { value: 0, index: 0 };
  for (let i = 0; i < count; i++) {
    advance(state, (note[4 + (i >> 1)] >> (i % 2 === 0 ? 0 : 4)) & 15);
    samples[i] = state.value;
  }
  return samples;
}

/** Microphone audio at any rate, down to the format's. */
export function toRate(chunks, from) {
  const length = chunks.reduce((sum, chunk) => sum + chunk.length, 0);
  const all = new Float32Array(length);
  let at = 0;
  for (const chunk of chunks) { all.set(chunk, at); at += chunk.length; }
  const ratio = from / RATE;
  const out = new Int16Array(Math.min(Math.floor(length / ratio), (RATE * MAX_MS) / 1000));
  for (let i = 0; i < out.length; i++) {
    // Averaging the samples each one covers keeps higher pitches from folding into noise.
    const start = Math.floor(i * ratio);
    const end = Math.max(start + 1, Math.floor((i + 1) * ratio));
    let sum = 0;
    for (let j = start; j < end; j++) sum += all[j];
    out[i] = Math.max(-32768, Math.min(32767, Math.round((sum / (end - start)) * 32767)));
  }
  return out;
}
