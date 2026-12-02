import React, { useEffect, useMemo, useRef, useState } from 'react';
import { getRedirectResult, onAuthStateChanged, signOut, type User } from 'firebase/auth';
import {
  BarChart3,
  Bell,
  Building2,
  Calculator,
  CalendarCheck,
  CalendarDays,
  Clock,
  Globe,
  History,
  LayoutDashboard,
  Lock,
  Moon,
  Settings,
  Sliders,
  Sun,
  Users,
  Wallet
} from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudDayComment,
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  CloudLeaveAdjustment,
  CloudLeaveBalance,
  CloudLeaveRequest,
  HolidayAuditLogItem,
  MonthlyEmployeeSummary,
  MonthlySalarySnapshot,
  SalaryItem,
  SalaryProfile
} from './types/models';
import { getFirebaseServices } from './firebase/config';
import {
  ensureAdminCode1001AndUnbind441,
  fetchUserLink,
  observeAllComments,
  observeAllEmployeeAccounts,
  observeAllEmployeeMonths,
  observeAllLeaveAdjustments,
  observeAllLeaveBalances,
  observeAllLeaveRequests,
  observeAllSalaryItems,
  observeAllSalaryProfiles,
  observeAllSalarySnapshots,
  observeCompanyPolicy,
  observeHolidayAuditLogs,
  observeMyAllMonths,
  observeMyComments,
  observeMyEmployeeAccount,
  observeMyLeaveAdjustments,
  observeMyLeaveBalances,
  observeMyLeaveRequests,
  observeMySalaryItems,
  observeMySalaryProfile,
  observeMySalarySnapshots,
  pushCompanyPolicyToCloud,
  pushHolidayAuditLogToCloud,
  verifyActiveEmployeeBinding,
  type CloudAuthResult
} from './firebase/syncService';
import {
  ADMIN_CODE,
  BOOTSTRAPPED_ADMIN_EMAIL,
  normalizeEmployeeCode,
  ROLE_ADMIN,
  sha256Password
} from './lib/crypto';
import {
  calculateEmployeeMonthlySummary,
  DEFAULT_SYMBOLS,
  ensureDefaultSymbols,
  resolveSalaryProfileForCode
} from './lib/payroll';
import {
  applyAppIconToDom,
  applyThemeToDom,
  buildIconSvgMarkup,
  getAppIconPreset,
  type AppIconKey,
  type ThemePresetKey
} from './lib/themes';
import { currentYearMonth, t } from './lib/i18n';
import {
  getCachedDriveAccessToken,
  getLastWebDriveBackupTime,
  isWebDriveAutoBackupEnabled,
  uploadJsonBackupToDrive
} from './firebase/driveBackup';
import {
  createEmptyNotificationState,
  evaluateWebAdminNotifications,
  evaluateWebEmployeeNotifications,
  getBrowserNotificationPermission,
  loadNotificationState,
  requestBrowserNotificationPermission,
  saveNotificationState,
  showBrowserNotification,
  type WebNotificationFeedState,
  type WebNotificationItem
} from './lib/notifications';
import { AuthView } from './components/AuthView';
import { NotificationsModal } from './components/NotificationsModal';
import { DashboardView } from './views/DashboardView';
import { EmployeesView } from './views/EmployeesView';
import { CalendarView } from './views/CalendarView';
import { OvertimeView } from './views/OvertimeView';
import { ReportsView } from './views/ReportsView';
import {
  SalaryCalculatorView,
  SalaryHistoryView,
  SalarySettingsView
} from './views/PayrollViews';
import { SettingsView } from './views/SettingsView';
import { LeavesView } from './views/LeavesView';
import { HolidaysView } from './views/HolidaysView';
import {
  getLastHolidaySyncMs,
  isHolidayAutoSyncEnabled,
  loadCachedAuditLogs,
  loadCachedHolidays,
  loadDismissedHolidayKeys,
  saveCachedAuditLogs,
  saveCachedHolidays,
  saveDismissedHolidayKeys,
  setHolidayAutoSyncEnabled,
  syncEgyptHolidaysFromWeb
} from './lib/egyptHolidays';

type TabKey =
  | 'dashboard'
  | 'employees'
  | 'calendar'
  | 'leaves'
  | 'holidays'
  | 'overtime'
  | 'reports'
  | 'salary_calculator'
  | 'salary_settings'
  | 'salary_history'
  | 'settings';

const LS_LANG = 'attpro_lang_v1';
const LS_THEME = 'attpro_theme_v1';
const LS_DARK = 'attpro_dark_v1';
const LS_ICON = 'attpro_icon_v1';
const LS_PIN_HASH = 'attpro_pin_hash_v1';
const LS_PIN_TIMEOUT = 'attpro_pin_timeout_v1';

export default function App() {
  const [isAr, setIsAr] = useState<boolean>(() => localStorage.getItem(LS_LANG) !== 'en');
  const [themePreset, setThemePreset] = useState<ThemePresetKey>(
    () => (localStorage.getItem(LS_THEME) as ThemePresetKey) || 'ROYAL_NAVY'
  );
  const [isDark, setIsDark] = useState<boolean>(() => localStorage.getItem(LS_DARK) === 'true');
  const [appIconPreset, setAppIconPreset] = useState<AppIconKey>(
    () => (localStorage.getItem(LS_ICON) as AppIconKey) || 'DEFAULT'
  );

  const [pinHash, setPinHash] = useState<string>(() => localStorage.getItem(LS_PIN_HASH) || '');
  const [pinTimeoutMins, setPinTimeoutMins] = useState<number>(
    () => Number(localStorage.getItem(LS_PIN_TIMEOUT) || '0') || 0
  );
  const [isLocked, setIsLocked] = useState<boolean>(() => Boolean(localStorage.getItem(LS_PIN_HASH)));
  const [unlockPinInput, setUnlockPinInput] = useState('');
  const [unlockError, setUnlockError] = useState(false);

  const [firebaseUser, setFirebaseUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [session, setSession] = useState<CloudAuthResult | null>(null);
  const [sessionNotice, setSessionNotice] = useState<string | null>(null);

  const [activeTab, setActiveTab] = useState<TabKey>('dashboard');
  const [selectedMonth, setSelectedMonth] = useState<string>(currentYearMonth());
  const [selectedEmpCode, setSelectedEmpCode] = useState<string>('');
  const [targetSalaryCode, setTargetSalaryCode] = useState<string>(ADMIN_CODE);
  const [pendingOpenDate, setPendingOpenDate] = useState<string | null>(null);

  const [accounts, setAccounts] = useState<CloudEmployeeAccount[]>([]);
  const [months, setMonths] = useState<CloudEmployeeMonth[]>([]);
  const [comments, setComments] = useState<CloudDayComment[]>([]);
  const [policy, setPolicy] = useState<CloudCompanyPolicy | null>(null);
  const [salaryProfiles, setSalaryProfiles] = useState<SalaryProfile[]>([]);
  const [salaryItems, setSalaryItems] = useState<SalaryItem[]>([]);
  const [salarySnapshots, setSalarySnapshots] = useState<MonthlySalarySnapshot[]>([]);
  const [leaveRequests, setLeaveRequests] = useState<CloudLeaveRequest[]>([]);
  const [leaveBalances, setLeaveBalances] = useState<CloudLeaveBalance[]>([]);
  const [leaveAdjustments, setLeaveAdjustments] = useState<CloudLeaveAdjustment[]>([]);
  const [holidayAuditLogs, setHolidayAuditLogs] = useState<HolidayAuditLogItem[]>(() => loadCachedAuditLogs());
  const [holidayAutoSync, setHolidayAutoSync] = useState<boolean>(() => isHolidayAutoSyncEnabled());
  const [holidaySyncBusy, setHolidaySyncBusy] = useState(false);
  const [lastHolidaySyncMsState, setLastHolidaySyncMsState] = useState<number>(() => getLastHolidaySyncMs());
  const [lastHolidaySyncSource, setLastHolidaySyncSource] = useState<string>('');
  const [lastHolidaySyncError, setLastHolidaySyncError] = useState<string | null>(null);
  const holidaySyncInFlightRef = useRef(false);
  const policyRef = useRef<CloudCompanyPolicy | null>(null);
  policyRef.current = policy;

  const [notifFeed, setNotifFeed] = useState<WebNotificationFeedState>(() => loadNotificationState());
  const notifFeedRef = useRef<WebNotificationFeedState>(notifFeed);
  notifFeedRef.current = notifFeed;
  const [showNotificationsModal, setShowNotificationsModal] = useState(false);
  const [browserNotifPermission, setBrowserNotifPermission] = useState<NotificationPermission | 'unsupported'>(() =>
    getBrowserNotificationPermission()
  );
  const [adminLeavesLoaded, setAdminLeavesLoaded] = useState(false);
  const [adminCommentsLoaded, setAdminCommentsLoaded] = useState(false);
  const [empAccountLoaded, setEmpAccountLoaded] = useState(false);
  const [empLeavesLoaded, setEmpLeavesLoaded] = useState(false);
  const [empCommentsLoaded, setEmpCommentsLoaded] = useState(false);
  const [empBalancesLoaded, setEmpBalancesLoaded] = useState(false);

  useEffect(() => {
    document.documentElement.lang = isAr ? 'ar' : 'en';
    document.documentElement.dir = isAr ? 'rtl' : 'ltr';
    localStorage.setItem(LS_LANG, isAr ? 'ar' : 'en');
  }, [isAr]);

  useEffect(() => {
    applyThemeToDom(themePreset, isDark);
    localStorage.setItem(LS_THEME, themePreset);
    localStorage.setItem(LS_DARK, String(isDark));
  }, [themePreset, isDark]);

  useEffect(() => {
    applyAppIconToDom(appIconPreset);
    localStorage.setItem(LS_ICON, appIconPreset);
  }, [appIconPreset]);

  // Idle auto-lock timer
  useEffect(() => {
    if (!pinHash || pinTimeoutMins <= 0 || isLocked || !session) return;
    let timer = window.setTimeout(() => setIsLocked(true), pinTimeoutMins * 60 * 1000);
    const resetTimer = () => {
      window.clearTimeout(timer);
      timer = window.setTimeout(() => setIsLocked(true), pinTimeoutMins * 60 * 1000);
    };
    window.addEventListener('pointerdown', resetTimer);
    window.addEventListener('keydown', resetTimer);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener('pointerdown', resetTimer);
      window.removeEventListener('keydown', resetTimer);
    };
  }, [pinHash, pinTimeoutMins, isLocked, session]);

  // Observe Firebase Auth
  useEffect(() => {
    const svc = getFirebaseServices();
    if (!svc) {
      setAuthReady(true);
      return;
    }
    getRedirectResult(svc.auth).catch(() => {});
    const unsub = onAuthStateChanged(svc.auth, async (user) => {
      setFirebaseUser(user);
      if (!user) {
        setSession(null);
        setAuthReady(true);
        return;
      }
      try {
        const link = await fetchUserLink(user.uid);
        const isBootstrappedEmail =
          (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase();
        if (link?.role === ROLE_ADMIN || (isBootstrappedEmail && link?.employeeCode === '441')) {
          if (link?.role !== ROLE_ADMIN || link?.employeeCode !== ADMIN_CODE) {
            await ensureAdminCode1001AndUnbind441().catch(() => {});
          }
          setSession({
            role: ROLE_ADMIN,
            employeeCode: ADMIN_CODE,
            displayName: user.displayName || 'Admin',
            resetVersion: 0
          });
          setTargetSalaryCode(ADMIN_CODE);
        } else if (link?.role === 'EMPLOYEE' && link.employeeCode) {
          const validAcc = await verifyActiveEmployeeBinding(link.employeeCode, user.uid);
          if (validAcc) {
            setSession({
              role: 'EMPLOYEE',
              employeeCode: validAcc.employeeCode,
              displayName: validAcc.employeeName,
              resetVersion: validAcc.resetVersion || 0
            });
            setSelectedEmpCode(validAcc.employeeCode);
            setTargetSalaryCode(validAcc.employeeCode);
          } else {
            setSession(null);
            setSessionNotice(
              t(
                'تم فك ربط حسابك أو إعادة ضبط كلمة المرور من الأدمن. أدخل كودك وكلمة المرور الجديدة.',
                'Your account binding or password was reset by Admin. Please sign in with your code.',
                isAr
              )
            );
          }
        }
      } catch {
        setSession(null);
      } finally {
        setAuthReady(true);
      }
    });
    return () => unsub();
  }, []);

  // Live Firestore subscriptions scoped cleanly by role
  useEffect(() => {
    setAdminLeavesLoaded(false);
    setAdminCommentsLoaded(false);
    setEmpAccountLoaded(false);
    setEmpLeavesLoaded(false);
    setEmpCommentsLoaded(false);
    setEmpBalancesLoaded(false);

    if (!session || !firebaseUser) return;
    const unsubs: Array<() => void> = [];
    unsubs.push(observeCompanyPolicy(setPolicy));
    unsubs.push(
      observeHolidayAuditLogs((logs) => {
        setHolidayAuditLogs(logs);
        if (logs.length > 0) {
          saveCachedAuditLogs(logs);
        }
      })
    );

    if (session.role === ROLE_ADMIN) {
      unsubs.push(
        observeAllEmployeeAccounts((list) => {
          setAccounts(list);
          setSelectedEmpCode((prev) => prev || list[0]?.employeeCode || '');
        })
      );
      unsubs.push(observeAllEmployeeMonths(setMonths));
      unsubs.push(
        observeAllComments((list) => {
          setComments(list);
          setAdminCommentsLoaded(true);
        })
      );
      unsubs.push(
        observeAllLeaveRequests((list) => {
          setLeaveRequests(list);
          setAdminLeavesLoaded(true);
        })
      );
      unsubs.push(observeAllLeaveBalances(setLeaveBalances));
      unsubs.push(observeAllLeaveAdjustments(setLeaveAdjustments));
      unsubs.push(observeAllSalaryProfiles(setSalaryProfiles));
      unsubs.push(observeAllSalaryItems(setSalaryItems));
      unsubs.push(observeAllSalarySnapshots(setSalarySnapshots));
    } else {
      const code = normalizeEmployeeCode(session.employeeCode);
      unsubs.push(
        observeMyEmployeeAccount(code, (acc) => {
          if (!acc || !acc.active || acc.claimedUid !== firebaseUser.uid || (acc.resetVersion || 0) !== session.resetVersion) {
            setSession(null);
            setSessionNotice(
              t(
                'تم تحديث أو إيقاف حسابك من الإدارة، يرجى إعادة التحقق من الدخول.',
                'Your account status was changed by Admin. Please re-authenticate.',
                isAr
              )
            );
            return;
          }
          setAccounts([acc]);
          setSelectedEmpCode(acc.employeeCode);
          setEmpAccountLoaded(true);
        })
      );
      unsubs.push(observeMyAllMonths(code, setMonths));
      unsubs.push(
        observeMyComments(firebaseUser.uid, (list) => {
          setComments(list);
          setEmpCommentsLoaded(true);
        })
      );
      unsubs.push(
        observeMyLeaveRequests(code, (list) => {
          setLeaveRequests(list);
          setEmpLeavesLoaded(true);
        })
      );
      unsubs.push(
        observeMyLeaveBalances(code, (list) => {
          setLeaveBalances(list);
          setEmpBalancesLoaded(true);
        })
      );
      unsubs.push(observeMyLeaveAdjustments(code, setLeaveAdjustments));
      unsubs.push(
        observeMySalaryProfile(code, (prof) => {
          setSalaryProfiles(prof ? [prof] : []);
        })
      );
      unsubs.push(observeMySalaryItems(code, setSalaryItems));
      unsubs.push(observeMySalarySnapshots(code, setSalarySnapshots));
    }

    return () => unsubs.forEach((u) => u());
  }, [session?.role, session?.employeeCode, session?.resetVersion, firebaseUser?.uid]);

  // Automatic daily Google Drive backup on Web when Admin has an active cached Drive session token
  useEffect(() => {
    if (session?.role !== ROLE_ADMIN) return;
    if (!isWebDriveAutoBackupEnabled()) return;
    if (!getCachedDriveAccessToken()) return;
    if (accounts.length === 0 && months.length === 0) return;
    const lastMs = getLastWebDriveBackupTime();
    const oneDayMs = 24 * 60 * 60 * 1000;
    if (lastMs > 0 && Date.now() - lastMs < oneDayMs) return;

    const timer = window.setTimeout(() => {
      const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
      uploadJsonBackupToDrive(
        {
          exportedAt: new Date().toISOString(),
          policy,
          accounts,
          months,
          comments,
          salaryProfiles,
          salaryItems,
          salarySnapshots
        },
        `AttendancePro_Web_Auto_${stamp}.json`,
        true
      ).catch(() => {
        // Silent background attempt; manual upload or re-link handles expired sessions
      });
    }, 4000);

    return () => window.clearTimeout(timer);
  }, [session?.role, accounts, months, comments, policy, salaryProfiles, salaryItems, salarySnapshots]);

  // Persist official holidays locally for resilient offline mode
  useEffect(() => {
    if (!policy) return;
    if (Array.isArray(policy.holidays)) {
      saveCachedHolidays(policy.holidays);
    }
    if (Array.isArray(policy.dismissedHolidayKeys)) {
      saveDismissedHolidayKeys(policy.dismissedHolidayKeys);
    }
    if (typeof policy.lastHolidaySyncMs === 'number' && policy.lastHolidaySyncMs > lastHolidaySyncMsState) {
      setLastHolidaySyncMsState(policy.lastHolidaySyncMs);
    }
  }, [policy]);

  const effectivePolicy: CloudCompanyPolicy | null = useMemo(() => {
    if (policy) return policy;
    const cached = loadCachedHolidays();
    if (cached.length === 0) return null;
    return {
      companyName: 'Attendance Pro',
      standardCheckInTime: '08:00',
      standardCheckOutTime: '17:00',
      weeklyRestDays: [6, 7],
      holidays: cached,
      symbols: DEFAULT_SYMBOLS,
      adminAnnouncement: '',
      dismissedHolidayKeys: loadDismissedHolidayKeys(),
      lastHolidaySyncMs: getLastHolidaySyncMs(),
      updatedByAdminUid: ''
    };
  }, [policy]);

  const runEgyptHolidaySync = async (manual: boolean) => {
    if (holidaySyncInFlightRef.current) return;
    if (typeof navigator !== 'undefined' && !navigator.onLine) {
      if (manual) {
        setLastHolidaySyncError(
          t('لا يوجد اتصال بالإنترنت — يتم استخدام النسخة المحفوظة محلياً.', 'Offline — using local cached holidays.', isAr)
        );
      }
      return;
    }
    holidaySyncInFlightRef.current = true;
    setHolidaySyncBusy(true);
    setLastHolidaySyncError(null);
    try {
      const curPolicy = policyRef.current;
      const existingHolidays = curPolicy?.holidays || loadCachedHolidays();
      const dismissedKeys = curPolicy?.dismissedHolidayKeys?.length
        ? curPolicy.dismissedHolidayKeys
        : loadDismissedHolidayKeys();
      const adminLabel =
        firebaseUser?.displayName || firebaseUser?.email?.split('@')[0] || `المسؤول (${ADMIN_CODE})`;

      const res = await syncEgyptHolidaysFromWeb({
        existingHolidays,
        dismissedKeys,
        adminName: manual ? adminLabel : 'المزامنة التلقائية'
      });

      if (res.sourcesSucceeded.length > 0) {
        setLastHolidaySyncMsState(res.syncedAtMs);
        setLastHolidaySyncSource(res.sourcesSucceeded.join(' + '));
      } else if (manual) {
        setLastHolidaySyncError(
          t(
            'تعذر الوصول لمصادر العطلات الرسمية حالياً. تم الإبقاء على النسخة المحلية.',
            'Could not reach official holiday sources. Keeping cached copy.',
            isAr
          )
        );
      }

      const hasDelta =
        res.outcome.addedCount > 0 || res.outcome.updatedCount > 0 || res.outcome.shiftedCount > 0;
      if (session?.role === ROLE_ADMIN && res.sourcesSucceeded.length > 0 && (hasDelta || !curPolicy?.lastHolidaySyncMs)) {
        await pushCompanyPolicyToCloud({
          companyName: curPolicy?.companyName || 'Attendance Pro',
          standardCheckInTime: curPolicy?.standardCheckInTime || '08:00',
          standardCheckOutTime: curPolicy?.standardCheckOutTime || '17:00',
          weeklyRestDays: curPolicy?.weeklyRestDays?.length ? curPolicy.weeklyRestDays : [6, 7],
          holidays: res.outcome.mergedHolidays,
          symbols: ensureDefaultSymbols(curPolicy?.symbols),
          adminAnnouncement: curPolicy?.adminAnnouncement || '',
          dismissedHolidayKeys: dismissedKeys,
          lastHolidaySyncMs: res.syncedAtMs
        });
        if (res.outcome.auditLogs.length > 0) {
          const batchLogs = res.outcome.auditLogs.slice(0, 25);
          await Promise.all(batchLogs.map((entry) => pushHolidayAuditLogToCloud(entry).catch(() => {})));
          const localLogs = loadCachedAuditLogs();
          const stamped = batchLogs.map((l, idx) => ({ ...l, id: `local_${res.syncedAtMs}_${idx}` }));
          saveCachedAuditLogs([...stamped, ...localLogs]);
          setHolidayAuditLogs([...stamped, ...localLogs].slice(0, 200));
        }
      }
    } catch (err) {
      if (manual) {
        setLastHolidaySyncError(err instanceof Error ? err.message : 'Sync failed');
      }
    } finally {
      holidaySyncInFlightRef.current = false;
      setHolidaySyncBusy(false);
    }
  };

  // Automatic startup, reconnect, and 12-hour periodic sync for official Egyptian holidays
  useEffect(() => {
    if (session?.role !== ROLE_ADMIN || !holidayAutoSync) return;
    const twelveHoursMs = 12 * 60 * 60 * 1000;
    const startupTimer = window.setTimeout(() => {
      const last = policyRef.current?.lastHolidaySyncMs || getLastHolidaySyncMs();
      const curHolidays = policyRef.current?.holidays || loadCachedHolidays();
      if (curHolidays.length === 0 || last <= 0 || Date.now() - last >= twelveHoursMs) {
        void runEgyptHolidaySync(false);
      }
    }, 1800);

    const onOnline = () => {
      void runEgyptHolidaySync(false);
    };
    window.addEventListener('online', onOnline);
    const interval = window.setInterval(() => {
      if (navigator.onLine) {
        void runEgyptHolidaySync(false);
      }
    }, twelveHoursMs);

    return () => {
      window.clearTimeout(startupTimer);
      window.removeEventListener('online', onOnline);
      window.clearInterval(interval);
    };
  }, [session?.role, holidayAutoSync, firebaseUser?.uid]);

  const summaries: MonthlyEmployeeSummary[] = useMemo(() => {
    const activeSymbols = ensureDefaultSymbols(effectivePolicy?.symbols);
    const weeklyRestDays = effectivePolicy?.weeklyRestDays?.length ? effectivePolicy.weeklyRestDays : [6, 7];
    const holidays = effectivePolicy?.holidays || [];
    const checkInStd = effectivePolicy?.standardCheckInTime || '08:00';
    const checkOutStd = effectivePolicy?.standardCheckOutTime || '17:00';
    return accounts.map((acc) => {
      const records =
        months.find((m) => m.employeeCode === acc.employeeCode && m.month === selectedMonth)?.records || [];
      const profile = resolveSalaryProfileForCode(acc.employeeCode, salaryProfiles, 0);
      return calculateEmployeeMonthlySummary({
        account: acc,
        month: selectedMonth,
        records,
        weeklyRestDays,
        holidays,
        standardCheckInTime: checkInStd,
        standardCheckOutTime: checkOutStd,
        salaryProfile: profile,
        symbols: activeSymbols
      });
    });
  }, [accounts, months, selectedMonth, effectivePolicy, salaryProfiles]);

  const handleSavePinSettings = async (pin: string | null, timeoutMins: number) => {
    if (pin === null) {
      localStorage.removeItem(LS_PIN_HASH);
      localStorage.setItem(LS_PIN_TIMEOUT, '0');
      setPinHash('');
      setPinTimeoutMins(0);
      setIsLocked(false);
    } else {
      const h = await sha256Password('PIN', pin);
      localStorage.setItem(LS_PIN_HASH, h);
      localStorage.setItem(LS_PIN_TIMEOUT, String(timeoutMins));
      setPinHash(h);
      setPinTimeoutMins(timeoutMins);
    }
  };

  const currentScopeKey = session
    ? `${session.role}:${normalizeEmployeeCode(session.employeeCode)}`
    : '';

  const openNotification = (item: WebNotificationItem) => {
    const prev = notifFeedRef.current;
    const next: WebNotificationFeedState = {
      ...prev,
      notifications: prev.notifications.map((n) => (n.id === item.id ? { ...n, isRead: true } : n))
    };
    notifFeedRef.current = next;
    saveNotificationState(next);
    setNotifFeed(next);
    setShowNotificationsModal(false);
    if (item.targetEmployeeCode) {
      setSelectedEmpCode(item.targetEmployeeCode);
      setTargetSalaryCode(item.targetEmployeeCode);
    }
    if (item.targetDate) {
      setSelectedMonth(item.targetDate.slice(0, 7));
      setPendingOpenDate(item.targetDate);
    }
    setActiveTab(item.targetTab as TabKey);
  };

  const markAllNotificationsRead = () => {
    const prev = notifFeedRef.current;
    const next: WebNotificationFeedState = {
      ...prev,
      notifications: prev.notifications.map((n) => ({ ...n, isRead: true }))
    };
    notifFeedRef.current = next;
    saveNotificationState(next);
    setNotifFeed(next);
  };

  const clearAllNotifications = () => {
    const prev = notifFeedRef.current;
    const next: WebNotificationFeedState = {
      ...prev,
      notifications: []
    };
    notifFeedRef.current = next;
    saveNotificationState(next);
    setNotifFeed(next);
  };

  // Evaluate Admin notifications on live Firestore snapshots
  useEffect(() => {
    if (!session || !firebaseUser || session.role !== ROLE_ADMIN) return;
    if (!adminLeavesLoaded || !adminCommentsLoaded) return;
    const outcome = evaluateWebAdminNotifications({
      previousState: notifFeedRef.current,
      scopeKey: currentScopeKey,
      leaveRequests,
      comments
    });
    notifFeedRef.current = outcome.nextState;
    saveNotificationState(outcome.nextState);
    setNotifFeed(outcome.nextState);
    outcome.newlyTriggered.forEach((item) => {
      showBrowserNotification(item, isAr, () => openNotification(item));
    });
  }, [session?.role, currentScopeKey, firebaseUser?.uid, adminLeavesLoaded, adminCommentsLoaded, leaveRequests, comments, isAr]);

  // Evaluate Employee notifications across all Admin-controlled collections
  useEffect(() => {
    if (!session || !firebaseUser || session.role !== 'EMPLOYEE') return;
    if (!empAccountLoaded || !empLeavesLoaded || !empCommentsLoaded || !empBalancesLoaded) return;
    const code = normalizeEmployeeCode(session.employeeCode);
    const myAcc = accounts.find((a) => normalizeEmployeeCode(a.employeeCode) === code) || null;
    if (!myAcc) return;

    const outcome = evaluateWebEmployeeNotifications({
      previousState: notifFeedRef.current,
      scopeKey: currentScopeKey,
      currentUid: firebaseUser.uid,
      symbols: effectivePolicy?.symbols,
      account: myAcc,
      months,
      policy: effectivePolicy,
      leaveRequests,
      leaveBalances,
      leaveAdjustments,
      comments,
      salaryProfiles,
      salaryItems,
      salarySnapshots
    });
    notifFeedRef.current = outcome.nextState;
    saveNotificationState(outcome.nextState);
    setNotifFeed(outcome.nextState);
    outcome.newlyTriggered.forEach((item) => {
      showBrowserNotification(item, isAr, () => openNotification(item));
    });
  }, [
    session?.role,
    session?.employeeCode,
    currentScopeKey,
    firebaseUser?.uid,
    empAccountLoaded,
    empLeavesLoaded,
    empCommentsLoaded,
    empBalancesLoaded,
    accounts,
    months,
    effectivePolicy,
    leaveRequests,
    leaveBalances,
    leaveAdjustments,
    comments,
    salaryProfiles,
    salaryItems,
    salarySnapshots,
    isAr
  ]);

  const scopedNotifications = useMemo(
    () => (currentScopeKey && notifFeed.scopeKey === currentScopeKey ? notifFeed.notifications : []),
    [notifFeed, currentScopeKey]
  );
  const unreadNotifications = useMemo(
    () => scopedNotifications.filter((n) => !n.isRead),
    [scopedNotifications]
  );
  const unreadNotificationsCount = unreadNotifications.length;
  const unreadByTab = useMemo(() => {
    const counts: Record<string, number> = {};
    for (const item of unreadNotifications) {
      counts[item.targetTab] = (counts[item.targetTab] || 0) + 1;
    }
    return counts;
  }, [unreadNotifications]);

  // Sync browser tab title with unread notification badge count
  useEffect(() => {
    if (session && unreadNotificationsCount > 0) {
      document.title = `(${unreadNotificationsCount}) Attendance Pro`;
    } else {
      document.title = 'Attendance Pro';
    }
  }, [session, unreadNotificationsCount]);

  const handleSignOut = async () => {
    const svc = getFirebaseServices();
    if (svc) await signOut(svc.auth);
    const cleared = createEmptyNotificationState();
    saveNotificationState(cleared);
    setNotifFeed(cleared);
    setSession(null);
  };

  if (!authReady) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-bg text-sm font-bold text-text-muted">
        {t('جاري الاتصال السحابي...', 'Connecting to Firebase...', isAr)}
      </div>
    );
  }

  if (!session) {
    return (
      <AuthView
        firebaseUser={firebaseUser}
        isAr={isAr}
        onToggleLang={() => setIsAr((v) => !v)}
        sessionNotice={sessionNotice}
        onDismissNotice={() => setSessionNotice(null)}
        onAuthenticated={(res) => {
          setSession(res);
          if (res.role === ROLE_ADMIN) {
            setTargetSalaryCode(ADMIN_CODE);
          } else {
            setSelectedEmpCode(res.employeeCode);
            setTargetSalaryCode(res.employeeCode);
          }
          setActiveTab('dashboard');
        }}
      />
    );
  }

  const isAdmin = session.role === ROLE_ADMIN;
  const myEmpAccount = accounts.find((a) => normalizeEmployeeCode(a.employeeCode) === normalizeEmployeeCode(session.employeeCode));
  const canEditOwnSalary = isAdmin || Boolean(myEmpAccount?.canEditSalary);
  const pendingLeaveCount = isAdmin ? leaveRequests.filter((r) => r.status === 'PENDING').length : 0;
  const leavesBadgeCount = isAdmin
    ? Math.max(pendingLeaveCount, unreadByTab.leaves || 0)
    : unreadByTab.leaves || 0;

  const allNavItems: Array<{ key: TabKey; labelAr: string; labelEn: string; icon: React.ReactNode; adminOnly?: boolean; badge?: number }> = [
    { key: 'dashboard', labelAr: 'الرئيسية', labelEn: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, badge: unreadByTab.dashboard || 0 },
    { key: 'employees', labelAr: 'الموظفون', labelEn: 'Employees', icon: <Users className="h-4 w-4" />, adminOnly: true },
    { key: 'calendar', labelAr: 'الحضور', labelEn: 'Calendar', icon: <CalendarDays className="h-4 w-4" />, badge: unreadByTab.calendar || 0 },
    { key: 'leaves', labelAr: 'الإجازات', labelEn: 'Leaves', icon: <CalendarCheck className="h-4 w-4" />, badge: leavesBadgeCount },
    { key: 'holidays', labelAr: 'العطلات الرسمية', labelEn: 'Holidays', icon: <Building2 className="h-4 w-4" /> },
    { key: 'overtime', labelAr: 'الإضافي', labelEn: 'Overtime', icon: <Clock className="h-4 w-4" /> },
    { key: 'salary_calculator', labelAr: 'حاسبة المرتب', labelEn: 'Calculator', icon: <Calculator className="h-4 w-4" /> },
    { key: 'salary_settings', labelAr: 'إعدادات المرتب', labelEn: 'Salary Rules', icon: <Sliders className="h-4 w-4" />, badge: unreadByTab.salary_settings || 0 },
    { key: 'salary_history', labelAr: 'سجل الرواتب', labelEn: 'Payslips', icon: <History className="h-4 w-4" />, badge: unreadByTab.salary_history || 0 },
    { key: 'reports', labelAr: 'التقارير', labelEn: 'Reports', icon: <BarChart3 className="h-4 w-4" /> },
    { key: 'settings', labelAr: 'الإعدادات', labelEn: 'Settings', icon: <Settings className="h-4 w-4" /> }
  ];
  const navItems = allNavItems.filter((item) => !item.adminOnly || isAdmin);

  return (
    <div className="min-h-screen bg-bg text-text-main">
      {/* PIN Lock Screen */}
      {isLocked && pinHash && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-bg/95 p-4 backdrop-blur-md">
          <div className="w-full max-w-sm space-y-4 rounded-3xl border border-border bg-surface p-6 text-center shadow-2xl">
            <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-primary text-on-primary">
              <Lock className="h-7 w-7" />
            </div>
            <h2 className="text-lg font-black">{t('الجلسة مقفولة', 'Session Locked', isAr)}</h2>
            <input
              type="password"
              value={unlockPinInput}
              onChange={(e) => {
                setUnlockPinInput(e.target.value);
                setUnlockError(false);
              }}
              placeholder="PIN"
              className="w-full rounded-xl border border-border bg-bg px-4 py-3 text-center text-lg font-black tracking-widest"
            />
            {unlockError && <p className="text-xs font-bold text-rose-600">{t('رمز PIN غير صحيح', 'Incorrect PIN', isAr)}</p>}
            <button
              type="button"
              onClick={async () => {
                const h = await sha256Password('PIN', unlockPinInput.trim());
                if (h === pinHash) {
                  setIsLocked(false);
                  setUnlockPinInput('');
                } else {
                  setUnlockError(true);
                }
              }}
              className="w-full rounded-xl bg-primary py-3 text-sm font-bold text-on-primary"
            >
              {t('فتح القفل', 'Unlock', isAr)}
            </button>
          </div>
        </div>
      )}

      {/* Top Sticky Bar */}
      <header className="no-print sticky top-0 z-30 border-b border-border bg-surface/90 backdrop-blur-md">
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-3 px-4 py-3">
          <div className="flex items-center gap-2.5">
            <div
              className="h-9 w-9 shrink-0 overflow-hidden shadow"
              dangerouslySetInnerHTML={{ __html: buildIconSvgMarkup(getAppIconPreset(appIconPreset)) }}
            />
            <div>
              <div className="text-sm font-black leading-tight text-text-main">
                {policy?.companyName || 'Attendance Pro'}
              </div>
              <div className="text-[11px] font-semibold text-text-muted">
                {isAdmin ? t(`بوابة الأدمن (${ADMIN_CODE})`, `Admin Web Portal (${ADMIN_CODE})`, isAr) : `${session.displayName} (${session.employeeCode})`}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => setShowNotificationsModal(true)}
              className="relative flex h-9 w-9 items-center justify-center rounded-xl border border-border bg-surface-variant"
              aria-label={t('الإشعارات', 'Notifications', isAr)}
              title={t('الإشعارات', 'Notifications', isAr)}
            >
              <Bell className="h-4 w-4 text-primary" />
              {unreadNotificationsCount > 0 && (
                <span className="absolute -end-1.5 -top-1.5 inline-flex h-4 min-w-[16px] items-center justify-center rounded-full bg-rose-600 px-1 text-[9px] font-black text-white shadow">
                  {unreadNotificationsCount > 99 ? '99+' : unreadNotificationsCount}
                </span>
              )}
            </button>
            <button
              type="button"
              onClick={() => setIsAr((v) => !v)}
              className="flex h-9 items-center gap-1 rounded-xl border border-border bg-surface-variant px-2.5 text-xs font-bold"
              title="AR/EN"
            >
              <Globe className="h-3.5 w-3.5 text-secondary" />
              <span>{isAr ? 'EN' : 'ع'}</span>
            </button>
            <button
              type="button"
              onClick={() => setIsDark((v) => !v)}
              className="flex h-9 w-9 items-center justify-center rounded-xl border border-border bg-surface-variant"
              aria-label="Toggle theme"
            >
              {isDark ? <Sun className="h-4 w-4 text-amber-500" /> : <Moon className="h-4 w-4 text-indigo-600" />}
            </button>
            {pinHash && (
              <button
                type="button"
                onClick={() => setIsLocked(true)}
                className="flex h-9 w-9 items-center justify-center rounded-xl border border-border bg-surface-variant"
                aria-label="Lock"
              >
                <Lock className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>
      </header>

      {/* Main Responsive Container */}
      <div className="mx-auto flex max-w-7xl gap-5 px-4 pb-24 pt-5 md:pb-8">
        {/* Desktop Sidebar */}
        <aside className="no-print hidden w-60 shrink-0 md:flex md:flex-col md:gap-1.5">
          <div className="sticky top-20 space-y-1 rounded-3xl border border-border bg-surface p-3 shadow-sm">
            {navItems.map((item) => {
              const active = activeTab === item.key;
              return (
                <button
                  key={item.key}
                  type="button"
                  onClick={() => setActiveTab(item.key)}
                  className={`flex w-full items-center justify-between gap-2.5 rounded-2xl px-3.5 py-2.5 text-xs font-extrabold transition ${
                    active ? 'bg-primary text-on-primary shadow-sm' : 'text-text-main hover:bg-surface-variant'
                  }`}
                >
                  <span className="flex items-center gap-2.5">
                    {item.icon}
                    <span>{isAr ? item.labelAr : item.labelEn}</span>
                  </span>
                  {item.badge !== undefined && item.badge > 0 && (
                    <span className="inline-flex h-5 min-w-[20px] items-center justify-center rounded-full bg-rose-600 px-1.5 text-[10px] font-black text-white">
                      {item.badge}
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </aside>

        {/* Workspace Content */}
        <main className="min-w-0 flex-1">
          {/* Mobile quick horizontal pill strip for Salary / Overtime / Reports / Settings */}
          <div className="no-print mb-4 flex gap-1.5 overflow-x-auto pb-1 md:hidden">
            {navItems.map((item) => (
              <button
                key={item.key}
                type="button"
                onClick={() => setActiveTab(item.key)}
                className={`inline-flex shrink-0 items-center gap-1.5 rounded-full border px-3 py-1.5 text-xs font-bold ${
                  activeTab === item.key ? 'border-primary bg-primary text-on-primary' : 'border-border bg-surface text-text-main'
                }`}
              >
                {item.icon}
                <span>{isAr ? item.labelAr : item.labelEn}</span>
                {item.badge !== undefined && item.badge > 0 && (
                  <span className="inline-flex h-4 min-w-[16px] items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-black text-white">
                    {item.badge}
                  </span>
                )}
              </button>
            ))}
          </div>

          {activeTab === 'dashboard' && (
            <DashboardView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              comments={comments}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              salarySnapshots={salarySnapshots}
              selectedMonth={selectedMonth}
              onSelectMonth={setSelectedMonth}
              summaries={summaries}
              onNavigate={(tab, code) => {
                if (code) setTargetSalaryCode(code);
                setActiveTab(tab as TabKey);
              }}
              onOpenCommentDay={(empCode, date) => {
                setSelectedEmpCode(empCode);
                setSelectedMonth(date.slice(0, 7));
                setPendingOpenDate(date);
                setActiveTab('calendar');
              }}
              onLockNow={() => setIsLocked(true)}
              pinEnabled={Boolean(pinHash)}
              unreadNotifications={unreadNotifications}
              onOpenNotification={openNotification}
              onOpenNotificationsModal={() => setShowNotificationsModal(true)}
              onMarkAllNotificationsRead={markAllNotificationsRead}
            />
          )}

          {activeTab === 'employees' && isAdmin && (
            <EmployeesView
              isAr={isAr}
              accounts={accounts}
              months={months}
              selectedMonth={selectedMonth}
              salaryProfiles={salaryProfiles}
              salarySnapshots={salarySnapshots}
            />
          )}

          {activeTab === 'calendar' && (
            <CalendarView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              comments={comments}
              leaveRequests={leaveRequests}
              salaryProfiles={salaryProfiles}
              selectedMonth={selectedMonth}
              onSelectMonth={setSelectedMonth}
              selectedEmpCode={selectedEmpCode}
              onSelectEmpCode={setSelectedEmpCode}
              pendingOpenDate={pendingOpenDate}
              onConsumePendingDate={() => setPendingOpenDate(null)}
              onOpenCalculator={(code) => {
                setTargetSalaryCode(code);
                setActiveTab('salary_calculator');
              }}
            />
          )}

          {activeTab === 'leaves' && (
            <LeavesView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              employeeName={session.displayName}
              adminDisplayName={firebaseUser?.displayName || firebaseUser?.email?.split('@')[0] || `المسؤول (${ADMIN_CODE})`}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              salaryProfiles={salaryProfiles}
              leaveRequests={leaveRequests}
              leaveBalances={leaveBalances}
              leaveAdjustments={leaveAdjustments}
              onOpenHolidays={() => setActiveTab('holidays')}
            />
          )}

          {activeTab === 'holidays' && (
            <HolidaysView
              isAr={isAr}
              isAdmin={isAdmin}
              adminDisplayName={firebaseUser?.displayName || firebaseUser?.email?.split('@')[0] || `المسؤول (${ADMIN_CODE})`}
              policy={effectivePolicy}
              auditLogs={holidayAuditLogs}
              leaveRequests={leaveRequests}
              autoSyncEnabled={holidayAutoSync}
              onToggleAutoSync={(enabled) => {
                setHolidayAutoSync(enabled);
                setHolidayAutoSyncEnabled(enabled);
              }}
              syncBusy={holidaySyncBusy}
              lastSyncMs={effectivePolicy?.lastHolidaySyncMs || lastHolidaySyncMsState}
              lastSyncSource={lastHolidaySyncSource}
              lastSyncError={lastHolidaySyncError}
              onSyncNow={() => runEgyptHolidaySync(true)}
            />
          )}

          {activeTab === 'overtime' && (
            <OvertimeView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              salarySnapshots={salarySnapshots}
              selectedMonth={selectedMonth}
              onSelectMonth={setSelectedMonth}
              summaries={summaries}
              onOpenCalculator={(code) => {
                setTargetSalaryCode(code);
                setActiveTab('salary_calculator');
              }}
            />
          )}

          {activeTab === 'salary_calculator' && (
            <SalaryCalculatorView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              salarySnapshots={salarySnapshots}
              selectedMonth={selectedMonth}
              onSelectMonth={setSelectedMonth}
              targetCode={targetSalaryCode}
              onSelectTargetCode={setTargetSalaryCode}
            />
          )}

          {activeTab === 'salary_settings' && (
            <SalarySettingsView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              canEditSalary={canEditOwnSalary}
              accounts={accounts}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              targetCode={targetSalaryCode}
              onSelectTargetCode={setTargetSalaryCode}
            />
          )}

          {activeTab === 'salary_history' && (
            <SalaryHistoryView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              canEditSalary={canEditOwnSalary}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              salarySnapshots={salarySnapshots}
              selectedMonth={selectedMonth}
              targetCode={targetSalaryCode}
              onSelectTargetCode={setTargetSalaryCode}
            />
          )}

          {activeTab === 'reports' && (
            <ReportsView
              isAr={isAr}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              accounts={accounts}
              months={months}
              policy={effectivePolicy}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              salarySnapshots={salarySnapshots}
              selectedMonth={selectedMonth}
              onSelectMonth={setSelectedMonth}
              summaries={summaries}
            />
          )}

          {activeTab === 'settings' && (
            <SettingsView
              isAr={isAr}
              onToggleLang={() => setIsAr((v) => !v)}
              isDark={isDark}
              onToggleDark={() => setIsDark((v) => !v)}
              themePreset={themePreset}
              onSelectTheme={setThemePreset}
              appIconPreset={appIconPreset}
              onSelectAppIcon={setAppIconPreset}
              isAdmin={isAdmin}
              employeeCode={session.employeeCode}
              userEmail={firebaseUser?.email || ''}
              policy={effectivePolicy}
              accounts={accounts}
              months={months}
              comments={comments}
              salaryProfiles={salaryProfiles}
              salaryItems={salaryItems}
              salarySnapshots={salarySnapshots}
              pinEnabled={Boolean(pinHash)}
              pinTimeoutMins={pinTimeoutMins}
              onSavePinSettings={handleSavePinSettings}
              onSignOut={handleSignOut}
              onOpenHolidays={() => setActiveTab('holidays')}
            />
          )}
        </main>
      </div>

      {/* Mobile Bottom Navigation Bar */}
      <nav className="no-print fixed bottom-0 left-0 right-0 z-30 flex items-center justify-around border-t border-border bg-surface/95 px-2 py-2 backdrop-blur-md md:hidden">
        {[
          { key: 'dashboard' as TabKey, labelAr: 'الرئيسية', labelEn: 'Home', icon: <LayoutDashboard className="h-4 w-4" />, badge: unreadByTab.dashboard || 0 },
          ...(isAdmin ? [{ key: 'employees' as TabKey, labelAr: 'الموظفون', labelEn: 'Staff', icon: <Users className="h-4 w-4" />, badge: 0 }] : []),
          { key: 'calendar' as TabKey, labelAr: 'الحضور', labelEn: 'Calendar', icon: <CalendarDays className="h-4 w-4" />, badge: unreadByTab.calendar || 0 },
          { key: 'leaves' as TabKey, labelAr: 'الإجازات', labelEn: 'Leaves', icon: <CalendarCheck className="h-4 w-4" />, badge: leavesBadgeCount },
          { key: 'salary_calculator' as TabKey, labelAr: 'المرتب', labelEn: 'Payroll', icon: <Wallet className="h-4 w-4" />, badge: (unreadByTab.salary_settings || 0) + (unreadByTab.salary_history || 0) },
          { key: 'settings' as TabKey, labelAr: 'الإعدادات', labelEn: 'Settings', icon: <Settings className="h-4 w-4" />, badge: 0 }
        ].map((item) => {
          const active = activeTab === item.key;
          return (
            <button
              key={item.key}
              type="button"
              onClick={() => setActiveTab(item.key)}
              className={`relative flex flex-col items-center gap-0.5 rounded-xl px-2 py-1 text-[10px] font-extrabold ${
                active ? 'text-secondary' : 'text-text-muted'
              }`}
            >
              <div className="relative">
                {item.icon}
                {item.badge > 0 && (
                  <span className="absolute -end-2 -top-1.5 inline-flex h-4 min-w-[16px] items-center justify-center rounded-full bg-rose-600 px-1 text-[9px] font-black text-white">
                    {item.badge}
                  </span>
                )}
              </div>
              <span>{isAr ? item.labelAr : item.labelEn}</span>
            </button>
          );
        })}
      </nav>

      {/* Notifications Inbox Modal */}
      <NotificationsModal
        open={showNotificationsModal}
        onClose={() => setShowNotificationsModal(false)}
        isAr={isAr}
        notifications={scopedNotifications}
        unreadCount={unreadNotificationsCount}
        browserPermission={browserNotifPermission}
        onRequestBrowserPermission={async () => {
          const perm = await requestBrowserNotificationPermission();
          setBrowserNotifPermission(perm);
        }}
        onOpenNotification={openNotification}
        onMarkAllRead={markAllNotificationsRead}
        onClearAll={clearAllNotifications}
      />
    </div>
  );
}
