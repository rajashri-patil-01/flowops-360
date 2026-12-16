import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  CheckCircle2,
  Eye,
  EyeOff,
  Lock,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../components/ui/ToastContext';
import { OrderToCashFlowSvg } from '../components/ui/BrandIllustrations';

const MODES = [
  { id: 'login', label: 'Sign In' },
  { id: 'register-user', label: 'Join Org' },
  { id: 'register-org', label: 'New Org' },
  { id: 'forgot', label: 'Reset Password' },
];

export default function LoginPage() {
  const {
    login,
    registerOrganization,
    registerUser,
    forgotPassword,
    resetPassword,
    sessionExpired,
  } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();

  const [mode, setMode] = useState('login');
  const [showPassword, setShowPassword] = useState(false);
  const [form, setForm] = useState({
    email: '',
    password: '',
    organizationCode: '',
    organizationName: '',
    fullName: '',
    resetToken: '',
    newPassword: '',
  });
  const [resetStep, setResetStep] = useState('request');
  const [devResetHint, setDevResetHint] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      if (mode === 'login') {
        await login(form.email, form.password);
        toast.success('Signed in');
        navigate('/dashboard');
      } else if (mode === 'register-org') {
        await registerOrganization({
          organizationCode: form.organizationCode,
          organizationName: form.organizationName,
          adminEmail: form.email,
          password: form.password,
          fullName: form.fullName,
        });
        toast.success('Workspace created on 14-day trial');
        navigate('/dashboard');
      } else if (mode === 'register-user') {
        await registerUser({
          organizationCode: form.organizationCode,
          email: form.email,
          password: form.password,
          fullName: form.fullName,
        });
        toast.success('Account created');
        navigate('/dashboard');
      } else if (mode === 'forgot') {
        if (resetStep === 'request') {
          const res = await forgotPassword(form.email);
          if (res?.devResetToken) {
            setDevResetHint(res.devResetToken);
            setForm((prev) => ({ ...prev, resetToken: res.devResetToken }));
          }
          setResetStep('confirm');
          toast.info(res?.message || 'Reset instructions sent');
        } else {
          await resetPassword(form.resetToken, form.newPassword);
          toast.success('Password updated');
          setMode('login');
          setResetStep('request');
        }
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#07080D] text-slate-100 flex flex-col lg:flex-row relative overflow-hidden">
      <div
        className="pointer-events-none absolute inset-0 opacity-[0.045]"
        style={{
          backgroundImage:
            'linear-gradient(to right, #94a3b8 1px, transparent 1px), linear-gradient(to bottom, #94a3b8 1px, transparent 1px)',
          backgroundSize: '44px 44px',
        }}
      />
      <div className="pointer-events-none absolute -top-36 -left-36 w-[520px] h-[520px] rounded-full bg-brand-500/20 blur-3xl" />

      {/* Left Column: Clean Product Showcase + Animated SVG Pipeline */}
      <div className="relative z-10 hidden lg:flex lg:w-[55%] flex-col justify-between p-12 xl:p-16 border-r border-slate-800/80">
        <div>
          <div className="flex items-center gap-3 animate-enter">
            <div className="w-9 h-9 rounded-lg bg-brand-600 shadow-lg shadow-brand-500/30 flex items-center justify-center">
              <svg viewBox="0 0 24 24" className="w-5 h-5 text-white" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round">
                <path d="M4 7h16M4 12h11M4 17h7" />
              </svg>
            </div>
            <span className="text-lg font-bold tracking-tight text-white">FlowOps 360</span>
          </div>

          <div className="mt-14 max-w-xl animate-enter stagger-1">
            <h2 className="text-4xl font-bold tracking-tight text-white leading-[1.16]">
              Run orders, warehouse stock, and finance from one place.
            </h2>
            <p className="mt-4 text-sm xl:text-[15px] text-slate-400 leading-relaxed">
              Built for operations teams who need live stock locks across warehouses, clean invoicing, bank statement reconciliation, and accurate demand forecasting.
            </p>
          </div>

          <div className="mt-10 max-w-xl rounded-2xl bg-[#10121A] border border-slate-800/90 p-5 shadow-2xl animate-enter stagger-2">
            <div className="flex items-center justify-between mb-2">
              <span className="text-[11px] font-medium text-slate-400">Live Order-to-Cash Pipeline</span>
              <span className="inline-flex items-center gap-1.5 text-[11px] text-emerald-400 font-medium">
                <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" /> Real-time locks
              </span>
            </div>
            <OrderToCashFlowSvg />
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 text-xs text-slate-400 pt-8 border-t border-slate-800/70">
          <div className="flex flex-wrap items-center gap-5">
            <span className="inline-flex items-center gap-1.5">
              <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" /> Multi-warehouse inventory
            </span>
            <span className="inline-flex items-center gap-1.5">
              <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" /> GST invoices &amp; refunds
            </span>
            <span className="inline-flex items-center gap-1.5">
              <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" /> Demand forecasting
            </span>
          </div>
          <span className="text-[11px] text-slate-500">India Edition • Owned by Rajashri Patil</span>
        </div>
      </div>

      {/* Right Column: Auth Card */}
      <div className="relative z-10 flex-1 flex items-center justify-center p-6 sm:p-10">
        <div className="w-full max-w-[420px] bg-white text-slate-900 rounded-2xl shadow-2xl border border-slate-200/90 p-7 sm:p-8 animate-enter">
          <div className="flex items-center justify-between mb-6">
            <div className="flex items-center gap-3">
              <div className="w-9 h-9 rounded-lg bg-brand-600 text-white font-bold flex items-center justify-center shadow-sm lg:hidden">
                F3
              </div>
              <div>
                <h1 className="text-xl font-bold text-navy-900 tracking-tight">
                  {mode === 'login'
                    ? 'Sign in'
                    : mode === 'register-org'
                    ? 'Create organization'
                    : mode === 'register-user'
                    ? 'Join workspace'
                    : 'Reset password'}
                </h1>
                <p className="text-xs text-slate-500">FlowOps 360 Workspace</p>
              </div>
            </div>
            <Lock className="w-4 h-4 text-slate-400" />
          </div>

          <div
            role="tablist"
            aria-label="Authentication mode"
            className="grid grid-cols-4 rounded-xl bg-slate-100 p-1 mb-5 text-xs font-medium gap-1"
          >
            {MODES.map((m) => (
              <button
                key={m.id}
                type="button"
                role="tab"
                aria-selected={mode === m.id}
                onClick={() => {
                  setMode(m.id);
                  setError('');
                  if (m.id === 'forgot') setResetStep('request');
                }}
                className={`py-1.5 px-1 rounded-lg text-center transition ${
                  mode === m.id ? 'bg-white shadow-sm text-navy-900 font-semibold' : 'text-slate-600 hover:text-navy-900'
                }`}
              >
                {m.label}
              </button>
            ))}
          </div>

          {sessionExpired && (
            <div className="mb-4 p-3 rounded-lg bg-amber-50 border border-amber-200 text-amber-800 text-xs">
              Session expired. Sign in again to continue.
            </div>
          )}

          {error && (
            <div role="alert" className="mb-4 p-3 rounded-lg bg-rose-50 border border-rose-200 text-rose-700 text-xs font-medium">
              {error}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            {(mode === 'register-org' || mode === 'register-user') && (
              <>
                <div>
                  <label htmlFor="org-code" className="block text-xs font-semibold text-slate-700 mb-1">
                    Organization Code
                  </label>
                  <input
                    id="org-code"
                    required
                    value={form.organizationCode}
                    onChange={(e) => setForm({ ...form, organizationCode: e.target.value })}
                    placeholder="PATIL-IND"
                    className="w-full px-3.5 py-2 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm focus:ring-2 focus:ring-brand-500 outline-none transition"
                  />
                </div>
                {mode === 'register-org' && (
                  <div>
                    <label htmlFor="org-name" className="block text-xs font-semibold text-slate-700 mb-1">
                      Organization Name
                    </label>
                    <input
                      id="org-name"
                      required
                      value={form.organizationName}
                      onChange={(e) => setForm({ ...form, organizationName: e.target.value })}
                      placeholder="Patil Logistics Pvt. Ltd."
                      className="w-full px-3.5 py-2 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm focus:ring-2 focus:ring-brand-500 outline-none transition"
                    />
                  </div>
                )}
                <div>
                  <label htmlFor="full-name" className="block text-xs font-semibold text-slate-700 mb-1">
                    Full Name
                  </label>
                  <input
                    id="full-name"
                    required
                    value={form.fullName}
                    onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                    placeholder="Rajashri Patil"
                    className="w-full px-3.5 py-2 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm focus:ring-2 focus:ring-brand-500 outline-none transition"
                  />
                </div>
              </>
            )}

            {!(mode === 'forgot' && resetStep === 'confirm') && (
              <div>
                <label htmlFor="auth-email" className="block text-xs font-semibold text-slate-700 mb-1">
                  Work Email
                </label>
                <input
                  id="auth-email"
                  type="email"
                  required
                  value={form.email}
                  onChange={(e) => setForm({ ...form, email: e.target.value })}
                  placeholder="rajashri@company.in"
                  className="w-full px-3.5 py-2 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm focus:ring-2 focus:ring-brand-500 outline-none transition"
                />
              </div>
            )}

            {mode !== 'forgot' && (
              <div>
                <label htmlFor="auth-password" className="block text-xs font-semibold text-slate-700 mb-1">
                  Password
                </label>
                <div className="relative">
                  <input
                    id="auth-password"
                    type={showPassword ? 'text' : 'password'}
                    required
                    minLength={8}
                    value={form.password}
                    onChange={(e) => setForm({ ...form, password: e.target.value })}
                    placeholder="Minimum 8 characters"
                    className="w-full px-3.5 py-2 pr-10 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm focus:ring-2 focus:ring-brand-500 outline-none transition"
                  />
                  <button
                    type="button"
                    aria-label={showPassword ? 'Hide input' : 'Reveal input'}
                    onClick={() => setShowPassword((s) => !s)}
                    className="absolute right-2.5 top-2 p-1 text-slate-400 hover:text-slate-700"
                  >
                    {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>
            )}

            {mode === 'forgot' && resetStep === 'confirm' && (
              <>
                {devResetHint && (
                  <div className="p-2.5 rounded-lg bg-brand-50 border border-blue-200 text-xs text-navy-900">
                    Reset Token: <span className="font-mono font-semibold">{devResetHint}</span>
                  </div>
                )}
                <div>
                  <label htmlFor="reset-token" className="block text-xs font-semibold text-slate-700 mb-1">
                    Reset Token
                  </label>
                  <input
                    id="reset-token"
                    required
                    value={form.resetToken}
                    onChange={(e) => setForm({ ...form, resetToken: e.target.value })}
                    className="w-full px-3.5 py-2 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm font-mono"
                  />
                </div>
                <div>
                  <label htmlFor="new-password" className="block text-xs font-semibold text-slate-700 mb-1">
                    New Password
                  </label>
                  <input
                    id="new-password"
                    type="password"
                    required
                    minLength={8}
                    value={form.newPassword}
                    onChange={(e) => setForm({ ...form, newPassword: e.target.value })}
                    className="w-full px-3.5 py-2 border border-slate-200 bg-slate-50 focus:bg-white rounded-lg text-sm"
                  />
                </div>
              </>
            )}

            <button
              type="submit"
              disabled={loading}
              className="w-full py-2.5 px-4 rounded-lg bg-brand-600 hover:bg-brand-700 active:scale-[0.99] text-white font-semibold text-sm shadow-sm disabled:opacity-50 inline-flex items-center justify-center gap-2 transition"
            >
              <span>
                {loading
                  ? 'Signing in...'
                  : mode === 'login'
                  ? 'Sign In'
                  : mode === 'register-org'
                  ? 'Start 14-day trial'
                  : mode === 'register-user'
                  ? 'Create account'
                  : resetStep === 'request'
                  ? 'Send reset token'
                  : 'Update password'}
              </span>
              {!loading && <ArrowRight className="w-4 h-4" />}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
