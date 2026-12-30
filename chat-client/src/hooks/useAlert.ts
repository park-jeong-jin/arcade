import { useEffect, useRef } from 'react';

// 원래 제목. 게임 중에 이 파일이 핫 리로드돼도 "● 게임 중"을 원래 제목으로 알지 않게 문서에 한 번만 적어 둔다
const TITLE = (document.documentElement.dataset.title ??= document.title);
export const SOUND_KEY = 'sound'; // 'off'면 소리를 끈다

let audio: AudioContext | undefined;
/** 짧은 음을 차례로. 소리를 껐거나 브라우저가 막으면(아직 페이지를 누른 적이 없으면) 조용히 넘어간다 */
export function play(notes: number[], seconds: number, type: OscillatorType = 'sine') {
  if (localStorage.getItem(SOUND_KEY) === 'off') return;
  try {
    audio ??= new AudioContext();
    if (audio.state === 'suspended') void audio.resume().catch(() => {});
    const t = audio.currentTime;
    notes.forEach((hz, i) => {
      const osc = audio!.createOscillator(), gain = audio!.createGain(), at = t + i * seconds;
      osc.type = type;
      osc.frequency.value = hz;
      gain.gain.setValueAtTime(0.08, at);
      gain.gain.exponentialRampToValueAtTime(0.001, at + seconds * 0.9);
      osc.connect(gain).connect(audio!.destination);
      osc.start(at);
      osc.stop(at + seconds);
    });
  } catch { /* 소리를 못 내는 브라우저 */ }
}
export const beep = () => play([660, 880], 0.12);

/** 알릴 것이 있으면 탭 제목에 보여주고, 다른 창을 보고 있을 때 새로 생겼으면 소리도 낸다 */
export function useAlert(text: string | null) {
  const before = useRef(text);
  useEffect(() => {
    document.title = text ? `● ${text}` : TITLE;
    if (text && text !== before.current && !document.hasFocus()) beep();
    before.current = text;
  }, [text]);
}
