import { useCallback, useEffect, useRef, useState } from 'react';

const Recognition = typeof window !== 'undefined' ? window.SpeechRecognition || window.webkitSpeechRecognition : null;

export const voiceSupported = Boolean(Recognition);

function normalize(text) {
  return (text || '')
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[^\p{L}\p{N}\s]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

/**
 * Voice Guardian: listens continuously with the Web Speech API and calls onDetected when the safe word
 * is heard. status: 'unsupported' | 'off' | 'starting' | 'listening' | 'denied' | 'error'
 */
export function useVoiceGuardian({ enabled, safeWord, onDetected }) {
  const [status, setStatus] = useState(voiceSupported ? 'off' : 'unsupported');
  const [lastHeard, setLastHeard] = useState('');
  const [errorText, setErrorText] = useState('');
  const recRef = useRef(null);
  const wantRef = useRef(false);
  const cooldownRef = useRef(0);
  const callbackRef = useRef(onDetected);
  const wordRef = useRef(normalize(safeWord));

  useEffect(() => {
    callbackRef.current = onDetected;
  }, [onDetected]);
  useEffect(() => {
    wordRef.current = normalize(safeWord);
  }, [safeWord]);

  const stop = useCallback(() => {
    wantRef.current = false;
    const rec = recRef.current;
    recRef.current = null;
    if (rec) {
      rec.onend = null;
      rec.onresult = null;
      rec.onerror = null;
      try {
        rec.abort();
      } catch {
        /* already stopped */
      }
    }
    setStatus(voiceSupported ? 'off' : 'unsupported');
  }, []);

  const start = useCallback(() => {
    if (!voiceSupported) {
      setStatus('unsupported');
      return;
    }
    if (!wordRef.current) {
      setStatus('error');
      setErrorText('Set a safe word first.');
      return;
    }
    if (recRef.current) return;
    wantRef.current = true;
    const rec = new Recognition();
    rec.continuous = true;
    rec.interimResults = true;
    rec.lang = navigator.language || 'en-IN';
    rec.maxAlternatives = 3;

    rec.onstart = () => {
      setStatus('listening');
      setErrorText('');
    };
    rec.onresult = (event) => {
      for (let i = event.resultIndex; i < event.results.length; i++) {
        const result = event.results[i];
        for (let a = 0; a < result.length; a++) {
          const heard = normalize(result[a].transcript);
          if (a === 0) setLastHeard(heard.slice(-80));
          const word = wordRef.current;
          if (word && (` ${heard} `).includes(` ${word} `)) {
            const now = Date.now();
            if (now - cooldownRef.current > 15000) {
              cooldownRef.current = now;
              callbackRef.current?.();
            }
            return;
          }
        }
      }
    };
    rec.onerror = (e) => {
      if (e.error === 'not-allowed' || e.error === 'service-not-allowed') {
        wantRef.current = false;
        setStatus('denied');
        setErrorText('Microphone access was blocked. Allow it in your browser settings to use Voice Guardian.');
      } else if (e.error === 'no-speech' || e.error === 'aborted') {
        /* silence: onend restarts */
      } else if (e.error === 'audio-capture') {
        wantRef.current = false;
        setStatus('error');
        setErrorText('No microphone was found.');
      } else {
        setErrorText(`Speech recognition error: ${e.error}`);
      }
    };
    rec.onend = () => {
      recRef.current = null;
      if (wantRef.current) {
        // Chrome stops after silence; restart while enabled
        setTimeout(() => {
          if (wantRef.current) start();
        }, 400);
      } else {
        setStatus((s) => (s === 'denied' || s === 'error' ? s : 'off'));
      }
    };
    recRef.current = rec;
    setStatus('starting');
    try {
      rec.start();
    } catch {
      recRef.current = null;
      setStatus('error');
      setErrorText('Could not start the microphone.');
    }
  }, []);

  useEffect(() => {
    if (enabled && safeWord) start();
    else stop();
    return () => stop();
  }, [enabled, safeWord, start, stop]);

  return { status, lastHeard, errorText, start, stop, supported: voiceSupported };
}
