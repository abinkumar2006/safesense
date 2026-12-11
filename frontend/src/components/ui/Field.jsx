import { useId } from 'react';

/** Labelled form control with error message and ARIA wiring. Renders input / select / textarea. */
export default function Field({ label, error, hint, as = 'input', className = '', children, id: idProp, required, ...props }) {
  const autoId = useId();
  const id = idProp || autoId;
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined;
  const common = {
    id,
    'aria-invalid': error ? 'true' : undefined,
    'aria-describedby': describedBy,
    required,
    className: `input ${error ? 'input-error' : ''} ${as === 'textarea' ? 'min-h-[110px] resize-y' : ''}`,
    ...props,
  };
  let control;
  if (as === 'select') control = <select {...common}>{children}</select>;
  else if (as === 'textarea') control = <textarea {...common} />;
  else control = <input {...common} />;

  return (
    <div className={className}>
      {label && (
        <label htmlFor={id} className="label">
          {label}
          {required && <span className="text-danger-600"> *</span>}
        </label>
      )}
      {control}
      {error ? (
        <p id={`${id}-error`} className="mt-1 text-xs font-medium text-danger-600">
          {error}
        </p>
      ) : hint ? (
        <p id={`${id}-hint`} className="mt-1 text-xs text-navy-500">
          {hint}
        </p>
      ) : null}
    </div>
  );
}
