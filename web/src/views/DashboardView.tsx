import React, { useState } from 'react';
import {
  Calculator,
  CalendarDays,
  CheckCheck,
  Clock,
  Lock,
  Megaphone,
  MessageSquare,
  Moon,
  Settings,
  Trash2,
  UserCheck,
  Users,
  Wallet
} from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudDayComment,
  CloudDayRecord,
  CloudEmployeeAccount,
  MonthlyEmployeeSummary,
  MonthlyPayrollBreakdown,
  MonthlySalarySnapshot,
  SalaryItem,
  SalaryProfile
} from '../types/models';
import { ADMIN_CODE, normalizeEmployeeCode, salaryScopeCodeForEmployee } from '../lib/crypto';
import {
  applyAutoOvertimeAndNightShift,
  calculateMonthlyPayroll,
  DEFAULT_SYMBOLS,
  ensureDefaultSymbols,
  resolveSalaryProfileForCode
} from '../lib/payroll';
import { formatEgp, t, todayIsoDate } from '../lib/i18n';
import {
  AttendanceBadge,
  EmployeeSelectorStrip,
  Modal,
  MonthYearSelector,
  StatCard
} from '../components/UiPrimitives';
import { UnreadNotificationsCard } from '../components/NotificationsModal';
import type { WebNotificationItem } from '../lib/notifications';
import {
  deleteCommentInCloud,
  pushCompanyPolicyToCloud,
  pushEmployeeMonthToCloud,
  replyToCommentInCloud
} from '../firebase/syncService';

export function DashboardView({
  isAr,
  isAdmin,
  employeeCode,
  accounts,
  months,
  policy,
  comments,
  salaryProfiles,
  salaryItems,
  salarySnapshots,
  selectedMonth,
  onSelectMonth,
  summaries,
  onNavigate,
  onOpenCommentDay,
  onLockNow,
  pinEnabled,
  unreadNotifications = [],
  onOpenNotification,
  onOpenNotificationsModal,
  onMarkAllNotificationsRead
}: {
  isAr: boolean;
  isAdmin: boolean;
  employeeCode: string;
  accounts: CloudEmployeeAccount[];
  months: Array<{ employeeCode: string; month: string; records: CloudDayRecord[] }>;
  policy: CloudCompanyPolicy | null;
  comments: CloudDayComment[];
  salaryProfiles: SalaryProfile[];
  salaryItems: SalaryItem[];
  salarySnapshots: MonthlySalarySnapshot[];
  selectedMonth: string;
  onSelectMonth: (m: string) => void;
  summaries: MonthlyEmployeeSummary[];
  onNavigate: (tab: string, targetSalaryCode?: string) => void;
  onOpenCommentDay: (empCode: string, date: string) => void;
  onLockNow: () => void;
  pinEnabled: boolean;
  unreadNotifications?: WebNotificationItem[];
  onOpenNotification?: (item: WebNotificationItem) => void;
  onOpenNotificationsModal?: () => void;
  onMarkAllNotificationsRead?: () => void;
}) {
  const [dashboardSalaryCode, setDashboardSalaryCode] = useState<string>(
    isAdmin ? ADMIN_CODE : normalizeEmployeeCode(employeeCode)
  );
  const [replyTarget, setReplyTarget] = useState<CloudDayComment | null>(null);
  const [replyText, setReplyText] = useState('');
  const [replyStatus, setReplyStatus] = useState<'RESOLVED' | 'REVIEWED' | 'PENDING'>('RESOLVED');
  const [showAnnouncementModal, setShowAnnouncementModal] = useState(false);
  const [announcementDraft, setAnnouncementDraft] = useState(policy?.adminAnnouncement || '');
  const [showAllComments, setShowAllComments] = useState(false);
  const [busyMsg, setBusyMsg] = useState<string | null>(null);

  const commentTsMs = (ts: unknown): number => {
    if (!ts) return 0;
    if (typeof ts === 'number' && Number.isFinite(ts)) return ts;
    if (typeof ts === 'object') {
      const o = ts as { toMillis?: () => number; seconds?: number };
      if (typeof o.toMillis === 'function') {
        try { return o.toMillis(); } catch { return 0; }
      }
      if (typeof o.seconds === 'number') return o.seconds * 1000;
    }
    return 0;
  };

  const today = todayIsoDate();
  const activeSymbols = ensureDefaultSymbols(policy?.symbols);
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkInTime = policy?.standardCheckInTime || '08:00';
  const checkOutTime = policy?.standardCheckOutTime || '17:00';

  const activeTargetCode = isAdmin ? dashboardSalaryCode : normalizeEmployeeCode(employeeCode);
  const targetAccount = accounts.find((a) => a.employeeCode === activeTargetCode);
  const targetRecordsForMonth = (() => {
    const scope = salaryScopeCodeForEmployee(activeTargetCode);
    const found = months.find(
      (m) => normalizeEmployeeCode(m.employeeCode) === scope && m.month === selectedMonth
    );
    return found?.records || [];
  })();

  const targetProfile = resolveSalaryProfileForCode(activeTargetCode, salaryProfiles, 0);
  const targetSnapshot = salarySnapshots.find(
    (s) => salaryScopeCodeForEmployee(s.employeeCode) === salaryScopeCodeForEmployee(activeTargetCode) && s.month === selectedMonth
  );
  const payrollBreakdown: MonthlyPayrollBreakdown = calculateMonthlyPayroll({
    month: selectedMonth,
    profile: targetProfile,
    records: targetRecordsForMonth,
    customItems: salaryItems,
    holidays,
    weeklyRestDays,
    standardCheckInTime: checkInTime,
    standardCheckOutTime: checkOutTime,
    snapshot: targetSnapshot || null,
    symbols: activeSymbols
  });

  // Today records per employee (Admin view)
  const todayMonthStr = today.slice(0, 7);
  const todayByEmp: Record<string, CloudDayRecord | undefined> = {};
  months
    .filter((m) => m.month === todayMonthStr)
    .forEach((m) => {
      const rec = m.records.find((r) => r.date === today);
      if (rec) todayByEmp[m.employeeCode] = rec;
    });

  const sortedComments = [...comments].sort((a, b) => {
    if (a.status === 'PENDING' && b.status !== 'PENDING') return -1;
    if (a.status !== 'PENDING' && b.status === 'PENDING') return 1;
    const tA = Math.max(commentTsMs(a.updatedAt), commentTsMs(a.createdAt));
    const tB = Math.max(commentTsMs(b.updatedAt), commentTsMs(b.createdAt));
    if (tB !== tA) return tB - tA;
    return b.date.localeCompare(a.date);
  });
  const pendingCount = comments.filter((c) => c.status === 'PENDING').length;

  const handleQuickMark = async (acc: CloudEmployeeAccount, status: string) => {
    setBusyMsg(`${acc.employeeName}...`);
    try {
      const bundle = months.find((m) => m.employeeCode === acc.employeeCode && m.month === todayMonthStr);
      const currentList = bundle ? [...bundle.records] : [];
      const existing = currentList.find((r) => r.date === today);
      const baseRec: CloudDayRecord = existing
        ? {
            ...existing,
            status,
            hasOvertime: false,
            overtimeDaysCount: 0,
            hasNightShift: status === 'O',
            nightShiftDaysCount: status === 'O' ? 1 : 0,
            overnightWork: status.toUpperCase() === 'NS' || status === 'ON',
            saturdayWork: false,
            fridayWork: false,
            officialHolidayWork: false,
            updatedAt: Date.now()
          }
        : {
            date: today,
            status,
            checkInTime: '',
            checkOutTime: '',
            holidayDay: false,
            hasOvertime: false,
            overtimeHours: 0,
            overtimeDaysCount: 0,
            hasNightShift: status === 'O',
            nightShiftHours: 0,
            nightShiftDaysCount: status === 'O' ? 1 : 0,
            overnightWork: status.toUpperCase() === 'NS' || status === 'ON',
            saturdayWork: false,
            fridayWork: false,
            officialHolidayWork: false,
            delayMinutes: 0,
            note: '',
            updatedAt: Date.now()
          };
      const calculated = applyAutoOvertimeAndNightShift(
        baseRec,
        weeklyRestDays,
        holidays,
        checkOutTime,
        activeSymbols
      );
      const nextRecords = currentList.filter((r) => r.date !== today).concat(calculated);
      await pushEmployeeMonthToCloud(acc.employeeCode, acc.employeeName, todayMonthStr, nextRecords);
    } finally {
      setBusyMsg(null);
    }
  };

  const handleMarkAllPresentToday = async () => {
    setBusyMsg(t('جاري تسجيل حضور الجميع...', 'Marking all active present...', isAr));
    try {
      const actives = accounts.filter((a) => a.active);
      for (const acc of actives) {
        const bundle = months.find((m) => m.employeeCode === acc.employeeCode && m.month === todayMonthStr);
        const currentList = bundle ? [...bundle.records] : [];
        const baseRec: CloudDayRecord = {
          date: today,
          status: '1',
          checkInTime: '',
          checkOutTime: '',
          holidayDay: false,
          hasOvertime: false,
          overtimeHours: 0,
          overtimeDaysCount: 0,
          hasNightShift: false,
          nightShiftHours: 0,
          nightShiftDaysCount: 0,
          overnightWork: false,
          saturdayWork: false,
          fridayWork: false,
          officialHolidayWork: false,
          delayMinutes: 0,
          note: '',
          updatedAt: Date.now()
        };
        const calculated = applyAutoOvertimeAndNightShift(
          baseRec,
          weeklyRestDays,
          holidays,
          checkOutTime,
          activeSymbols
        );
        const nextRecords = currentList.filter((r) => r.date !== today).concat(calculated);
        await pushEmployeeMonthToCloud(acc.employeeCode, acc.employeeName, todayMonthStr, nextRecords);
      }
    } finally {
      setBusyMsg(null);
    }
  };

  return (
    <div className="space-y-5">
      {/* Hero Banner */}
      <div className="hero-card rounded-3xl p-5 text-white shadow-lg sm:p-6">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-bold text-teal-200">Attendance Pro | حضور برو Web</span>
              <span className="rounded-lg bg-white/15 px-2 py-0.5 text-[10px] font-bold text-white/95">
                {t('تطوير: M.Tal3t', 'Dev: M.Tal3t', isAr)}
              </span>
            </div>
            <h2 className="mt-1 text-xl font-black sm:text-2xl">
              {policy?.companyName || t('لوحة إدارة الحضور والرواتب', 'Attendance & Payroll Dashboard', isAr)}
            </h2>
            <p className="mt-1 text-xs text-white/80">
              {isAdmin
                ? t(`تاريخ اليوم: ${today} • الأدمن (${ADMIN_CODE})`, `Today: ${today} • Admin (${ADMIN_CODE})`, isAr)
                : t(`مرحباً ${accounts[0]?.employeeName || employeeCode} (${employeeCode}) • ${today}`, `Welcome ${accounts[0]?.employeeName || employeeCode} (${employeeCode}) • ${today}`, isAr)}
            </p>
          </div>
          <div className="flex items-center gap-2">
            {pinEnabled && (
              <button
                type="button"
                onClick={onLockNow}
                className="flex h-9 w-9 items-center justify-center rounded-full bg-white/15 hover:bg-white/25"
                title={t('قفل الجلسة', 'Lock Session', isAr)}
              >
                <Lock className="h-4 w-4" />
              </button>
            )}
            <span className="rounded-xl bg-emerald-400/20 px-3 py-1.5 text-xs font-bold text-emerald-200">
              {t('متزامن لحظياً مع Android', 'Synced Live with Android', isAr)}
            </span>
          </div>
        </div>
        {busyMsg && <p className="mt-2 text-xs font-bold text-amber-200">{busyMsg}</p>}
      </div>

      {unreadNotifications.length > 0 && onOpenNotification && onOpenNotificationsModal && onMarkAllNotificationsRead && (
        <UnreadNotificationsCard
          isAr={isAr}
          unreadNotifications={unreadNotifications}
          onOpenNotification={onOpenNotification}
          onOpenAll={onOpenNotificationsModal}
          onMarkAllRead={onMarkAllNotificationsRead}
        />
      )}

      {/* Admin Announcement Banner */}
      {(policy?.adminAnnouncement || isAdmin) && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-indigo-200 bg-indigo-50/90 px-4 py-3 text-indigo-950 dark:border-indigo-900 dark:bg-indigo-950/50 dark:text-indigo-100">
          <div className="flex items-start gap-2.5">
            <Megaphone className="mt-0.5 h-5 w-5 shrink-0 text-indigo-600 dark:text-indigo-300" />
            <div>
              <div className="text-xs font-extrabold">{t('إعلان الإدارة', 'Admin Announcement', isAr)}</div>
              <p className="text-xs opacity-90">
                {policy?.adminAnnouncement || t('لا يوجد إعلان حالياً — اضغط للتعديل', 'No announcement set — click to add', isAr)}
              </p>
            </div>
          </div>
          {isAdmin && (
            <button
              type="button"
              onClick={() => {
                setAnnouncementDraft(policy?.adminAnnouncement || '');
                setShowAnnouncementModal(true);
              }}
              className="rounded-xl bg-indigo-600 px-3 py-1.5 text-xs font-bold text-white hover:opacity-90"
            >
              {t('تعديل الإعلان', 'Edit', isAr)}
            </button>
          )}
        </div>
      )}

      {/* Month Switcher */}
      <MonthYearSelector month={selectedMonth} onChange={onSelectMonth} isAr={isAr} />

      {/* Salary Overview + Admin Flipper */}
      <div className="space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-extrabold text-text-main">
              {isAdmin
                ? targetAccount
                  ? `${t('ملخص مرتب:', 'Payroll for:', isAr)} ${targetAccount.employeeName} (${targetAccount.employeeCode})`
                  : t(`مرتبي الشخصي (الأدمن ${ADMIN_CODE})`, `My Personal Salary (Admin ${ADMIN_CODE})`, isAr)
                : t('ملخص المرتب الشهري المتوقع', 'Expected Monthly Salary', isAr)}
            </h3>
            <p className="text-xs text-text-muted">
              {t('سعر الساعة:', 'Hourly rate:', isAr)} {payrollBreakdown.hourlyRate.toFixed(3)} {isAr ? 'ج.م' : 'EGP'}
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => onNavigate('salary_calculator', activeTargetCode)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-secondary px-3 py-2 text-xs font-bold text-on-secondary"
            >
              <Calculator className="h-3.5 w-3.5" />
              <span>{t('الحاسبة والضرائب', 'Calculator & Tax', isAr)}</span>
            </button>
            <button
              type="button"
              onClick={() => onNavigate('salary_settings', activeTargetCode)}
              className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3 py-2 text-xs font-bold text-text-main"
            >
              <Settings className="h-3.5 w-3.5" />
              <span>{t('إعدادات المرتب', 'Salary Settings', isAr)}</span>
            </button>
            <button
              type="button"
              onClick={() => onNavigate('salary_history', activeTargetCode)}
              className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3 py-2 text-xs font-bold text-text-main"
            >
              <Wallet className="h-3.5 w-3.5" />
              <span>{t('المفردات والسجل', 'History & Payslip', isAr)}</span>
            </button>
          </div>
        </div>

        {isAdmin && accounts.length > 0 && (
          <EmployeeSelectorStrip
            employees={accounts}
            selectedCode={dashboardSalaryCode}
            onSelect={setDashboardSalaryCode}
            includeAdmin={true}
            isAr={isAr}
          />
        )}

        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <div className="rounded-2xl bg-emerald-50 p-3.5 dark:bg-emerald-950/40">
            <div className="text-[11px] font-bold text-emerald-700 dark:text-emerald-300">
              {t('صافي القبض المتوقع', 'Expected Net', isAr)}
            </div>
            <div className="mt-1 text-lg font-black text-emerald-600 dark:text-emerald-400">
              {formatEgp(payrollBreakdown.netSalary, isAr)}
            </div>
          </div>
          <div className="rounded-2xl bg-surface-variant p-3.5">
            <div className="text-[11px] font-bold text-text-muted">{t('إجمالي المستحقات', 'Gross Earnings', isAr)}</div>
            <div className="mt-1 text-base font-extrabold text-text-main">
              {formatEgp(payrollBreakdown.grossSalary, isAr, 0)}
            </div>
          </div>
          <div className="rounded-2xl bg-surface-variant p-3.5">
            <div className="text-[11px] font-bold text-text-muted">{t('الإضافي + الوجبات', 'Overtime + Meals', isAr)}</div>
            <div className="mt-1 text-base font-extrabold text-teal-600 dark:text-teal-400">
              {formatEgp(payrollBreakdown.totalOvertimePayIncludingMeals, isAr, 0)}
            </div>
          </div>
          <div className="rounded-2xl bg-rose-50 p-3.5 dark:bg-rose-950/40">
            <div className="text-[11px] font-bold text-rose-700 dark:text-rose-300">{t('الخصومات والضريبة', 'Deductions & Tax', isAr)}</div>
            <div className="mt-1 text-base font-extrabold text-rose-600 dark:text-rose-400">
              {formatEgp(payrollBreakdown.totalDeductions, isAr, 0)}
            </div>
          </div>
        </div>
        {(payrollBreakdown.absenceDeduction > 0 || payrollBreakdown.lateDeduction > 0 || payrollBreakdown.halfDayDeduction > 0 || payrollBreakdown.sickDeduction > 0) && (
          <div className="rounded-2xl bg-rose-50 px-3.5 py-2 text-xs font-bold text-rose-700 dark:bg-rose-950/40 dark:text-rose-300">
            {t(
              `خصومات الحضور والمرضي المطبّقة: -${formatEgp(payrollBreakdown.absenceDeduction + payrollBreakdown.lateDeduction + payrollBreakdown.halfDayDeduction + payrollBreakdown.sickDeduction, isAr)} (${payrollBreakdown.absentDays} غياب • ${payrollBreakdown.lateMinutesTotal} د تأخير • ${payrollBreakdown.halfDays} نص يوم • ${payrollBreakdown.sickDays} مرضي 75%)`,
              `Attendance & Sick Deductions: -${formatEgp(payrollBreakdown.absenceDeduction + payrollBreakdown.lateDeduction + payrollBreakdown.halfDayDeduction + payrollBreakdown.sickDeduction, isAr)}`,
              isAr
            )}
          </div>
        )}
      </div>

      {/* KPI Grid */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <StatCard
          label={isAdmin ? t('الموظفون النشطون', 'Active Employees', isAr) : t('أيام العمل الفعلية', 'Working Days', isAr)}
          value={isAdmin ? accounts.filter((a) => a.active).length : payrollBreakdown.actualWorkingDays}
          icon={<Users className="h-4 w-4" />}
        />
        <StatCard
          label={t('ساعات الإضافي الكلية', 'Total Overtime Hours', isAr)}
          value={`${payrollBreakdown.totalOvertimeHours.toFixed(1)} س`}
          accentClass="text-secondary"
          icon={<Clock className="h-4 w-4" />}
        />
        <StatCard
          label={t('السهرات (أيام / ساعات)', 'Night Shifts', isAr)}
          value={`${payrollBreakdown.nightShiftCount} (${payrollBreakdown.nightShiftHours.toFixed(1)}h)`}
          accentClass="text-indigo-600 dark:text-indigo-400"
          icon={<Moon className="h-4 w-4" />}
        />
        <StatCard
          label={t('بدل وجبات الإضافي', 'Overtime Meals', isAr)}
          value={formatEgp(payrollBreakdown.overtimeMealsAmount, isAr, 0)}
          accentClass="text-emerald-600 dark:text-emerald-400"
          icon={<CalendarDays className="h-4 w-4" />}
        />
      </div>

      {/* Comments & Inquiries Section */}
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <MessageSquare className="h-5 w-5 text-amber-500" />
            <h3 className="text-sm font-extrabold text-text-main">
              {t('التعليقات والاستفسارات على أيام الحضور', 'Day Attendance Comments & Inquiries', isAr)}
            </h3>
            {pendingCount > 0 && (
              <span className="rounded-full bg-amber-500 px-2.5 py-0.5 text-[11px] font-black text-white">
                {pendingCount} {t('بانتظار الرد', 'Pending', isAr)}
              </span>
            )}
          </div>
          <button
            type="button"
            onClick={() => onNavigate('calendar')}
            className="text-xs font-bold text-secondary underline"
          >
            {t('فتح تقويم الحضور', 'Open Calendar', isAr)}
          </button>
        </div>

        {sortedComments.length === 0 ? (
          <p className="text-xs text-text-muted">
            {t('لا توجد تعليقات مسجلة حتى الآن. يمكنك الضغط على أي يوم في التقويم لإضافة تعليق.', 'No comments yet. Click any day in the calendar to add a note or inquiry.', isAr)}
          </p>
        ) : (
          <div className="space-y-2.5">
            {(showAllComments ? sortedComments : sortedComments.slice(0, 8)).map((c) => {
              const isPending = c.status === 'PENDING';
              return (
                <div
                  key={c.id}
                  className={`rounded-2xl border p-3.5 transition ${
                    isPending
                      ? 'border-amber-300 bg-amber-50/70 dark:border-amber-700 dark:bg-amber-950/30'
                      : 'border-purple-200 bg-purple-50/50 dark:border-purple-800 dark:bg-purple-950/20'
                  }`}
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <button
                      type="button"
                      onClick={() => onOpenCommentDay(c.employeeCode, c.date)}
                      className="flex flex-col items-start text-start hover:underline"
                    >
                      <span className="text-xs font-extrabold text-text-main">{c.employeeName}</span>
                      <span className="text-[11px] font-semibold text-text-muted">
                        {t(`كود: ${c.employeeCode}`, `Code: ${c.employeeCode}`, isAr)} • 📅 {c.date}
                      </span>
                    </button>
                    <div className="flex items-center gap-1.5">
                      <span
                        className={`rounded-full px-2 py-0.5 text-[10px] font-bold text-white ${
                          isPending ? 'bg-amber-500' : 'bg-purple-600'
                        }`}
                      >
                        {c.status === 'PENDING'
                          ? t('قيد المراجعة', 'Pending', isAr)
                          : c.status === 'RESOLVED'
                            ? t('تم الرد', 'Resolved', isAr)
                            : t('مراجع', 'Reviewed', isAr)}
                      </span>
                      {isAdmin && (
                        <>
                          <button
                            type="button"
                            onClick={() => {
                              setReplyTarget(c);
                              setReplyText(c.adminReply || '');
                              setReplyStatus(c.status === 'PENDING' ? 'RESOLVED' : c.status);
                            }}
                            className="rounded-lg bg-primary px-2.5 py-1 text-[11px] font-bold text-on-primary"
                          >
                            {t('رد / فتح', 'Reply', isAr)}
                          </button>
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                await deleteCommentInCloud(c.id);
                              } catch (err) {
                                setBusyMsg((err as Error).message || 'Delete failed');
                              }
                            }}
                            className="rounded-lg bg-rose-100 p-1.5 text-rose-700 hover:bg-rose-200"
                            title={t('حذف التعليق بالكامل', 'Delete Comment', isAr)}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                  <p className="mt-1.5 text-xs font-semibold text-text-main">{c.commentText}</p>
                  {c.adminReply && (
                    <p className="mt-1.5 rounded-xl bg-surface px-3 py-1.5 text-xs text-emerald-700 dark:text-emerald-300">
                      <strong>{t('رد الإدارة:', 'Admin Reply:', isAr)}</strong> {c.adminReply}
                    </p>
                  )}
                </div>
              );
            })}
            {sortedComments.length > 8 && (
              <button
                type="button"
                onClick={() => setShowAllComments((v) => !v)}
                className="w-full rounded-xl border border-border bg-surface-variant py-2 text-xs font-bold text-secondary hover:opacity-90"
              >
                {showAllComments
                  ? t('إخفاء التعليقات الأقدم', 'Show Fewer Comments', isAr)
                  : t(`عرض كل التعليقات (${sortedComments.length})`, `Show All Comments (${sortedComments.length})`, isAr)}
              </button>
            )}
          </div>
        )}
      </div>

      {/* Quick Daily Attendance for Admin */}
      {isAdmin && accounts.length > 0 && (
        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <UserCheck className="h-5 w-5 text-emerald-600" />
              <h3 className="text-sm font-extrabold text-text-main">
                {t(`التسجيل السريع لحضور اليوم (${today})`, `Quick Attendance for Today (${today})`, isAr)}
              </h3>
            </div>
            <button
              type="button"
              onClick={handleMarkAllPresentToday}
              className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white hover:opacity-90"
            >
              <CheckCheck className="h-4 w-4" />
              <span>{t('تحضير جميع النشطين الآن', 'Mark All Active Present', isAr)}</span>
            </button>
          </div>
          <div className="divide-y divide-border">
            {accounts.filter((a) => a.active).map((emp) => {
              const rec = todayByEmp[emp.employeeCode];
              const empScope = salaryScopeCodeForEmployee(emp.employeeCode);
              const empProf = resolveSalaryProfileForCode(emp.employeeCode, salaryProfiles, 0);
              const empMonthRecs =
                months.find((m) => normalizeEmployeeCode(m.employeeCode) === empScope && m.month === selectedMonth)?.records || [];
              const empSnap = salarySnapshots.find(
                (s) => salaryScopeCodeForEmployee(s.employeeCode) === empScope && s.month === selectedMonth
              );
              const empBd = calculateMonthlyPayroll({
                month: selectedMonth,
                profile: empProf,
                records: empMonthRecs,
                customItems: salaryItems,
                holidays,
                weeklyRestDays,
                standardCheckInTime: checkInTime,
                standardCheckOutTime: checkOutTime,
                snapshot: empSnap || null,
                symbols: activeSymbols
              });
              return (
                <div key={emp.employeeCode} className="flex flex-wrap items-center justify-between gap-2 py-2.5">
                  <div>
                    <div className="text-xs font-extrabold text-text-main">{emp.employeeName}</div>
                    <div className="text-[11px] font-bold text-text-muted">
                      {t(`كود: ${emp.employeeCode}`, `Code: ${emp.employeeCode}`, isAr)}
                    </div>
                    <div className="text-[11px] text-text-muted">
                      {emp.department} • {rec ? t('الحالة اليوم:', 'Today:', isAr) : t('غير مسجل اليوم', 'Not recorded', isAr)}{' '}
                      {rec && <AttendanceBadge code={rec.status} symbols={activeSymbols} compact />}
                    </div>
                    {(empBd.basicSalary > 0 || empBd.netSalary > 0 || emp.canEditSalary) && (
                      <button
                        type="button"
                        onClick={() => setDashboardSalaryCode(emp.employeeCode)}
                        className="mt-1 inline-flex flex-wrap items-center gap-1.5 rounded-lg bg-emerald-50 px-2 py-0.5 text-[10px] font-extrabold text-emerald-700 hover:opacity-85 dark:bg-emerald-950/40 dark:text-emerald-300"
                      >
                        <span>
                          {t(
                            `الأساسي: ${formatEgp(empBd.basicSalary, isAr, 0)} • صافي متوقع: ${formatEgp(empBd.netSalary, isAr, 0)}`,
                            `Basic: ${formatEgp(empBd.basicSalary, isAr, 0)} • Net: ${formatEgp(empBd.netSalary, isAr, 0)}`,
                            isAr
                          )}
                        </span>
                        {emp.canEditSalary && (
                          <span className="text-secondary">• {t('تعديل متاح', 'Editable', isAr)}</span>
                        )}
                      </button>
                    )}
                  </div>
                  <div className="flex items-center gap-1.5">
                    {['1', '0', 'O', 'Ns', 'L'].map((st) => (
                      <button
                        key={st}
                        type="button"
                        onClick={() => handleQuickMark(emp, st)}
                        className={`rounded-xl border px-2.5 py-1.5 text-xs font-extrabold transition ${
                          rec?.status === st
                            ? 'border-primary bg-primary text-on-primary'
                            : 'border-border bg-surface-variant text-text-main hover:opacity-80'
                        }`}
                      >
                        {st}
                      </button>
                    ))}
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Reply Modal */}
      <Modal
        open={Boolean(replyTarget)}
        onClose={() => setReplyTarget(null)}
        title={t('الرد على تعليق الموظف', 'Reply to Employee Comment', isAr)}
      >
        {replyTarget && (
          <div className="space-y-4">
            <div className="rounded-2xl bg-surface-variant p-3 text-xs">
              <div className="font-extrabold">
                {replyTarget.employeeName} ({replyTarget.employeeCode}) • {replyTarget.date}
              </div>
              <p className="mt-1">{replyTarget.commentText}</p>
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">{t('رد الإدارة', 'Admin Reply', isAr)}</label>
              <textarea
                rows={3}
                value={replyText}
                onChange={(e) => setReplyText(e.target.value)}
                className="w-full rounded-xl border border-border bg-bg p-3 text-sm outline-none focus:border-secondary"
              />
            </div>
            <div className="flex gap-2">
              {(['RESOLVED', 'REVIEWED', 'PENDING'] as const).map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setReplyStatus(st)}
                  className={`flex-1 rounded-xl border py-2 text-xs font-bold ${
                    replyStatus === st ? 'border-secondary bg-secondary text-on-secondary' : 'border-border'
                  }`}
                >
                  {st === 'RESOLVED' ? t('تم الحل', 'Resolved', isAr) : st === 'REVIEWED' ? t('مراجع', 'Reviewed', isAr) : t('معلق', 'Pending', isAr)}
                </button>
              ))}
            </div>
            <div className="flex gap-2">
              <button
                type="button"
                onClick={async () => {
                  try {
                    await replyToCommentInCloud(replyTarget.id, replyText, replyStatus);
                    setReplyTarget(null);
                  } catch (err) {
                    setBusyMsg((err as Error).message || 'Reply failed');
                  }
                }}
                className="flex-1 rounded-xl bg-primary py-2.5 text-sm font-bold text-on-primary"
              >
                {t('حفظ الرد', 'Save Reply', isAr)}
              </button>
              <button
                type="button"
                onClick={async () => {
                  try {
                    await deleteCommentInCloud(replyTarget.id);
                    setReplyTarget(null);
                  } catch (err) {
                    setBusyMsg((err as Error).message || 'Delete failed');
                  }
                }}
                className="rounded-xl bg-rose-600 px-4 py-2.5 text-sm font-bold text-white"
              >
                {t('حذف التعليق', 'Delete', isAr)}
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Announcement Modal */}
      <Modal
        open={showAnnouncementModal}
        onClose={() => setShowAnnouncementModal(false)}
        title={t('إعلان وتعميم الإدارة للموظفين', 'Admin Announcement Broadcast', isAr)}
      >
        <div className="space-y-4">
          <textarea
            rows={4}
            value={announcementDraft}
            onChange={(e) => setAnnouncementDraft(e.target.value)}
            placeholder={t('اكتب تنبيه أو إجازة أو إعلان يظهر لجميع الموظفين...', 'Type broadcast notice for all employees...', isAr)}
            className="w-full rounded-xl border border-border bg-bg p-3 text-sm outline-none focus:border-secondary"
          />
          <button
            type="button"
            onClick={async () => {
              try {
                await pushCompanyPolicyToCloud({
                  companyName: policy?.companyName || 'Attendance Pro',
                  standardCheckInTime: policy?.standardCheckInTime || '08:00',
                  standardCheckOutTime: policy?.standardCheckOutTime || '17:00',
                  weeklyRestDays: policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7],
                  holidays: policy?.holidays || [],
                  symbols: policy?.symbols?.length ? policy.symbols : DEFAULT_SYMBOLS,
                  adminAnnouncement: announcementDraft,
                  dismissedHolidayKeys: policy?.dismissedHolidayKeys,
                  lastHolidaySyncMs: policy?.lastHolidaySyncMs
                });
                setShowAnnouncementModal(false);
              } catch (err) {
                setBusyMsg((err as Error).message || 'Publish failed');
              }
            }}
            className="w-full rounded-xl bg-primary py-3 text-sm font-bold text-on-primary"
          >
            {t('حفظ ونشر للجميع', 'Save & Publish', isAr)}
          </button>
        </div>
      </Modal>
    </div>
  );
}
