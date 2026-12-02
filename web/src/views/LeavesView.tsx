import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  BarChart3,
  CalendarDays,
  Check,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock3,
  Download,
  Edit3,
  Image as ImageIcon,
  Paperclip,
  Plus,
  Printer,
  Trash2,
  Wallet,
  X,
  XCircle
} from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudDayRecord,
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  CloudLeaveAdjustment,
  CloudLeaveBalance,
  CloudLeaveRequest,
  CloudSymbolItem,
  LeaveType,
  SalaryProfile
} from '../types/models';
import { normalizeEmployeeCode } from '../lib/crypto';
import { applyAutoOvertimeAndNightShift, DEFAULT_SYMBOLS, resolveSalaryProfileForCode } from '../lib/payroll';
import {
  buildLeaveReport,
  calculateEmployeeYearBalance,
  computeLeaveDayBreakdown,
  countDaysInclusive,
  downloadLeaveReportCsv,
  expandDateRange,
  formatDaysText,
  groupConsecutiveDates,
  LEAVE_CATEGORIES,
  resolveAttendanceLeaveType,
  resolveAttendanceStatusForLeaveType,
  resolveCanonicalLeaveBucket,
  resolveDefaultLeaveTypeCode,
  SICK_SALARY_DEDUCTION_RATE,
  validateLeaveAction
} from '../lib/leaves';
import { formatEgp, t, todayIsoDate } from '../lib/i18n';
import { AttendanceBadge } from '../components/UiPrimitives';
import {
  createDirectAdminLeaveInCloud,
  deleteLeaveAdjustmentInCloud,
  deleteLeaveRequestInCloud,
  pushEmployeeMonthToCloud,
  pushLeaveAdjustmentToCloud,
  pushLeaveBalanceToCloud,
  respondToLeaveRequestInCloud,
  submitLeaveRequestToCloud
} from '../firebase/syncService';

interface AdminLeaveOption {
  type: LeaveType;
  category: string;
  labelAr: string;
  labelEn: string;
  hintAr: string;
  hintEn: string;
}

function hintForLeaveCategory(category: string): { hintAr: string; hintEn: string } {
  switch (category) {
    case 'LEAVE_ANNUAL':
      return { hintAr: 'تخصم من الرصيد السنوي', hintEn: 'Deducts Annual' };
    case 'LEAVE_CASUAL':
      return { hintAr: 'تخصم من الرصيد العارض', hintEn: 'Deducts Casual' };
    case 'LEAVE_SICK':
      return { hintAr: 'خصم نسبة أجر اليوم الأساسي على أيام العمل فقط', hintEn: 'Daily basic % deducted on working days only' };
    case 'LEAVE_FACTORY':
      return { hintAr: 'تخصم من السنوي وتُسجل مستقلة', hintEn: 'Deducts Annual, tracked separate' };
    default:
      return { hintAr: 'إجازة مخصصة', hintEn: 'Custom leave' };
  }
}

function buildAdminLeaveTypes(symbols: CloudSymbolItem[]): AdminLeaveOption[] {
  return symbols
    .filter((s) => s.code.trim() !== '' && LEAVE_CATEGORIES.has(s.category || ''))
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0))
    .map((s) => {
      const hints = hintForLeaveCategory(s.category);
      return {
        type: s.code.trim(),
        category: s.category,
        labelAr: s.titleAr?.trim() || s.code.trim(),
        labelEn: s.titleEn?.trim() || s.titleAr?.trim() || s.code.trim(),
        hintAr: hints.hintAr,
        hintEn: hints.hintEn
      };
    });
}

function leaveTypeLabel(code: LeaveType, isAr: boolean, symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS): string {
  const clean = (code || '').trim();
  const up = clean.toUpperCase();
  if (!clean || up === 'UNASSIGNED') return t('لم يُحدد النوع بعد', 'Type Pending Admin', isAr);
  if (up === 'OTHER') return t('إجازة أخرى', 'Other Leave', isAr);

  const matched =
    symbols.find((s) => s.code.trim().toUpperCase() === up) ||
    (() => {
      const resolved = resolveAttendanceStatusForLeaveType(clean, symbols);
      return resolved ? symbols.find((s) => s.code.trim().toUpperCase() === resolved.trim().toUpperCase()) : undefined;
    })();
  if (matched) {
    const base = isAr ? (matched.titleAr || matched.code) : (matched.titleEn || matched.titleAr || matched.code);
    return `${base} (${matched.code})`;
  }
  const bucket = resolveCanonicalLeaveBucket(clean, symbols);
  if (bucket === 'V') return `${t('إجازة سنوية', 'Annual', isAr)} (${clean})`;
  if (bucket === 'C') return `${t('إجازة عارضة', 'Casual', isAr)} (${clean})`;
  if (bucket === 'S') return `${t('إجازة مرضية', 'Sick', isAr)} (${clean})`;
  if (bucket === 'FH') return `${t('إجازة مصنع', 'Factory', isAr)} (${clean})`;
  return clean;
}

async function compressImageFileToBase64(file: File): Promise<string> {
  const dataUrl: string = await new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new Error('Failed to read image'));
    reader.readAsDataURL(file);
  });
  const img: HTMLImageElement = await new Promise((resolve, reject) => {
    const el = new Image();
    el.onload = () => resolve(el);
    el.onerror = () => reject(new Error('Invalid image'));
    el.src = dataUrl;
  });
  const canvas = document.createElement('canvas');
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas unavailable');

  for (const maxDim of [960, 720, 540, 380]) {
    const scale = Math.min(1, maxDim / Math.max(img.width || 1, img.height || 1));
    const w = Math.max(1, Math.round((img.width || 1) * scale));
    const h = Math.max(1, Math.round((img.height || 1) * scale));
    canvas.width = w;
    canvas.height = h;
    ctx.drawImage(img, 0, 0, w, h);
    for (const q of [0.8, 0.65, 0.5, 0.35]) {
      const jpeg = canvas.toDataURL('image/jpeg', q);
      const b64 = jpeg.split(',')[1] || '';
      if (b64 && b64.length <= 380000) return b64;
    }
  }
  throw new Error('حجم الصورة كبير جداً بعد الضغط');
}

export function LeavesView({
  isAr,
  isAdmin,
  employeeCode,
  employeeName,
  adminDisplayName,
  accounts,
  months,
  policy,
  salaryProfiles,
  leaveRequests,
  leaveBalances,
  leaveAdjustments,
  onOpenHolidays
}: {
  isAr: boolean;
  isAdmin: boolean;
  employeeCode: string;
  employeeName: string;
  adminDisplayName: string;
  accounts: CloudEmployeeAccount[];
  months: CloudEmployeeMonth[];
  policy: CloudCompanyPolicy | null;
  salaryProfiles: SalaryProfile[];
  leaveRequests: CloudLeaveRequest[];
  leaveBalances: CloudLeaveBalance[];
  leaveAdjustments: CloudLeaveAdjustment[];
  onOpenHolidays?: () => void;
}) {
  const today = todayIsoDate();
  const currentYear = Number(today.slice(0, 4)) || 2026;

  const [subTab, setSubTab] = useState<'REQUESTS' | 'BALANCES' | 'REPORTS_OR_HISTORY'>('REQUESTS');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'>('ALL');
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);

  // Employee Request Form (Full-Month Calendar + Image Attachment, NO leave type picker!)
  const [calMonth, setCalMonth] = useState(today.slice(0, 7));
  const [selectedDates, setSelectedDates] = useState<string[]>([today]);
  const [rangeMode, setRangeMode] = useState(false);
  const [rangeAnchor, setRangeAnchor] = useState<string | null>(null);
  const [notes, setNotes] = useState('');
  const [attachmentBase64, setAttachmentBase64] = useState('');
  const [previewImageBase64, setPreviewImageBase64] = useState<string | null>(null);

  // Balance & Report controls
  const [balanceYear, setBalanceYear] = useState(currentYear);
  const [selectedBalCode, setSelectedBalCode] = useState<string>('ALL');
  const [adminCalEmpCode, setAdminCalEmpCode] = useState<string>('ALL');
  const [reportMode, setReportMode] = useState<'MONTHLY' | 'ANNUAL'>('MONTHLY');
  const [reportMonth, setReportMonth] = useState(today.slice(0, 7));
  const [reportYear, setReportYear] = useState(currentYear);
  const [reportEmpCode, setReportEmpCode] = useState<string>('ALL');

  // Admin Modals State
  const [editingReq, setEditingReq] = useState<CloudLeaveRequest | null>(null);
  const [modalType, setModalType] = useState<LeaveType>('V');
  const [modalStart, setModalStart] = useState(today);
  const [modalEnd, setModalEnd] = useState(today);
  const [modalNotes, setModalNotes] = useState('');
  const [modalReply, setModalReply] = useState('');
  const [modalOverride, setModalOverride] = useState(false);

  const [directModalOpen, setDirectModalOpen] = useState(false);
  const [directEmpCode, setDirectEmpCode] = useState(accounts[0]?.employeeCode || '');
  const [directType, setDirectType] = useState<LeaveType>('V');
  const [directStart, setDirectStart] = useState(today);
  const [directEnd, setDirectEnd] = useState(today);
  const [directNotes, setDirectNotes] = useState('');
  const [directOverride, setDirectOverride] = useState(false);

  const [quotaModal, setQuotaModal] = useState<{ empCode: string; empName: string; annual: string; casual: string } | null>(null);
  const [adjModal, setAdjModal] = useState<{ empCode: string; empName: string; type: string; sign: 1 | -1; days: string; date: string; reason: string } | null>(null);

  const activeSymbols = policy?.symbols?.length ? policy.symbols : DEFAULT_SYMBOLS;
  const adminLeaveOptions = useMemo(() => buildAdminLeaveTypes(activeSymbols), [activeSymbols]);
  const defaultLeaveCode = useMemo(() => resolveDefaultLeaveTypeCode(activeSymbols), [activeSymbols]);
  const annualSym = useMemo(() => activeSymbols.find((s) => s.category === 'LEAVE_ANNUAL'), [activeSymbols]);
  const casualSym = useMemo(() => activeSymbols.find((s) => s.category === 'LEAVE_CASUAL'), [activeSymbols]);
  const sickSym = useMemo(() => activeSymbols.find((s) => s.category === 'LEAVE_SICK'), [activeSymbols]);
  const factorySym = useMemo(() => activeSymbols.find((s) => s.category === 'LEAVE_FACTORY'), [activeSymbols]);
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkOutTime = policy?.standardCheckOutTime || '17:00';

  const pendingCount = useMemo(() => leaveRequests.filter((r) => r.status === 'PENDING').length, [leaveRequests]);
  const approvedCount = useMemo(() => leaveRequests.filter((r) => r.status === 'APPROVED').length, [leaveRequests]);
  const rejectedCount = useMemo(() => leaveRequests.filter((r) => r.status === 'REJECTED').length, [leaveRequests]);
  const cancelledCount = useMemo(() => leaveRequests.filter((r) => r.status === 'CANCELLED').length, [leaveRequests]);

  const filteredRequests = useMemo(() => {
    if (statusFilter === 'ALL') return leaveRequests;
    return leaveRequests.filter((r) => r.status === statusFilter);
  }, [leaveRequests, statusFilter]);

  const recordsForEmp = (code: string): CloudDayRecord[] => {
    const norm = normalizeEmployeeCode(code);
    const out: CloudDayRecord[] = [];
    for (const m of months) {
      if (normalizeEmployeeCode(m.employeeCode) === norm) out.push(...m.records);
    }
    return out;
  };

  const syncDatesToAttendance = async (
    targetCode: string,
    empName: string,
    sDate: string,
    eDate: string,
    leaveType: LeaveType,
    noteText: string
  ) => {
    const statusCode = resolveAttendanceStatusForLeaveType(leaveType, activeSymbols);
    if (!statusCode) return;
    const dates = expandDateRange(sDate, eDate);
    const byMonth = new Map<string, string[]>();
    for (const d of dates) {
      const m = d.slice(0, 7);
      byMonth.set(m, [...(byMonth.get(m) || []), d]);
    }
    for (const [mStr, mDates] of byMonth.entries()) {
      const existingMonth = months.find(
        (m) => normalizeEmployeeCode(m.employeeCode) === targetCode && m.month === mStr
      );
      const nextMap = new Map((existingMonth?.records || []).map((r) => [r.date, r]));
      for (const dateStr of mDates) {
        const base: CloudDayRecord = {
          date: dateStr,
          status: statusCode,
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
          note: noteText,
          updatedAt: Date.now()
        };
        nextMap.set(dateStr, applyAutoOvertimeAndNightShift(base, weeklyRestDays, holidays, checkOutTime, activeSymbols));
      }
      await pushEmployeeMonthToCloud(targetCode, empName, mStr, Array.from(nextMap.values()));
    }
  };

  const removeDatesFromAttendance = async (targetCode: string, empName: string, sDate: string, eDate: string) => {
    const dates = expandDateRange(sDate, eDate);
    const byMonth = new Map<string, Set<string>>();
    for (const d of dates) {
      const m = d.slice(0, 7);
      if (!byMonth.has(m)) byMonth.set(m, new Set());
      byMonth.get(m)!.add(d);
    }
    for (const [mStr, dateSet] of byMonth.entries()) {
      const existingMonth = months.find(
        (m) => normalizeEmployeeCode(m.employeeCode) === targetCode && m.month === mStr
      );
      if (!existingMonth) continue;
      const filtered = existingMonth.records.filter(
        (r) => !(dateSet.has(r.date) && resolveAttendanceLeaveType(r.status, activeSymbols) !== null)
      );
      await pushEmployeeMonthToCloud(targetCode, empName, mStr, filtered);
    }
  };

  const groupedRanges = useMemo(() => groupConsecutiveDates(selectedDates), [selectedDates]);

  const empBreakdown = useMemo(() => {
    let totalDays = 0;
    let workingDeductibleDays = 0;
    let weekendDays = 0;
    let officialHolidayDays = 0;
    for (const r of groupedRanges) {
      const b = computeLeaveDayBreakdown(r.startDate, r.endDate, weeklyRestDays, holidays);
      totalDays += b.totalDays;
      workingDeductibleDays += b.workingDeductibleDays;
      weekendDays += b.weekendDays;
      officialHolidayDays += b.officialHolidayDays;
    }
    return { totalDays, workingDeductibleDays, weekendDays, officialHolidayDays };
  }, [groupedRanges, weeklyRestDays, holidays]);

  const empValidation = useMemo(() => {
    if (groupedRanges.length === 0) {
      return {
        valid: false,
        daysCount: 0,
        deductibleDaysCount: 0,
        weekendDaysCount: 0,
        officialHolidayDaysCount: 0,
        overlappingDates: [],
        insufficientAnnualBy: 0,
        insufficientCasualBy: 0,
        requiresExceptionOverride: false,
        errorMessageAr: 'اضغط على يوم واحد على الأقل من التقويم',
        errorMessageEn: 'Select at least one day from the calendar'
      };
    }
    for (const r of groupedRanges) {
      const check = validateLeaveAction({
        employeeCode,
        employeeName,
        startDate: r.startDate,
        endDate: r.endDate,
        assignedLeaveType: 'UNASSIGNED',
        leaveRequests,
        balances: leaveBalances,
        adjustments: leaveAdjustments,
        attendanceRecords: recordsForEmp(employeeCode),
        symbols: activeSymbols,
        weeklyRestDays,
        holidays
      });
      if (!check.valid) return check;
    }
    return {
      valid: true,
      daysCount: empBreakdown.totalDays,
      deductibleDaysCount: empBreakdown.workingDeductibleDays,
      weekendDaysCount: empBreakdown.weekendDays,
      officialHolidayDaysCount: empBreakdown.officialHolidayDays,
      overlappingDates: [],
      insufficientAnnualBy: 0,
      insufficientCasualBy: 0,
      requiresExceptionOverride: false,
      errorMessageAr: '',
      errorMessageEn: ''
    };
  }, [employeeCode, employeeName, groupedRanges, empBreakdown, leaveRequests, leaveBalances, leaveAdjustments, months, weeklyRestDays, holidays, activeSymbols]);

  const empLeaveDayStatusMap = useMemo(() => {
    const code = normalizeEmployeeCode(employeeCode);
    const map = new Map<string, CloudLeaveRequest>();
    for (const req of leaveRequests) {
      if (
        normalizeEmployeeCode(req.employeeCode) === code &&
        (req.status === 'PENDING' || req.status === 'APPROVED')
      ) {
        for (const d of expandDateRange(req.startDate, req.endDate || req.startDate)) {
          map.set(d, req);
        }
      }
    }
    return map;
  }, [employeeCode, leaveRequests]);

  const modalEndNormalized = modalEnd >= modalStart ? modalEnd : modalStart;
  const modalBreakdown = useMemo(
    () => (editingReq ? computeLeaveDayBreakdown(modalStart, modalEndNormalized, weeklyRestDays, holidays) : null),
    [editingReq, modalStart, modalEndNormalized, weeklyRestDays, holidays]
  );

  const modalValidation = useMemo(() => {
    if (!editingReq) return null;
    return validateLeaveAction({
      employeeCode: editingReq.employeeCode,
      employeeName: editingReq.employeeName,
      startDate: modalStart,
      endDate: modalEndNormalized,
      assignedLeaveType: modalType,
      leaveRequests,
      balances: leaveBalances,
      adjustments: leaveAdjustments,
      attendanceRecords: recordsForEmp(editingReq.employeeCode),
      symbols: activeSymbols,
      excludeRequestId: editingReq.id,
      allowExceptionOverride: modalOverride,
      weeklyRestDays,
      holidays
    });
  }, [editingReq, modalType, modalStart, modalEndNormalized, modalOverride, leaveRequests, leaveBalances, leaveAdjustments, months, activeSymbols, weeklyRestDays, holidays]);

  const directEndNormalized = directEnd >= directStart ? directEnd : directStart;
  const directBreakdown = useMemo(
    () => (directModalOpen ? computeLeaveDayBreakdown(directStart, directEndNormalized, weeklyRestDays, holidays) : null),
    [directModalOpen, directStart, directEndNormalized, weeklyRestDays, holidays]
  );

  const directValidation = useMemo(() => {
    const emp = accounts.find((a) => a.employeeCode === directEmpCode);
    if (!emp) return null;
    return validateLeaveAction({
      employeeCode: emp.employeeCode,
      employeeName: emp.employeeName,
      startDate: directStart,
      endDate: directEndNormalized,
      assignedLeaveType: directType,
      leaveRequests,
      balances: leaveBalances,
      adjustments: leaveAdjustments,
      attendanceRecords: recordsForEmp(emp.employeeCode),
      symbols: activeSymbols,
      allowExceptionOverride: directOverride,
      weeklyRestDays,
      holidays
    });
  }, [directEmpCode, directType, directStart, directEndNormalized, directOverride, accounts, leaveRequests, leaveBalances, leaveAdjustments, months, activeSymbols, weeklyRestDays, holidays]);

  const handleEmployeeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!empValidation.valid || groupedRanges.length === 0) {
      setFeedback(isAr ? empValidation.errorMessageAr : empValidation.errorMessageEn);
      return;
    }
    setBusy(true);
    try {
      for (const r of groupedRanges) {
        const br = computeLeaveDayBreakdown(r.startDate, r.endDate, weeklyRestDays, holidays);
        await submitLeaveRequestToCloud({
          employeeCode,
          employeeName,
          startDate: r.startDate,
          endDate: r.endDate,
          daysCount: br.totalDays,
          deductedDays: br.workingDeductibleDays,
          weekendDaysCount: br.weekendDays,
          officialHolidayDaysCount: br.officialHolidayDays,
          notes,
          attachmentImageBase64: attachmentBase64
        });
      }
      setNotes('');
      setAttachmentBase64('');
      setSelectedDates([]);
      setRangeAnchor(null);
      setFeedback(t('تم إرسال طلب الإجازة للمراجعة (يحدد المسؤول نوع الإجازة عند الاعتماد)', 'Leave request submitted for Admin review', isAr));
    } catch (err) {
      setFeedback((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteLeave = async (req: CloudLeaveRequest) => {
    const msg = t(
      `هل تريد حذف إجازة ${req.employeeName || req.employeeCode} (${req.startDate} → ${req.endDate || req.startDate}) نهائياً؟`,
      `Permanently delete leave (${req.startDate} → ${req.endDate || req.startDate})?`
    , isAr);
    if (!window.confirm(msg)) return;
    setBusy(true);
    try {
      await deleteLeaveRequestInCloud(req.id);
      if (req.status === 'APPROVED') {
        const targetCode = normalizeEmployeeCode(req.employeeCode);
        const empName = accounts.find((a) => normalizeEmployeeCode(a.employeeCode) === targetCode)?.employeeName || req.employeeName || targetCode;
        await removeDatesFromAttendance(targetCode, empName, req.startDate, req.endDate || req.startDate);
      }
      setFeedback(t('تم حذف الإجازة وتحديث السجل والحضور', 'Leave deleted & synced', isAr));
    } catch (err) {
      setFeedback((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleOpenApproveOrEdit = (req: CloudLeaveRequest) => {
    setEditingReq(req);
    const reqClean = (req.leaveType || '').trim();
    const matchedOpt = adminLeaveOptions.find((o) => o.type.toUpperCase() === reqClean.toUpperCase());
    const resolvedFallback = reqClean && reqClean.toUpperCase() !== 'UNASSIGNED'
      ? (reqClean.toUpperCase() === 'OTHER' ? 'OTHER' : (resolveAttendanceStatusForLeaveType(reqClean, activeSymbols) || defaultLeaveCode))
      : defaultLeaveCode;
    setModalType(matchedOpt ? matchedOpt.type : resolvedFallback);
    setModalStart(req.startDate);
    setModalEnd(req.endDate || req.startDate);
    setModalNotes(req.reason || '');
    setModalReply(req.adminReply || '');
    setModalOverride(Boolean(req.exceptionOverride));
  };

  const handleConfirmModal = async () => {
    if (!editingReq || !modalValidation?.valid) return;
    setBusy(true);
    try {
      const targetCode = normalizeEmployeeCode(editingReq.employeeCode);
      const empName =
        accounts.find((a) => normalizeEmployeeCode(a.employeeCode) === targetCode)?.employeeName ||
        editingReq.employeeName ||
        targetCode;
      const wasApproved = editingReq.status === 'APPROVED';
      const stamp = new Date().toISOString().slice(0, 16).replace('T', ' ');
      const editEntry = wasApproved
        ? `${editingReq.editHistory ? `${editingReq.editHistory} | ` : ''}تعديل (${stamp} - ${adminDisplayName}): ${editingReq.leaveType} [${editingReq.startDate}..${editingReq.endDate}] -> ${modalType} [${modalStart}..${modalEnd}]`
        : undefined;

      const br = computeLeaveDayBreakdown(modalStart, modalEndNormalized, weeklyRestDays, holidays);
      await respondToLeaveRequestInCloud({
        requestId: editingReq.id,
        status: 'APPROVED',
        adminReply: modalReply,
        assignedLeaveType: modalType,
        reviewedByName: adminDisplayName,
        exceptionOverride: modalOverride,
        startDate: modalStart,
        endDate: modalEndNormalized,
        daysCount: br.totalDays,
        deductedDays: br.workingDeductibleDays,
        weekendDaysCount: br.weekendDays,
        officialHolidayDaysCount: br.officialHolidayDays,
        reason: modalNotes,
        editHistoryAppend: editEntry
      });

      if (wasApproved) {
        await removeDatesFromAttendance(targetCode, empName, editingReq.startDate, editingReq.endDate);
      }
      await syncDatesToAttendance(
        targetCode,
        empName,
        modalStart,
        modalEndNormalized,
        modalType,
        modalNotes ? `إجازة معتمدة: ${modalNotes}` : 'إجازة معتمدة'
      );
      setEditingReq(null);
      setFeedback(t('تم اعتماد الإجازة ومزامنتها مع الحضور والأرصدة بنجاح', 'Leave approved & synced', isAr));
    } catch (err) {
      setFeedback((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleReject = async (req: CloudLeaveRequest) => {
    setBusy(true);
    try {
      await respondToLeaveRequestInCloud({
        requestId: req.id,
        status: 'REJECTED',
        adminReply: t('تم رفض طلب الإجازة من المسؤول', 'Rejected by Admin', isAr),
        assignedLeaveType: req.leaveType,
        reviewedByName: adminDisplayName
      });
      setFeedback(t('تم رفض الطلب وإبلاغ الموظف', 'Request rejected', isAr));
    } catch (err) {
      setFeedback((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleCancelApproved = async (req: CloudLeaveRequest) => {
    setBusy(true);
    try {
      const targetCode = normalizeEmployeeCode(req.employeeCode);
      const empName = accounts.find((a) => normalizeEmployeeCode(a.employeeCode) === targetCode)?.employeeName || req.employeeName || targetCode;
      const stamp = new Date().toISOString().slice(0, 16).replace('T', ' ');
      const editEntry = `${req.editHistory ? `${req.editHistory} | ` : ''}إلغاء الاعتماد (${stamp} - ${adminDisplayName})`;
      await respondToLeaveRequestInCloud({
        requestId: req.id,
        status: 'CANCELLED',
        adminReply: t('تم إلغاء الإجازة واسترجاع الرصيد والخصم المرتبط بها', 'Leave cancelled and balance restored', isAr),
        assignedLeaveType: req.leaveType,
        reviewedByName: adminDisplayName,
        editHistoryAppend: editEntry
      });
      await removeDatesFromAttendance(targetCode, empName, req.startDate, req.endDate);
      setFeedback(t('تم إلغاء الإجازة واسترجاع الرصيد وخصم المرضي تلقائياً', 'Cancelled & restored automatically', isAr));
    } catch (err) {
      setFeedback((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmDirectLeave = async () => {
    const emp = accounts.find((a) => a.employeeCode === directEmpCode);
    if (!emp || !directValidation?.valid) return;
    setBusy(true);
    try {
      const br = computeLeaveDayBreakdown(directStart, directEndNormalized, weeklyRestDays, holidays);
      await createDirectAdminLeaveInCloud({
        employeeCode: emp.employeeCode,
        employeeName: emp.employeeName,
        leaveType: directType,
        startDate: directStart,
        endDate: directEndNormalized,
        daysCount: br.totalDays,
        deductedDays: br.workingDeductibleDays,
        weekendDaysCount: br.weekendDays,
        officialHolidayDaysCount: br.officialHolidayDays,
        notes: directNotes,
        adminName: adminDisplayName,
        exceptionOverride: directOverride
      });
      await syncDatesToAttendance(
        normalizeEmployeeCode(emp.employeeCode),
        emp.employeeName,
        directStart,
        directEndNormalized,
        directType,
        directNotes ? `إجازة معتمدة: ${directNotes}` : 'إجازة معتمدة'
      );
      setDirectModalOpen(false);
      setDirectNotes('');
      setFeedback(t('تم تسجيل واعتماد الإجازة للموظف مباشرة', 'Direct leave created & synced', isAr));
    } catch (err) {
      setFeedback((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const balanceTargets = useMemo(() => {
    if (!isAdmin) return accounts.slice(0, 1);
    if (selectedBalCode === 'ALL') return accounts;
    return accounts.filter((a) => normalizeEmployeeCode(a.employeeCode) === normalizeEmployeeCode(selectedBalCode));
  }, [accounts, isAdmin, selectedBalCode]);

  const leaveReport = useMemo(
    () =>
      buildLeaveReport({
        periodLabel: reportMode === 'ANNUAL' ? String(reportYear) : reportMonth,
        accounts,
        months,
        leaveRequests,
        balances: leaveBalances,
        adjustments: leaveAdjustments,
        salaryProfiles,
        symbols: activeSymbols,
        employeeCodeFilter: reportEmpCode === 'ALL' ? null : reportEmpCode,
        weeklyRestDays,
        holidays
      }),
    [reportMode, reportMonth, reportYear, accounts, months, leaveRequests, leaveBalances, leaveAdjustments, salaryProfiles, activeSymbols, reportEmpCode, weeklyRestDays, holidays]
  );

  return (
    <div className="space-y-5">
      {/* Hero Summary */}
      <div className="hero-card rounded-3xl p-5 text-white shadow-lg">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <span className="text-xs font-bold text-teal-200">{t('نظام إدارة الإجازات — Attendance Pro', 'Leave Management System', isAr)}</span>
            <h2 className="mt-1 text-xl font-black">
              {isAdmin ? t('إدارة إجازات وأرصدة الموظفين', 'Employee Leaves, Balances & Reports', isAr) : t('طلب ومتابعة ورصيد الإجازات', 'Request, Track & Leave Balances', isAr)}
            </h2>
          </div>
          <div className="flex flex-wrap gap-2 text-xs font-black">
            <span className="rounded-xl bg-amber-500/30 px-3 py-1.5">{t('قيد المراجعة:', 'Pending:', isAr)} {pendingCount}</span>
            <span className="rounded-xl bg-emerald-500/30 px-3 py-1.5">{t('مقبولة:', 'Approved:', isAr)} {approvedCount}</span>
            <span className="rounded-xl bg-rose-500/30 px-3 py-1.5">{t('مرفوضة:', 'Rejected:', isAr)} {rejectedCount}</span>
            {cancelledCount > 0 && (
              <span className="rounded-xl bg-white/20 px-3 py-1.5">{t('ملغاة:', 'Cancelled:', isAr)} {cancelledCount}</span>
            )}
          </div>
        </div>
      </div>

      {/* Role Sub-Tabs */}
      <div className="no-print flex flex-wrap gap-2">
        <button
          type="button"
          onClick={() => setSubTab('REQUESTS')}
          className={`inline-flex items-center gap-1.5 rounded-2xl border px-4 py-2 text-xs font-extrabold ${
            subTab === 'REQUESTS' ? 'border-primary bg-primary text-on-primary' : 'border-border bg-surface text-text-main'
          }`}
        >
          <CalendarDays className="h-4 w-4" />
          <span>{isAdmin ? t(`الطلبات (${pendingCount})`, `Requests (${pendingCount})`, isAr) : t('طلب إجازة وطلباتي', 'Request & Track', isAr)}</span>
        </button>
        <button
          type="button"
          onClick={() => setSubTab('BALANCES')}
          className={`inline-flex items-center gap-1.5 rounded-2xl border px-4 py-2 text-xs font-extrabold ${
            subTab === 'BALANCES' ? 'border-primary bg-primary text-on-primary' : 'border-border bg-surface text-text-main'
          }`}
        >
          <Wallet className="h-4 w-4" />
          <span>{isAdmin ? t('أرصدة الموظفين', 'Leave Balances', isAr) : t('رصيد الإجازات', 'My Balances', isAr)}</span>
        </button>
        <button
          type="button"
          onClick={() => setSubTab('REPORTS_OR_HISTORY')}
          className={`inline-flex items-center gap-1.5 rounded-2xl border px-4 py-2 text-xs font-extrabold ${
            subTab === 'REPORTS_OR_HISTORY' ? 'border-primary bg-primary text-on-primary' : 'border-border bg-surface text-text-main'
          }`}
        >
          <BarChart3 className="h-4 w-4" />
          <span>{isAdmin ? t('التقارير الشهرية والسنوية', 'Leave Reports', isAr) : t('سجل الإجازات', 'Leave History', isAr)}</span>
        </button>
        {isAdmin && onOpenHolidays && (
          <button
            type="button"
            onClick={onOpenHolidays}
            className="inline-flex items-center gap-1.5 rounded-2xl border border-teal-500/40 bg-teal-50 px-4 py-2 text-xs font-extrabold text-teal-800 hover:bg-teal-100 dark:bg-teal-950/40 dark:text-teal-200"
          >
            <CalendarDays className="h-4 w-4" />
            <span>{t('إدارة العطلات الرسمية', 'Official Holidays', isAr)}</span>
          </button>
        )}
      </div>

      {feedback && (
        <div className="flex items-center justify-between rounded-2xl border border-emerald-300 bg-emerald-50 px-4 py-3 text-xs font-bold text-emerald-900">
          <span>{feedback}</span>
          <button type="button" onClick={() => setFeedback(null)} className="underline">OK</button>
        </div>
      )}

      {/* ==================== TAB 1: REQUESTS ==================== */}
      {subTab === 'REQUESTS' && (
        <div className="space-y-4">
          {!isAdmin && (() => {
            const [cy, cm] = calMonth.split('-').map(Number);
            const firstDow = new Date(Date.UTC(cy || 2026, (cm || 1) - 1, 1)).getUTCDay();
            const daysCount = new Date(Date.UTC(cy || 2026, cm || 1, 0)).getUTCDate();
            const shiftMonth = (delta: number) => {
              const d = new Date(Date.UTC(cy || 2026, (cm || 1) - 1 + delta, 1));
              setCalMonth(d.toISOString().slice(0, 7));
            };
            const toggleDay = (dateStr: string) => {
              if (empLeaveDayStatusMap.has(dateStr)) return;
              if (rangeMode) {
                if (!rangeAnchor || dateStr < rangeAnchor) {
                  setRangeAnchor(dateStr);
                  setSelectedDates([dateStr]);
                } else {
                  const list = expandDateRange(rangeAnchor, dateStr).filter((d) => !empLeaveDayStatusMap.has(d));
                  setSelectedDates(list);
                  setRangeAnchor(null);
                }
              } else {
                setRangeAnchor(null);
                setSelectedDates((prev) =>
                  prev.includes(dateStr) ? prev.filter((x) => x !== dateStr) : [...prev, dateStr].sort()
                );
              }
            };
            const dayHeaders = isAr
              ? ['أحد', 'إثنين', 'ثلاثاء', 'أربعاء', 'خميس', 'جمعة', 'سبت']
              : ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
            return (
              <form onSubmit={handleEmployeeSubmit} className="space-y-4 rounded-3xl border border-border bg-surface p-5 shadow-sm">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-extrabold text-text-main">{t('طلب إجازة', 'Leave Request', isAr)}</h3>
                  <span className="rounded-lg bg-teal-50 px-2.5 py-1 text-xs font-black text-teal-700">
                    {t(`المحدد: ${selectedDates.length} يوم`, `Selected: ${selectedDates.length}d`, isAr)}
                  </span>
                </div>

                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => { setRangeMode(false); setRangeAnchor(null); }}
                    className={`flex-1 rounded-xl border px-3 py-1.5 text-xs font-bold ${!rangeMode ? 'border-teal-600 bg-teal-600 text-white' : 'border-border bg-bg'}`}
                  >
                    {t('اضغط على الأيام المطلوبة', 'Tap Individual Days', isAr)}
                  </button>
                  <button
                    type="button"
                    onClick={() => { setRangeMode(true); setRangeAnchor(selectedDates[0] || null); }}
                    className={`flex-1 rounded-xl border px-3 py-1.5 text-xs font-bold ${rangeMode ? 'border-primary bg-primary text-on-primary' : 'border-border bg-bg'}`}
                  >
                    {t('فترة متصلة (من → إلى)', 'Date Range', isAr)}
                  </button>
                </div>

                <div className="flex items-center justify-between rounded-xl bg-surface-variant px-3 py-2">
                  <button type="button" onClick={() => shiftMonth(-1)} className="rounded-lg p-1.5 hover:bg-bg">
                    <ChevronRight className="h-4 w-4" />
                  </button>
                  <span className="text-sm font-black text-primary">{calMonth}</span>
                  <button type="button" onClick={() => shiftMonth(1)} className="rounded-lg p-1.5 hover:bg-bg">
                    <ChevronLeft className="h-4 w-4" />
                  </button>
                </div>

                <div className="grid grid-cols-7 gap-1.5 text-center text-[11px] font-bold text-text-muted">
                  {dayHeaders.map((h, i) => (
                    <div key={h} className={i >= 5 ? 'text-rose-600' : ''}>{h}</div>
                  ))}
                  {Array.from({ length: firstDow }).map((_, idx) => (
                    <div key={`pad_${idx}`} />
                  ))}
                  {Array.from({ length: daysCount }).map((_, idx) => {
                    const dayNum = idx + 1;
                    const dateStr = `${calMonth}-${String(dayNum).padStart(2, '0')}`;
                    const existing = empLeaveDayStatusMap.get(dateStr);
                    const isSel = selectedDates.includes(dateStr);
                    const cellCls = isSel
                      ? 'border-teal-500 bg-primary text-on-primary font-black'
                      : existing?.status === 'APPROVED'
                        ? 'border-emerald-400 bg-emerald-50 text-emerald-700 cursor-not-allowed'
                        : existing?.status === 'PENDING'
                          ? 'border-amber-400 bg-amber-50 text-amber-700 cursor-not-allowed'
                          : 'border-border bg-bg hover:border-primary';
                    return (
                      <button
                        key={dateStr}
                        type="button"
                        onClick={() => toggleDay(dateStr)}
                        className={`flex min-h-[44px] flex-col items-center justify-center rounded-xl border text-xs font-bold transition ${cellCls}`}
                      >
                        <span>{dayNum}</span>
                        {isSel && <span className="text-[9px] text-teal-200">✓</span>}
                        {!isSel && existing?.status === 'APPROVED' && (() => {
                          const sym =
                            resolveAttendanceStatusForLeaveType(existing.leaveType, activeSymbols) ||
                            (existing.leaveType === 'OTHER' ? t('أخرى', 'Other', isAr) : '✓');
                          return <AttendanceBadge code={sym} symbols={activeSymbols} compact />;
                        })()}
                        {!isSel && existing?.status === 'PENDING' && <span className="text-[9px]">⏳</span>}
                      </button>
                    );
                  })}
                </div>

                <p className="text-[11px] font-semibold text-text-muted">
                  {t(
                    `يتم تحديد نوع الإجازة (${adminLeaveOptions.map((o) => `${o.labelAr} ${o.type}`).join(' / ') || 'حسب الرموز المعتمدة'}) بواسطة المسؤول عند مراجعة الطلب.`,
                    `Leave type (${adminLeaveOptions.map((o) => `${o.labelEn} ${o.type}`).join(' / ') || 'configured symbols'}) is assigned by Admin on review.`,
                    isAr
                  )}
                </p>

                <div>
                  <label className="mb-1 block text-xs font-bold text-text-muted">{t('ملاحظات (اختياري)', 'Notes (optional)', isAr)}</label>
                  <textarea
                    rows={2}
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder={t('اكتب أي تفاصيل إضافية إن وجدت...', 'Optional notes...', isAr)}
                    className="w-full rounded-xl border border-border bg-bg p-3 text-sm outline-none focus:border-secondary"
                  />
                </div>

                <div className="space-y-2">
                  <label className="inline-flex w-full cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed border-teal-500 bg-teal-50/40 px-4 py-2.5 text-xs font-bold text-teal-700 hover:bg-teal-50">
                    <Paperclip className="h-4 w-4" />
                    <span>{attachmentBase64 ? t('تغيير الصورة المرفقة', 'Change Attached Image', isAr) : t('إرفاق صورة أو روشتة للمراجعة (اختياري)', 'Attach Image / Document (Optional)', isAr)}</span>
                    <input
                      type="file"
                      accept="image/*"
                      className="hidden"
                      onChange={async (e) => {
                        const inputEl = e.currentTarget;
                        const f = inputEl.files?.[0];
                        inputEl.value = '';
                        if (!f) return;
                        try {
                          const b64 = await compressImageFileToBase64(f);
                          setAttachmentBase64(b64);
                        } catch (err) {
                          setFeedback((err as Error).message);
                        }
                      }}
                    />
                  </label>
                  {attachmentBase64 && (
                    <div className="flex items-center justify-between rounded-xl border border-border bg-bg p-2">
                      <button type="button" onClick={() => setPreviewImageBase64(attachmentBase64)} className="flex items-center gap-2 text-xs font-bold text-teal-700">
                        <img src={`data:image/jpeg;base64,${attachmentBase64}`} alt="Attachment" className="h-12 w-12 rounded-lg object-cover" />
                        <span>{t('عرض الصورة المرفقة', 'View Attached Image', isAr)}</span>
                      </button>
                      <button type="button" onClick={() => setAttachmentBase64('')} className="rounded-lg px-2 py-1 text-xs font-bold text-rose-600">
                        {t('إزالة', 'Remove', isAr)}
                      </button>
                    </div>
                  )}
                </div>

                {empBreakdown.totalDays > 0 && (
                  <div className="rounded-2xl border border-teal-200 bg-teal-50/70 p-3 text-xs text-teal-900 dark:border-teal-800 dark:bg-teal-950/30 dark:text-teal-200">
                    <div className="font-extrabold">
                      {t(
                        `حساب أيام الإجازة: إجمالي المدة ${empBreakdown.totalDays} يوم • المخصوم الفعلي ${empBreakdown.workingDeductibleDays} يوم عمل`,
                        `Leave Breakdown: Total ${empBreakdown.totalDays}d • Deductible ${empBreakdown.workingDeductibleDays} working d`,
                        isAr
                      )}
                    </div>
                    {(empBreakdown.weekendDays > 0 || empBreakdown.officialHolidayDays > 0) && (
                      <div className="mt-1 text-[11px]">
                        {t(
                          `مستبعد من الخصم: ${empBreakdown.weekendDays} راحة أسبوعية (ج/س) + ${empBreakdown.officialHolidayDays} عطلة رسمية مؤكدة`,
                          `Excluded from deduction: ${empBreakdown.weekendDays} weekend(s) + ${empBreakdown.officialHolidayDays} confirmed holiday(s)`,
                          isAr
                        )}
                      </div>
                    )}
                  </div>
                )}

                {!empValidation.valid && selectedDates.length > 0 && (
                  <p className="text-xs font-bold text-rose-600">{isAr ? empValidation.errorMessageAr : empValidation.errorMessageEn}</p>
                )}

                <button
                  type="submit"
                  disabled={busy || !empValidation.valid || selectedDates.length === 0}
                  className="w-full rounded-2xl bg-primary py-3 text-sm font-black text-on-primary shadow-md hover:opacity-95 disabled:opacity-60"
                >
                  {busy ? t('جاري الإرسال...', 'Submitting...', isAr) : t(`تقديم طلب الإجازة (${empBreakdown.totalDays} مدة • ${empBreakdown.workingDeductibleDays} عمل)`, `Submit Leave (${empBreakdown.totalDays}d / ${empBreakdown.workingDeductibleDays} working)`, isAr)}
                </button>
              </form>
            );
          })()}

          {isAdmin && (() => {
            const [cy, cm] = calMonth.split('-').map(Number);
            const firstDow = new Date(Date.UTC(cy || 2026, (cm || 1) - 1, 1)).getUTCDay();
            const daysCount = new Date(Date.UTC(cy || 2026, cm || 1, 0)).getUTCDate();
            const shiftAdminMonth = (delta: number) => {
              const d = new Date(Date.UTC(cy || 2026, (cm || 1) - 1 + delta, 1));
              setCalMonth(d.toISOString().slice(0, 7));
            };
            const dayHeaders = isAr
              ? ['أحد', 'إثنين', 'ثلاثاء', 'أربعاء', 'خميس', 'جمعة', 'سبت']
              : ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
            const normFilter = adminCalEmpCode === 'ALL' ? null : normalizeEmployeeCode(adminCalEmpCode);
            const adminLeavesByDate = new Map<string, CloudLeaveRequest[]>();
            for (const req of leaveRequests) {
              if (req.status !== 'APPROVED' && req.status !== 'PENDING') continue;
              if (normFilter && normalizeEmployeeCode(req.employeeCode) !== normFilter) continue;
              for (const d of expandDateRange(req.startDate, req.endDate || req.startDate)) {
                if (d.startsWith(calMonth)) {
                  const arr = adminLeavesByDate.get(d) || [];
                  arr.push(req);
                  adminLeavesByDate.set(d, arr);
                }
              }
            }
            return (
              <div className="space-y-4">
                <div className="space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-sm">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-extrabold text-text-main">
                      {t('تقويم الإجازات (المعتمد بالرمز)', 'Leaves Calendar (With Leave Symbols)', isAr)}
                    </h3>
                    <select
                      value={adminCalEmpCode}
                      onChange={(e) => setAdminCalEmpCode(e.target.value)}
                      className="rounded-xl border border-border bg-bg px-3 py-1.5 text-xs font-bold"
                    >
                      <option value="ALL">{t(`كل الموظفين (${accounts.length})`, `All Employees (${accounts.length})`, isAr)}</option>
                      {accounts.map((a) => (
                        <option key={a.employeeCode} value={a.employeeCode}>
                          {a.employeeName} ({a.employeeCode})
                        </option>
                      ))}
                    </select>
                  </div>

                  <div className="flex items-center justify-between rounded-xl bg-surface-variant px-3 py-2">
                    <button type="button" onClick={() => shiftAdminMonth(-1)} className="rounded-lg p-1.5 hover:bg-bg">
                      <ChevronRight className="h-4 w-4" />
                    </button>
                    <span className="text-sm font-black text-primary">{calMonth}</span>
                    <button type="button" onClick={() => shiftAdminMonth(1)} className="rounded-lg p-1.5 hover:bg-bg">
                      <ChevronLeft className="h-4 w-4" />
                    </button>
                  </div>

                  <div className="grid grid-cols-7 gap-1.5 text-center text-[11px] font-bold text-text-muted">
                    {dayHeaders.map((h, i) => (
                      <div key={h} className={i >= 5 ? 'text-rose-600' : ''}>{h}</div>
                    ))}
                    {Array.from({ length: firstDow }).map((_, idx) => (
                      <div key={`apad_${idx}`} />
                    ))}
                    {Array.from({ length: daysCount }).map((_, idx) => {
                      const dayNum = idx + 1;
                      const dateStr = `${calMonth}-${String(dayNum).padStart(2, '0')}`;
                      const dayLeaves = adminLeavesByDate.get(dateStr) || [];
                      const approved = dayLeaves.filter((l) => l.status === 'APPROVED');
                      const pending = dayLeaves.filter((l) => l.status === 'PENDING');
                      const cellCls = approved.length > 0
                        ? 'border-emerald-400 bg-emerald-50 text-emerald-800 hover:border-emerald-600'
                        : pending.length > 0
                          ? 'border-amber-400 bg-amber-50 text-amber-800 hover:border-amber-600'
                          : 'border-border bg-bg hover:border-primary';
                      return (
                        <button
                          key={dateStr}
                          type="button"
                          onClick={() => {
                            if (dayLeaves.length === 1) {
                              handleOpenApproveOrEdit(dayLeaves[0]);
                            } else if (dayLeaves.length > 1) {
                              const summary = dayLeaves
                                .map((l) => {
                                  const s =
                                    l.status === 'APPROVED'
                                      ? (resolveAttendanceStatusForLeaveType(l.leaveType, activeSymbols) ||
                                        (l.leaveType === 'OTHER' ? t('أخرى', 'Other', isAr) : '✓'))
                                      : '⏳';
                                  return `${l.employeeName || l.employeeCode} (${s})`;
                                })
                                .join(' • ');
                              setFeedback(`${dateStr}: ${summary}`);
                            } else {
                              setDirectEmpCode(
                                adminCalEmpCode !== 'ALL'
                                  ? adminCalEmpCode
                                  : accounts[0]?.employeeCode || ''
                              );
                              setDirectType(defaultLeaveCode);
                              setDirectStart(dateStr);
                              setDirectEnd(dateStr);
                              setDirectModalOpen(true);
                            }
                          }}
                          className={`flex min-h-[48px] flex-col items-center justify-center gap-0.5 rounded-xl border text-xs font-bold transition ${cellCls}`}
                        >
                          <span>{dayNum}</span>
                          {approved.length > 0 && (() => {
                            const first = approved[0];
                            const sym =
                              resolveAttendanceStatusForLeaveType(first.leaveType, activeSymbols) ||
                              (first.leaveType === 'OTHER' ? t('أخرى', 'Other', isAr) : '✓');
                            return (
                              <span className="inline-flex items-center gap-0.5">
                                <AttendanceBadge code={sym} symbols={activeSymbols} compact />
                                {approved.length > 1 && (
                                  <span className="text-[9px] font-black text-emerald-700">+{approved.length - 1}</span>
                                )}
                              </span>
                            );
                          })()}
                          {approved.length === 0 && pending.length > 0 && (
                            <span className="text-[10px]">⏳{pending.length > 1 ? pending.length : ''}</span>
                          )}
                        </button>
                      );
                    })}
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => {
                    setDirectEmpCode(accounts[0]?.employeeCode || '');
                    setDirectType(defaultLeaveCode);
                    setDirectModalOpen(true);
                  }}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-2xl bg-teal-600 py-3 text-sm font-black text-white shadow-sm hover:opacity-95"
                >
                  <Plus className="h-4 w-4" />
                  <span>{t('إضافة إجازة مباشرة لموظف', 'Add Direct Leave for Employee', isAr)}</span>
                </button>
              </div>
            );
          })()}

          <div className="flex flex-wrap gap-2">
            {([
              { k: 'ALL', ar: `الكل (${leaveRequests.length})`, en: `All (${leaveRequests.length})` },
              { k: 'PENDING', ar: `قيد المراجعة (${pendingCount})`, en: `Pending (${pendingCount})` },
              { k: 'APPROVED', ar: `مقبول (${approvedCount})`, en: `Approved (${approvedCount})` },
              { k: 'REJECTED', ar: `مرفوض (${rejectedCount})`, en: `Rejected (${rejectedCount})` },
              { k: 'CANCELLED', ar: `ملغى (${cancelledCount})`, en: `Cancelled (${cancelledCount})` }
            ] as const).map((f) => (
              <button
                key={f.k}
                type="button"
                onClick={() => setStatusFilter(f.k)}
                className={`rounded-full border px-3.5 py-1.5 text-xs font-bold ${
                  statusFilter === f.k ? 'border-primary bg-primary text-on-primary' : 'border-border bg-surface text-text-main'
                }`}
              >
                {isAr ? f.ar : f.en}
              </button>
            ))}
          </div>

          {filteredRequests.length === 0 ? (
            <div className="rounded-3xl border border-border bg-surface p-8 text-center text-xs font-bold text-text-muted">
              {t('لا توجد طلبات إجازة في هذا القسم حالياً.', 'No leave requests found here.', isAr)}
            </div>
          ) : (
            <div className="space-y-3">
              {filteredRequests.map((req) => {
                const liveBr = computeLeaveDayBreakdown(req.startDate, req.endDate || req.startDate, weeklyRestDays, holidays);
                const days = req.daysCount || liveBr.totalDays || 1;
                const deducted = liveBr.workingDeductibleDays;
                const excludedRest = liveBr.weekendDays;
                const excludedHol = liveBr.officialHolidayDays;
                const dateDisplay = !req.endDate || req.endDate === req.startDate ? req.startDate : `${req.startDate} → ${req.endDate}`;
                const empProfile = resolveSalaryProfileForCode(req.employeeCode, salaryProfiles, 0);
                const sickPct = Math.round(((empProfile.sickLeaveDeductionRate ?? SICK_SALARY_DEDUCTION_RATE) * 100) * 10) / 10;
                const statusClass =
                  req.status === 'APPROVED'
                    ? 'bg-emerald-100 text-emerald-800'
                    : req.status === 'REJECTED'
                      ? 'bg-rose-100 text-rose-800'
                      : req.status === 'CANCELLED'
                        ? 'bg-slate-200 text-slate-700'
                        : 'bg-amber-100 text-amber-800';
                return (
                  <div key={req.id} className="space-y-3 rounded-3xl border border-border bg-surface p-4 shadow-sm">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-2">
                        <CalendarDays className="h-4 w-4 text-secondary" />
                        <span className="text-xs font-black text-text-main">
                          {isAdmin ? `${req.employeeName} (${req.employeeCode}) • ` : ''}{dateDisplay} ({days} {t('يوم', 'd', isAr)} • {deducted} {t('مخصوم', 'deducted', isAr)})
                        </span>
                        <span className="rounded-lg bg-surface-variant px-2 py-0.5 text-[11px] font-bold">
                          {leaveTypeLabel(req.leaveType, isAr, activeSymbols)}
                        </span>
                        {(excludedRest > 0 || excludedHol > 0) && (
                          <span className="rounded-lg bg-teal-50 px-2 py-0.5 text-[10px] font-bold text-teal-700">
                            {t(
                              `مستبعد: ${excludedRest} راحة${excludedHol > 0 ? ` + ${excludedHol} رسمية` : ''}`,
                              `Excl: ${excludedRest} rest${excludedHol > 0 ? ` + ${excludedHol} hol` : ''}`,
                              isAr
                            )}
                          </span>
                        )}
                        {req.exceptionOverride && (
                          <span className="rounded-lg bg-amber-100 px-2 py-0.5 text-[10px] font-bold text-amber-800">
                            {t('موافقة استثنائية', 'Override', isAr)}
                          </span>
                        )}
                      </div>
                      <span className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-extrabold ${statusClass}`}>
                        {req.status === 'APPROVED' ? <CheckCircle2 className="h-3.5 w-3.5" /> : req.status === 'PENDING' ? <Clock3 className="h-3.5 w-3.5" /> : <XCircle className="h-3.5 w-3.5" />}
                        {req.status === 'APPROVED' ? t('مقبول', 'Approved', isAr) : req.status === 'REJECTED' ? t('مرفوض', 'Rejected', isAr) : req.status === 'CANCELLED' ? t('ملغى', 'Cancelled', isAr) : t('قيد المراجعة', 'Pending', isAr)}
                      </span>
                    </div>

                    {req.reason && <p className="text-xs font-semibold text-text-main">{t('ملاحظات:', 'Notes:', isAr)} {req.reason}</p>}

                    {req.attachmentImageBase64 && (
                      <button
                        type="button"
                        onClick={() => setPreviewImageBase64(req.attachmentImageBase64!)}
                        className="flex w-full items-center gap-3 rounded-2xl border border-teal-300/60 bg-teal-50/50 p-2 text-start hover:bg-teal-50"
                      >
                        <img
                          src={`data:image/jpeg;base64,${req.attachmentImageBase64}`}
                          alt="Leave attachment"
                          className="h-12 w-12 rounded-xl object-cover"
                        />
                        <div className="flex-1 text-xs">
                          <div className="flex items-center gap-1 font-bold text-teal-700">
                            <ImageIcon className="h-3.5 w-3.5" />
                            <span>{t('صورة مرفقة للمراجعة', 'Attached Image for Review', isAr)}</span>
                          </div>
                          <div className="text-[10px] text-text-muted">{t('اضغط لعرض الصورة بالحجم الكامل', 'Tap to view full-size', isAr)}</div>
                        </div>
                      </button>
                    )}

                    {req.status === 'APPROVED' && resolveCanonicalLeaveBucket(req.leaveType, activeSymbols) === 'S' && (
                      <div className="rounded-xl bg-amber-50 px-3 py-2 text-[11px] font-bold text-amber-900">
                        {t(
                          `خصم الإجازة المرضية: ${sickPct}% من أجر اليوم الأساسي على أيام العمل الفعلية فقط (${deducted} يوم) بدون خصم عن الجمعة والسبت والعطلات الرسمية المؤكدة.`,
                          `Sick rule: ${sickPct}% daily basic on ${deducted} working day(s) only (weekends & confirmed holidays excluded).`,
                          isAr
                        )}
                      </div>
                    )}

                    {(req.reviewedByName || req.adminReply || req.editHistory) && (
                      <div className="rounded-2xl bg-surface-variant px-3 py-2 text-xs text-text-main space-y-1">
                        {req.reviewedByName && (
                          <div className="font-bold">
                            {t('المسؤول:', 'Reviewed by:', isAr)} {req.reviewedByName}
                            {req.reviewedAtMs ? ` • ${new Date(req.reviewedAtMs).toISOString().slice(0, 16).replace('T', ' ')}` : ''}
                          </div>
                        )}
                        {req.adminReply && <div>{req.adminReply}</div>}
                        {req.editHistory && <div className="text-[10px] text-text-muted">{req.editHistory}</div>}
                      </div>
                    )}

                    {isAdmin && (
                      <div className="flex flex-wrap gap-2 border-t border-border pt-2">
                        {req.status === 'PENDING' && (
                          <>
                            <button type="button" onClick={() => handleOpenApproveOrEdit(req)} className="inline-flex flex-1 items-center justify-center gap-1 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-bold text-white">
                              <Check className="h-3.5 w-3.5" />
                              <span>{t('اعتماد وتحديد النوع', 'Approve & Assign Type', isAr)}</span>
                            </button>
                            <button type="button" onClick={() => handleReject(req)} className="inline-flex items-center justify-center gap-1 rounded-xl bg-rose-600 px-3 py-2 text-xs font-bold text-white">
                              <span>{t('رفض', 'Reject', isAr)}</span>
                            </button>
                          </>
                        )}
                        {req.status === 'APPROVED' && (
                          <>
                            <button type="button" onClick={() => handleOpenApproveOrEdit(req)} className="inline-flex flex-1 items-center justify-center gap-1 rounded-xl border border-border bg-surface-variant px-3 py-2 text-xs font-bold">
                              <Edit3 className="h-3.5 w-3.5" />
                              <span>{t('تعديل الإجازة', 'Edit', isAr)}</span>
                            </button>
                            <button type="button" onClick={() => handleCancelApproved(req)} className="inline-flex flex-1 items-center justify-center gap-1 rounded-xl bg-rose-50 px-3 py-2 text-xs font-bold text-rose-700">
                              <AlertTriangle className="h-3.5 w-3.5" />
                              <span>{t('إلغاء واسترجاع الرصيد', 'Cancel & Restore', isAr)}</span>
                            </button>
                          </>
                        )}
                        {(req.status === 'REJECTED' || req.status === 'CANCELLED') && (
                          <button type="button" onClick={() => handleOpenApproveOrEdit(req)} className="inline-flex flex-1 items-center justify-center gap-1 rounded-xl bg-primary px-3 py-2 text-xs font-bold text-on-primary">
                            <span>{t('إعادة المراجعة والاعتماد', 'Re-review', isAr)}</span>
                          </button>
                        )}
                        <button type="button" onClick={() => handleDeleteLeave(req)} className="rounded-xl border border-border px-3 py-2 text-rose-600">
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    )}

                    {!isAdmin && req.status === 'PENDING' && (
                      <div className="flex justify-end">
                        <button type="button" onClick={() => handleDeleteLeave(req)} className="inline-flex items-center gap-1 rounded-xl bg-rose-50 px-3 py-1.5 text-[11px] font-bold text-rose-600">
                          <Trash2 className="h-3 w-3" />
                          <span>{t('سحب الطلب', 'Cancel Request', isAr)}</span>
                        </button>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* ==================== TAB 2: BALANCES (Exact 4-Row Table) ==================== */}
      {subTab === 'BALANCES' && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-border bg-surface p-3">
            <div className="flex items-center gap-2">
              <button type="button" onClick={() => setBalanceYear((y) => y - 1)} className="rounded-lg border border-border px-2.5 py-1 text-xs font-bold">&lt;</button>
              <span className="text-sm font-black text-primary">{t(`السنة: ${balanceYear}`, `Year: ${balanceYear}`, isAr)}</span>
              <button type="button" onClick={() => setBalanceYear((y) => y + 1)} className="rounded-lg border border-border px-2.5 py-1 text-xs font-bold">&gt;</button>
            </div>
            {isAdmin && (
              <select
                value={selectedBalCode}
                onChange={(e) => setSelectedBalCode(e.target.value)}
                className="rounded-xl border border-border bg-bg px-3 py-1.5 text-xs font-bold"
              >
                <option value="ALL">{t(`جميع الموظفين (${accounts.length})`, `All Employees (${accounts.length})`, isAr)}</option>
                {accounts.map((a) => (
                  <option key={a.employeeCode} value={a.employeeCode}>{a.employeeName} ({a.employeeCode})</option>
                ))}
              </select>
            )}
          </div>

          {balanceTargets.map((emp) => {
            const bal = calculateEmployeeYearBalance({
              employeeCode: emp.employeeCode,
              employeeName: emp.employeeName,
              year: balanceYear,
              balances: leaveBalances,
              adjustments: leaveAdjustments,
              leaveRequests,
              attendanceRecords: recordsForEmp(emp.employeeCode),
              symbols: activeSymbols,
              weeklyRestDays,
              holidays
            });
            return (
              <div key={emp.employeeCode} className="space-y-3 rounded-3xl border border-border bg-surface p-4 shadow-sm">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h3 className="text-sm font-black text-text-main">{emp.employeeName} ({emp.employeeCode})</h3>
                    <p className="text-[11px] text-text-muted">
                      {t(
                        `إجمالي المدة (${balanceYear}): ${bal.totalLeaveDays} يوم • المخصوم الفعلي: ${bal.annualTotalDeducted + bal.casualUsedDays} يوم عمل`,
                        `Total (${balanceYear}): ${bal.totalLeaveDays}d • Deducted: ${bal.annualTotalDeducted + bal.casualUsedDays} working d`,
                        isAr
                      )}
                      {(bal.excludedWeekendDays > 0 || bal.excludedOfficialHolidayDays > 0) && (
                        <span>
                          {' '}• {t(`مستبعد: ${bal.excludedWeekendDays} راحة + ${bal.excludedOfficialHolidayDays} رسمية`, `Excl: ${bal.excludedWeekendDays} rest + ${bal.excludedOfficialHolidayDays} hol`, isAr)}
                        </span>
                      )}
                    </p>
                  </div>
                  {isAdmin && (
                    <div className="flex flex-wrap gap-1.5">
                      <button
                        type="button"
                        onClick={() => setQuotaModal({ empCode: emp.employeeCode, empName: emp.employeeName, annual: String(bal.annualQuota), casual: String(bal.casualQuota) })}
                        className="rounded-xl border border-border bg-surface-variant px-3 py-1.5 text-xs font-bold"
                      >
                        {t('تعديل الحصة', 'Edit Quotas', isAr)}
                      </button>
                      <button
                        type="button"
                        onClick={() => setAdjModal({ empCode: emp.employeeCode, empName: emp.employeeName, type: annualSym?.code || 'V', sign: 1, days: '1', date: today, reason: '' })}
                        className="rounded-xl bg-teal-600 px-3 py-1.5 text-xs font-bold text-white"
                      >
                        {t('تسوية +/-', 'Adjust +/-', isAr)}
                      </button>
                    </div>
                  )}
                </div>

                <div className="overflow-hidden rounded-2xl border border-border">
                  <table className="w-full text-xs">
                    <thead className="bg-primary text-on-primary">
                      <tr>
                        <th className="px-3 py-2 text-start">{t('نوع الإجازة', 'Type', isAr)}</th>
                        <th className="px-3 py-2 text-center">{t('الرصيد الأصلي', 'Original', isAr)}</th>
                        <th className="px-3 py-2 text-center">{t('المستخدم', 'Used', isAr)}</th>
                        <th className="px-3 py-2 text-end">{t('المتبقي', 'Remaining', isAr)}</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border">
                      {bal.tableRows.map((row) => (
                        <tr key={row.typeCode}>
                          <td className="px-3 py-2.5 font-bold">
                            {isAr ? row.labelAr : row.labelEn}
                            {(isAr ? row.noteAr : row.noteEn) && (
                              <div className="text-[10px] font-normal text-text-muted">{isAr ? row.noteAr : row.noteEn}</div>
                            )}
                          </td>
                          <td className="px-3 py-2.5 text-center font-semibold">{row.originalQuotaText}</td>
                          <td className="px-3 py-2.5 text-center font-bold text-primary">{row.usedText}</td>
                          <td className="px-3 py-2.5 text-end font-black text-emerald-600">{row.remainingText}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {bal.adjustments.length > 0 && (
                  <div className="space-y-1.5 border-t border-border pt-2">
                    <div className="text-[11px] font-bold text-text-muted">{t('سجل التسويات اليدوية:', 'Manual Adjustments:', isAr)}</div>
                    {bal.adjustments.map((adj) => (
                      <div key={adj.id} className="flex items-center justify-between rounded-xl bg-surface-variant px-3 py-1.5 text-xs">
                        <div>
                          <span className={`font-black ${adj.deltaDays >= 0 ? 'text-emerald-600' : 'text-rose-600'}`}>
                            {adj.deltaDays >= 0 ? `+${adj.deltaDays}` : adj.deltaDays}{' '}
                            {resolveCanonicalLeaveBucket(adj.leaveType, activeSymbols) === 'C'
                              ? (casualSym ? (isAr ? casualSym.titleAr : casualSym.titleEn) : t('عارضة', 'Casual', isAr))
                              : (annualSym ? (isAr ? annualSym.titleAr : annualSym.titleEn) : t('سنوية', 'Annual', isAr))}
                          </span>
                          <span className="mx-2 text-text-muted">• {adj.reason} • {adj.adjustmentDate} ({adj.adminName})</span>
                        </div>
                        {isAdmin && (
                          <button type="button" onClick={() => deleteLeaveAdjustmentInCloud(adj.id)} className="text-rose-600">
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* ==================== TAB 3: HISTORY (Employee) or REPORTS (Admin) ==================== */}
      {subTab === 'REPORTS_OR_HISTORY' && (
        isAdmin ? (
          <div className="space-y-4">
            <div className="no-print flex flex-wrap items-center justify-between gap-2 rounded-3xl border border-border bg-surface p-4">
              <div className="flex gap-2">
                <button type="button" onClick={() => setReportMode('MONTHLY')} className={`rounded-xl px-3.5 py-2 text-xs font-bold ${reportMode === 'MONTHLY' ? 'bg-primary text-on-primary' : 'bg-surface-variant'}`}>
                  {t('شهري', 'Monthly', isAr)}
                </button>
                <button type="button" onClick={() => setReportMode('ANNUAL')} className={`rounded-xl px-3.5 py-2 text-xs font-bold ${reportMode === 'ANNUAL' ? 'bg-primary text-on-primary' : 'bg-surface-variant'}`}>
                  {t('سنوي كامل', 'Annual', isAr)}
                </button>
              </div>
              {reportMode === 'MONTHLY' ? (
                <input type="month" value={reportMonth} onChange={(e) => setReportMonth(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-1.5 text-xs font-bold" />
              ) : (
                <div className="flex items-center gap-2">
                  <button type="button" onClick={() => setReportYear((y) => y - 1)} className="rounded-lg border border-border px-2.5 py-1 text-xs font-bold">&lt;</button>
                  <span className="text-sm font-black">{reportYear}</span>
                  <button type="button" onClick={() => setReportYear((y) => y + 1)} className="rounded-lg border border-border px-2.5 py-1 text-xs font-bold">&gt;</button>
                </div>
              )}
              <select value={reportEmpCode} onChange={(e) => setReportEmpCode(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-1.5 text-xs font-bold">
                <option value="ALL">{t('كل الموظفين', 'All Employees', isAr)}</option>
                {accounts.map((a) => <option key={a.employeeCode} value={a.employeeCode}>{a.employeeName}</option>)}
              </select>
              <div className="flex gap-2">
                <button type="button" onClick={() => window.print()} className="inline-flex items-center gap-1 rounded-xl bg-primary px-3 py-2 text-xs font-bold text-on-primary">
                  <Printer className="h-3.5 w-3.5" />
                  <span>PDF</span>
                </button>
                <button type="button" onClick={() => downloadLeaveReportCsv(policy?.companyName || 'Attendance Pro', leaveReport)} className="inline-flex items-center gap-1 rounded-xl bg-emerald-600 px-3 py-2 text-xs font-bold text-white">
                  <Download className="h-3.5 w-3.5" />
                  <span>CSV</span>
                </button>
              </div>
            </div>

            {(() => {
              const showCasualCol = Boolean(casualSym) || leaveReport.totalCasualDays > 0;
              const showFactoryCol = Boolean(factorySym) || leaveReport.totalFactoryDays > 0;
              const showAnnualCol = Boolean(annualSym) || leaveReport.totalAnnualDays > 0;
              const showSickCol = Boolean(sickSym) || leaveReport.totalSickDays > 0;
              const annLabel = annualSym ? `${isAr ? annualSym.titleAr : annualSym.titleEn} (${annualSym.code})` : t('سنوية', 'Annual', isAr);
              const casLabel = casualSym ? `${isAr ? casualSym.titleAr : casualSym.titleEn} (${casualSym.code})` : t('عارضة', 'Casual', isAr);
              const sickLabel = sickSym ? `${isAr ? sickSym.titleAr : sickSym.titleEn} (${sickSym.code})` : t('مرضية', 'Sick', isAr);
              const facLabel = factorySym ? `${isAr ? factorySym.titleAr : factorySym.titleEn} (${factorySym.code})` : t('مصنع', 'Factory', isAr);
              return (
                <>
                  <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                    {showAnnualCol && <div className="rounded-2xl border border-border bg-surface p-3"><div className="text-[11px] text-text-muted">{annLabel}</div><div className="text-lg font-black text-teal-600">{leaveReport.totalAnnualDeductedDays} <span className="text-xs font-bold text-text-muted">/ {leaveReport.totalAnnualDays}</span></div></div>}
                    {showCasualCol && <div className="rounded-2xl border border-border bg-surface p-3"><div className="text-[11px] text-text-muted">{casLabel}</div><div className="text-lg font-black text-blue-600">{leaveReport.totalCasualDeductedDays} <span className="text-xs font-bold text-text-muted">/ {leaveReport.totalCasualDays}</span></div></div>}
                    {showSickCol && <div className="rounded-2xl border border-border bg-surface p-3"><div className="text-[11px] text-text-muted">{sickLabel}</div><div className="text-lg font-black text-amber-600">{leaveReport.totalSickBillableDays} <span className="text-xs font-bold text-text-muted">/ {leaveReport.totalSickDays}</span></div></div>}
                    {showFactoryCol && <div className="rounded-2xl border border-border bg-surface p-3"><div className="text-[11px] text-text-muted">{facLabel}</div><div className="text-lg font-black text-purple-600">{leaveReport.totalFactoryDeductedDays} <span className="text-xs font-bold text-text-muted">/ {leaveReport.totalFactoryDays}</span></div></div>}
                  </div>

                  <div className="overflow-x-auto rounded-3xl border border-border bg-surface shadow-sm">
                    <table className="w-full text-xs">
                      <thead className="bg-surface-variant text-text-muted">
                        <tr>
                          <th className="px-3 py-2.5 text-start">{t('الموظف', 'Employee', isAr)}</th>
                          {showAnnualCol && <th className="px-2 py-2.5 text-center">{annualSym ? (isAr ? annualSym.titleAr : annualSym.titleEn) : t('سنوية', 'Ann', isAr)}</th>}
                          {showCasualCol && <th className="px-2 py-2.5 text-center">{casualSym ? (isAr ? casualSym.titleAr : casualSym.titleEn) : t('عارضة', 'Cas', isAr)}</th>}
                          {showSickCol && <th className="px-2 py-2.5 text-center">{sickSym ? (isAr ? sickSym.titleAr : sickSym.titleEn) : t('مرضية', 'Sick', isAr)}</th>}
                          {showFactoryCol && <th className="px-2 py-2.5 text-center">{factorySym ? (isAr ? factorySym.titleAr : factorySym.titleEn) : t('مصنع', 'Fac', isAr)}</th>}
                          <th className="px-2 py-2.5 text-center">{t('المخصوم / المدة', 'Ded / Dur', isAr)}</th>
                          {showAnnualCol && <th className="px-2 py-2.5 text-center">{t('متبقي سنوي', 'Rem Ann', isAr)}</th>}
                          {showCasualCol && <th className="px-2 py-2.5 text-center">{t('متبقي عارض', 'Rem Cas', isAr)}</th>}
                          {showSickCol && <th className="px-3 py-2.5 text-end">{t('خصم المرضي', 'Sick Ded', isAr)}</th>}
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border">
                        {leaveReport.rows.map((r) => (
                          <tr key={r.employeeCode}>
                            <td className="px-3 py-2.5 font-bold">{r.employeeName} ({r.employeeCode})</td>
                            {showAnnualCol && <td className="px-2 py-2.5 text-center">{r.annualDeductedDays}{r.annualDays !== r.annualDeductedDays ? ` (${r.annualDays})` : ''}</td>}
                            {showCasualCol && <td className="px-2 py-2.5 text-center">{r.casualDeductedDays}{r.casualDays !== r.casualDeductedDays ? ` (${r.casualDays})` : ''}</td>}
                            {showSickCol && <td className="px-2 py-2.5 text-center">{r.sickBillableDays}{r.sickDays !== r.sickBillableDays ? ` (${r.sickDays})` : ''}</td>}
                            {showFactoryCol && <td className="px-2 py-2.5 text-center">{r.factoryDeductedDays}{r.factoryDays !== r.factoryDeductedDays ? ` (${r.factoryDays})` : ''}</td>}
                            <td className="px-2 py-2.5 text-center font-bold">{r.totalDeductedDays} / {r.totalLeaveDays}</td>
                            {showAnnualCol && <td className="px-2 py-2.5 text-center font-bold text-emerald-600">{formatDaysText(r.annualRemaining)}</td>}
                            {showCasualCol && <td className="px-2 py-2.5 text-center font-bold text-emerald-600">{formatDaysText(r.casualRemaining)}</td>}
                            {showSickCol && <td className="px-3 py-2.5 text-end font-bold text-rose-600">{formatEgp(r.sickSalaryDeduction, isAr)}</td>}
                          </tr>
                        ))}
                        <tr className="bg-surface-variant/60 font-black">
                          <td className="px-3 py-2.5">{t('الإجمالي العام', 'Grand Total', isAr)}</td>
                          {showAnnualCol && <td className="px-2 py-2.5 text-center">{leaveReport.totalAnnualDeductedDays}</td>}
                          {showCasualCol && <td className="px-2 py-2.5 text-center">{leaveReport.totalCasualDeductedDays}</td>}
                          {showSickCol && <td className="px-2 py-2.5 text-center">{leaveReport.totalSickBillableDays}</td>}
                          {showFactoryCol && <td className="px-2 py-2.5 text-center">{leaveReport.totalFactoryDeductedDays}</td>}
                          <td className="px-2 py-2.5 text-center">{leaveReport.totalAllDeductedDays} / {leaveReport.totalAllLeaveDays}</td>
                          {showAnnualCol && <td className="px-2 py-2.5 text-center">{formatDaysText(leaveReport.totalAnnualRemaining)}</td>}
                          {showCasualCol && <td className="px-2 py-2.5 text-center">{formatDaysText(leaveReport.totalCasualRemaining)}</td>}
                          {showSickCol && <td className="px-3 py-2.5 text-end text-rose-600">{formatEgp(leaveReport.totalSickSalaryDeduction, isAr)}</td>}
                        </tr>
                      </tbody>
                    </table>
                  </div>
                </>
              );
            })()}
          </div>
        ) : (
          <div className="space-y-3">
            {leaveRequests.map((req) => (
              <div key={req.id} className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-border bg-surface p-3 text-xs">
                <div>
                  <div className="font-black">{req.startDate}{req.endDate && req.endDate !== req.startDate ? ` → ${req.endDate}` : ''} • {leaveTypeLabel(req.leaveType, isAr, activeSymbols)}</div>
                  {req.reason && <div className="text-text-muted">{req.reason}</div>}
                  {req.reviewedByName && <div className="text-[10px] text-teal-600">{t('اعتمده:', 'Reviewed by:', isAr)} {req.reviewedByName}</div>}
                </div>
                <span className="rounded-lg bg-surface-variant px-2.5 py-1 font-bold">{req.status}</span>
              </div>
            ))}
          </div>
        )
      )}

      {/* ==================== MODAL: ADMIN APPROVE / EDIT ==================== */}
      {editingReq && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="text-base font-black">{editingReq.status === 'APPROVED' ? t('تعديل الإجازة المعتمدة', 'Edit Approved Leave', isAr) : t('اعتماد الإجازة وتحديد نوعها', 'Approve & Assign Type', isAr)}</h3>
            <p className="text-xs font-bold text-secondary">{editingReq.employeeName} ({editingReq.employeeCode})</p>
            {editingReq.attachmentImageBase64 && (
              <button
                type="button"
                onClick={() => setPreviewImageBase64(editingReq.attachmentImageBase64!)}
                className="flex w-full items-center gap-3 rounded-2xl border border-teal-300/60 bg-teal-50/50 p-2 text-start"
              >
                <img src={`data:image/jpeg;base64,${editingReq.attachmentImageBase64}`} alt="Leave attachment" className="h-12 w-12 rounded-xl object-cover" />
                <span className="text-xs font-bold text-teal-700">{t('عرض الصورة المرفقة للمراجعة', 'View Attached Photo', isAr)}</span>
              </button>
            )}
            <div className="grid grid-cols-2 gap-2">
              {adminLeaveOptions.map((lt) => (
                <button
                  key={lt.type}
                  type="button"
                  onClick={() => setModalType(lt.type)}
                  className={`rounded-xl border p-2 text-start text-xs font-bold ${modalType === lt.type ? 'border-primary bg-primary text-on-primary' : 'border-border bg-bg'}`}
                >
                  <div>{isAr ? lt.labelAr : lt.labelEn} ({lt.type})</div>
                  <div className="text-[10px] opacity-80">{isAr ? lt.hintAr : lt.hintEn}</div>
                </button>
              ))}
              <button
                type="button"
                onClick={() => setModalType('OTHER')}
                className={`rounded-xl border p-2 text-start text-xs font-bold ${modalType === 'OTHER' ? 'border-primary bg-primary text-on-primary' : 'border-border bg-bg'}`}
              >
                <div>{t('إجازة أخرى', 'Other Leave', isAr)}</div>
                <div className="text-[10px] opacity-80">{t('بدون خصم رصيد محدد', 'Unmapped leave', isAr)}</div>
              </button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input type="date" value={modalStart} onChange={(e) => setModalStart(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold" />
              <input type="date" min={modalStart} value={modalEnd} onChange={(e) => setModalEnd(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold" />
            </div>
            {modalBreakdown && modalBreakdown.totalDays > 0 && (
              <div className="rounded-xl border border-teal-200 bg-teal-50/70 p-2.5 text-[11px] font-bold text-teal-900">
                {t(
                  `المدة: ${modalBreakdown.totalDays} يوم • المخصوم الفعلي: ${modalBreakdown.workingDeductibleDays} يوم عمل (راحة: ${modalBreakdown.weekendDays} • رسمية: ${modalBreakdown.officialHolidayDays})`,
                  `Duration: ${modalBreakdown.totalDays}d • Deductible: ${modalBreakdown.workingDeductibleDays} working d (Rest: ${modalBreakdown.weekendDays} • Hol: ${modalBreakdown.officialHolidayDays})`,
                  isAr
                )}
              </div>
            )}
            <input type="text" value={modalNotes} onChange={(e) => setModalNotes(e.target.value)} placeholder={t('ملاحظات', 'Notes', isAr)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs" />
            <input type="text" value={modalReply} onChange={(e) => setModalReply(e.target.value)} placeholder={t('رد المسؤول (اختياري)', 'Admin reply', isAr)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs" />
            {modalValidation && !modalValidation.valid && (
              <div className="rounded-xl bg-rose-50 p-2 text-xs font-bold text-rose-700">{isAr ? modalValidation.errorMessageAr : modalValidation.errorMessageEn}</div>
            )}
            {(modalValidation?.requiresExceptionOverride || modalOverride) && (
              <label className="flex items-center gap-2 rounded-xl bg-amber-50 p-2 text-xs font-bold text-amber-900">
                <input type="checkbox" checked={modalOverride} onChange={(e) => setModalOverride(e.target.checked)} />
                <span>{t('موافقة استثنائية (السماح برصيد سالب)', 'Allow negative balance override', isAr)}</span>
              </label>
            )}
            <div className="flex gap-2">
              <button type="button" disabled={busy || !modalValidation?.valid} onClick={handleConfirmModal} className="flex-1 rounded-xl bg-emerald-600 py-2.5 text-xs font-black text-white disabled:opacity-50">
                {t('اعتماد وحفظ', 'Save & Approve', isAr)}
              </button>
              <button type="button" onClick={() => setEditingReq(null)} className="rounded-xl border border-border px-4 py-2.5 text-xs font-bold">
                {t('إلغاء', 'Cancel', isAr)}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ==================== MODAL: DIRECT ADMIN LEAVE ==================== */}
      {directModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="text-base font-black">{t('إضافة إجازة مباشرة لموظف', 'Add Direct Employee Leave', isAr)}</h3>
            <select value={directEmpCode} onChange={(e) => setDirectEmpCode(e.target.value)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold">
              {accounts.map((a) => <option key={a.employeeCode} value={a.employeeCode}>{a.employeeName} ({a.employeeCode})</option>)}
            </select>
            <div className="grid grid-cols-2 gap-2">
              {adminLeaveOptions.map((lt) => (
                <button key={lt.type} type="button" onClick={() => setDirectType(lt.type)} className={`rounded-xl border p-2 text-xs font-bold ${directType === lt.type ? 'border-primary bg-primary text-on-primary' : 'border-border bg-bg'}`}>
                  {isAr ? lt.labelAr : lt.labelEn} ({lt.type})
                </button>
              ))}
              <button type="button" onClick={() => setDirectType('OTHER')} className={`rounded-xl border p-2 text-xs font-bold ${directType === 'OTHER' ? 'border-primary bg-primary text-on-primary' : 'border-border bg-bg'}`}>
                {t('إجازة أخرى', 'Other Leave', isAr)}
              </button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input type="date" value={directStart} onChange={(e) => setDirectStart(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold" />
              <input type="date" min={directStart} value={directEnd} onChange={(e) => setDirectEnd(e.target.value)} className="rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold" />
            </div>
            {directBreakdown && directBreakdown.totalDays > 0 && (
              <div className="rounded-xl border border-teal-200 bg-teal-50/70 p-2.5 text-[11px] font-bold text-teal-900">
                {t(
                  `المدة: ${directBreakdown.totalDays} يوم • المخصوم الفعلي: ${directBreakdown.workingDeductibleDays} يوم عمل (راحة: ${directBreakdown.weekendDays} • رسمية: ${directBreakdown.officialHolidayDays})`,
                  `Duration: ${directBreakdown.totalDays}d • Deductible: ${directBreakdown.workingDeductibleDays} working d (Rest: ${directBreakdown.weekendDays} • Hol: ${directBreakdown.officialHolidayDays})`,
                  isAr
                )}
              </div>
            )}
            <input type="text" value={directNotes} onChange={(e) => setDirectNotes(e.target.value)} placeholder={t('ملاحظات (اختياري)', 'Notes (optional)', isAr)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs" />
            {directValidation && !directValidation.valid && (
              <div className="rounded-xl bg-rose-50 p-2 text-xs font-bold text-rose-700">{isAr ? directValidation.errorMessageAr : directValidation.errorMessageEn}</div>
            )}
            {(directValidation?.requiresExceptionOverride || directOverride) && (
              <label className="flex items-center gap-2 rounded-xl bg-amber-50 p-2 text-xs font-bold text-amber-900">
                <input type="checkbox" checked={directOverride} onChange={(e) => setDirectOverride(e.target.checked)} />
                <span>{t('موافقة استثنائية (رصيد سالب)', 'Allow negative override', isAr)}</span>
              </label>
            )}
            <div className="flex gap-2">
              <button type="button" disabled={busy || !directValidation?.valid} onClick={handleConfirmDirectLeave} className="flex-1 rounded-xl bg-teal-600 py-2.5 text-xs font-black text-white disabled:opacity-50">
                {t('حفظ واعتماد', 'Save Approved', isAr)}
              </button>
              <button type="button" onClick={() => setDirectModalOpen(false)} className="rounded-xl border border-border px-4 py-2.5 text-xs font-bold">
                {t('إلغاء', 'Cancel', isAr)}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ==================== MODAL: QUOTA EDIT ==================== */}
      {quotaModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-sm space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="text-sm font-black">{t(`تعديل أرصدة ${balanceYear} — ${quotaModal.empName}`, `Edit Quotas ${balanceYear}`, isAr)}</h3>
            <label className="block text-xs font-bold">{annualSym ? `${isAr ? annualSym.titleAr : annualSym.titleEn} (${annualSym.code})` : t('الرصيد السنوي', 'Annual Quota', isAr)}</label>
            <input type="number" value={quotaModal.annual} onChange={(e) => setQuotaModal({ ...quotaModal, annual: e.target.value })} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold" />
            {casualSym && (
              <>
                <label className="block text-xs font-bold">{`${isAr ? casualSym.titleAr : casualSym.titleEn} (${casualSym.code})`}</label>
                <input type="number" value={quotaModal.casual} onChange={(e) => setQuotaModal({ ...quotaModal, casual: e.target.value })} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold" />
              </>
            )}
            <div className="flex gap-2">
              <button
                type="button"
                onClick={async () => {
                  await pushLeaveBalanceToCloud({
                    employeeCode: quotaModal.empCode,
                    year: balanceYear,
                    annualQuota: Number(quotaModal.annual) || 21,
                    casualQuota: Number(quotaModal.casual) || 7,
                    adminName: adminDisplayName
                  });
                  setQuotaModal(null);
                  setFeedback(t('تم تحديث الحصص بنجاح', 'Quotas updated', isAr));
                }}
                className="flex-1 rounded-xl bg-primary py-2 text-xs font-black text-on-primary"
              >
                {t('حفظ', 'Save', isAr)}
              </button>
              <button type="button" onClick={() => setQuotaModal(null)} className="rounded-xl border border-border px-4 py-2 text-xs font-bold">{t('إلغاء', 'Cancel', isAr)}</button>
            </div>
          </div>
        </div>
      )}

      {/* ==================== MODAL: MANUAL ADJUSTMENT ==================== */}
      {adjModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-sm space-y-3 rounded-3xl border border-border bg-surface p-5 shadow-2xl">
            <h3 className="text-sm font-black">{t(`تسوية يدوية ${balanceYear} — ${adjModal.empName}`, `Manual Adjustment`, isAr)}</h3>
            <div className="flex gap-2">
              <button type="button" onClick={() => setAdjModal({ ...adjModal, type: annualSym?.code || 'V' })} className={`flex-1 rounded-xl border py-1.5 text-xs font-bold ${resolveCanonicalLeaveBucket(adjModal.type, activeSymbols) !== 'C' ? 'bg-primary text-on-primary' : 'bg-bg'}`}>
                {annualSym ? `${isAr ? annualSym.titleAr : annualSym.titleEn} (${annualSym.code})` : t('سنوي', 'Annual', isAr)}
              </button>
              {casualSym && (
                <button type="button" onClick={() => setAdjModal({ ...adjModal, type: casualSym.code })} className={`flex-1 rounded-xl border py-1.5 text-xs font-bold ${resolveCanonicalLeaveBucket(adjModal.type, activeSymbols) === 'C' ? 'bg-primary text-on-primary' : 'bg-bg'}`}>
                  {`${isAr ? casualSym.titleAr : casualSym.titleEn} (${casualSym.code})`}
                </button>
              )}
            </div>
            <div className="flex gap-2">
              <button type="button" onClick={() => setAdjModal({ ...adjModal, sign: 1 })} className={`flex-1 rounded-xl border py-1.5 text-xs font-bold ${adjModal.sign > 0 ? 'bg-emerald-600 text-white' : 'bg-bg'}`}>{t('+ إضافة', '+ Add', isAr)}</button>
              <button type="button" onClick={() => setAdjModal({ ...adjModal, sign: -1 })} className={`flex-1 rounded-xl border py-1.5 text-xs font-bold ${adjModal.sign < 0 ? 'bg-rose-600 text-white' : 'bg-bg'}`}>{t('- خصم', '- Deduct', isAr)}</button>
            </div>
            <input type="number" step="0.5" value={adjModal.days} onChange={(e) => setAdjModal({ ...adjModal, days: e.target.value })} placeholder={t('الأيام', 'Days', isAr)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold" />
            <input type="date" value={adjModal.date} onChange={(e) => setAdjModal({ ...adjModal, date: e.target.value })} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs font-bold" />
            <input type="text" value={adjModal.reason} onChange={(e) => setAdjModal({ ...adjModal, reason: e.target.value })} placeholder={t('سبب التعديل (مطلوب)', 'Reason (required)', isAr)} className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-xs" />
            <div className="flex gap-2">
              <button
                type="button"
                disabled={!adjModal.reason.trim() || !(Number(adjModal.days) > 0)}
                onClick={async () => {
                  const id = `${normalizeEmployeeCode(adjModal.empCode)}_${balanceYear}_${Math.random().toString(36).slice(2, 10)}`;
                  await pushLeaveAdjustmentToCloud({
                    id,
                    employeeCode: adjModal.empCode,
                    year: balanceYear,
                    leaveType: adjModal.type,
                    deltaDays: Number(adjModal.days) * adjModal.sign,
                    reason: adjModal.reason,
                    adjustmentDate: adjModal.date,
                    adminName: adminDisplayName
                  });
                  setAdjModal(null);
                  setFeedback(t('تم تسجيل التسوية اليدوية', 'Adjustment saved', isAr));
                }}
                className="flex-1 rounded-xl bg-primary py-2 text-xs font-black text-on-primary disabled:opacity-50"
              >
                {t('حفظ التسوية', 'Save', isAr)}
              </button>
              <button type="button" onClick={() => setAdjModal(null)} className="rounded-xl border border-border px-4 py-2 text-xs font-bold">{t('إلغاء', 'Cancel', isAr)}</button>
            </div>
          </div>
        </div>
      )}

      {/* ==================== MODAL: FULL-SIZE IMAGE PREVIEW ==================== */}
      {previewImageBase64 && (
        <div
          onClick={() => setPreviewImageBase64(null)}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4"
        >
          <button
            type="button"
            onClick={() => setPreviewImageBase64(null)}
            className="absolute right-4 top-4 rounded-full bg-white/20 p-2 text-white hover:bg-white/30"
          >
            <X className="h-6 w-6" />
          </button>
          <img
            src={`data:image/jpeg;base64,${previewImageBase64}`}
            alt="Leave photo preview"
            onClick={(e) => e.stopPropagation()}
            className="max-h-[90vh] max-w-[95vw] rounded-2xl object-contain shadow-2xl"
          />
        </div>
      )}
    </div>
  );
}
