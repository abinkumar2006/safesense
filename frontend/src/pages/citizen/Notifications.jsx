import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AlertOctagon, Bell, CheckCheck, FileText, Info, Moon, Radio, ShieldCheck } from 'lucide-react';
import Card from '../../components/ui/Card.jsx';
import Button from '../../components/ui/Button.jsx';
import { EmptyState, ErrorBanner, SkeletonCard } from '../../components/ui/Feedback.jsx';
import { notificationApi } from '../../api/services.js';
import { errorMessage } from '../../api/client.js';
import { useToast } from '../../context/ToastContext.jsx';
import { timeAgo } from '../../utils/format.js';

const ICONS = {
  SOS_ALERT: { icon: AlertOctagon, cls: 'bg-danger-100 text-danger-700' },
  SOS_RESOLVED: { icon: ShieldCheck, cls: 'bg-safe-100 text-safe-700' },
  LIVE_SHARE: { icon: Radio, cls: 'bg-teal-100 text-teal-800' },
  JOURNEY: { icon: Moon, cls: 'bg-navy-100 text-navy-800' },
  SLEEP_CHECK: { icon: Moon, cls: 'bg-caution-100 text-caution-700' },
  REPORT_STATUS: { icon: FileText, cls: 'bg-teal-100 text-teal-800' },
  NEW_REPORT: { icon: FileText, cls: 'bg-navy-100 text-navy-800' },
  SYSTEM: { icon: Info, cls: 'bg-navy-100 text-navy-800' },
};

/** In-app notification feed (shared by citizen and government layouts). */
export default function Notifications() {
  const navigate = useNavigate();
  const toast = useToast();
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setError('');
    try {
      setData(await notificationApi.list(0, 50));
    } catch (e) {
      setError(errorMessage(e, 'Could not load notifications'));
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const open = async (n) => {
    if (!n.read) {
      notificationApi.read(n.id).catch(() => {});
      setData((d) => ({ ...d, unreadCount: Math.max(0, d.unreadCount - 1), content: d.content.map((x) => (x.id === n.id ? { ...x, read: true } : x)) }));
    }
    if (!n.link) return;
    if (/^https?:\/\//.test(n.link)) {
      const url = new URL(n.link);
      if (url.pathname.startsWith('/track/')) navigate(url.pathname);
      else window.open(n.link, '_blank', 'noopener');
    } else navigate(n.link);
  };

  const readAll = async () => {
    try {
      await notificationApi.readAll();
      setData((d) => ({ ...d, unreadCount: 0, content: d.content.map((x) => ({ ...x, read: true })) }));
    } catch (e) {
      toast.error(errorMessage(e));
    }
  };

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="page-title">Notifications</h1>
          <p className="muted">{data ? `${data.unreadCount} unread` : 'Alerts, report updates and journey check-ins.'}</p>
        </div>
        {data?.unreadCount > 0 && (
          <Button variant="secondary" size="sm" icon={CheckCheck} onClick={readAll}>
            Mark all read
          </Button>
        )}
      </div>
      <ErrorBanner message={error} onRetry={load} />
      {!data && !error && [0, 1, 2].map((i) => <SkeletonCard key={i} lines={2} />)}
      {data && data.content.length === 0 && <EmptyState icon={Bell} title="You're all caught up" message="Alerts from your guardians and updates on your reports will appear here." />}
      {data && data.content.length > 0 && (
        <Card padded={false} className="divide-y divide-navy-100 overflow-hidden">
          {data.content.map((n) => {
            const s = ICONS[n.type] || ICONS.SYSTEM;
            return (
              <button key={n.id} type="button" onClick={() => open(n)} className={`flex w-full items-start gap-3 px-4 py-3.5 text-left transition hover:bg-navy-50 ${n.read ? '' : 'bg-teal-50/40'}`}>
                <span className={`mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${s.cls}`}>
                  <s.icon className="h-4 w-4" aria-hidden="true" />
                </span>
                <span className="min-w-0 flex-1">
                  <span className="flex items-start justify-between gap-2">
                    <span className={`text-sm ${n.read ? 'font-medium text-navy-800' : 'font-semibold text-navy-900'}`}>{n.title}</span>
                    <span className="shrink-0 text-[11px] text-navy-400">{timeAgo(n.createdAt)}</span>
                  </span>
                  {n.message && <span className="mt-0.5 block text-sm text-navy-600">{n.message}</span>}
                  {n.link && <span className="mt-1 block text-xs font-semibold text-teal-700">{n.link.includes('/track/') ? 'Open live tracking →' : 'Open →'}</span>}
                </span>
                {!n.read && <span className="mt-2 h-2 w-2 shrink-0 rounded-full bg-teal-500" aria-label="Unread" />}
              </button>
            );
          })}
        </Card>
      )}
    </div>
  );
}
