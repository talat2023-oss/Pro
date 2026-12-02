import React, { useEffect, useState } from 'react';
import {
  Building2,
  CalendarDays,
  CloudUpload,
  Download,
  FolderOpen,
  Globe,
  KeyRound,
  Lock,
  LogOut,
  Moon,
  Palette,
  Plus,
  Sparkles,
  Sun,
  Trash2
} from 'lucide-react';
import { ADMIN_CODE, isValidEmployeeCodeFormat, normalizeEmployeeCode } from '../lib/crypto';
import type {
  CloudCompanyPolicy,
  CloudDayComment,
  CloudDayRecord,
  CloudEmployeeAccount,
  MonthlySalarySnapshot,
  SalaryItem,
  SalaryProfile
} from '../types/models';
import { DEFAULT_SYMBOLS } from '../lib/payroll';
import {
  APP_ICON_PRESETS,
  buildIconSvgMarkup,
  THEME_PRESETS,
  type AppIconKey,
  type ThemePresetKey
} from '../lib/themes';
import { exportCloudBackupJson } from '../lib/exportHelpers';
import { DAY_NAMES_AR, DAY_NAMES_EN, t } from '../lib/i18n';
import {
  changeOwnEmployeePassword,
  pushCompanyPolicyToCloud,
  resetEmployeePasswordInCloud
} from '../firebase/syncService';
import {
  downloadDriveBackup,
  getCachedDriveAccessToken,
  getLastWebDriveBackupTime,
  isWebDriveAutoBackupEnabled,
  listDriveBackups,
  setWebDriveAutoBackupEnabled,
  uploadJsonBackupToDrive,
  type DriveBackupFile
} from '../firebase/driveBackup';
import { Modal } from '../components/UiPrimitives';

export function SettingsView({
  isAr,
  onToggleLang,
  isDark,
  onToggleDark,
  themePreset,
  onSelectTheme,
  appIconPreset,
  onSelectAppIcon,
  isAdmin,
  employeeCode,
  userEmail,
  policy,
  accounts,
  months,
  comments,
  salaryProfiles,
  salaryItems,
  salarySnapshots,
  pinEnabled,
  pinTimeoutMins,
  onSavePinSettings,
  onSignOut,
  onOpenHolidays
}: {
  isAr: boolean;
  onToggleLang: () => void;
  isDark: boolean;
  onToggleDark: () => void;
  themePreset: ThemePresetKey;
  onSelectTheme: (key: ThemePresetKey) => void;
  appIconPreset: AppIconKey;
  onSelectAppIcon: (key: AppIconKey) => void;
  isAdmin: boolean;
  employeeCode: string;
  userEmail: string;
  policy: CloudCompanyPolicy | null;
  accounts: CloudEmployeeAccount[];
  months: Array<{ employeeCode: string; month: string; records: CloudDayRecord[] }>;
  comments: CloudDayComment[];
  salaryProfiles: SalaryProfile[];
  salaryItems: SalaryItem[];
  salarySnapshots: MonthlySalarySnapshot[];
  pinEnabled: boolean;
  pinTimeoutMins: number;
  onSavePinSettings: (pin: string | null, timeoutMins: number) => void;
  onSignOut: () => void;
  onOpenHolidays?: () => void;
}) {
  const [companyName, setCompanyName] = useState(policy?.companyName || 'Attendance Pro');
  const [checkIn, setCheckIn] = useState(policy?.standardCheckInTime || '08:00');
  const [checkOut, setCheckOut] = useState(policy?.standardCheckOutTime || '17:00');
  const [restDays, setRestDays] = useState<number[]>(policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7]);
  const [holidays, setHolidays] = useState(policy?.holidays || []);

  useEffect(() => {
    if (!policy) return;
    setCompanyName(policy.companyName || 'Attendance Pro');
    setCheckIn(policy.standardCheckInTime || '08:00');
    setCheckOut(policy.standardCheckOutTime || '17:00');
    setRestDays(policy.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7]);
    setHolidays(policy.holidays || []);
  }, [policy]);
  const [newHolDate, setNewHolDate] = useState('');
  const [newHolName, setNewHolName] = useState('');

  const [pinDraft, setPinDraft] = useState('');
  const [timeoutDraft, setTimeoutDraft] = useState(pinTimeoutMins);
  const [newEmpPass, setNewEmpPass] = useState('');
  const [resetEmpCode, setResetEmpCode] = useState('');
  const [resetTempPass, setResetTempPass] = useState('');
  const [resetBusy, setResetBusy] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [driveBusy, setDriveBusy] = useState(false);
  const [driveFiles, setDriveFiles] = useState<DriveBackupFile[]>([]);
  const [driveToken, setDriveToken] = useState<string>(() => getCachedDriveAccessToken());
  const [driveAutoDaily, setDriveAutoDaily] = useState<boolean>(() => isWebDriveAutoBackupEnabled());
  const [lastDriveBackupMs, setLastDriveBackupMs] = useState<number>(() => getLastWebDriveBackupTime());
  const [showDriveModal, setShowDriveModal] = useState(false);

  const normalizedResetCode = normalizeEmployeeCode(resetEmpCode);
  const matchedResetAccount = normalizedResetCode
    ? accounts.find((a) => normalizeEmployeeCode(a.employeeCode) === normalizedResetCode)
    : undefined;

  const handleAdminResetEmployeePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    setMsg(null);

    if (!normalizedResetCode) {
      setErrorMsg(t('يرجى إدخال كود الموظف أولاً', 'Please enter an employee code first', isAr));
      return;
    }
    if (normalizedResetCode === ADMIN_CODE) {
      setErrorMsg(
        t(
          `كود ${ADMIN_CODE} محجوز للأدمن ولا يمكن إعادة ضبطه من هنا`,
          `Code ${ADMIN_CODE} is reserved for Admin and cannot be reset here`,
          isAr
        )
      );
      return;
    }
    if (!isValidEmployeeCodeFormat(normalizedResetCode)) {
      setErrorMsg(t('صيغة كود الموظف غير صالحة', 'Invalid employee code format', isAr));
      return;
    }

    const cleanTemp = resetTempPass.trim();
    if (cleanTemp && cleanTemp.length < 4) {
      setErrorMsg(
        t(
          'كلمة المرور المؤقتة يجب أن لا تقل عن 4 أحرف أو أرقام',
          'Temporary password must be at least 4 characters',
          isAr
        )
      );
      return;
    }

    setResetBusy(true);
    try {
      await resetEmployeePasswordInCloud(normalizedResetCode, cleanTemp);
      setResetEmpCode('');
      setResetTempPass('');
      setMsg(
        t(
          `تمت إعادة ضبط كلمة المرور وفك ربط الحساب للكود (${normalizedResetCode}). سيتم إجبار الموظف على إعادة التحقق عند الدخول.`,
          `Password and device binding reset for (${normalizedResetCode}). Active sessions will be forced to re-authenticate.`,
          isAr
        )
      );
    } catch (err: unknown) {
      const rawMessage = (err as Error)?.message || '';
      if (rawMessage.includes('الموظف غير موجود')) {
        setErrorMsg(
          t(
            `الكود (${normalizedResetCode}) غير موجود في السحابة`,
            `Employee code (${normalizedResetCode}) was not found in cloud`,
            isAr
          )
        );
      } else {
        setErrorMsg(rawMessage || t('فشلت إعادة ضبط كلمة المرور', 'Failed to reset employee password', isAr));
      }
    } finally {
      setResetBusy(false);
    }
  };

  const handleSaveCompanyPolicy = async () => {
    await pushCompanyPolicyToCloud({
      companyName,
      standardCheckInTime: checkIn,
      standardCheckOutTime: checkOut,
      weeklyRestDays: restDays,
      holidays,
      symbols: policy?.symbols?.length ? policy.symbols : DEFAULT_SYMBOLS,
      adminAnnouncement: policy?.adminAnnouncement || '',
      dismissedHolidayKeys: policy?.dismissedHolidayKeys,
      lastHolidaySyncMs: policy?.lastHolidaySyncMs
    });
    setMsg(t('تم حفظ ومزامنة سياسة الشركة والراحات والأعياد مع Android', 'Company policy synced with Android', isAr));
  };

  return (
    <div className="space-y-5">
      {errorMsg && (
        <div className="flex items-center justify-between rounded-2xl border border-rose-300 bg-rose-50 px-4 py-3 text-xs font-bold text-rose-900">
          <span>{errorMsg}</span>
          <button type="button" onClick={() => setErrorMsg(null)} className="underline">OK</button>
        </div>
      )}

      {msg && (
        <div className="flex items-center justify-between rounded-2xl border border-emerald-300 bg-emerald-50 px-4 py-3 text-xs font-bold text-emerald-900">
          <span>{msg}</span>
          <button type="button" onClick={() => setMsg(null)} className="underline">OK</button>
        </div>
      )}

      {/* Themes & Language */}
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Palette className="h-5 w-5 text-secondary" />
            <h3 className="text-sm font-extrabold text-text-main">{t('المظهر والثيمات واللغة', 'Appearance, Themes & Language', isAr)}</h3>
          </div>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={onToggleDark}
              className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3 py-2 text-xs font-bold"
            >
              {isDark ? <Sun className="h-4 w-4 text-amber-500" /> : <Moon className="h-4 w-4 text-indigo-600" />}
              <span>{isDark ? t('الوضع الفاتح', 'Light Mode', isAr) : t('الوضع الداكن', 'Dark Mode', isAr)}</span>
            </button>
            <button
              type="button"
              onClick={onToggleLang}
              className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3 py-2 text-xs font-bold"
            >
              <Globe className="h-4 w-4 text-secondary" />
              <span>{isAr ? 'English (LTR)' : 'العربية (RTL)'}</span>
            </button>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-6">
          {THEME_PRESETS.map((preset) => {
            const active = themePreset === preset.key;
            return (
              <button
                key={preset.key}
                type="button"
                onClick={() => onSelectTheme(preset.key)}
                className={`flex flex-col items-start gap-2 rounded-2xl border p-3 text-start transition ${
                  active ? 'border-2 border-secondary bg-surface-variant shadow-sm' : 'border-border bg-bg'
                }`}
              >
                <div className="flex w-full gap-1.5">
                  <span className="h-5 flex-1 rounded-lg" style={{ backgroundColor: preset.swatchPrimary }} />
                  <span className="h-5 w-5 rounded-lg" style={{ backgroundColor: preset.swatchAccent }} />
                </div>
                <span className="text-xs font-extrabold text-text-main">{isAr ? preset.titleAr : preset.titleEn}</span>
              </button>
            );
          })}
        </div>

        {/* App Icon Style Picker */}
        <div className="mt-4 border-t border-border pt-4">
          <div className="mb-2.5 flex items-center gap-2">
            <Sparkles className="h-4 w-4 text-secondary" />
            <h4 className="text-xs font-extrabold text-text-main">
              {t('تغيير شكل أيقونة البرنامج', 'Change App Icon Style', isAr)}
            </h4>
          </div>
          <div className="grid grid-cols-3 gap-2.5 sm:grid-cols-6">
            {APP_ICON_PRESETS.map((iconPreset) => {
              const active = appIconPreset === iconPreset.key;
              return (
                <button
                  key={iconPreset.key}
                  type="button"
                  onClick={() => {
                    onSelectAppIcon(iconPreset.key);
                    setMsg(
                      t(
                        `تم تغيير شكل الأيقونة إلى: ${iconPreset.titleAr}`,
                        `App icon changed to: ${iconPreset.titleEn}`,
                        isAr
                      )
                    );
                  }}
                  className={`flex flex-col items-center gap-1.5 rounded-2xl border p-2.5 text-center transition ${
                    active ? 'border-2 border-secondary bg-surface-variant shadow-sm' : 'border-border bg-bg'
                  }`}
                >
                  <div
                    className="h-10 w-10 overflow-hidden shadow-sm"
                    dangerouslySetInnerHTML={{ __html: buildIconSvgMarkup(iconPreset) }}
                  />
                  <span className="text-[11px] font-extrabold text-text-main">
                    {isAr ? iconPreset.titleAr : iconPreset.titleEn}
                  </span>
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {/* Security PIN & Account */}
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="mb-3 flex items-center gap-2">
          <Lock className="h-5 w-5 text-secondary" />
          <h3 className="text-sm font-extrabold text-text-main">{t('الأمان وقفل الجلسة السريع', 'Security & Quick PIN Lock', isAr)}</h3>
        </div>
        <div className="grid gap-3 sm:grid-cols-3">
          <input
            type="password"
            maxLength={8}
            value={pinDraft}
            onChange={(e) => setPinDraft(e.target.value)}
            placeholder={pinEnabled ? t('رمز PIN جديد للتعديل', 'New PIN', isAr) : t('تعيين PIN (4-8 أرقام)', 'Set PIN (4-8 digits)', isAr)}
            className="rounded-xl border border-border bg-bg px-3 py-2.5 text-sm"
          />
          <select
            value={timeoutDraft}
            onChange={(e) => setTimeoutDraft(Number(e.target.value))}
            className="rounded-xl border border-border bg-bg px-3 py-2.5 text-sm font-bold"
          >
            <option value={0}>{t('قفل تلقائي عند الخمول: معطل', 'Auto-lock: Off', isAr)}</option>
            <option value={1}>{t('قفل تلقائي بعد 1 دقيقة', 'Auto-lock: 1 min', isAr)}</option>
            <option value={5}>{t('قفل تلقائي بعد 5 دقائق', 'Auto-lock: 5 mins', isAr)}</option>
            <option value={15}>{t('قفل تلقائي بعد 15 دقيقة', 'Auto-lock: 15 mins', isAr)}</option>
          </select>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => {
                if (pinDraft.trim().length >= 4) {
                  onSavePinSettings(pinDraft.trim(), timeoutDraft);
                  setPinDraft('');
                  setMsg(t('تم تفعيل رمز القفل على المتصفح', 'Session PIN updated', isAr));
                }
              }}
              className="flex-1 rounded-xl bg-primary px-3 py-2.5 text-xs font-bold text-on-primary"
            >
              {t('تفعيل PIN', 'Save PIN', isAr)}
            </button>
            {pinEnabled && (
              <button
                type="button"
                onClick={() => {
                  onSavePinSettings(null, 0);
                  setMsg(t('تم إزالة رمز PIN', 'PIN removed', isAr));
                }}
                className="rounded-xl bg-rose-50 px-3 py-2.5 text-xs font-bold text-rose-600"
              >
                {t('إلغاء', 'Disable', isAr)}
              </button>
            )}
          </div>
        </div>

        {isAdmin ? (
          <form onSubmit={handleAdminResetEmployeePassword} className="mt-4 space-y-2.5 border-t border-border pt-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-1.5">
                <KeyRound className="h-4 w-4 text-secondary" />
                <span className="text-xs font-extrabold text-text-main">
                  {t(
                    'إعادة ضبط كلمة مرور موظف بالكود (إجبار إعادة التحقق)',
                    'Reset Employee Password by Code (Force Re-Authentication)',
                    isAr
                  )}
                </span>
              </div>
              {matchedResetAccount && (
                <span className="rounded-full bg-surface-variant px-2.5 py-0.5 text-[11px] font-bold text-text-main">
                  {matchedResetAccount.employeeName} •{' '}
                  {matchedResetAccount.claimedUid
                    ? t('مربوط بجهاز', 'Bound', isAr)
                    : t('غير مربوط', 'Unbound', isAr)}{' '}
                  • v{matchedResetAccount.resetVersion || 0}
                </span>
              )}
            </div>
            <p className="text-[11px] text-text-muted">
              {t(
                'أدخل كود الموظف لمسح الربط الحالي وزيادة رقم الجلسة مما يجبره على إعادة تسجيل الدخول. اترك كلمة المرور المؤقتة فارغة ليحدد الموظف كلمة جديدة عند الدخول.',
                'Enter an employee code to clear their current device binding and bump resetVersion, forcing immediate re-authentication. Leave temp password empty to let the employee pick a new password on sign-in.',
                isAr
              )}
            </p>
            <div className="grid gap-2 sm:grid-cols-3">
              <input
                type="text"
                list="settings-reset-employee-codes"
                value={resetEmpCode}
                onChange={(e) => setResetEmpCode(e.target.value)}
                placeholder={t('كود الموظف (مثال: 441)', 'Employee code (e.g. 441)', isAr)}
                className="rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold"
              />
              <datalist id="settings-reset-employee-codes">
                {accounts.map((a) => (
                  <option key={a.employeeCode} value={a.employeeCode}>
                    {a.employeeName} ({a.employeeCode})
                  </option>
                ))}
              </datalist>
              <input
                type="password"
                value={resetTempPass}
                onChange={(e) => setResetTempPass(e.target.value)}
                placeholder={t('كلمة مرور مؤقتة (اختياري، 4 أحرف+)', 'Temp password (optional, 4+ chars)', isAr)}
                className="rounded-xl border border-border bg-bg px-3 py-2 text-sm"
              />
              <button
                type="submit"
                disabled={resetBusy}
                className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-secondary px-4 py-2 text-xs font-bold text-on-secondary disabled:opacity-60"
              >
                <KeyRound className="h-4 w-4" />
                <span>
                  {resetBusy
                    ? t('جاري إعادة الضبط...', 'Resetting...', isAr)
                    : t('إعادة ضبط وإجبار إعادة الدخول', 'Reset & Force Re-Auth', isAr)}
                </span>
              </button>
            </div>
          </form>
        ) : (
          <div className="mt-4 flex flex-wrap gap-2 border-t border-border pt-4">
            <input
              type="password"
              value={newEmpPass}
              onChange={(e) => setNewEmpPass(e.target.value)}
              placeholder={t('تغيير كلمة المرور الخاصة بك (4 أحرف+)', 'Change your password (4+ chars)', isAr)}
              className="flex-1 rounded-xl border border-border bg-bg px-3 py-2 text-sm"
            />
            <button
              type="button"
              onClick={async () => {
                if (newEmpPass.length < 4) return;
                await changeOwnEmployeePassword(employeeCode, newEmpPass);
                setNewEmpPass('');
                setMsg(t('تم تغيير كلمة مرورك بنجاح', 'Your password was updated', isAr));
              }}
              className="inline-flex items-center gap-1.5 rounded-xl bg-secondary px-4 py-2 text-xs font-bold text-on-secondary"
            >
              <KeyRound className="h-4 w-4" />
              <span>{t('تغيير كلمة المرور', 'Update Password', isAr)}</span>
            </button>
          </div>
        )}
      </div>

      {/* Company Schedule & Policy (Admin edits, Employee views) */}
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="mb-3 flex items-center gap-2">
          <Building2 className="h-5 w-5 text-secondary" />
          <h3 className="text-sm font-extrabold text-text-main">{t('بيانات الشركة والدوام والراحات والإجازات الرسمية', 'Company Schedule, Weekly Rest & Holidays', isAr)}</h3>
        </div>
        <div className="grid gap-3 sm:grid-cols-3">
          <div>
            <label className="mb-1 block text-xs font-bold text-text-muted">{t('اسم الشركة', 'Company Name', isAr)}</label>
            <input type="text" disabled={!isAdmin} value={companyName} onChange={(e) => setCompanyName(e.target.value)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold disabled:opacity-70" />
          </div>
          <div>
            <label className="mb-1 block text-xs font-bold text-text-muted">{t('موعد الحضور القياسي', 'Standard Check-In', isAr)}</label>
            <input type="time" disabled={!isAdmin} value={checkIn} onChange={(e) => setCheckIn(e.target.value)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold disabled:opacity-70" />
          </div>
          <div>
            <label className="mb-1 block text-xs font-bold text-text-muted">{t('موعد الانصراف القياسي', 'Standard Check-Out', isAr)}</label>
            <input type="time" disabled={!isAdmin} value={checkOut} onChange={(e) => setCheckOut(e.target.value)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold disabled:opacity-70" />
          </div>
        </div>

        <div className="mt-4">
          <div className="mb-1.5 text-xs font-bold text-text-muted">{t('أيام الراحة الأسبوعية', 'Weekly Rest Days', isAr)}</div>
          <div className="flex flex-wrap gap-1.5">
            {[1, 2, 3, 4, 5, 6, 7].map((d) => {
              const active = restDays.includes(d);
              return (
                <button
                  key={d}
                  type="button"
                  disabled={!isAdmin}
                  onClick={() =>
                    setRestDays(active ? restDays.filter((x) => x !== d) : [...restDays, d].sort())
                  }
                  className={`rounded-xl border px-3 py-1.5 text-xs font-bold ${
                    active ? 'border-secondary bg-secondary text-on-secondary' : 'border-border bg-bg text-text-main'
                  }`}
                >
                  {isAr ? DAY_NAMES_AR[d] : DAY_NAMES_EN[d]}
                </button>
              );
            })}
          </div>
        </div>

        {/* Holidays */}
        <div className="mt-4 border-t border-border pt-4">
          <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
            <div className="text-xs font-bold text-text-muted">{t('الإجازات والأعياد الرسمية', 'Official Holidays', isAr)}</div>
            {onOpenHolidays && (
              <button
                type="button"
                onClick={onOpenHolidays}
                className="inline-flex items-center gap-1.5 rounded-xl bg-teal-600 px-3 py-1.5 text-xs font-extrabold text-white shadow-sm"
              >
                <CalendarDays className="h-3.5 w-3.5" />
                <span>{t('لوحة إدارة العطلات الرسمية (مصر والمزامنة الذكية)', 'Official Holidays Dashboard (Egypt Auto-Sync)', isAr)}</span>
              </button>
            )}
          </div>
          {isAdmin && (
            <div className="mb-3 flex flex-wrap gap-2">
              <input type="date" value={newHolDate} onChange={(e) => setNewHolDate(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-2 text-xs" />
              <input type="text" value={newHolName} onChange={(e) => setNewHolName(e.target.value)} placeholder={t('اسم المناسبة', 'Holiday name', isAr)} className="flex-1 rounded-xl border border-border bg-bg px-3 py-2 text-xs" />
              <button
                type="button"
                onClick={() => {
                  if (!newHolDate) return;
                  setHolidays([
                    ...holidays.filter((h) => h.date !== newHolDate),
                    {
                      date: newHolDate,
                      endDate: newHolDate,
                      name: newHolName || newHolDate,
                      holidayType: 'NATIONAL',
                      status: 'CONFIRMED',
                      sourceName: 'إعدادات الشركة',
                      isManuallyModified: true,
                      lastUpdatedAt: Date.now()
                    }
                  ]);
                  setNewHolDate('');
                  setNewHolName('');
                }}
                className="inline-flex items-center gap-1 rounded-xl bg-secondary px-3 py-2 text-xs font-bold text-on-secondary"
              >
                <Plus className="h-3.5 w-3.5" />
                <span>{t('إضافة', 'Add', isAr)}</span>
              </button>
            </div>
          )}
          <div className="flex flex-wrap gap-2">
            {holidays.map((h) => (
              <div key={`${h.date}_${h.name}`} className="inline-flex items-center gap-2 rounded-full border border-border bg-bg px-3 py-1 text-xs font-bold">
                <span>
                  {h.name} ({h.date}{h.endDate && h.endDate !== h.date ? ` → ${h.endDate}` : ''})
                </span>
                <span className={`rounded-md px-1.5 py-0.5 text-[10px] ${h.status === 'EXPECTED' ? 'bg-amber-100 text-amber-800' : 'bg-emerald-100 text-emerald-800'}`}>
                  {h.status === 'EXPECTED' ? t('متوقعة', 'Expected', isAr) : t('مؤكدة', 'Confirmed', isAr)}
                </span>
                {isAdmin && (
                  <button type="button" onClick={() => setHolidays(holidays.filter((x) => !(x.date === h.date && x.name === h.name)))} className="text-rose-600">
                    <Trash2 className="h-3 w-3" />
                  </button>
                )}
              </div>
            ))}
          </div>
        </div>

        {isAdmin && (
          <button
            type="button"
            onClick={handleSaveCompanyPolicy}
            className="mt-4 w-full rounded-2xl bg-primary py-3 text-sm font-bold text-on-primary"
          >
            {t('حفظ سياسة الشركة في السحابة', 'Save Company Policy to Cloud', isAr)}
          </button>
        )}
      </div>

      {/* Backup & Sign Out */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div>
          <div className="text-xs font-extrabold text-text-main">{userEmail}</div>
          <div className="text-[11px] text-text-muted">
            {isAdmin ? t(`حساب الأدمن (${ADMIN_CODE})`, `Admin (${ADMIN_CODE})`, isAr) : `${t('كود الموظف:', 'Code:', isAr)} ${employeeCode}`}
          </div>
          {isAdmin && (
            <div className="mt-1 flex flex-wrap items-center gap-3 text-[11px] text-text-muted">
              <label className="inline-flex cursor-pointer items-center gap-1.5 font-bold text-text-main">
                <input
                  type="checkbox"
                  checked={driveAutoDaily}
                  onChange={(e) => {
                    const next = e.target.checked;
                    setDriveAutoDaily(next);
                    setWebDriveAutoBackupEnabled(next);
                  }}
                />
                <span>{t('نسخ احتياطي يومي تلقائي على Drive', 'Daily Auto Drive Backup', isAr)}</span>
              </label>
              {lastDriveBackupMs > 0 && (
                <span>
                  {t('آخر رفع:', 'Last Drive upload:', isAr)}{' '}
                  {new Date(lastDriveBackupMs).toLocaleString()}
                </span>
              )}
            </div>
          )}
        </div>
        <div className="flex flex-wrap gap-2">
          {isAdmin && (
            <>
              <button
                type="button"
                disabled={driveBusy}
                onClick={async () => {
                  setDriveBusy(true);
                  try {
                    const uploaded = await uploadJsonBackupToDrive({
                      exportedAt: new Date().toISOString(),
                      policy,
                      accounts,
                      months,
                      comments,
                      salaryProfiles,
                      salaryItems,
                      salarySnapshots
                    });
                    setLastDriveBackupMs(Date.now());
                    setMsg(
                      t(
                        `تم رفع النسخة الاحتياطية إلى Google Drive: ${uploaded.name}`,
                        `Uploaded backup to Google Drive: ${uploaded.name}`,
                        isAr
                      )
                    );
                  } catch (err: unknown) {
                    setMsg((err as Error)?.message || t('تعذر الرفع إلى Google Drive', 'Drive upload failed', isAr));
                  } finally {
                    setDriveBusy(false);
                  }
                }}
                className="inline-flex items-center gap-1.5 rounded-xl bg-primary px-4 py-2.5 text-xs font-bold text-on-primary disabled:opacity-60"
              >
                <CloudUpload className="h-4 w-4" />
                <span>{driveBusy ? t('جاري الرفع...', 'Uploading...', isAr) : t('رفع إلى Google Drive', 'Backup to Google Drive', isAr)}</span>
              </button>
              <button
                type="button"
                disabled={driveBusy}
                onClick={async () => {
                  setDriveBusy(true);
                  try {
                    const res = await listDriveBackups();
                    setDriveToken(res.accessToken);
                    setDriveFiles(res.files);
                    setShowDriveModal(true);
                  } catch (err: unknown) {
                    setMsg((err as Error)?.message || t('تعذر جلب نسخ Google Drive', 'Failed to list Drive backups', isAr));
                  } finally {
                    setDriveBusy(false);
                  }
                }}
                className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3.5 py-2.5 text-xs font-bold text-text-main disabled:opacity-60"
              >
                <FolderOpen className="h-4 w-4 text-secondary" />
                <span>{t('نسخ Drive', 'Drive Backups', isAr)}</span>
              </button>
            </>
          )}
          <button
            type="button"
            onClick={() =>
              exportCloudBackupJson({
                exportedAt: new Date().toISOString(),
                policy,
                accounts,
                months,
                comments,
                salaryProfiles,
                salaryItems,
                salarySnapshots
              })
            }
            className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-4 py-2.5 text-xs font-bold text-text-main"
          >
            <Download className="h-4 w-4 text-secondary" />
            <span>{t('نسخة احتياطية JSON', 'Download JSON Backup', isAr)}</span>
          </button>
          <button
            type="button"
            onClick={onSignOut}
            className="inline-flex items-center gap-1.5 rounded-xl bg-rose-600 px-4 py-2.5 text-xs font-bold text-white"
          >
            <LogOut className="h-4 w-4" />
            <span>{t('تسجيل الخروج', 'Sign Out', isAr)}</span>
          </button>
        </div>
      </div>

      <Modal
        open={showDriveModal}
        onClose={() => setShowDriveModal(false)}
        title={t('النسخ الاحتياطية على Google Drive', 'Google Drive Backups', isAr)}
      >
        {driveFiles.length === 0 ? (
          <p className="text-xs text-text-muted">
            {t('لا توجد ملفات نسخ احتياطية مرفوعة في مجلد Attendance Pro Backups بعد.', 'No backup files found in Attendance Pro Backups yet.', isAr)}
          </p>
        ) : (
          <div className="space-y-2">
            {driveFiles.map((file) => (
              <div key={file.id} className="flex items-center justify-between gap-2 rounded-2xl border border-border bg-bg p-3 text-xs">
                <div className="min-w-0">
                  <div className="truncate font-extrabold text-text-main">{file.name}</div>
                  <div className="text-[11px] text-text-muted">
                    {Math.max(1, Math.round(file.sizeBytes / 1024))} KB • {file.modifiedTime.slice(0, 16).replace('T', ' ')}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={async () => {
                    if (!driveToken) return;
                    const text = await downloadDriveBackup(driveToken, file.id);
                    const blob = new Blob([text], { type: 'application/json;charset=utf-8' });
                    const url = URL.createObjectURL(blob);
                    const a = document.createElement('a');
                    a.href = url;
                    a.download = file.name.endsWith('.json') ? file.name : `${file.name}.json`;
                    document.body.appendChild(a);
                    a.click();
                    document.body.removeChild(a);
                    URL.revokeObjectURL(url);
                  }}
                  className="inline-flex shrink-0 items-center gap-1 rounded-xl bg-secondary px-3 py-1.5 font-bold text-on-secondary"
                >
                  <Download className="h-3.5 w-3.5" />
                  <span>{t('تنزيل', 'Download', isAr)}</span>
                </button>
              </div>
            ))}
          </div>
        )}
      </Modal>
      {/* Developer Attribution */}
      <div className="flex items-center justify-between rounded-3xl border border-border bg-surface-variant/60 px-5 py-3.5 text-xs">
        <span className="font-bold text-text-muted">{t('المبرمج والمطور:', 'Developed by:', isAr)}</span>
        <span className="text-sm font-black text-primary">M.Tal3t</span>
      </div>
    </div>
  );
}
