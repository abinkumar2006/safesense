import { useState } from 'react';
import { Link, NavLink, Outlet } from 'react-router-dom';
import { BarChart3, ListChecks, LogOut, Map, Menu, Route as RouteIcon, TrendingUp, X } from 'lucide-react';
import { useAuth } from '../../context/AuthContext.jsx';
import Logo from '../ui/Logo.jsx';
import NotificationBell from './NotificationBell.jsx';

const NAV = [
  { to: '/gov', label: 'Dashboard', icon: BarChart3, end: true },
  { to: '/gov/issues', label: 'Issue Queue', icon: ListChecks },
  { to: '/gov/corridors', label: 'Corridors & AI', icon: RouteIcon },
  { to: '/gov/impact', label: 'Impact Tracker', icon: TrendingUp },
  { to: '/gov/map', label: 'City Map', icon: Map },
];

export default function GovLayout() {
  const { user, logout } = useAuth();
  const [open, setOpen] = useState(false);

  const nav = (
    <nav className="flex flex-col gap-1" aria-label="Government navigation">
      {NAV.map((n) => (
        <NavLink
          key={n.to}
          to={n.to}
          end={n.end}
          onClick={() => setOpen(false)}
          className={({ isActive }) =>
            `flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
              isActive ? 'bg-teal-500/15 text-white' : 'text-navy-200 hover:bg-white/5 hover:text-white'
            }`
          }
        >
          {({ isActive }) => (
            <>
              <n.icon className={`h-4 w-4 ${isActive ? 'text-teal-300' : ''}`} aria-hidden="true" />
              {n.label}
            </>
          )}
        </NavLink>
      ))}
    </nav>
  );

  return (
    <div className="min-h-screen lg:flex">
      <aside className="sticky top-0 hidden h-screen w-64 shrink-0 flex-col bg-navy-950 px-4 py-5 lg:flex">
        <Link to="/gov" className="mb-8 px-2">
          <Logo light />
          <p className="mt-1 text-[11px] font-medium uppercase tracking-wider text-teal-300">Authority console</p>
        </Link>
        {nav}
        <div className="mt-auto rounded-xl bg-white/5 p-3 text-xs text-navy-200">
          <p className="font-semibold text-white">{user?.fullName}</p>
          <p className="truncate">{user?.email}</p>
          <button type="button" onClick={() => logout()} className="mt-2 inline-flex items-center gap-1.5 font-semibold text-teal-300 hover:text-teal-200">
            <LogOut className="h-3.5 w-3.5" aria-hidden="true" /> Log out
          </button>
        </div>
      </aside>

      {open && (
        <div className="fixed inset-0 z-[1200] lg:hidden" role="dialog" aria-modal="true" aria-label="Navigation">
          <div className="absolute inset-0 bg-navy-950/50" onClick={() => setOpen(false)} aria-hidden="true" />
          <div className="absolute inset-y-0 left-0 flex w-72 flex-col bg-navy-950 px-4 py-5">
            <div className="mb-6 flex items-center justify-between px-2">
              <Logo light />
              <button type="button" onClick={() => setOpen(false)} className="rounded-lg p-1.5 text-navy-200 hover:bg-white/10" aria-label="Close menu">
                <X className="h-5 w-5" />
              </button>
            </div>
            {nav}
            <button type="button" onClick={() => logout()} className="mt-auto flex items-center gap-2 px-3 py-2 text-sm font-medium text-navy-200 hover:text-white">
              <LogOut className="h-4 w-4" aria-hidden="true" /> Log out
            </button>
          </div>
        </div>
      )}

      <div className="min-w-0 flex-1">
        <header className="sticky top-0 z-[700] flex h-14 items-center justify-between border-b border-navy-100 bg-white/90 px-4 backdrop-blur sm:px-6">
          <div className="flex items-center gap-2">
            <button type="button" onClick={() => setOpen(true)} className="rounded-lg p-2 text-navy-700 hover:bg-navy-50 lg:hidden" aria-label="Open menu">
              <Menu className="h-5 w-5" />
            </button>
            <span className="lg:hidden">
              <Logo compact />
            </span>
            <p className="hidden text-sm font-medium text-navy-500 sm:block">People report. AI understands. Government acts. SAFE SENSE improves.</p>
          </div>
          <NotificationBell to="/gov/notifications" />
        </header>
        <main className="mx-auto max-w-7xl px-4 py-6 sm:px-6" id="main">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
