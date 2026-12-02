import React, { useEffect, useState } from 'react';
import {
  Calculator,
  MessageSquare,
  Palette,
  Plus,
  RotateCcw,
  Send,
  Trash2
} from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudDayComment,
  CloudDayRecord,
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  CloudLeaveRequest,
  CloudSymbolItem,
  SalaryProfile
} from '../types/models';
import { normalizeEmployeeCode } from '../lib/crypto';
import { holidayCoversDate, isHolidayConfirmed } from '../lib/egyptHolidays';
import {
  expandDateRange,
  resolveAttendanceLeaveType,
  resolveAttendanceStatusForLeaveType
} from '../lib/leaves';
import {
  ABSENT_OR_LEAVE_CATEGORIES,
  applyAutoOvertimeAndNightShift,
  calculateHalfDayMissedMinutes,
  calculateLateMissedMinutes,
  calculateMonthlyPayroll,
  CATEGORY_OPTIONS,
  computeWorkedMinutes,
  createDefaultSalaryProfile,
  DEFAULT_SYMBOLS,
  ensureDefaultSymbols,
  formatMinutesAsTime,
  getDayOfWeek,
  isHolidayOrRestDay,
  parseTimeMinutes,
  resolveCategoryForCode,
  resolveSalaryProfileForCode,
  standardDailyWorkingMinutes
} from '../lib/payroll';
import { DAY_NAMES_AR, DAY_NAMES_EN, t } from '../lib/i18n';
import { AttendanceBadge, EmployeeSelectorStrip, Modal, MonthYearSelector } from '../components/UiPrimitives';
import {
  deleteCommentInCloud,
  pushCompanyPolicyToCloud,
  pushEmployeeMonthToCloud,
  renameLeaveTypeInCloud,
  replyToCommentInCloud,
  submitDayCommentToCloud
} from '../firebase/syncService';

export function CalendarView({
  isAr,
  isAdmin,
  employeeCode,
  accounts,
  months,
  policy,
  comments,
  leaveRequests = [],
  salaryProfiles = [],
  selectedMonth,
  onSelectMonth,
  selectedEmpCode,
  onSelectEmpCode,
  pendingOpenDate,
  onConsumePendingDate,
  onOpenCalculator
}: {
  isAr: boolean;
  isAdmin: boolean;
  employeeCode: string;
  accounts: CloudEmployeeAccount[];
  months: CloudEmployeeMonth[];
  policy: CloudCompanyPolicy | null;
  comments: CloudDayComment[];
  leaveRequests?: CloudLeaveRequest[];
  salaryProfiles?: SalaryProfile[];
  selectedMonth: string;
  onSelectMonth: (m: string) => void;
  selectedEmpCode: string;
  onSelectEmpCode: (code: string) => void;
  pendingOpenDate: string | null;
  onConsumePendingDate: () => void;
  onOpenCalculator: (code: string) => void;
}) {
  const activeSymbols = ensureDefaultSymbols(policy?.symbols);
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkOutStd = policy?.standardCheckOutTime || '17:00';
  const checkInStd = policy?.standardCheckInTime || '08:00';

  const activeEmpCode = isAdmin ? selectedEmpCode : normalizeEmployeeCode(employeeCode);
  const activeEmp = accounts.find((a) => a.employeeCode === activeEmpCode) || accounts[0];
  const monthBundle = months.find(
    (m) => m.employeeCode === (activeEmp?.employeeCode || activeEmpCode) && m.month === selectedMonth
  );
  const monthRecords = monthBundle?.records || [];
  const recordsByDate = Object.fromEntries(monthRecords.map((r) => [r.date, r]));

  const resolvedEmpCode = normalizeEmployeeCode(activeEmp?.employeeCode || activeEmpCode);
  const approvedLeaveByDate: Record<string, CloudLeaveRequest> = {};
  leaveRequests
    .filter(
      (req) =>
        req.status === 'APPROVED' &&
        normalizeEmployeeCode(req.employeeCode) === resolvedEmpCode
    )
    .forEach((req) => {
      expandDateRange(req.startDate, req.endDate || req.startDate).forEach((d) => {
        if (d.startsWith(selectedMonth)) {
          approvedLeaveByDate[d] = req;
        }
      });
    });

  const effectiveRecordsByDate: Record<string, CloudDayRecord> = { ...recordsByDate };
  Object.entries(approvedLeaveByDate).forEach(([dateStr, req]) => {
    const resolvedSymbol =
      resolveAttendanceStatusForLeaveType(req.leaveType, activeSymbols) ||
      (req.leaveType === 'OTHER' ? (isAr ? 'أخرى' : 'Other') : null);
    if (!resolvedSymbol) return;
    const existing = effectiveRecordsByDate[dateStr];
    const existingIsLeave = existing ? resolveAttendanceLeaveType(existing.status, activeSymbols) !== null : false;
    const shouldOverlay = !existing || (!existingIsLeave && (req.reviewedAtMs || 0) > (existing.updatedAt || 0));
    if (shouldOverlay) {
      const leaveNote = req.reason || req.adminReply || '';
      effectiveRecordsByDate[dateStr] = existing
        ? { ...existing, status: resolvedSymbol, note: existing.note || leaveNote }
        : {
            date: dateStr,
            status: resolvedSymbol,
            checkInTime: '',
            checkOutTime: '',
            holidayDay: isHolidayOrRestDay(dateStr, weeklyRestDays, holidays),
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
            note: leaveNote,
            updatedAt: req.reviewedAtMs || Date.now()
          };
    }
  });

  const empMonthComments = comments.filter(
    (c) =>
      normalizeEmployeeCode(c.employeeCode) === normalizeEmployeeCode(activeEmp?.employeeCode || activeEmpCode) &&
      c.date.startsWith(selectedMonth)
  );
  const commentsByDate: Record<string, CloudDayComment[]> = {};
  empMonthComments.forEach((c) => {
    commentsByDate[c.date] = commentsByDate[c.date] || [];
    commentsByDate[c.date].push(c);
  });

  const [editingDate, setEditingDate] = useState<string | null>(null);
  const [formStatus, setFormStatus] = useState('1');
  const [formCheckIn, setFormCheckIn] = useState(checkInStd);
  const [formCheckOut, setFormCheckOut] = useState(checkOutStd);
  const [formNight, setFormNight] = useState(false);
  const [formOvertimeHrs, setFormOvertimeHrs] = useState('0');
  const [formDelayMins, setFormDelayMins] = useState('0');
  const [formOvernight, setFormOvernight] = useState(false);
  const [formSat, setFormSat] = useState(false);
  const [formFri, setFormFri] = useState(false);
  const [formHolidayWork, setFormHolidayWork] = useState(false);
  const [formNote, setFormNote] = useState('');
  const [newCommentText, setNewCommentText] = useState('');
  const [replyDrafts, setReplyDrafts] = useState<Record<string, string>>({});
  const [calendarError, setCalendarError] = useState<string | null>(null);

  const activeProfile: SalaryProfile = activeEmp
    ? resolveSalaryProfileForCode(activeEmp.employeeCode, salaryProfiles, 0)
    : createDefaultSalaryProfile();
  const workingHours = activeProfile.monthlyWorkingHours > 0 ? activeProfile.monthlyWorkingHours : 240;
  const hourlyRate = activeProfile.basicSalary > 0 ? activeProfile.basicSalary / workingHours : 0;
  const dailyBaseRate = activeProfile.basicSalary / 30;

  const [showManageSymbols, setShowManageSymbols] = useState(false);
  const [editSymOldCode, setEditSymOldCode] = useState<string | null>(null);
  const [symCode, setSymCode] = useState('');
  const [symTitleAr, setSymTitleAr] = useState('');
  const [symTitleEn, setSymTitleEn] = useState('');
  const [symColor, setSymColor] = useState('#3B82F6');
  const [symCategory, setSymCategory] = useState('LEAVE_ANNUAL');

  const openDayModal = (dateStr: string) => {
    const existing = effectiveRecordsByDate[dateStr];
    setEditingDate(dateStr);
    setNewCommentText('');
    if (existing) {
      setFormStatus(existing.status);
      setFormCheckIn(existing.checkInTime || checkInStd);
      setFormCheckOut(existing.checkOutTime || checkOutStd);
      setFormNight(existing.hasNightShift);
      setFormOvertimeHrs(String(existing.overtimeHours || 0));
      setFormDelayMins(String(existing.delayMinutes || 0));
      setFormOvernight(existing.overnightWork);
      setFormSat(existing.saturdayWork);
      setFormFri(existing.fridayWork);
      setFormHolidayWork(existing.officialHolidayWork);
      setFormNote(existing.note || '');
    } else {
      const dow = getDayOfWeek(dateStr);
      const isFri = dow === 6;
      const isSat = dow === 7;
      setFormStatus('1');
      setFormCheckIn(checkInStd);
      setFormCheckOut(checkOutStd);
      setFormNight(false);
      setFormOvertimeHrs('0');
      setFormDelayMins('0');
      setFormOvernight(false);
      setFormSat(isSat);
      setFormFri(isFri);
      setFormHolidayWork(holidays.some((h) => isHolidayConfirmed(h) && holidayCoversDate(h, dateStr)));
      setFormNote('');
    }
  };

  useEffect(() => {
    if (pendingOpenDate && pendingOpenDate.startsWith(selectedMonth)) {
      openDayModal(pendingOpenDate);
      onConsumePendingDate();
    }
  }, [pendingOpenDate, selectedMonth]);

  const [yearNum, monthNum] = selectedMonth.split('-').map(Number);
  const daysInMonth = new Date(yearNum || 2026, monthNum || 1, 0).getDate();
  const daysArray = Array.from({ length: daysInMonth }, (_, i) => {
    const dayStr = String(i + 1).padStart(2, '0');
    return `${selectedMonth}-${dayStr}`;
  });

  const handleSaveDay = async () => {
    if (!editingDate || !activeEmp) return;
    try {
      setCalendarError(null);
      const cat = resolveCategoryForCode(formStatus, activeSymbols);
      const parsedDelay = parseInt(formDelayMins, 10) || 0;
      const effectiveDelay =
        cat === 'HALF_DAY'
          ? calculateHalfDayMissedMinutes(formCheckIn, formCheckOut, workingHours, parsedDelay)
          : cat === 'LATE'
            ? (parsedDelay > 0 ? parsedDelay : calculateLateMissedMinutes(formCheckIn, formCheckOut, checkInStd, checkOutStd))
            : parsedDelay;
      const raw: CloudDayRecord = {
        date: editingDate,
        status: formStatus,
        checkInTime: formCheckIn,
        checkOutTime: formCheckOut,
        holidayDay: isHolidayOrRestDay(editingDate, weeklyRestDays, holidays),
        hasOvertime: Number(formOvertimeHrs) > 0,
        overtimeHours: Number(formOvertimeHrs) || 0,
        overtimeDaysCount: 0,
        hasNightShift: formNight,
        nightShiftHours: formNight ? 3 : 0,
        nightShiftDaysCount: formNight ? 1 : 0,
        overnightWork: formOvernight,
        saturdayWork: formSat,
        fridayWork: formFri,
        officialHolidayWork: formHolidayWork,
        delayMinutes: effectiveDelay,
        note: formNote,
        updatedAt: Date.now()
      };
      const calculated = applyAutoOvertimeAndNightShift(
        raw,
        weeklyRestDays,
        holidays,
        checkOutStd,
        activeSymbols
      );
      const updatedList = monthRecords.filter((r) => r.date !== editingDate).concat(calculated);
      await pushEmployeeMonthToCloud(activeEmp.employeeCode, activeEmp.employeeName, selectedMonth, updatedList);
      setEditingDate(null);
    } catch (err) {
      setCalendarError((err as Error).message || t('فشل حفظ اليوم', 'Failed to save day', isAr));
    }
  };

  const handleDeleteDay = async () => {
    if (!editingDate || !activeEmp) return;
    try {
      setCalendarError(null);
      const updatedList = monthRecords.filter((r) => r.date !== editingDate);
      await pushEmployeeMonthToCloud(activeEmp.employeeCode, activeEmp.employeeName, selectedMonth, updatedList);
      setEditingDate(null);
    } catch (err) {
      setCalendarError((err as Error).message || t('فشل حذف سجل اليوم', 'Failed to delete day', isAr));
    }
  };

  const handleSaveSymbol = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanCode = symCode.trim();
    if (!cleanCode) return;
    try {
      setCalendarError(null);
      const nextItem: CloudSymbolItem = {
        code: cleanCode,
        titleAr: symTitleAr.trim() || cleanCode,
        titleEn: symTitleEn.trim() || symTitleAr.trim() || cleanCode,
        description: symTitleAr.trim() || cleanCode,
        colorHex: symColor,
        systemDefault: false,
        sortOrder: activeSymbols.length + 1,
        category: symCategory
      };
      const nextList = editSymOldCode
        ? activeSymbols.filter((s) => s.code !== editSymOldCode && s.code !== cleanCode).concat(nextItem)
        : activeSymbols.filter((s) => s.code !== cleanCode).concat(nextItem);

      // If renamed an existing code, migrate affected cloud attendance months & leaves automatically!
      if (editSymOldCode && editSymOldCode !== cleanCode) {
        const oldUpper = editSymOldCode.trim().toUpperCase();
        for (const mBundle of months) {
          const hasOld = mBundle.records.some((r) => r.status.trim().toUpperCase() === oldUpper);
          if (hasOld) {
            const migrated = mBundle.records.map((r) =>
              r.status.trim().toUpperCase() === oldUpper ? { ...r, status: cleanCode, updatedAt: Date.now() } : r
            );
            await pushEmployeeMonthToCloud(mBundle.employeeCode, mBundle.employeeName, mBundle.month, migrated);
          }
        }
        await renameLeaveTypeInCloud(editSymOldCode, cleanCode);
      }

      await pushCompanyPolicyToCloud({
        companyName: policy?.companyName || 'Attendance Pro',
        standardCheckInTime: checkInStd,
        standardCheckOutTime: checkOutStd,
        weeklyRestDays,
        holidays,
        symbols: nextList,
        adminAnnouncement: policy?.adminAnnouncement || '',
        dismissedHolidayKeys: policy?.dismissedHolidayKeys,
        lastHolidaySyncMs: policy?.lastHolidaySyncMs
      });
      setEditSymOldCode(null);
      setSymCode('');
      setSymTitleAr('');
      setSymTitleEn('');
    } catch (err) {
      setCalendarError((err as Error).message || t('فشل حفظ الرمز', 'Failed to save symbol', isAr));
    }
  };

  const activeDayComments = editingDate ? commentsByDate[editingDate] || [] : [];

  const liveModalPreview = editingDate
    ? (() => {
        const previewRaw: CloudDayRecord = {
          date: editingDate,
          status: formStatus,
          checkInTime: formCheckIn,
          checkOutTime: formCheckOut,
          holidayDay: isHolidayOrRestDay(editingDate, weeklyRestDays, holidays),
          hasOvertime: Number(formOvertimeHrs) > 0,
          overtimeHours: Number(formOvertimeHrs) || 0,
          overtimeDaysCount: 0,
          hasNightShift: formNight,
          nightShiftHours: formNight ? activeProfile.nightShiftHours || 3 : 0,
          nightShiftDaysCount: formNight ? 1 : 0,
          overnightWork: formOvernight,
          saturdayWork: formSat,
          fridayWork: formFri,
          officialHolidayWork: formHolidayWork,
          delayMinutes: parseInt(formDelayMins, 10) || 0,
          note: formNote,
          updatedAt: Date.now()
        };
        const calculated = applyAutoOvertimeAndNightShift(
          previewRaw,
          weeklyRestDays,
          holidays,
          checkOutStd,
          activeSymbols
        );
        const dayPayroll = calculateMonthlyPayroll({
          month: selectedMonth,
          profile: activeProfile,
          records: [calculated],
          holidays,
          weeklyRestDays,
          standardCheckOutTime: checkOutStd,
          symbols: activeSymbols,
          standardCheckInTime: checkInStd
        });
        const cat = resolveCategoryForCode(calculated.status, activeSymbols);
        return { calculated, dayPayroll, cat };
      })()
    : null;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <MonthYearSelector month={selectedMonth} onChange={onSelectMonth} isAr={isAr} />
        <div className="flex gap-2">
          {isAdmin && (
            <button
              type="button"
              onClick={() => setShowManageSymbols(true)}
              className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface px-3 py-2 text-xs font-bold text-text-main shadow-sm"
            >
              <Palette className="h-4 w-4 text-secondary" />
              <span>{t('إدارة رموز الحضور والإجازات', 'Manage Symbols', isAr)}</span>
            </button>
          )}
          <button
            type="button"
            onClick={() => activeEmp && onOpenCalculator(activeEmp.employeeCode)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-secondary px-3.5 py-2 text-xs font-bold text-on-secondary shadow-sm"
          >
            <Calculator className="h-4 w-4" />
            <span>{t('مرتب الشهر', 'Month Payslip', isAr)}</span>
          </button>
        </div>
      </div>

      {isAdmin && accounts.length > 0 && (
        <EmployeeSelectorStrip
          employees={accounts}
          selectedCode={activeEmp?.employeeCode || activeEmpCode}
          onSelect={onSelectEmpCode}
          includeAdmin={false}
          isAr={isAr}
        />
      )}

      {calendarError && (
        <div className="flex items-center justify-between rounded-2xl border border-rose-300 bg-rose-50 px-4 py-2.5 text-xs font-bold text-rose-900">
          <span>{calendarError}</span>
          <button type="button" onClick={() => setCalendarError(null)} className="underline">OK</button>
        </div>
      )}

      {activeProfile.basicSalary > 0 && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-emerald-200 bg-emerald-50/70 px-4 py-2.5 text-xs font-bold text-emerald-900 dark:border-emerald-800 dark:bg-emerald-950/30 dark:text-emerald-200">
          <span>
            {t(
              `الراتب الأساسي: ${activeProfile.basicSalary.toLocaleString()} ج.م • قيمة اليوم (/30): ${dailyBaseRate.toFixed(2)} ج.م`,
              `Basic: ${activeProfile.basicSalary.toLocaleString()} EGP • Daily (/30): ${dailyBaseRate.toFixed(2)} EGP`,
              isAr
            )}
          </span>
          <span>
            {t(`سعر الساعة: ${hourlyRate.toFixed(2)} ج.م`, `Hourly Rate: ${hourlyRate.toFixed(2)} EGP`, isAr)}
          </span>
        </div>
      )}

      {/* Quick Jump Strip for Commented Days */}
      {empMonthComments.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 rounded-2xl border border-amber-300 bg-amber-50/70 px-3.5 py-2.5 dark:border-amber-800 dark:bg-amber-950/30">
          <span className="flex items-center gap-1 text-xs font-extrabold text-amber-800 dark:text-amber-300">
            <MessageSquare className="h-4 w-4" />
            {t('أيام بها تعليقات هذا الشهر:', 'Commented Days:', isAr)}
          </span>
          {Array.from(new Set(empMonthComments.map((c) => c.date))).map((dt) => {
            const hasPending = (commentsByDate[dt] || []).some((c) => c.status === 'PENDING');
            return (
              <button
                key={dt}
                type="button"
                onClick={() => openDayModal(dt)}
                className={`rounded-full px-3 py-1 text-xs font-bold text-white ${
                  hasPending ? 'bg-amber-500' : 'bg-purple-600'
                }`}
              >
                {dt.slice(8)} {hasPending ? '• ⏳' : '• ✓'}
              </button>
            );
          })}
        </div>
      )}

      {/* Symbols Legend */}
      <div className="flex flex-wrap gap-1.5 rounded-2xl border border-border bg-surface p-3 shadow-sm">
        {activeSymbols.map((s) => (
          <div key={s.code} className="inline-flex items-center gap-1.5 rounded-full bg-surface-variant px-2.5 py-1 text-[11px] font-bold">
            <span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: s.colorHex }} />
            <span>{s.code}: {isAr ? s.titleAr : s.titleEn || s.titleAr}</span>
          </div>
        ))}
        <div className="inline-flex items-center gap-1.5 rounded-full bg-surface-variant px-2.5 py-1 text-[11px] font-bold">
          <span className="h-2.5 w-2.5 rounded-full bg-blue-600" />
          <span>{t('ملاحظة الإدارة', 'Admin Note', isAr)}</span>
        </div>
      </div>

      {/* Days Grid */}
      <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4 md:grid-cols-7">
        {daysArray.map((dateStr) => {
          const rec = effectiveRecordsByDate[dateStr];
          const dayCommentsList = commentsByDate[dateStr] || [];
          const hasComments = dayCommentsList.length > 0;
          const hasPending = dayCommentsList.some((c) => c.status === 'PENDING');
          const hasAdminNote = Boolean(rec?.note && rec.note.trim());
          const dow = getDayOfWeek(dateStr) || 1;
          const isRest = isHolidayOrRestDay(dateStr, weeklyRestDays, holidays);
          const dayName = isAr ? DAY_NAMES_AR[dow] : DAY_NAMES_EN[dow];

          let borderClass = 'border-border bg-surface';
          if (hasPending) {
            borderClass = 'border-2 border-amber-500 bg-amber-50/70 dark:bg-amber-950/30';
          } else if (hasComments) {
            borderClass = 'border-2 border-purple-500 bg-purple-50/60 dark:bg-purple-950/30';
          } else if (isRest) {
            borderClass = 'border-border bg-surface-variant/60';
          }

          return (
            <button
              key={dateStr}
              type="button"
              onClick={() => openDayModal(dateStr)}
              className={`flex flex-col items-start justify-between rounded-2xl border p-3 text-start shadow-sm transition hover:scale-[1.01] hover:shadow ${borderClass}`}
            >
              <div className="flex w-full items-center justify-between gap-1">
                <div className="flex items-center gap-1">
                  <span className="text-sm font-black text-text-main">{dateStr.slice(8)}</span>
                  {hasAdminNote && <span className="h-2 w-2 rounded-full bg-blue-600" title={rec?.note} />}
                </div>
                <div className="flex items-center gap-1">
                  {hasComments && (
                    <span
                      className={`inline-flex items-center gap-0.5 rounded-full px-1.5 py-0.5 text-[10px] font-bold text-white ${
                        hasPending ? 'bg-amber-500' : 'bg-purple-600'
                      }`}
                    >
                      <MessageSquare className="h-2.5 w-2.5" />
                      {dayCommentsList.length}
                    </span>
                  )}
                  {rec && <AttendanceBadge code={rec.status} symbols={activeSymbols} compact />}
                </div>
              </div>
              <div className="mt-2 w-full">
                <div className="text-[11px] font-bold text-text-muted">{dayName}</div>
                <div className="mt-1 flex flex-wrap gap-1">
                  {rec?.hasNightShift && (
                    <span className="rounded bg-indigo-100 px-1 text-[9px] font-bold text-indigo-700">
                      {t('سهرة', 'Night', isAr)}
                    </span>
                  )}
                  {rec?.saturdayWork && (
                    <span className="rounded bg-emerald-100 px-1 text-[9px] font-bold text-emerald-700">
                      {t('سبت', 'Sat', isAr)}
                    </span>
                  )}
                  {rec?.overnightWork && (
                    <span className="rounded bg-purple-100 px-1 text-[9px] font-bold text-purple-700">
                      {t('بيات', '25.5h', isAr)}
                    </span>
                  )}
                </div>
              </div>
            </button>
          );
        })}
      </div>

      {/* Day Details + Comments + Edit Modal */}
      <Modal
        open={Boolean(editingDate)}
        onClose={() => setEditingDate(null)}
        title={`${t('تفاصيل اليوم:', 'Day Details:', isAr)} ${editingDate || ''} (${activeEmp?.employeeName || ''})`}
      >
        {editingDate && (
          <div className="space-y-4">
            {approvedLeaveByDate[editingDate] && (() => {
              const appLeave = approvedLeaveByDate[editingDate];
              const sym =
                resolveAttendanceStatusForLeaveType(appLeave.leaveType, activeSymbols) ||
                (appLeave.leaveType === 'OTHER' ? (isAr ? 'أخرى' : 'Other') : appLeave.leaveType);
              return (
                <div className="rounded-2xl border border-emerald-300 bg-emerald-50/80 p-3 text-xs text-emerald-900 dark:border-emerald-800 dark:bg-emerald-950/30 dark:text-emerald-200">
                  <div className="flex items-center justify-between gap-2 font-extrabold">
                    <span>{t(`إجازة معتمدة (${sym})`, `Approved Leave (${sym})`, isAr)}</span>
                    <AttendanceBadge code={sym} symbols={activeSymbols} compact />
                  </div>
                  {appLeave.reviewedByName && (
                    <div className="mt-1 text-[11px] opacity-85">
                      {t('اعتمده:', 'Reviewed by:', isAr)} {appLeave.reviewedByName}
                    </div>
                  )}
                  {(appLeave.adminReply || appLeave.reason) && (
                    <div className="mt-1 text-[11px] font-semibold">
                      {appLeave.adminReply || appLeave.reason}
                    </div>
                  )}
                </div>
              );
            })()}
            {/* TOP: Comments & Inquiries Section */}
            <div className="space-y-2.5 rounded-2xl border border-amber-300 bg-amber-50/50 p-3.5 dark:border-amber-800 dark:bg-amber-950/20">
              <div className="flex items-center gap-1.5 text-xs font-extrabold text-text-main">
                <MessageSquare className="h-4 w-4 text-amber-500" />
                <span>{t('التعليقات والاستفسارات على هذا اليوم', 'Comments & Inquiries for this Day', isAr)}</span>
              </div>

              {activeDayComments.length === 0 ? (
                <p className="text-xs text-text-muted">
                  {t('لا توجد تعليقات لهذا اليوم.', 'No comments on this day.', isAr)}
                </p>
              ) : (
                <div className="space-y-2">
                  {activeDayComments.map((c) => (
                    <div key={c.id} className="rounded-xl border border-border bg-surface p-3 text-xs">
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-bold text-text-main">{c.commentText}</span>
                        {(isAdmin || c.status === 'PENDING') && (
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                setCalendarError(null);
                                await deleteCommentInCloud(c.id);
                              } catch (err) {
                                setCalendarError((err as Error).message || t('فشل حذف التعليق', 'Delete failed', isAr));
                              }
                            }}
                            className="rounded-lg bg-rose-50 p-1 text-rose-600"
                            title={t('حذف التعليق', 'Delete Comment', isAr)}
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                      {c.adminReply && (
                        <div className="mt-1.5 rounded-lg bg-emerald-50 p-2 text-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-200">
                          <strong>{t('رد الإدارة:', 'Reply:', isAr)}</strong> {c.adminReply}
                        </div>
                      )}
                      {isAdmin && (
                        <div className="mt-2 flex gap-1.5">
                          <input
                            type="text"
                            value={replyDrafts[c.id] ?? c.adminReply ?? ''}
                            onChange={(e) => setReplyDrafts({ ...replyDrafts, [c.id]: e.target.value })}
                            placeholder={t('اكتب رد الإدارة...', 'Write admin reply...', isAr)}
                            className="flex-1 rounded-lg border border-border bg-bg px-2.5 py-1.5 text-xs"
                          />
                          <button
                            type="button"
                            onClick={async () => {
                              try {
                                setCalendarError(null);
                                await replyToCommentInCloud(c.id, replyDrafts[c.id] ?? c.adminReply ?? '', 'RESOLVED');
                              } catch (err) {
                                setCalendarError((err as Error).message || t('فشل إرسال الرد', 'Reply failed', isAr));
                              }
                            }}
                            className="rounded-lg bg-primary px-3 py-1.5 text-xs font-bold text-on-primary"
                          >
                            {t('رد', 'Reply', isAr)}
                          </button>
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              )}

              {!isAdmin && activeEmp && (
                <div className="flex gap-2 pt-1">
                  <input
                    type="text"
                    value={newCommentText}
                    onChange={(e) => setNewCommentText(e.target.value)}
                    placeholder={t('أضف استفسار أو تعليق على هذا اليوم...', 'Add note or inquiry for this day...', isAr)}
                    className="flex-1 rounded-xl border border-border bg-surface px-3 py-2 text-xs"
                  />
                  <button
                    type="button"
                    onClick={async () => {
                      if (!newCommentText.trim()) return;
                      try {
                        setCalendarError(null);
                        await submitDayCommentToCloud(
                          activeEmp.employeeCode,
                          activeEmp.employeeName,
                          editingDate,
                          newCommentText
                        );
                        setNewCommentText('');
                      } catch (err) {
                        setCalendarError((err as Error).message || t('فشل إرسال التعليق', 'Failed to send comment', isAr));
                      }
                    }}
                    className="inline-flex items-center gap-1 rounded-xl bg-amber-500 px-3 py-2 text-xs font-bold text-white"
                  >
                    <Send className="h-3.5 w-3.5" />
                    <span>{t('إرسال', 'Send', isAr)}</span>
                  </button>
                </div>
              )}
            </div>

            {activeProfile.basicSalary > 0 && liveModalPreview && (
              <div className="rounded-2xl border border-teal-200 bg-teal-50/70 p-3 text-xs dark:border-teal-800 dark:bg-teal-950/30">
                <div className="flex flex-wrap items-center justify-between gap-2 font-extrabold text-teal-900 dark:text-teal-200">
                  <span>{t('الأثر المالي لهذا اليوم حسب المرتب الحالي:', 'Daily Salary Impact:', isAr)}</span>
                  <span>
                    {t(`اليومي: ${dailyBaseRate.toFixed(2)} ج.م • الساعة: ${hourlyRate.toFixed(2)} ج.م`, `Daily: ${dailyBaseRate.toFixed(2)} • Hr: ${hourlyRate.toFixed(2)}`, isAr)}
                  </span>
                </div>
                <p className="mt-1 font-bold text-teal-800 dark:text-teal-300">
                  {liveModalPreview.cat === 'ABSENT'
                    ? t(
                        `غياب: قيمة اليوم من الأساسي = ${dailyBaseRate.toFixed(2)} ج.م (بدون إضافي أو وجبة)`,
                        `Absent: Daily basic share = ${dailyBaseRate.toFixed(2)} EGP (No overtime)`,
                        isAr
                      )
                    : liveModalPreview.cat === 'HALF_DAY'
                      ? t(
                          `نص يوم: ناقص ${liveModalPreview.dayPayroll.halfDayMissedMinutesTotal} د — خصم تلقائي: ${liveModalPreview.dayPayroll.halfDayDeduction.toFixed(2)} ج.م`,
                          `Half Day: Missed ${liveModalPreview.dayPayroll.halfDayMissedMinutesTotal}m — Deduction: ${liveModalPreview.dayPayroll.halfDayDeduction.toFixed(2)} EGP`,
                          isAr
                        )
                      : liveModalPreview.dayPayroll.lateDeduction > 0
                        ? t(
                            `تأخير ${liveModalPreview.dayPayroll.lateMinutesTotal} د — خصم التأخير: ${liveModalPreview.dayPayroll.lateDeduction.toFixed(2)} ج.م`,
                            `Late ${liveModalPreview.dayPayroll.lateMinutesTotal}m — Deduction: ${liveModalPreview.dayPayroll.lateDeduction.toFixed(2)} EGP`,
                            isAr
                          )
                        : ABSENT_OR_LEAVE_CATEGORIES.has(liveModalPreview.cat)
                          ? t(
                              `إجازة / راحة (مشمولة بالأساسي ${dailyBaseRate.toFixed(2)} ج.م/يوم)${liveModalPreview.dayPayroll.totalOvertimePayIncludingMeals > 0 ? ` + إضافي ${liveModalPreview.dayPayroll.totalOvertimePayIncludingMeals.toFixed(2)} ج.م` : ''}`,
                              `Leave/Rest (Covered by basic ${dailyBaseRate.toFixed(2)}/day)`,
                              isAr
                            )
                          : liveModalPreview.dayPayroll.totalOvertimePayIncludingMeals > 0
                            ? t(
                                `حضور محسوب بالأساسي + إضافي ووجبات: +${liveModalPreview.dayPayroll.totalOvertimePayIncludingMeals.toFixed(2)} ج.م (${liveModalPreview.dayPayroll.totalOvertimeHours.toFixed(1)} س)`,
                                `Present + Overtime & Meals: +${liveModalPreview.dayPayroll.totalOvertimePayIncludingMeals.toFixed(2)} EGP (${liveModalPreview.dayPayroll.totalOvertimeHours.toFixed(1)}h)`,
                                isAr
                              )
                            : t(
                                `يوم حضور منتظم (قيمة اليوم من الأساسي: ${dailyBaseRate.toFixed(2)} ج.م)`,
                                `Regular Present Day (Daily basic share: ${dailyBaseRate.toFixed(2)} EGP)`,
                                isAr
                              )}
                </p>
              </div>
            )}

            {!isAdmin && formNote.trim() && (
              <div className="rounded-2xl border border-blue-200 bg-blue-50/80 p-3 text-xs font-bold text-blue-900 dark:border-blue-800 dark:bg-blue-950/30 dark:text-blue-200">
                <div>{t('ملاحظة الإدارة على هذا اليوم:', 'Admin Note for this Day:', isAr)}</div>
                <p className="mt-1 font-semibold">{formNote}</p>
              </div>
            )}

            {/* Attendance Record Details / Edit (Admin edits, Employee views read-only) */}
            <div>
              <label className="mb-1.5 block text-xs font-bold text-text-muted">{t('رمز الحالة', 'Attendance Symbol', isAr)}</label>
              <div className="flex flex-wrap gap-1.5">
                {activeSymbols.map((s) => (
                  <button
                    key={s.code}
                    type="button"
                    disabled={!isAdmin}
                    onClick={() => {
                      const prevCat = resolveCategoryForCode(formStatus, activeSymbols);
                      const nextCat = s.category || resolveCategoryForCode(s.code, activeSymbols);
                      setFormStatus(s.code);
                      if (nextCat === 'HALF_DAY') {
                        setFormOvernight(false);
                        setFormNight(false);
                        setFormSat(false);
                        setFormFri(false);
                        setFormHolidayWork(false);
                        setFormOvertimeHrs('0');
                        if (prevCat !== 'HALF_DAY') {
                          const startMins = parseTimeMinutes(formCheckIn) ?? parseTimeMinutes(checkInStd) ?? 480;
                          const inStr = formCheckIn || formatMinutesAsTime(startMins);
                          const dailyTarget = standardDailyWorkingMinutes(workingHours);
                          const outStr = !formCheckOut || formCheckOut === checkOutStd
                            ? formatMinutesAsTime(startMins + Math.floor(dailyTarget / 2))
                            : formCheckOut;
                          setFormCheckIn(inStr);
                          setFormCheckOut(outStr);
                          const missed = calculateHalfDayMissedMinutes(inStr, outStr, workingHours);
                          setFormDelayMins(String(missed));
                        }
                      } else if (nextCat === 'LATE' && prevCat !== 'LATE') {
                        const inStr = formCheckIn || checkInStd;
                        const outStr = formCheckOut || checkOutStd;
                        setFormCheckIn(inStr);
                        setFormCheckOut(outStr);
                        const late = calculateLateMissedMinutes(inStr, outStr, checkInStd, checkOutStd);
                        setFormDelayMins(String(late));
                      }
                    }}
                    className={`rounded-xl border px-3 py-1.5 text-xs font-extrabold transition ${
                      formStatus === s.code ? 'ring-2 ring-primary ring-offset-1' : 'opacity-80'
                    }`}
                    style={{
                      backgroundColor: formStatus === s.code ? s.colorHex : undefined,
                      color: formStatus === s.code ? '#FFF' : undefined
                    }}
                  >
                    {s.code} ({isAr ? s.titleAr : s.titleEn || s.titleAr})
                  </button>
                ))}
              </div>
            </div>

            {(() => {
              const selectedCat = resolveCategoryForCode(formStatus, activeSymbols);
              const isHd = selectedCat === 'HALF_DAY';
              const isLt = selectedCat === 'LATE';
              const workedMins = computeWorkedMinutes(formCheckIn, formCheckOut);
              const missedMins = calculateHalfDayMissedMinutes(formCheckIn, formCheckOut, workingHours, parseInt(formDelayMins, 10) || 0);
              const hdDeductionEgp = (missedMins / 60.0) * hourlyRate;
              const activeLateMins = isLt
                ? (parseInt(formDelayMins, 10) || calculateLateMissedMinutes(formCheckIn, formCheckOut, checkInStd, checkOutStd))
                : 0;
              const lateDedEgp = (activeLateMins / 60.0) * hourlyRate;

              return (
                <>
                  {isHd && (
                    <div className="rounded-2xl border border-pink-300 bg-pink-50/70 p-3 text-xs dark:border-pink-800 dark:bg-pink-950/30">
                      <div className="font-extrabold text-pink-700 dark:text-pink-300">
                        {t('تفاصيل ساعات العمل — نص يوم (خصم فرق الساعات تلقائياً)', 'Half-Day Hours (Auto Salary Deduction)', isAr)}
                      </div>
                      <div className="mt-2 grid grid-cols-2 gap-3">
                        <div>
                          <label className="mb-1 block text-xs font-bold text-pink-800 dark:text-pink-200">{t('اشتغل من إمتى', 'Worked From', isAr)}</label>
                          <input
                            type="time"
                            disabled={!isAdmin}
                            value={formCheckIn}
                            onChange={(e) => {
                              const nextIn = e.target.value;
                              setFormCheckIn(nextIn);
                              setFormDelayMins(String(calculateHalfDayMissedMinutes(nextIn, formCheckOut, workingHours)));
                            }}
                            className="w-full rounded-xl border border-pink-300 bg-bg px-3 py-2 text-sm"
                          />
                        </div>
                        <div>
                          <label className="mb-1 block text-xs font-bold text-pink-800 dark:text-pink-200">{t('مشي إمتى', 'Left At', isAr)}</label>
                          <input
                            type="time"
                            disabled={!isAdmin}
                            value={formCheckOut}
                            onChange={(e) => {
                              const nextOut = e.target.value;
                              setFormCheckOut(nextOut);
                              setFormDelayMins(String(calculateHalfDayMissedMinutes(formCheckIn, nextOut, workingHours)));
                            }}
                            className="w-full rounded-xl border border-pink-300 bg-bg px-3 py-2 text-sm"
                          />
                        </div>
                      </div>
                      <div className="mt-2 font-bold text-rose-600">
                        {t(
                          `اشتغل: ${workedMins !== null ? (workedMins / 60).toFixed(1) : '--'} س | ناقص للخصم: ${(missedMins / 60).toFixed(1)} س (${missedMins} د)${hourlyRate > 0 ? ` | الخصم: ${hdDeductionEgp.toFixed(2)} ج.م` : ''}`,
                          `Worked: ${workedMins !== null ? (workedMins / 60).toFixed(1) : '--'}h | Missed: ${(missedMins / 60).toFixed(1)}h (${missedMins}m)${hourlyRate > 0 ? ` | Deduct: ${hdDeductionEgp.toFixed(2)} EGP` : ''}`,
                          isAr
                        )}
                      </div>
                    </div>
                  )}

                  {isLt && (
                    <div className="rounded-2xl border border-orange-300 bg-orange-50/70 p-3 text-xs dark:border-orange-800 dark:bg-orange-950/30">
                      <div className="font-extrabold text-orange-700 dark:text-orange-300">
                        {t(`تفاصيل وقت التأخير (${checkInStd} - ${checkOutStd})`, `Late Arrival/Departure (${checkInStd} - ${checkOutStd})`, isAr)}
                      </div>
                      <div className="mt-2 grid grid-cols-2 gap-3">
                        <div>
                          <label className="mb-1 block text-xs font-bold text-orange-800 dark:text-orange-200">{t('جه إمتى', 'Arrived At', isAr)}</label>
                          <input
                            type="time"
                            disabled={!isAdmin}
                            value={formCheckIn}
                            onChange={(e) => {
                              const nextIn = e.target.value;
                              setFormCheckIn(nextIn);
                              setFormDelayMins(String(calculateLateMissedMinutes(nextIn, formCheckOut, checkInStd, checkOutStd)));
                            }}
                            className="w-full rounded-xl border border-orange-300 bg-bg px-3 py-2 text-sm"
                          />
                        </div>
                        <div>
                          <label className="mb-1 block text-xs font-bold text-orange-800 dark:text-orange-200">{t('مشي إمتى', 'Left At', isAr)}</label>
                          <input
                            type="time"
                            disabled={!isAdmin}
                            value={formCheckOut}
                            onChange={(e) => {
                              const nextOut = e.target.value;
                              setFormCheckOut(nextOut);
                              setFormDelayMins(String(calculateLateMissedMinutes(formCheckIn, nextOut, checkInStd, checkOutStd)));
                            }}
                            className="w-full rounded-xl border border-orange-300 bg-bg px-3 py-2 text-sm"
                          />
                        </div>
                      </div>
                      <div className="mt-2 font-bold text-rose-600">
                        {t(
                          `إجمالي التأخير: ${activeLateMins} د${hourlyRate > 0 ? ` | الخصم من المرتب: ${lateDedEgp.toFixed(2)} ج.م` : ''}`,
                          `Total Delay: ${activeLateMins}m${hourlyRate > 0 ? ` | Deduction: ${lateDedEgp.toFixed(2)} EGP` : ''}`,
                          isAr
                        )}
                      </div>
                    </div>
                  )}

                  {!isHd && !isLt && (
                    <div className="grid grid-cols-2 gap-3">
                      <div>
                        <label className="mb-1 block text-xs font-bold text-text-muted">{t('الحضور', 'Check In', isAr)}</label>
                        <input
                          type="time"
                          disabled={!isAdmin}
                          value={formCheckIn}
                          onChange={(e) => setFormCheckIn(e.target.value)}
                          className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm"
                        />
                      </div>
                      <div>
                        <label className="mb-1 block text-xs font-bold text-text-muted">{t('الانصراف', 'Check Out', isAr)}</label>
                        <input
                          type="time"
                          disabled={!isAdmin}
                          value={formCheckOut}
                          onChange={(e) => setFormCheckOut(e.target.value)}
                          className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm"
                        />
                      </div>
                    </div>
                  )}
                </>
              );
            })()}

            <div className="grid grid-cols-2 gap-2 text-xs font-bold">
              <label className="flex items-center gap-2 rounded-xl border border-border p-2.5">
                <input type="checkbox" disabled={!isAdmin} checked={formNight} onChange={(e) => setFormNight(e.target.checked)} />
                <span>{t('سهرة (3 ساعات + 85 ج)', 'Night Shift (3h + 85)', isAr)}</span>
              </label>
              <label className="flex items-center gap-2 rounded-xl border border-border p-2.5">
                <input type="checkbox" disabled={!isAdmin} checked={formSat} onChange={(e) => setFormSat(e.target.checked)} />
                <span>{t('عمل السبت (16 س / 22 س)', 'Saturday Work', isAr)}</span>
              </label>
              <label className="flex items-center gap-2 rounded-xl border border-border p-2.5">
                <input type="checkbox" disabled={!isAdmin} checked={formOvernight} onChange={(e) => setFormOvernight(e.target.checked)} />
                <span>{t('بيات (25.5 س بدون وجبة)', 'Overnight (25.5h, No meal)', isAr)}</span>
              </label>
              <label className="flex items-center gap-2 rounded-xl border border-border p-2.5">
                <input type="checkbox" disabled={!isAdmin} checked={formFri} onChange={(e) => setFormFri(e.target.checked)} />
                <span>{t('عمل الجمعة', 'Friday Work', isAr)}</span>
              </label>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="mb-1 block text-xs font-bold text-text-muted">{t('ساعات إضافي يدوية', 'Extra OT Hours', isAr)}</label>
                <input
                  type="number"
                  step="0.5"
                  disabled={!isAdmin}
                  value={formOvertimeHrs}
                  onChange={(e) => setFormOvertimeHrs(e.target.value)}
                  className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-bold text-text-muted">{t('دقائق التأخير / الخصم', 'Delay / Missed Mins', isAr)}</label>
                <input
                  type="number"
                  disabled={!isAdmin}
                  value={formDelayMins}
                  onChange={(e) => setFormDelayMins(e.target.value)}
                  className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm"
                />
              </div>
            </div>

            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">{t('ملاحظات اليوم', 'Day Note', isAr)}</label>
              <input
                type="text"
                disabled={!isAdmin}
                value={formNote}
                onChange={(e) => setFormNote(e.target.value)}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm"
              />
            </div>

            {isAdmin && (
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={handleSaveDay}
                  className="flex-1 rounded-xl bg-primary py-3 text-sm font-bold text-on-primary"
                >
                  {t('حفظ سجل اليوم', 'Save Day Record', isAr)}
                </button>
                {recordsByDate[editingDate] && (
                  <button
                    type="button"
                    onClick={handleDeleteDay}
                    className="rounded-xl bg-rose-600 px-4 py-3 text-sm font-bold text-white"
                  >
                    {t('حذف', 'Delete', isAr)}
                  </button>
                )}
              </div>
            )}
          </div>
        )}
      </Modal>

      {/* Admin Manage Symbols Modal */}
      <Modal
        open={showManageSymbols}
        onClose={() => setShowManageSymbols(false)}
        title={t('تعديل وإضافة رموز الحضور والإجازات', 'Manage Attendance Symbols', isAr)}
        maxWidth="max-w-2xl"
      >
        <div className="space-y-4">
          <div className="max-h-60 space-y-2 overflow-y-auto">
            {activeSymbols.map((s) => (
              <div key={s.code} className="flex items-center justify-between gap-2 rounded-2xl border border-border p-2.5 text-xs">
                <div className="flex items-center gap-2">
                  <AttendanceBadge code={s.code} symbols={activeSymbols} />
                  <div>
                    <div className="font-extrabold">{s.titleAr} ({s.titleEn})</div>
                    <div className="text-[11px] text-text-muted">{t('الفئة:', 'Category:', isAr)} {s.category}</div>
                  </div>
                </div>
                <div className="flex gap-1">
                  <button
                    type="button"
                    onClick={() => {
                      setEditSymOldCode(s.code);
                      setSymCode(s.code);
                      setSymTitleAr(s.titleAr);
                      setSymTitleEn(s.titleEn);
                      setSymColor(s.colorHex);
                      setSymCategory(s.category || 'CUSTOM_WORK');
                    }}
                    className="rounded-lg bg-surface-variant px-2.5 py-1 font-bold"
                  >
                    {t('تعديل', 'Edit', isAr)}
                  </button>
                  {activeSymbols.length > 1 && (
                    <button
                      type="button"
                      onClick={async () => {
                        const nextList = activeSymbols.filter((x) => x.code !== s.code);
                        await pushCompanyPolicyToCloud({
                          companyName: policy?.companyName || 'Attendance Pro',
                          standardCheckInTime: checkInStd,
                          standardCheckOutTime: checkOutStd,
                          weeklyRestDays,
                          holidays,
                          symbols: nextList,
                          adminAnnouncement: policy?.adminAnnouncement || '',
                          dismissedHolidayKeys: policy?.dismissedHolidayKeys,
                          lastHolidaySyncMs: policy?.lastHolidaySyncMs
                        });
                      }}
                      className="rounded-lg bg-rose-50 px-2.5 py-1 font-bold text-rose-600"
                    >
                      {t('حذف', 'Delete', isAr)}
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>

          <form onSubmit={handleSaveSymbol} className="space-y-3 rounded-2xl border border-border bg-bg p-3.5 text-xs">
            <div className="font-extrabold">
              {editSymOldCode ? t(`تعديل الرمز (${editSymOldCode})`, `Edit Symbol (${editSymOldCode})`, isAr) : t('إضافة رمز جديد', 'Add New Symbol', isAr)}
            </div>
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
              <input
                type="text"
                required
                placeholder={t('الرمز (مثال: M)', 'Code (e.g. M)', isAr)}
                value={symCode}
                onChange={(e) => setSymCode(e.target.value)}
                className="rounded-xl border border-border bg-surface px-2.5 py-2 font-bold"
              />
              <input
                type="text"
                required
                placeholder={t('الاسم بالعربية', 'Arabic Name', isAr)}
                value={symTitleAr}
                onChange={(e) => setSymTitleAr(e.target.value)}
                className="rounded-xl border border-border bg-surface px-2.5 py-2"
              />
              <input
                type="text"
                placeholder={t('الاسم بالإنجليزية', 'English Name', isAr)}
                value={symTitleEn}
                onChange={(e) => setSymTitleEn(e.target.value)}
                className="rounded-xl border border-border bg-surface px-2.5 py-2"
              />
              <input
                type="color"
                value={symColor}
                onChange={(e) => setSymColor(e.target.value)}
                className="h-9 w-full cursor-pointer rounded-xl border border-border bg-surface p-1"
              />
            </div>
            <div>
              <label className="mb-1 block font-bold text-text-muted">{t('تصنيف الحساب المالي للرمز', 'Payroll Calculation Category', isAr)}</label>
              <select
                value={symCategory}
                onChange={(e) => setSymCategory(e.target.value)}
                className="w-full rounded-xl border border-border bg-surface px-3 py-2 font-bold"
              >
                {CATEGORY_OPTIONS.map((opt) => (
                  <option key={opt.key} value={opt.key}>
                    {isAr ? opt.titleAr : opt.titleEn}
                  </option>
                ))}
              </select>
            </div>
            <div className="flex gap-2">
              <button type="submit" className="inline-flex flex-1 items-center justify-center gap-1 rounded-xl bg-primary py-2.5 font-bold text-on-primary">
                <Plus className="h-4 w-4" />
                <span>{editSymOldCode ? t('حفظ وتحديث السجلات', 'Save & Migrate', isAr) : t('إضافة الرمز', 'Add Symbol', isAr)}</span>
              </button>
              <button
                type="button"
                onClick={async () => {
                  await pushCompanyPolicyToCloud({
                    companyName: policy?.companyName || 'Attendance Pro',
                    standardCheckInTime: checkInStd,
                    standardCheckOutTime: checkOutStd,
                    weeklyRestDays,
                    holidays,
                    symbols: DEFAULT_SYMBOLS,
                    adminAnnouncement: policy?.adminAnnouncement || '',
                    dismissedHolidayKeys: policy?.dismissedHolidayKeys,
                    lastHolidaySyncMs: policy?.lastHolidaySyncMs
                  });
                }}
                className="inline-flex items-center gap-1 rounded-xl border border-border bg-surface px-3 py-2.5 font-bold"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                <span>{t('الافتراضي', 'Reset', isAr)}</span>
              </button>
            </div>
          </form>
        </div>
      </Modal>
    </div>
  );
}
