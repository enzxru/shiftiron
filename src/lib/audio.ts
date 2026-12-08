let context: AudioContext | null = null;

export function primeAudio(): void {
  const Ctx =
    window.AudioContext ||
    (window as Window & { webkitAudioContext?: typeof AudioContext })
      .webkitAudioContext;
  if (!Ctx) return;
  if (!context) context = new Ctx();
  if (context.state === "suspended") void context.resume();
}

export function alertRestDone(): void {
  primeAudio();
  if (context) {
    const now = context.currentTime;
    const tone = (frequency: number, start: number, duration: number) => {
      const oscillator = context!.createOscillator();
      const gain = context!.createGain();
      oscillator.type = "sine";
      oscillator.frequency.value = frequency;
      gain.gain.setValueAtTime(0.0001, start);
      gain.gain.exponentialRampToValueAtTime(0.18, start + 0.02);
      gain.gain.exponentialRampToValueAtTime(0.0001, start + duration);
      oscillator.connect(gain);
      gain.connect(context!.destination);
      oscillator.start(start);
      oscillator.stop(start + duration + 0.02);
    };
    tone(740, now, 0.18);
    tone(988, now + 0.2, 0.28);
  }
  if (typeof navigator.vibrate === "function") {
    navigator.vibrate([160, 70, 160, 70, 240]);
  }
}
