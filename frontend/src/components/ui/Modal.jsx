import { useEffect, useId, useRef } from 'react';
import { createPortal } from 'react-dom';
import { X } from 'lucide-react';

/** Accessible modal: focus moves in, Escape closes (unless dismissible=false), body scroll is locked. */
export default function Modal({ open, onClose, title, description, children, footer, size = 'md', dismissible = true, tone = 'default' }) {
  const titleId = useId();
  const panelRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const previouslyFocused = document.activeElement;
    const t = setTimeout(() => {
      const focusable = panelRef.current?.querySelector('[data-autofocus], button, [href], input, select, textarea');
      (focusable || panelRef.current)?.focus();
    }, 20);
    const onKey = (e) => {
      if (e.key === 'Escape' && dismissible) onClose?.();
    };
    document.addEventListener('keydown', onKey);
    return () => {
      clearTimeout(t);
      document.body.style.overflow = prevOverflow;
      document.removeEventListener('keydown', onKey);
      if (previouslyFocused && previouslyFocused.focus) previouslyFocused.focus();
    };
  }, [open, dismissible, onClose]);

  if (!open) return null;
  const widths = { sm: 'sm:max-w-sm', md: 'sm:max-w-lg', lg: 'sm:max-w-2xl', xl: 'sm:max-w-4xl' };
  const header = tone === 'danger' ? 'bg-danger-600 text-white' : 'text-navy-900';

  return createPortal(
    <div className="fixed inset-0 z-[1500] flex items-end justify-center sm:items-center sm:p-4" role="presentation">
      <div className="absolute inset-0 bg-navy-950/50 backdrop-blur-[2px]" onClick={dismissible ? onClose : undefined} aria-hidden="true" />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={title ? titleId : undefined}
        tabIndex={-1}
        className={`relative flex max-h-[92vh] w-full animate-slide-up flex-col overflow-hidden rounded-t-3xl bg-white shadow-lift sm:rounded-3xl ${widths[size]}`}
      >
        {(title || dismissible) && (
          <div className={`flex items-start justify-between gap-4 px-5 pb-3 pt-5 ${header}`}>
            <div className="min-w-0">
              {title && (
                <h2 id={titleId} className="text-lg font-semibold">
                  {title}
                </h2>
              )}
              {description && <p className={`mt-1 text-sm ${tone === 'danger' ? 'text-white/85' : 'text-navy-500'}`}>{description}</p>}
            </div>
            {dismissible && (
              <button
                type="button"
                onClick={onClose}
                className={`rounded-lg p-1.5 ${tone === 'danger' ? 'text-white/80 hover:bg-white/10' : 'text-navy-400 hover:bg-navy-50 hover:text-navy-700'}`}
                aria-label="Close dialog"
              >
                <X className="h-5 w-5" />
              </button>
            )}
          </div>
        )}
        <div className="overflow-y-auto px-5 pb-5 pt-1">{children}</div>
        {footer && <div className="flex flex-wrap justify-end gap-2 border-t border-navy-100 bg-navy-50/50 px-5 py-3 safe-bottom">{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}
