import { encodeVoice, toRate, MAX_MS } from "./voice-note";

// What River stores for one photo or recording, less the 16 bytes encryption adds.
const MAX_BYTES = 512 * 1024 - 16;

/** A picture file as a JPEG small enough to send. */
export async function preparePhoto(file) {
  const picture = await createImageBitmap(file);
  for (const side of [1280, 960, 640]) {
    const scale = Math.min(1, side / Math.max(picture.width, picture.height));
    const canvas = document.createElement("canvas");
    canvas.width = Math.max(1, Math.round(picture.width * scale));
    canvas.height = Math.max(1, Math.round(picture.height * scale));
    canvas.getContext("2d").drawImage(picture, 0, 0, canvas.width, canvas.height);
    for (const quality of [0.86, 0.7, 0.5]) {
      const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", quality));
      if (blob && blob.size <= MAX_BYTES) {
        return { bytes: new Uint8Array(await blob.arrayBuffer()), w: canvas.width, h: canvas.height };
      }
    }
  }
  throw new Error("Too big");
}

/** Records the microphone. finish() gives the voice message, cancel() throws it away. */
export async function startRecording(onLimit) {
  const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
  const release = () => stream.getTracks().forEach((track) => track.stop());
  let recorder;
  try {
    recorder = new MediaRecorder(stream);
    recorder.start();
  } catch (error) {
    release();
    throw error;
  }
  const parts = [];
  recorder.ondataavailable = (event) => parts.push(event.data);
  const stopped = new Promise((resolve) => { recorder.onstop = resolve; });
  const timer = setTimeout(() => onLimit?.(), MAX_MS);
  const stop = async () => {
    clearTimeout(timer);
    if (recorder.state !== "inactive") recorder.stop();
    await stopped;
    release();
  };
  return {
    cancel: stop,
    async finish() {
      await stop();
      const context = new AudioContext();
      try {
        const audio = await context.decodeAudioData(await new Blob(parts).arrayBuffer());
        const samples = toRate([audio.getChannelData(0)], audio.sampleRate);
        return { bytes: encodeVoice(samples), ms: Math.round((samples.length * 1000) / 16000) };
      } finally {
        context.close().catch(() => {});
      }
    }
  };
}
