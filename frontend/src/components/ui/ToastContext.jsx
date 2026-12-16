import React, { createContext, useCallback, useContext, useMemo, useState } from 'react';
import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react';

const ToastContext = createContext(null);

const STYLES = {
  success: 'bg-emerald-50/95 dark:bg-emerald-950/90 border-emerald-200 dark:border-emerald-800/70 text-emerald-900 dark:text-emerald-100',
  error: 'bg-rose-50/95 dark:bg-rose-950/90 border-rose-200 dark:border-rose-800/70 text-rose-900 dark:text-rose-100',
  warning: 'bg-amber-50/95 dark:bg-amber-950/90 border-amber-200 dark:border-amber-800/70 text-amber-900 dark:text-amber-100',
  info: 'bg-white/95 dark:bg-[#141722]/95 border-slate-200 dark:border-white/[0.1] text-slate-900 dark:text-slate-100',
};

const ICONS = {
  success: CheckCircle2,
  error: AlertCircle,
  warning: AlertCircle,
  info: Info,
};

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const dismiss = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const notify = useCallback((message, { type = 'info', durationMs = 4000 } = {}) => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
    setToasts((prev) => [...prev.slice(-4), { id, message, type }]);
    if (durationMs > 0) {
      setTimeout(() => dismiss(id), durationMs);
    }
    return id;
  }, [dismiss]);

  const value = useMemo(
    () => ({
      notify,
      success: (msg) => notify(msg, { type: 'success' }),
      error: (msg) => notify(msg, { type: 'error', durationMs: 6000 }),
      warning: (msg) => notify(msg, { type: 'warning', durationMs: 5000 }),
      info: (msg) => notify(msg, { type: 'info' }),
      dismiss,
    }),
    [notify, dismiss]
  );

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div
        role="status"
        aria-live="polite"
        className="fixed bottom-4 right-4 z-50 flex flex-col gap-2 w-full max-w-sm pointer-events-none px-4 sm:px-0"
      >
        {toasts.map((t) => {
          const Icon = ICONS[t.type] || Info;
          return (
            <div
              key={t.id}
              className={`pointer-events-auto flex items-start gap-2.5 p-3.5 rounded-xl border backdrop-blur-md shadow-elevated text-sm animate-toast ${STYLES[t.type] || STYLES.info}`}
            >
              <Icon className="w-4 h-4 mt-0.5 shrink-0" />
              <div className="flex-1 font-medium">{t.message}</div>
              <button
                type="button"
                aria-label="Dismiss notification"
                onClick={() => dismiss(t.id)}
                className="p-0.5 rounded hover:bg-black/5"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          );
        })}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const ctx = useContext(ToastContext);
  if (!ctx) {
    return {
      notify: () => {},
      success: () => {},
      error: () => {},
      warning: () => {},
      info: () => {},
      dismiss: () => {},
    };
  }
  return ctx;
}
