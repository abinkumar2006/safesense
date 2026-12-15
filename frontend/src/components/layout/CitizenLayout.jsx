import { useState } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import {
  Bell,
  FileText,
  Home,
  LifeBuoy,
  LogOut,
  Map,
  Menu,
  Mic,
  Moon,
  Navigation,
  PlusCircle,
  Radio,
  User,
  Users,
} from 'lucide-react';
import { SafetyProvider, useSafety } from '../../context/SafetyContext.jsx';
import { useAuth } from '../../context/AuthContext.jsx';
import Logo from '../ui/Logo.jsx';
import Modal from '../ui/Modal.jsx';
import NotificationBell from './NotificationBell.jsx';
import GuardianAlarm from './GuardianAlarm.jsx';
import { initials } from '../../utils/format.js';

const NAV = [
  { to: '/app', label: 'Home', icon: Home, end: true },
  { to: '/app/route', label: 'Safe Route', icon: Navigation },
  { to: '/app/map', label: 'Map Explorer', icon: Map },
  { to: '/app/report', label: 'Report an Issue', icon: PlusCircle },
  { to: '/app/reports', label: 'My Reports', icon: FileText },
  { to: '/app/guardians', label: 'Guardian Circle', icon: Users },
  { to: '/app/journey', label: 'Sleep Protection', icon: Moon },
  { to: '/app/help', label: 'Nearby Help', icon: LifeBuoy },
  { to: '/app/notifications', label: 'Notifications', icon: Bell },
  { to: '/app/profile', label: 'Profile & Settings', icon: User },
];

const BOTTOM = [
  { to: '/app', label: 'Home', icon: Home, end: true },
  { to: '/app/route', label: 'Route', icon: Navigation },
  { to: '/app/map', label: 'Map', icon: Map },
  { to: '/app/report', label: 'Report', icon: PlusCircle },
];

export default function CitizenLayout() {
  return (
    <SafetyProvider>
      <Shell />
      <GuardianAlarm />
    </SafetyProvider>
  );
}

function Shell() {
  const { user, logout } = useAuth();
  const { voice, share, journeyLive, sos } = useSafety();
  const [moreOpen, setMoreOpen] = useState(false);
  const location = useLocation();
  const listening = voice.status === 'listening' || voice.status === 'starting';

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-[700] border-b border-navy-100 bg-white/90 backdrop-blur">
        <div className="mx-auto flex h-14 max-w-6xl items-center justify-between gap-3 px-4">
          <Link to="/app" aria-label="SAFE SENSE home">
            <Logo />
          </Link>
          <div className="flex items-center gap-1">
            {listening && (
              <span className="hidden items-center gap-1.5 rounded-full bg-teal-50 px-2.5 py-1 text-xs font-medium text-teal-800 sm:inline-flex" title="Voice Guardian is listening for your safe word">
                <Mic className="h-3.5 w-3.5" aria-hidden="true" /> Listening
              </span>
            )}
            {(share?.active || journeyLive) && !sos && (
              <span className="hidden items-center gap-1.5 rounded-full bg-navy-900 px-2.5 py-1 text-xs font-medium text-white sm:inline-flex">
                <Radio className="h-3.5 w-3.5 text-teal-300" aria-hidden="true" /> {journeyLive ? 'Journey protected' : 'Sharing live'}
              </span>
            )}
            <NotificationBell to="/app/notifications" />
            <Link
              to="/app/profile"
              className="ml-1 hidden h-9 w-9 items-center justify-center rounded-full bg-navy-900 text-xs font-semibold text-white md:inline-flex"
              aria-label="Profile"
            >
              {initials(user?.fullName)}
            </Link>
          </div>
        </div>
      </header>

      <div className="mx-auto flex max-w-6xl gap-6 px-4">
        <aside className="sticky top-14 hidden h-[calc(100vh-3.5rem)] w-60 shrink-0 flex-col py-5 md:flex" aria-label="Main navigation">
          <nav className="flex flex-col gap-1">
            {NAV.map((n) => (
              <NavLink
                key={n.to}
                to={n.to}
                end={n.end}
                className={({ isActive }) =>
                  `flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                    isActive ? 'bg-navy-900 text-white' : 'text-navy-700 hover:bg-white hover:shadow-card'
                  }`
                }
              >
                <n.icon className="h-4 w-4" aria-hidden="true" />
                {n.label}
              </NavLink>
            ))}
          </nav>
          <button
            type="button"
            onClick={() => logout()}
            className="mt-auto flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium text-navy-500 hover:bg-white hover:text-navy-800"
          >
            <LogOut className="h-4 w-4" aria-hidden="true" /> Log out
          </button>
        </aside>

        <main className="min-w-0 flex-1 pb-28 pt-5 md:pb-12" id="main">
          <Outlet />
        </main>
      </div>

      <SosFab />

      {/* mobile bottom navigation */}
      <nav className="fixed inset-x-0 bottom-0 z-[700] border-t border-navy-100 bg-white/95 backdrop-blur safe-bottom md:hidden" aria-label="Main navigation">
        <div className="grid grid-cols-5">
          {BOTTOM.map((n) => (
            <NavLink
              key={n.to}
              to={n.to}
              end={n.end}
              className={({ isActive }) =>
                `flex flex-col items-center gap-0.5 py-2 text-[11px] font-medium ${isActive ? 'text-teal-700' : 'text-navy-500'}`
              }
            >
              <n.icon className="h-5 w-5" aria-hidden="true" />
              {n.label}
            </NavLink>
          ))}
          <button
            type="button"
            onClick={() => setMoreOpen(true)}
            className={`flex flex-col items-center gap-0.5 py-2 text-[11px] font-medium ${
              ['/app/reports', '/app/guardians', '/app/journey', '/app/help', '/app/profile', '/app/notifications'].includes(location.pathname)
                ? 'text-teal-700'
                : 'text-navy-500'
            }`}
            aria-haspopup="dialog"
          >
            <Menu className="h-5 w-5" aria-hidden="true" />
            More
          </button>
        </div>
      </nav>

      <Modal open={moreOpen} onClose={() => setMoreOpen(false)} title="More" size="sm">
        <div className="grid grid-cols-3 gap-2 pb-2">
          {NAV.slice(4).map((n) => (
            <Link
              key={n.to}
              to={n.to}
              onClick={() => setMoreOpen(false)}
              className="flex flex-col items-center gap-2 rounded-2xl border border-navy-100 p-3 text-center text-xs font-medium text-navy-800 hover:bg-navy-50"
            >
              <n.icon className="h-5 w-5 text-teal-700" aria-hidden="true" />
              {n.label}
            </Link>
          ))}
          <button
            type="button"
            onClick={() => {
              setMoreOpen(false);
              logout();
            }}
            className="flex flex-col items-center gap-2 rounded-2xl border border-navy-100 p-3 text-center text-xs font-medium text-navy-800 hover:bg-navy-50"
          >
            <LogOut className="h-5 w-5 text-navy-500" aria-hidden="true" />
            Log out
          </button>
        </div>
      </Modal>
    </div>
  );
}

/** Always-visible SOS button (one tap opens the 5-second cancel countdown). */
function SosFab() {
  const { requestSos, sos } = useSafety();
  return (
    <button
      type="button"
      onClick={() => requestSos('MANUAL')}
      className="fixed bottom-20 right-4 z-[750] flex h-16 w-16 items-center justify-center rounded-full bg-danger-600 text-base font-extrabold tracking-wide text-white shadow-sos transition hover:bg-danger-700 active:scale-95 md:bottom-6 md:right-6"
      aria-label={sos ? 'SOS active — view details' : 'Send SOS emergency alert'}
    >
      {sos && <span className="absolute inset-0 animate-pulse-ring rounded-full bg-danger-500/60" aria-hidden="true" />}
      <span className="relative">SOS</span>
    </button>
  );
}
