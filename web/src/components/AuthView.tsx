import React, { useState } from 'react';
import type { User } from 'firebase/auth';
import { signInWithPopup, signInWithRedirect, signOut } from 'firebase/auth';
import { Eye, EyeOff, KeyRound, Lock, LogIn, LogOut, ShieldCheck, Settings2 } from 'lucide-react';
import {
  DEFAULT_DATABASE_ID,
  DEFAULT_PROJECT_ID,
  getFirebaseServices,
  isFirebaseConfigured,
  resolveFirebaseConfig,
  saveRuntimeFirebaseConfig,
  clearRuntimeFirebaseConfig
} from '../firebase/config';
import { ADMIN_CODE } from '../lib/crypto';
import { loginOrClaimEmployee, registerAdminSession, type CloudAuthResult } from '../firebase/syncService';
import { t } from '../lib/i18n';

export function AuthView({
  firebaseUser,
  isAr,
  onToggleLang,
  sessionNotice,
  onDismissNotice,
  onAuthenticated,
  initialCode = ''
}: {
  firebaseUser: User | null;
  isAr: boolean;
  onToggleLang: () => void;
  sessionNotice: string | null;
  onDismissNotice: () => void;
  onAuthenticated: (res: CloudAuthResult) => void;
  initialCode?: string;
}) {
  const configured = isFirebaseConfigured();
  const currentCfg = resolveFirebaseConfig();

  const [showSetup, setShowSetup] = useState(!configured);
  const [apiKeyInput, setApiKeyInput] = useState(currentCfg.apiKey);
  const [appIdInput, setAppIdInput] = useState(currentCfg.appId);
  const [authDomainInput, setAuthDomainInput] = useState(currentCfg.authDomain);

  const [codeInput, setCodeInput] = useState(initialCode);
  const [passwordInput, setPasswordInput] = useState('');
  const [showPass, setShowPass] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSaveWebConfig = (e: React.FormEvent) => {
    e.preventDefault();
    if (!apiKeyInput.trim() || !appIdInput.trim()) {
      setError(t('يرجى إدخال Web API Key و Web App ID من Firebase Console', 'Please enter Web API Key and Web App ID', isAr));
      return;
    }
    saveRuntimeFirebaseConfig({
      apiKey: apiKeyInput.trim(),
      appId: appIdInput.trim(),
      authDomain: authDomainInput.trim() || `${DEFAULT_PROJECT_ID}.firebaseapp.com`,
      projectId: DEFAULT_PROJECT_ID,
      databaseId: DEFAULT_DATABASE_ID
    });
    window.location.reload();
  };

  const handleGoogleSignIn = async () => {
    const svc = getFirebaseServices();
    if (!svc) return;
    setLoading(true);
    setError(null);
    try {
      await signInWithPopup(svc.auth, svc.googleProvider);
    } catch (err: unknown) {
      const code = (err as { code?: string })?.code || '';
      if (code === 'auth/popup-blocked' || code === 'auth/operation-not-supported-in-this-environment') {
        await signInWithRedirect(svc.auth, svc.googleProvider);
      } else if (code !== 'auth/popup-closed-by-user' && code !== 'auth/cancelled-popup-request') {
        setError((err as Error)?.message || t('تعذر تسجيل الدخول عبر Google', 'Google Sign-In failed', isAr));
      }
    } finally {
      setLoading(false);
    }
  };

  const handleCodeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanCode = codeInput.trim();
    if (!cleanCode) {
      setError(t('أدخل كود الدخول', 'Enter your access code', isAr));
      return;
    }
    if (passwordInput.length < 4) {
      setError(t('كلمة المرور يجب أن لا تقل عن 4 أحرف', 'Password must be at least 4 characters', isAr));
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const result =
        cleanCode === ADMIN_CODE
          ? await registerAdminSession(cleanCode, passwordInput)
          : await loginOrClaimEmployee(cleanCode, passwordInput);
      onAuthenticated(result);
    } catch (err: unknown) {
      setError((err as Error)?.message || t('تعذر تسجيل الدخول', 'Sign-in failed', isAr));
    } finally {
      setLoading(false);
    }
  };

  const handleSignOutGoogle = async () => {
    const svc = getFirebaseServices();
    if (!svc) return;
    await signOut(svc.auth);
  };

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-bg px-4 py-8">
      <div className="w-full max-w-md space-y-4">
        {/* Hero */}
        <div className="hero-card rounded-3xl p-6 text-white shadow-xl">
          <div className="flex items-start justify-between gap-2">
            <div>
              <p className="text-xs font-bold text-teal-200">Attendance Pro | حضور برو Web</p>
              <h1 className="mt-1 text-2xl font-black">
                {t('تسجيل الدخول السحابي الموحد', 'Unified Cloud Sign-In', isAr)}
              </h1>
              <p className="mt-1 text-xs text-white/80">
                {t(
                  'مزامنة فورية مشتركة مع تطبيق Android على نفس قاعدة البيانات والصلاحيات',
                  'Real-time shared workspace synced with Android app & permissions',
                  isAr
                )}
              </p>
            </div>
            <button
              type="button"
              onClick={onToggleLang}
              className="rounded-xl bg-white/15 px-3 py-1.5 text-xs font-bold hover:bg-white/25"
            >
              {isAr ? 'EN' : 'عربي'}
            </button>
          </div>
        </div>

        {sessionNotice && (
          <div className="flex items-start justify-between gap-2 rounded-2xl border border-amber-300 bg-amber-50 p-3 text-xs font-semibold text-amber-900">
            <span>{sessionNotice}</span>
            <button type="button" onClick={onDismissNotice} className="underline">
              {t('إغلاق', 'Dismiss', isAr)}
            </button>
          </div>
        )}

        {error && (
          <div className="rounded-2xl border border-rose-300 bg-rose-50 p-3 text-xs font-bold text-rose-800">
            {error}
          </div>
        )}

        {showSetup ? (
          <form
            onSubmit={handleSaveWebConfig}
            className="space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-md"
          >
            <div className="flex items-center gap-2 text-sm font-extrabold text-primary">
              <Settings2 className="h-4 w-4" />
              <span>{t('ربط إعدادات الويب بمشروع Firebase', 'Connect Web App to Firebase Project', isAr)}</span>
            </div>
            <p className="text-xs leading-relaxed text-text-muted">
              {t(
                `لتشغيل المتصفح على نفس مشروع (${DEFAULT_PROJECT_ID}) وقاعدة (${DEFAULT_DATABASE_ID})، أدخل Web API Key و Web App ID من Firebase Console -> Project Settings -> Add Web App (أو أضفهما في ملف .env):`,
                `Enter Web API Key and Web App ID from Firebase Console -> Project Settings -> Web App for project ${DEFAULT_PROJECT_ID}:`,
                isAr
              )}
            </p>
            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">Web API Key (VITE_FIREBASE_API_KEY)</label>
              <input
                type="text"
                value={apiKeyInput}
                onChange={(e) => setApiKeyInput(e.target.value)}
                placeholder="AIza..."
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm outline-none focus:border-secondary"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">Web App ID (VITE_FIREBASE_APP_ID)</label>
              <input
                type="text"
                value={appIdInput}
                onChange={(e) => setAppIdInput(e.target.value)}
                placeholder="1:894604348246:web:..."
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm outline-none focus:border-secondary"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">Auth Domain</label>
              <input
                type="text"
                value={authDomainInput}
                onChange={(e) => setAuthDomainInput(e.target.value)}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm outline-none focus:border-secondary"
              />
            </div>
            <div className="flex gap-2">
              <button
                type="submit"
                className="flex-1 rounded-xl bg-primary py-2.5 text-sm font-bold text-on-primary hover:opacity-90"
              >
                {t('حفظ والاتصال', 'Save & Connect', isAr)}
              </button>
              {configured && (
                <button
                  type="button"
                  onClick={() => setShowSetup(false)}
                  className="rounded-xl border border-border px-4 py-2.5 text-sm font-bold"
                >
                  {t('إلغاء', 'Cancel', isAr)}
                </button>
              )}
            </div>
          </form>
        ) : !firebaseUser ? (
          <div className="space-y-4 rounded-3xl border border-border bg-surface p-6 text-center shadow-md">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-surface-variant text-secondary">
              <ShieldCheck className="h-8 w-8" />
            </div>
            <div>
              <h2 className="text-lg font-extrabold text-text-main">
                {t('الخطوة 1: تسجيل الدخول بحساب Google', 'Step 1: Sign in with Google', isAr)}
              </h2>
              <p className="mt-1 text-xs text-text-muted">
                {t(
                  'نفس حساب Google المستخدم في تطبيق الأندرويد لربط الجلسة بأمان',
                  'Same Google account used on Android to securely verify your identity',
                  isAr
                )}
              </p>
            </div>
            <button
              type="button"
              disabled={loading}
              onClick={handleGoogleSignIn}
              className="flex w-full items-center justify-center gap-2 rounded-2xl bg-primary px-4 py-3.5 text-sm font-extrabold text-on-primary shadow-md hover:opacity-90 disabled:opacity-50"
            >
              <LogIn className="h-4 w-4" />
              <span>{loading ? t('جاري الاتصال...', 'Connecting...', isAr) : t('متابعة بحساب Google', 'Continue with Google', isAr)}</span>
            </button>
            <button
              type="button"
              onClick={() => setShowSetup(true)}
              className="text-xs font-semibold text-text-muted underline"
            >
              {t('تعديل إعدادات ربط Firebase Web', 'Configure Firebase Web Credentials', isAr)}
            </button>
          </div>
        ) : (
          <form
            onSubmit={handleCodeSubmit}
            className="space-y-4 rounded-3xl border border-border bg-surface p-6 shadow-md"
          >
            <div className="flex items-center justify-between rounded-2xl bg-surface-variant px-3.5 py-2.5">
              <div className="min-w-0">
                <div className="truncate text-xs font-extrabold text-text-main">{firebaseUser.displayName || 'Google User'}</div>
                <div className="truncate text-[11px] text-text-muted">{firebaseUser.email}</div>
              </div>
              <button
                type="button"
                onClick={handleSignOutGoogle}
                className="flex items-center gap-1 rounded-xl border border-border bg-surface px-2.5 py-1.5 text-[11px] font-bold text-rose-600"
              >
                <LogOut className="h-3.5 w-3.5" />
                <span>{t('تغيير', 'Switch', isAr)}</span>
              </button>
            </div>

            <div>
              <h2 className="text-base font-extrabold text-text-main">
                {t('الخطوة 2: أدخل الكود وكلمة المرور', 'Step 2: Enter Code & Password', isAr)}
              </h2>
              <p className="mt-0.5 text-xs text-text-muted">
                {t(
                  'أدخل كود الأدمن أو كود الموظف وسيتم فتح صلاحيتك تلقائياً',
                  'Enter Admin or Employee code; your role opens automatically',
                  isAr
                )}
              </p>
            </div>

            <div>
              <label className="mb-1 flex items-center gap-1.5 text-xs font-bold text-text-muted">
                <KeyRound className="h-3.5 w-3.5" />
                <span>{t('كود الدخول / الموظف', 'Access / Employee Code', isAr)}</span>
              </label>
              <input
                type="text"
                value={codeInput}
                onChange={(e) => setCodeInput(e.target.value)}
                placeholder={t('مثال: 101 أو كود الإدارة', 'e.g. 101 or Admin code', isAr)}
                className="w-full rounded-xl border border-border bg-bg px-3.5 py-3 text-sm font-bold outline-none focus:border-secondary"
              />
            </div>

            <div>
              <label className="mb-1 flex items-center gap-1.5 text-xs font-bold text-text-muted">
                <Lock className="h-3.5 w-3.5" />
                <span>{t('كلمة المرور', 'Password', isAr)}</span>
              </label>
              <div className="relative">
                <input
                  type={showPass ? 'text' : 'password'}
                  value={passwordInput}
                  onChange={(e) => setPasswordInput(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-xl border border-border bg-bg px-3.5 py-3 text-sm outline-none focus:border-secondary"
                />
                <button
                  type="button"
                  onClick={() => setShowPass(!showPass)}
                  className={`absolute top-1/2 -translate-y-1/2 text-text-muted ${isAr ? 'left-3' : 'right-3'}`}
                >
                  {showPass ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={loading}
              className="w-full rounded-2xl bg-secondary py-3.5 text-sm font-extrabold text-on-secondary shadow-md hover:opacity-90 disabled:opacity-50"
            >
              {loading ? t('جاري التحقق...', 'Verifying...', isAr) : t('دخول إلى النظام', 'Enter Workspace', isAr)}
            </button>

            <div className="flex items-center justify-between pt-1 text-[11px] text-text-muted">
              <button
                type="button"
                onClick={() => {
                  clearRuntimeFirebaseConfig();
                  setShowSetup(true);
                }}
                className="underline"
              >
                {t('إعدادات الاتصال', 'Connection Setup', isAr)}
              </button>
              <span>Project: {DEFAULT_PROJECT_ID}</span>
            </div>
          </form>
        )}
      </div>
    </div>
  );
}
