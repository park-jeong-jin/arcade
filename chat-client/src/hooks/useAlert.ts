import { useEffect, useRef } from 'react';

const TITLE = document.title;
export const SOUND_KEY = 'sound'; // 'off'면 소리를 끈다

let audio: AudioContext | undefined;
/** 짧은 두 음. 브라우저가 막으면(아직 페이지를 누른 적이 없으면) 조용히 넘어간다 */
export function beep() {
  try {
    audio ??= new AudioContext();
    if (audio.state === 'suspended') void audio.resume().catch(() => {});
    const t = audio.currentTime;
    [660, 880].forEach((hz, i) => {
      const osc = audio!.createOscillator(), gain = audio!.createGain();
      osc.frequency.value = hz;
      gain.gain.setValueAtTime(0.08, t + i * 0.12);
      gain.gain.exponentialRampToValueAtTime(0.001, t + i * 0.12 + 0.11);
      osc.connect(gain).connect(audio!.destination);
      osc.start(t + i * 0.12);
      osc.stop(t + i * 0.12 + 0.12);
    });
  } catch { /* 소리를 못 내는 브라우저 */ }
}

/** 알릴 것이 있으면 탭 제목에 보여주고, 다른 창을 보고 있을 때 새로 생겼으면 소리도 낸다 */
export function useAlert(text: string | null) {
  const before = useRef(text);
  useEffect(() => {
    document.title = text ? `● ${text}` : TITLE;
    if (text && text !== before.current && !document.hasFocus() && localStorage.getItem(SOUND_KEY) !== 'off') beep();
    before.current = text;
  }, [text]);
}
