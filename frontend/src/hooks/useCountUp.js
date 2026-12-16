import { useEffect, useState } from 'react';

export function useCountUp(target, { duration = 450 } = {}) {
  const num = Number(target || 0);
  const isTestEnv = import.meta.env?.MODE === 'test';
  const [display, setDisplay] = useState(isTestEnv ? num : 0);

  useEffect(() => {
    if (isTestEnv || !Number.isFinite(num) || duration <= 0) {
      setDisplay(num);
      return undefined;
    }
    let frameId;
    const start = performance.now();
    const from = 0;

    const tick = (now) => {
      const progress = Math.min(1, (now - start) / duration);
      const eased = 1 - Math.pow(1 - progress, 3);
      setDisplay(from + (num - from) * eased);
      if (progress < 1) {
        frameId = requestAnimationFrame(tick);
      } else {
        setDisplay(num);
      }
    };

    frameId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frameId);
  }, [num, duration, isTestEnv]);

  return display;
}

export default useCountUp;
