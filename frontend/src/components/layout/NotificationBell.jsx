import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Bell } from 'lucide-react';
import { notificationApi } from '../../api/services.js';
import { useInterval } from '../../hooks/useDebounce.js';

/** Bell with unread count, refreshed every 20 s and on navigation. */
export default function NotificationBell({ to }) {
  const [unread, setUnread] = useState(0);
  const location = useLocation();

  const load = useCallback(() => {
    notificationApi
      .list(0, 1)
      .then((r) => setUnread(r.unreadCount || 0))
      .catch(() => {});
  }, []);

  useEffect(() => {
    load();
  }, [load, location.pathname]);
  useInterval(load, 20000);

  return (
    <Link
      to={to}
      className="relative inline-flex h-10 w-10 items-center justify-center rounded-xl text-navy-700 hover:bg-navy-50"
      aria-label={unread ? `Notifications, ${unread} unread` : 'Notifications'}
    >
      <Bell className="h-5 w-5" aria-hidden="true" />
      {unread > 0 && (
        <span className="absolute right-1 top-1 flex h-[18px] min-w-[18px] items-center justify-center rounded-full bg-danger-600 px-1 text-[10px] font-bold text-white">
          {unread > 9 ? '9+' : unread}
        </span>
      )}
    </Link>
  );
}
