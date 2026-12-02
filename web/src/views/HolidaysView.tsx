import React, { useEffect, useMemo, useState } from 'react';
import {
  ArrowRightLeft,
  Building2,
  CalendarDays,
  CheckCircle2,
  Clock,
  Edit3,
  ExternalLink,
  History,
  Lock,
  Plus,
  RefreshCw,
  ShieldAlert,
  Trash2,
  Wifi,
  WifiOff
} from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudHolidayItem,
  CloudLeaveRequest,
  HolidayAuditLogItem,
  HolidayStatus,
  HolidayType
} from '../types/models';
import {
  effectiveEndDate,
  holidayCoversDate,
  holidayUidKey,
  isHolidayConfirmed,
  isHolidayExpected,
  isHolidayShifted,
  isValidHolidayIsoDate,
  loadCachedAuditLogs,
  loadCachedHolidays,
  loadDismissedHolidayKeys,
  normalizeHolidayName,
  saveCachedAuditLogs,
  saveCachedHolidays,
  saveDismissedHolidayKeys
} from '../lib/egyptHolidays';
import { computeLeaveDayBreakdown, expandDateRange } from '../lib/leaves';
import { DEFAULT_SYMBOLS } from '../lib/payroll';
import { t, todayIsoDate } from '../lib/i18n';
import { Modal } from '../components/UiPrimitives';
import {
  pushCompanyPolicyToCloud,
  pushHolidayAuditLogToCloud,
  respondToLeaveRequestInCloud
} from '../firebase/syncService';

type HolidayFilterTab = 'ALL' | 'CONFIRMED' | 'EXPECTED' | 'SHIFTED' | 'COMPANY';

interface RetroactivePromptState {
  holiday: CloudHolidayItem;
  nextHolidays: CloudHolidayItem[];
  affectedLeaves: CloudLeaveRequest[];
  affectedYear: number;
}

function formatTs(ms?: number): string {
  if (!ms || !Number.isFinite(ms)) return '';
  try {
    return new Date(ms).toISOString().slice(0, 16).replace('T', ' ');
  } catch {
    return '';
  }
}

export function HolidaysView({
  isAr,
  isAdmin,
  adminDisplayName,
  policy,
  auditLogs,
  leaveRequests,
  autoSyncEnabled,
  onToggleAutoSync,
  syncBusy,
  lastSyncMs,
  lastSyncSource,
  lastSyncError,
  onSyncNow
}: {
  isAr: boolean;
  isAdmin: boolean;
  adminDisplayName: string;
  policy: CloudCompanyPolicy | null;
  auditLogs: HolidayAuditLogItem[];
  leaveRequests: CloudLeaveRequest[];
  autoSyncEnabled: boolean;
  onToggleAutoSync: (enabled: boolean) => void;
  syncBusy: boolean;
  lastSyncMs: number;
  lastSyncSource: string;
  lastSyncError: string | null;
  onSyncNow: () => Promise<void> | void;
}) {
  const today = todayIsoDate();
  const currentYear = Number(today.slice(0, 4)) || new Date().getFullYear();

  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  const [filterTab, setFilterTab] = useState<HolidayFilterTab>('ALL');
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [showAddEditModal, setShowAddEditModal] = useState(false);
  const [editingHoliday, setEditingHoliday] = useState<CloudHolidayItem | null>(null);
  const [formName, setFormName] = useState('');
  const [formNameEn, setFormNameEn] = useState('');
  const [formDate, setFormDate] = useState(today);
  const [formEndDate, setFormEndDate] = useState(today);
  const [formType, setFormType] = useState<HolidayType>('NATIONAL');
  const [formStatus, setFormStatus] = useState<HolidayStatus>('CONFIRMED');
  const [formCompanyExc, setFormCompanyExc] = useState(false);
  const [formSource, setFormSource] = useState('');
  const [formNotes, setFormNotes] = useState('');

  const [shiftTarget, setShiftTarget] = useState<CloudHolidayItem | null>(null);
  const [shiftNewStart, setShiftNewStart] = useState(today);
  const [shiftNewEnd, setShiftNewEnd] = useState(today);
  const [shiftNotes, setShiftNotes] = useState('');

  const [deleteTarget, setDeleteTarget] = useState<CloudHolidayItem | null>(null);
  const [showAuditModal, setShowAuditModal] = useState(false);
  const [retroPrompt, setRetroPrompt] = useState<RetroactivePromptState | null>(null);

  const holidays = useMemo<CloudHolidayItem[]>(() => {
    const list = policy?.holidays?.length ? policy.holidays : loadCachedHolidays();
    return [...list].sort((a, b) => a.date.localeCompare(b.date));
  }, [policy?.holidays]);

  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];

  const mergedAuditLogs = useMemo(() => {
    const cached = loadCachedAuditLogs();
    const combined = [...auditLogs, ...cached];
    const seen = new Set<string>();
    const dedup: HolidayAuditLogItem[] = [];
    for (const entry of combined) {
      const key = `${entry.timestamp}_${entry.holidayUidKey}_${entry.action}_${entry.details}`;
      if (!seen.has(key)) {
        seen.add(key);
        dedup.push(entry);
      }
    }
    return dedup.sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
  }, [auditLogs]);

  const counts = useMemo(
    () => ({
      total: holidays.length,
      confirmed: holidays.filter(isHolidayConfirmed).length,
      expected: holidays.filter(isHolidayExpected).length,
      shifted: holidays.filter(isHolidayShifted).length,
      company: holidays.filter((h) => Boolean(h.isCompanyException) || h.holidayType === 'COMPANY_EXCEPTIONAL').length
    }),
    [holidays]
  );

  const filteredHolidays = useMemo(() => {
    switch (filterTab) {
      case 'CONFIRMED':
        return holidays.filter(isHolidayConfirmed);
      case 'EXPECTED':
        return holidays.filter(isHolidayExpected);
      case 'SHIFTED':
        return holidays.filter(isHolidayShifted);
      case 'COMPANY':
        return holidays.filter((h) => Boolean(h.isCompanyException) || h.holidayType === 'COMPANY_EXCEPTIONAL');
      default:
        return holidays;
    }
  }, [holidays, filterTab]);

  const checkRetroactiveOverlap = (confirmedHoliday: CloudHolidayItem, nextHolidays: CloudHolidayItem[]) => {
    if (!isHolidayConfirmed(confirmedHoliday)) return;
    const hDates = new Set(expandDateRange(confirmedHoliday.date, effectiveEndDate(confirmedHoliday)));
    const overlapping = leaveRequests.filter((req) => {
      if (req.status !== 'APPROVED') return false;
      const dates = expandDateRange(req.startDate, req.endDate || req.startDate);
      return dates.some((d) => Number(d.slice(0, 4)) === currentYear && hDates.has(d));
    });
    if (overlapping.length > 0) {
      setRetroPrompt({
        holiday: confirmedHoliday,
        nextHolidays,
        affectedLeaves: overlapping,
        affectedYear: currentYear
      });
    }
  };

  const persistHolidaysAndLog = async (params: {
    nextHolidays: CloudHolidayItem[];
    nextDismissedKeys?: string[];
    logEntry: Omit<HolidayAuditLogItem, 'id'>;
  }) => {
    const cleanList = [...params.nextHolidays].sort((a, b) => a.date.localeCompare(b.date));
    saveCachedHolidays(cleanList);
    const dismissed = params.nextDismissedKeys ?? policy?.dismissedHolidayKeys ?? loadDismissedHolidayKeys();
    saveDismissedHolidayKeys(dismissed);

    const localLog: HolidayAuditLogItem = {
      ...params.logEntry,
      id: `local_${params.logEntry.timestamp}_${Math.random().toString(36).slice(2, 7)}`
    };
    saveCachedAuditLogs([localLog, ...loadCachedAuditLogs()]);

    await pushCompanyPolicyToCloud({
      companyName: policy?.companyName || 'Attendance Pro',
      standardCheckInTime: policy?.standardCheckInTime || '08:00',
      standardCheckOutTime: policy?.standardCheckOutTime || '17:00',
      weeklyRestDays,
      holidays: cleanList,
      symbols: policy?.symbols?.length ? policy.symbols : DEFAULT_SYMBOLS,
      adminAnnouncement: policy?.adminAnnouncement || '',
      dismissedHolidayKeys: dismissed,
      lastHolidaySyncMs: policy?.lastHolidaySyncMs ?? lastSyncMs
    });
    await pushHolidayAuditLogToCloud(params.logEntry);
  };

  const openAddModal = (companyExceptional: boolean) => {
    setEditingHoliday(null);
    setFormName('');
    setFormNameEn('');
    setFormDate(today);
    setFormEndDate(today);
    setFormType(companyExceptional ? 'COMPANY_EXCEPTIONAL' : 'NATIONAL');
    setFormStatus('CONFIRMED');
    setFormCompanyExc(companyExceptional);
    setFormSource(
      companyExceptional
        ? t('إجازة استثنائية خاصة بالشركة', 'Company Exceptional Decree', isAr)
        : t('إضافة يدوية من المسؤول', 'Manual Admin Entry', isAr)
    );
    setFormNotes('');
    setShowAddEditModal(true);
  };

  const openEditModal = (h: CloudHolidayItem) => {
    setEditingHoliday(h);
    setFormName(h.name);
    setFormNameEn(h.nameEn || '');
    setFormDate(h.date);
    setFormEndDate(effectiveEndDate(h));
    setFormType((h.holidayType as HolidayType) || (h.isCompanyException ? 'COMPANY_EXCEPTIONAL' : 'NATIONAL'));
    setFormStatus(isHolidayConfirmed(h) ? 'CONFIRMED' : 'EXPECTED');
    setFormCompanyExc(Boolean(h.isCompanyException));
    setFormSource(h.sourceName || '');
    setFormNotes(h.notes || '');
    setShowAddEditModal(true);
  };

  const handleSaveModal = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const cleanName = formName.trim();
    if (!cleanName) {
      setErrorMsg(t('يرجى إدخال اسم العطلة', 'Holiday name is required', isAr));
      return;
    }
    if (!isValidHolidayIsoDate(formDate)) {
      setErrorMsg(t('تاريخ البداية غير صالح', 'Invalid start date', isAr));
      return;
    }
    const endIso = formEndDate && formEndDate >= formDate && isValidHolidayIsoDate(formEndDate) ? formEndDate : formDate;
    const nowMs = Date.now();
    const editingKey = editingHoliday ? holidayUidKey(editingHoliday) : null;

    // Duplicate prevention for new entries
    const duplicate = holidays.find((h) => {
      if (editingHoliday && holidayUidKey(h) === editingKey && h.date === editingHoliday.date) return false;
      return h.date === formDate && normalizeHolidayName(h.name) === normalizeHolidayName(cleanName);
    });
    if (duplicate) {
      setErrorMsg(t('هذه العطلة مسجلة بالفعل في نفس التاريخ', 'This holiday already exists on that date', isAr));
      return;
    }

    const updatedItem: CloudHolidayItem = {
      date: formDate,
      endDate: endIso,
      name: cleanName,
      nameEn: formNameEn.trim(),
      holidayType: formCompanyExc ? 'COMPANY_EXCEPTIONAL' : formType,
      status: formStatus,
      sourceName: formSource.trim() || t('إضافة يدوية من المسؤول', 'Manual Admin Entry', isAr),
      sourceUrl: editingHoliday?.sourceUrl || '',
      originalDate: editingHoliday?.originalDate || '',
      isManuallyModified: true,
      isCompanyException: formCompanyExc,
      uidKey: editingHoliday?.uidKey || `manual_${formDate}_${normalizeHolidayName(cleanName).replace(/\s+/g, '_')}`,
      notes: formNotes.trim(),
      lastUpdatedByName: adminDisplayName,
      lastUpdatedAt: nowMs
    };

    const nextHolidays = editingHoliday
      ? holidays.filter((h) => !(holidayUidKey(h) === editingKey && h.date === editingHoliday.date)).concat(updatedItem)
      : holidays.concat(updatedItem);

    setBusy(true);
    try {
      await persistHolidaysAndLog({
        nextHolidays,
        logEntry: {
          holidayUidKey: holidayUidKey(updatedItem),
          holidayName: updatedItem.name,
          holidayDate: updatedItem.date,
          action: editingHoliday ? 'UPDATED' : 'ADDED',
          adminName: adminDisplayName,
          details: `${updatedItem.date}${endIso !== updatedItem.date ? ` → ${endIso}` : ''} (${updatedItem.status})`,
          previousValue: editingHoliday ? `${editingHoliday.name} (${editingHoliday.date})` : undefined,
          newValue: `${updatedItem.name} (${updatedItem.date})`,
          timestamp: nowMs
        }
      });
      setShowAddEditModal(false);
      setFeedback(t('تم حفظ العطلة الرسمية ومزامنتها سحابياً', 'Official holiday saved & synced', isAr));
      if (isHolidayConfirmed(updatedItem)) {
        checkRetroactiveOverlap(updatedItem, nextHolidays);
      }
    } catch (err) {
      setErrorMsg((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleToggleConfirm = async (target: CloudHolidayItem) => {
    setErrorMsg(null);
    const nextStatus: HolidayStatus = isHolidayConfirmed(target) ? 'EXPECTED' : 'CONFIRMED';
    const nowMs = Date.now();
    const tKey = holidayUidKey(target);
    const updatedItem: CloudHolidayItem = {
      ...target,
      status: nextStatus,
      isManuallyModified: true,
      lastUpdatedByName: adminDisplayName,
      lastUpdatedAt: nowMs
    };
    const nextHolidays = holidays.map((h) =>
      holidayUidKey(h) === tKey && h.date === target.date ? updatedItem : h
    );
    setBusy(true);
    try {
      await persistHolidaysAndLog({
        nextHolidays,
        logEntry: {
          holidayUidKey: tKey,
          holidayName: target.name,
          holidayDate: target.date,
          action: nextStatus === 'CONFIRMED' ? 'CONFIRMED' : 'UNCONFIRMED',
          adminName: adminDisplayName,
          details:
            nextStatus === 'CONFIRMED'
              ? `تأكيد العطلة الرسمية (${target.date}) واعتمادها في الخصم والإجازات`
              : `إلغاء التأكيد وإعادتها لحالة متوقعة (${target.date})`,
          previousValue: target.status || 'CONFIRMED',
          newValue: nextStatus,
          timestamp: nowMs
        }
      });
      setFeedback(
        nextStatus === 'CONFIRMED'
          ? t('تم تأكيد العطلة وتطبيقها على الإجازات والمرتبات', 'Holiday confirmed & applied', isAr)
          : t('تم تحويل العطلة إلى متوقعة (غير مؤكدة)', 'Holiday marked as expected', isAr)
      );
      if (nextStatus === 'CONFIRMED') {
        checkRetroactiveOverlap(updatedItem, nextHolidays);
      }
    } catch (err) {
      setErrorMsg((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmShift = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!shiftTarget || !isValidHolidayIsoDate(shiftNewStart)) return;
    setErrorMsg(null);
    const endIso = shiftNewEnd >= shiftNewStart && isValidHolidayIsoDate(shiftNewEnd) ? shiftNewEnd : shiftNewStart;
    const nowMs = Date.now();
    const tKey = holidayUidKey(shiftTarget);
    const origDate = shiftTarget.originalDate?.trim() || shiftTarget.date;
    const shiftedItem: CloudHolidayItem = {
      ...shiftTarget,
      date: shiftNewStart,
      endDate: endIso,
      holidayType: 'SHIFTED',
      status: 'CONFIRMED',
      originalDate: origDate,
      isManuallyModified: true,
      sourceName: shiftTarget.sourceName || 'قرار ترحيل رسمي',
      notes: shiftNotes.trim() || `ترحيل من الموعد الأصلي ${origDate}`,
      lastUpdatedByName: adminDisplayName,
      lastUpdatedAt: nowMs
    };
    const nextHolidays = holidays.map((h) =>
      holidayUidKey(h) === tKey && h.date === shiftTarget.date ? shiftedItem : h
    );
    setBusy(true);
    try {
      await persistHolidaysAndLog({
        nextHolidays,
        logEntry: {
          holidayUidKey: tKey,
          holidayName: shiftedItem.name,
          holidayDate: shiftedItem.date,
          action: 'SHIFTED',
          adminName: adminDisplayName,
          details: `ترحيل موعد العطلة من ${origDate} إلى ${shiftedItem.date}`,
          previousValue: origDate,
          newValue: shiftedItem.date,
          timestamp: nowMs
        }
      });
      setShiftTarget(null);
      setFeedback(t('تم ترحيل العطلة الرسمية وتحديث التقويم', 'Holiday shifted & synced', isAr));
      checkRetroactiveOverlap(shiftedItem, nextHolidays);
    } catch (err) {
      setErrorMsg((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setErrorMsg(null);
    const nowMs = Date.now();
    const tKey = holidayUidKey(deleteTarget);
    const altKey = `${deleteTarget.date}_${normalizeHolidayName(deleteTarget.name)}`;
    const nextHolidays = holidays.filter((h) => !(holidayUidKey(h) === tKey && h.date === deleteTarget.date));
    const currentDismissed = policy?.dismissedHolidayKeys ?? loadDismissedHolidayKeys();
    const nextDismissed = Array.from(new Set([...currentDismissed, tKey, altKey])).slice(0, 200);

    setBusy(true);
    try {
      await persistHolidaysAndLog({
        nextHolidays,
        nextDismissedKeys: nextDismissed,
        logEntry: {
          holidayUidKey: tKey,
          holidayName: deleteTarget.name,
          holidayDate: deleteTarget.date,
          action: 'DELETED',
          adminName: adminDisplayName,
          details: `حذف العطلة (${deleteTarget.date}) ومنع إعادة إضافتها عند المزامنة التلقائية`,
          previousValue: deleteTarget.date,
          timestamp: nowMs
        }
      });
      setDeleteTarget(null);
      setFeedback(t('تم حذف العطلة وحفظ القرار لمنع إعادة إضافتها', 'Holiday deleted permanently', isAr));
    } catch (err) {
      setErrorMsg((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const handleApplyRetroactive = async () => {
    if (!retroPrompt) return;
    setBusy(true);
    try {
      let updatedCount = 0;
      const stamp = new Date().toISOString().slice(0, 16).replace('T', ' ');
      for (const req of retroPrompt.affectedLeaves) {
        const endDate = req.endDate || req.startDate;
        const br = computeLeaveDayBreakdown(req.startDate, endDate, weeklyRestDays, retroPrompt.nextHolidays);
        const append = `${req.editHistory ? `${req.editHistory} | ` : ''}إعادة احتساب عطلة رسمية (${stamp} - ${adminDisplayName}): المخصوم=${br.workingDeductibleDays} يوم عمل`;
        await respondToLeaveRequestInCloud({
          requestId: req.id,
          status: 'APPROVED',
          adminReply: req.adminReply || 'تحديث أيام الخصم بعد اعتماد عطلة رسمية',
          assignedLeaveType: req.leaveType,
          reviewedByName: adminDisplayName,
          exceptionOverride: Boolean(req.exceptionOverride),
          startDate: req.startDate,
          endDate,
          daysCount: br.totalDays,
          deductedDays: br.workingDeductibleDays,
          weekendDaysCount: br.weekendDays,
          officialHolidayDaysCount: br.officialHolidayDays,
          reason: req.reason,
          editHistoryAppend: append
        });
        updatedCount++;
      }
      setRetroPrompt(null);
      setFeedback(
        t(
          `تمت إعادة احتساب ${updatedCount} إجازة في ${retroPrompt.affectedYear} بنجاح`,
          `Recalculated ${updatedCount} leave(s) in ${retroPrompt.affectedYear}`,
          isAr
        )
      );
    } catch (err) {
      setErrorMsg((err as Error).message);
    } finally {
      setBusy(false);
    }
  };

  const effectiveLastSync = Math.max(lastSyncMs, policy?.lastHolidaySyncMs || 0);

  return (
    <div className="space-y-4">
      {/* Hero Banner */}
      <div className="hero-card rounded-3xl p-5 text-white shadow-lg">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              {isOnline ? (
                <Wifi className="h-4 w-4 text-emerald-300" />
              ) : (
                <WifiOff className="h-4 w-4 text-amber-300" />
              )}
              <span className="text-xs font-extrabold text-teal-200">
                {isOnline
                  ? t(
                      'متصل • مزامنة مع مجلس الوزراء والمصادر الرسمية المصرية (يعمل دون إنترنت)',
                      'Online • Synced with Egypt Official Sources (Offline Ready)',
                      isAr
                    )
                  : t(
                      'وضع عدم الاتصال • يعمل من آخر نسخة محفوظة محلياً',
                      'Offline Mode • Operating from Local Cached Database',
                      isAr
                    )}
              </span>
            </div>
            <h2 className="text-xl font-black">
              {t('إدارة العطلات الرسمية — جمهورية مصر العربية', 'Official Holidays Management — Egypt', isAr)}
            </h2>
            <p className="text-[11px] text-white/80">
              {effectiveLastSync > 0
                ? t(
                    `آخر تحديث: ${formatTs(effectiveLastSync)}${lastSyncSource ? ` • ${lastSyncSource}` : ''}`,
                    `Last synced: ${formatTs(effectiveLastSync)}${lastSyncSource ? ` • ${lastSyncSource}` : ''}`,
                    isAr
                  )
                : t('لم تتم المزامنة التلقائية بعد — اضغط تحديث للجلب الآن', 'Not synced yet — tap Sync Now', isAr)}
            </p>
            {lastSyncError && (
              <p className="text-[11px] font-bold text-amber-200">{lastSyncError}</p>
            )}
          </div>

          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => setShowAuditModal(true)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-white/15 px-3 py-2 text-xs font-bold text-white hover:bg-white/25"
            >
              <History className="h-4 w-4" />
              <span>{t(`سجل التعديلات (${mergedAuditLogs.length})`, `Audit Log (${mergedAuditLogs.length})`, isAr)}</span>
            </button>
            {isAdmin && (
              <button
                type="button"
                disabled={syncBusy}
                onClick={() => onSyncNow()}
                className="inline-flex items-center gap-1.5 rounded-xl bg-teal-400 px-3.5 py-2 text-xs font-black text-slate-900 shadow hover:opacity-95 disabled:opacity-60"
              >
                <RefreshCw className={`h-4 w-4 ${syncBusy ? 'animate-spin' : ''}`} />
                <span>
                  {syncBusy
                    ? t('جاري التحديث...', 'Syncing...', isAr)
                    : t('تحديث من المصادر الرسمية', 'Sync Official Sources', isAr)}
                </span>
              </button>
            )}
          </div>
        </div>

        {/* Summary Chips */}
        <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-4">
          <div className="rounded-2xl bg-white/15 px-3 py-2 text-center">
            <div className="text-lg font-black">{counts.total}</div>
            <div className="text-[11px] opacity-85">{t('إجمالي العطلات', 'Total', isAr)}</div>
          </div>
          <div className="rounded-2xl bg-emerald-500/25 px-3 py-2 text-center">
            <div className="text-lg font-black text-emerald-200">{counts.confirmed}</div>
            <div className="text-[11px] opacity-85">{t('مؤكدة ومعتمدة', 'Confirmed', isAr)}</div>
          </div>
          <div className="rounded-2xl bg-amber-500/25 px-3 py-2 text-center">
            <div className="text-lg font-black text-amber-200">{counts.expected}</div>
            <div className="text-[11px] opacity-85">{t('متوقعة (غير مؤكدة)', 'Expected', isAr)}</div>
          </div>
          <div className="rounded-2xl bg-sky-500/25 px-3 py-2 text-center">
            <div className="text-lg font-black text-sky-200">{counts.shifted}</div>
            <div className="text-[11px] opacity-85">{t('مرحّلة بقرار', 'Shifted', isAr)}</div>
          </div>
        </div>
      </div>

      {/* Auto-sync toggle & policy info */}
      <div className="grid gap-3 md:grid-cols-2">
        <div className="flex items-center justify-between gap-3 rounded-2xl border border-border bg-surface p-3.5 text-xs shadow-sm">
          <div>
            <div className="font-extrabold text-text-main">
              {t('التحديث التلقائي الذكي للعطلات (مصر)', 'Smart Egypt Auto-Update', isAr)}
            </div>
            <div className="text-[11px] text-text-muted">
              {t(
                'فحص تلقائي عند التشغيل وعودة الإنترنت بدون مسح تعديلات المسؤول',
                'Auto-checks on startup & reconnect while preserving manual edits',
                isAr
              )}
            </div>
          </div>
          <input
            type="checkbox"
            disabled={!isAdmin}
            checked={autoSyncEnabled}
            onChange={(e) => onToggleAutoSync(e.target.checked)}
            className="h-4 w-4 accent-primary"
          />
        </div>

        <div className="flex items-start gap-2.5 rounded-2xl border border-teal-200 bg-teal-50/70 p-3.5 text-xs text-teal-900 dark:border-teal-800 dark:bg-teal-950/30 dark:text-teal-200">
          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-teal-600" />
          <div>
            <span className="font-extrabold">
              {t('قاعدة الحماية والربط بالإجازات والمرتبات: ', 'Protection & Leave/Payroll Rule: ', isAr)}
            </span>
            <span>
              {t(
                'العطلات المؤكدة فقط تُستبعد من خصم رصيد السنوي والعارضة وخصم المرضي وتُحتسب كأجر عطلة رسمية؛ بينما المتوقعة تبقى غير مفعلة حتى الاعتماد.',
                'Only CONFIRMED holidays are excluded from leave deductions and sick salary deductions. EXPECTED dates remain informational until confirmed.',
                isAr
              )}
            </span>
          </div>
        </div>
      </div>

      {errorMsg && (
        <div className="flex items-center justify-between rounded-2xl border border-rose-300 bg-rose-50 px-4 py-2.5 text-xs font-bold text-rose-900">
          <span>{errorMsg}</span>
          <button type="button" onClick={() => setErrorMsg(null)} className="underline">OK</button>
        </div>
      )}

      {feedback && (
        <div className="flex items-center justify-between rounded-2xl border border-emerald-300 bg-emerald-50 px-4 py-2.5 text-xs font-bold text-emerald-900">
          <span>{feedback}</span>
          <button type="button" onClick={() => setFeedback(null)} className="underline">OK</button>
        </div>
      )}

      {/* Admin Quick Add Bar + Filters */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap gap-1.5">
          {([
            { k: 'ALL', ar: `الكل (${counts.total})`, en: `All (${counts.total})` },
            { k: 'CONFIRMED', ar: `مؤكدة (${counts.confirmed})`, en: `Confirmed (${counts.confirmed})` },
            { k: 'EXPECTED', ar: `متوقعة (${counts.expected})`, en: `Expected (${counts.expected})` },
            { k: 'SHIFTED', ar: `مرحّلة (${counts.shifted})`, en: `Shifted (${counts.shifted})` },
            { k: 'COMPANY', ar: `خاصة بالشركة (${counts.company})`, en: `Company (${counts.company})` }
          ] as const).map((tab) => (
            <button
              key={tab.k}
              type="button"
              onClick={() => setFilterTab(tab.k)}
              className={`rounded-full border px-3 py-1.5 text-xs font-bold transition ${
                filterTab === tab.k
                  ? 'border-primary bg-primary text-on-primary shadow-sm'
                  : 'border-border bg-surface text-text-main hover:bg-surface-variant'
              }`}
            >
              {isAr ? tab.ar : tab.en}
            </button>
          ))}
        </div>

        {isAdmin && (
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => openAddModal(false)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-primary px-3.5 py-2 text-xs font-black text-on-primary shadow-sm"
            >
              <Plus className="h-4 w-4" />
              <span>{t('إضافة عطلة رسمية', 'Add Official Holiday', isAr)}</span>
            </button>
            <button
              type="button"
              onClick={() => openAddModal(true)}
              className="inline-flex items-center gap-1.5 rounded-xl bg-purple-600 px-3.5 py-2 text-xs font-black text-white shadow-sm"
            >
              <Building2 className="h-4 w-4" />
              <span>{t('عطلة شركة استثنائية', 'Company Holiday', isAr)}</span>
            </button>
          </div>
        )}
      </div>

      {/* Holidays List */}
      {filteredHolidays.length === 0 ? (
        <div className="rounded-3xl border border-border bg-surface p-8 text-center text-xs font-bold text-text-muted">
          {t('لا توجد عطلات مسجلة ضمن هذا التصنيف حالياً.', 'No holidays match this filter yet.', isAr)}
        </div>
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {filteredHolidays.map((h) => {
            const confirmed = isHolidayConfirmed(h);
            const shifted = isHolidayShifted(h);
            const endIso = effectiveEndDate(h);
            const isMulti = endIso !== h.date;
            const dateDisplay = isMulti ? `${h.date} → ${endIso}` : h.date;
            const typeLabel =
              h.isCompanyException || h.holidayType === 'COMPANY_EXCEPTIONAL'
                ? t('عطلة شركة استثنائية', 'Company Exceptional', isAr)
                : shifted
                  ? t('عطلة مرحّلة', 'Shifted', isAr)
                  : h.holidayType === 'RELIGIOUS'
                    ? t('عطلة دينية', 'Religious', isAr)
                    : t('عطلة وطنية رسمية', 'National', isAr);

            return (
              <div
                key={`${holidayUidKey(h)}_${h.date}`}
                className="flex flex-col justify-between gap-3 rounded-3xl border border-border bg-surface p-4 shadow-sm"
              >
                <div className="space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-black text-text-main">
                        {!isAr && h.nameEn ? h.nameEn : h.name}
                      </h3>
                      {isAr && h.nameEn && (
                        <div className="text-[11px] text-text-muted">{h.nameEn}</div>
                      )}
                      <div className="mt-1 inline-flex items-center gap-1.5 text-xs font-extrabold text-teal-600 dark:text-teal-400">
                        <CalendarDays className="h-3.5 w-3.5" />
                        <span>{dateDisplay}</span>
                      </div>
                    </div>

                    <span
                      className={`shrink-0 rounded-full px-2.5 py-1 text-[10px] font-black ${
                        confirmed
                          ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950/50 dark:text-emerald-300'
                          : 'bg-amber-100 text-amber-800 dark:bg-amber-950/50 dark:text-amber-300'
                      }`}
                    >
                      {confirmed ? t('مؤكدة ✓', 'Confirmed ✓', isAr) : t('متوقعة (غير مؤكدة)', 'Expected', isAr)}
                    </span>
                  </div>

                  <div className="flex flex-wrap gap-1.5 text-[10px] font-bold">
                    <span className="rounded-lg bg-surface-variant px-2 py-0.5 text-text-main">
                      {typeLabel}
                    </span>
                    {h.isManuallyModified && (
                      <span className="inline-flex items-center gap-1 rounded-lg bg-indigo-100 px-2 py-0.5 text-indigo-800 dark:bg-indigo-950/50 dark:text-indigo-200">
                        <Lock className="h-2.5 w-2.5" />
                        {t('تعديل مسؤول محمي', 'Admin Protected', isAr)}
                      </span>
                    )}
                    {h.originalDate && h.originalDate !== h.date && (
                      <span className="rounded-lg bg-sky-100 px-2 py-0.5 text-sky-800 dark:bg-sky-950/50 dark:text-sky-200">
                        {t(`الموعد الأصلي: ${h.originalDate}`, `Original: ${h.originalDate}`, isAr)}
                      </span>
                    )}
                  </div>

                  <div className="space-y-0.5 text-[11px] text-text-muted">
                    {h.sourceName && (
                      <div className="flex items-center gap-1.5">
                        <span>{t('المصدر:', 'Source:', isAr)} {h.sourceName}</span>
                        {h.sourceUrl && (
                          <a
                            href={h.sourceUrl}
                            target="_blank"
                            rel="noreferrer"
                            className="inline-flex items-center text-secondary hover:underline"
                          >
                            <ExternalLink className="h-3 w-3" />
                          </a>
                        )}
                      </div>
                    )}
                    {(h.lastUpdatedByName || h.lastUpdatedAt) && (
                      <div className="flex items-center gap-1">
                        <Clock className="h-3 w-3" />
                        <span>
                          {h.lastUpdatedByName ? `${h.lastUpdatedByName} • ` : ''}
                          {formatTs(h.lastUpdatedAt)}
                        </span>
                      </div>
                    )}
                    {h.notes && <div className="font-semibold text-text-main">{h.notes}</div>}
                  </div>
                </div>

                {isAdmin && (
                  <div className="flex flex-wrap gap-1.5 border-t border-border pt-2.5 text-[11px] font-bold">
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => handleToggleConfirm(h)}
                      className={`inline-flex flex-1 items-center justify-center gap-1 rounded-xl px-2.5 py-1.5 ${
                        confirmed
                          ? 'bg-amber-50 text-amber-800 hover:bg-amber-100'
                          : 'bg-emerald-600 text-white hover:opacity-95'
                      }`}
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      <span>
                        {confirmed
                          ? t('إلغاء التأكيد', 'Unconfirm', isAr)
                          : t('تأكيد العطلة', 'Confirm', isAr)}
                      </span>
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => {
                        setShiftTarget(h);
                        setShiftNewStart(h.date);
                        setShiftNewEnd(effectiveEndDate(h));
                        setShiftNotes(h.notes || '');
                      }}
                      className="inline-flex items-center gap-1 rounded-xl border border-border bg-surface-variant px-2.5 py-1.5 text-text-main"
                    >
                      <ArrowRightLeft className="h-3.5 w-3.5 text-sky-600" />
                      <span>{t('ترحيل', 'Shift', isAr)}</span>
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => openEditModal(h)}
                      className="inline-flex items-center gap-1 rounded-xl border border-border bg-surface-variant px-2.5 py-1.5 text-text-main"
                    >
                      <Edit3 className="h-3.5 w-3.5 text-secondary" />
                      <span>{t('تعديل', 'Edit', isAr)}</span>
                    </button>
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => setDeleteTarget(h)}
                      className="rounded-xl bg-rose-50 px-2.5 py-1.5 text-rose-600 hover:bg-rose-100"
                      aria-label={t('حذف', 'Delete', isAr)}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Add / Edit Holiday Modal */}
      <Modal
        open={showAddEditModal}
        onClose={() => setShowAddEditModal(false)}
        title={
          editingHoliday
            ? t('تعديل العطلة الرسمية', 'Edit Official Holiday', isAr)
            : formCompanyExc
              ? t('إضافة عطلة شركة استثنائية', 'Add Company Exceptional Holiday', isAr)
              : t('إضافة عطلة رسمية جديدة', 'Add Official Holiday', isAr)
        }
      >
        <form onSubmit={handleSaveModal} className="space-y-3 text-xs">
          <div>
            <label className="mb-1 block font-bold text-text-muted">{t('اسم العطلة (بالعربية)', 'Holiday Name (Arabic)', isAr)}</label>
            <input
              type="text"
              required
              value={formName}
              onChange={(e) => setFormName(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold"
            />
          </div>
          <div>
            <label className="mb-1 block font-bold text-text-muted">{t('الاسم بالإنجليزية (اختياري)', 'English Name (Optional)', isAr)}</label>
            <input
              type="text"
              value={formNameEn}
              onChange={(e) => setFormNameEn(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm"
            />
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block font-bold text-text-muted">{t('تاريخ البداية', 'Start Date', isAr)}</label>
              <input
                type="date"
                required
                value={formDate}
                onChange={(e) => {
                  const v = e.target.value;
                  setFormDate(v);
                  if (formEndDate < v) setFormEndDate(v);
                }}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 font-bold"
              />
            </div>
            <div>
              <label className="mb-1 block font-bold text-text-muted">{t('تاريخ النهاية', 'End Date', isAr)}</label>
              <input
                type="date"
                min={formDate}
                value={formEndDate}
                onChange={(e) => setFormEndDate(e.target.value)}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 font-bold"
              />
            </div>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block font-bold text-text-muted">{t('نوع العطلة', 'Holiday Type', isAr)}</label>
              <select
                value={formType}
                onChange={(e) => {
                  const next = e.target.value as HolidayType;
                  setFormType(next);
                  if (next === 'COMPANY_EXCEPTIONAL') setFormCompanyExc(true);
                }}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 font-bold"
              >
                <option value="NATIONAL">{t('وطنية رسمية', 'National', isAr)}</option>
                <option value="RELIGIOUS">{t('دينية / هجرية', 'Religious', isAr)}</option>
                <option value="SHIFTED">{t('مرحّلة بقرار', 'Shifted', isAr)}</option>
                <option value="COMPANY_EXCEPTIONAL">{t('استثنائية للشركة', 'Company Exceptional', isAr)}</option>
              </select>
            </div>
            <div>
              <label className="mb-1 block font-bold text-text-muted">{t('حالة التأكيد', 'Status', isAr)}</label>
              <select
                value={formStatus}
                onChange={(e) => setFormStatus(e.target.value as HolidayStatus)}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 font-bold"
              >
                <option value="CONFIRMED">{t('مؤكدة ✓', 'Confirmed', isAr)}</option>
                <option value="EXPECTED">{t('متوقعة (غير مؤكدة)', 'Expected (Unconfirmed)', isAr)}</option>
              </select>
            </div>
          </div>
          <label className="flex items-center gap-2 rounded-xl border border-border bg-bg p-2.5 font-bold">
            <input
              type="checkbox"
              checked={formCompanyExc}
              onChange={(e) => setFormCompanyExc(e.target.checked)}
            />
            <span>{t('عطلة استثنائية خاصة بالشركة', 'Mark as Company Exceptional Holiday', isAr)}</span>
          </label>
          <div>
            <label className="mb-1 block font-bold text-text-muted">{t('مصدر الإعلان', 'Announcement Source', isAr)}</label>
            <input
              type="text"
              value={formSource}
              onChange={(e) => setFormSource(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2"
            />
          </div>
          <div>
            <label className="mb-1 block font-bold text-text-muted">{t('ملاحظات (اختياري)', 'Notes (Optional)', isAr)}</label>
            <textarea
              rows={2}
              value={formNotes}
              onChange={(e) => setFormNotes(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2"
            />
          </div>
          <button
            type="submit"
            disabled={busy}
            className="w-full rounded-xl bg-primary py-3 text-sm font-black text-on-primary disabled:opacity-60"
          >
            {busy ? t('جاري الحفظ...', 'Saving...', isAr) : t('حفظ العطلة الرسمية', 'Save Holiday', isAr)}
          </button>
        </form>
      </Modal>

      {/* Shift / Postpone Holiday Modal */}
      <Modal
        open={Boolean(shiftTarget)}
        onClose={() => setShiftTarget(null)}
        title={t(`ترحيل موعد العطلة: ${shiftTarget?.name || ''}`, `Shift Holiday Date: ${shiftTarget?.name || ''}`, isAr)}
      >
        {shiftTarget && (
          <form onSubmit={handleConfirmShift} className="space-y-3 text-xs">
            <div className="rounded-xl bg-sky-50 p-3 font-bold text-sky-900 dark:bg-sky-950/40 dark:text-sky-200">
              {t(`الموعد الحالي/الأصلي: ${shiftTarget.originalDate || shiftTarget.date}`, `Original Date: ${shiftTarget.originalDate || shiftTarget.date}`, isAr)}
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="mb-1 block font-bold text-text-muted">{t('تاريخ البداية الجديد', 'New Start Date', isAr)}</label>
                <input
                  type="date"
                  required
                  value={shiftNewStart}
                  onChange={(e) => {
                    const v = e.target.value;
                    setShiftNewStart(v);
                    if (shiftNewEnd < v) setShiftNewEnd(v);
                  }}
                  className="w-full rounded-xl border border-border bg-bg px-3 py-2 font-bold"
                />
              </div>
              <div>
                <label className="mb-1 block font-bold text-text-muted">{t('تاريخ النهاية الجديد', 'New End Date', isAr)}</label>
                <input
                  type="date"
                  min={shiftNewStart}
                  value={shiftNewEnd}
                  onChange={(e) => setShiftNewEnd(e.target.value)}
                  className="w-full rounded-xl border border-border bg-bg px-3 py-2 font-bold"
                />
              </div>
            </div>
            <input
              type="text"
              value={shiftNotes}
              onChange={(e) => setShiftNotes(e.target.value)}
              placeholder={t('رقم قرار مجلس الوزراء / ملاحظات الترحيل', 'Cabinet decree note', isAr)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2"
            />
            <button
              type="submit"
              disabled={busy}
              className="w-full rounded-xl bg-sky-600 py-3 text-sm font-black text-white disabled:opacity-60"
            >
              {t('اعتماد الترحيل والتأكيد', 'Confirm Shift', isAr)}
            </button>
          </form>
        )}
      </Modal>

      {/* Delete Confirmation Modal */}
      <Modal
        open={Boolean(deleteTarget)}
        onClose={() => setDeleteTarget(null)}
        title={t('حذف العطلة الرسمية', 'Delete Official Holiday', isAr)}
      >
        {deleteTarget && (
          <div className="space-y-4 text-xs">
            <p className="font-bold text-text-main">
              {t(
                `هل تريد حذف (${deleteTarget.name}) بتاريخ ${deleteTarget.date}؟ سيتم حفظ الحذف حتى لا تعود تلقائياً عند المزامنة.`,
                `Delete ${deleteTarget.name} (${deleteTarget.date})? Auto-sync will remember this removal.`,
                isAr
              )}
            </p>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={busy}
                onClick={handleConfirmDelete}
                className="flex-1 rounded-xl bg-rose-600 py-2.5 font-black text-white"
              >
                {t('نعم، حذف نهائي', 'Delete', isAr)}
              </button>
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                className="rounded-xl border border-border px-4 py-2.5 font-bold"
              >
                {t('إلغاء', 'Cancel', isAr)}
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Retroactive Recalculation Prompt Modal */}
      <Modal
        open={Boolean(retroPrompt)}
        onClose={() => setRetroPrompt(null)}
        title={t('إجازات متداخلة مع العطلة المعتمدة', 'Overlapping Leaves Detected', isAr)}
      >
        {retroPrompt && (
          <div className="space-y-4 text-xs">
            <p className="font-bold leading-relaxed text-text-main">
              {t(
                `توجد ${retroPrompt.affectedLeaves.length} إجازة معتمدة في السنة الحالية (${retroPrompt.affectedYear}) تتقاطع مع عطلة (${retroPrompt.holiday.name}). هل تريد إعادة احتساب أيام الخصم الفعلية لهذه الإجازات الآن؟ لن تتأثر سجلات السنوات السابقة أبداً.`,
                `Found ${retroPrompt.affectedLeaves.length} approved leave(s) in ${retroPrompt.affectedYear} overlapping with (${retroPrompt.holiday.name}). Recalculate deducted working days for these current-year records now? Prior years remain locked.`,
                isAr
              )}
            </p>
            <div className="flex gap-2">
              <button
                type="button"
                disabled={busy}
                onClick={handleApplyRetroactive}
                className="flex-1 rounded-xl bg-emerald-600 py-2.5 font-black text-white"
              >
                {t('نعم، إعادة الاحتساب الآن', 'Yes, Recalculate', isAr)}
              </button>
              <button
                type="button"
                onClick={() => setRetroPrompt(null)}
                className="rounded-xl border border-border px-4 py-2.5 font-bold"
              >
                {t('إبقاء السجلات كما هي', 'Keep Existing', isAr)}
              </button>
            </div>
          </div>
        )}
      </Modal>

      {/* Audit Log Modal */}
      <Modal
        open={showAuditModal}
        onClose={() => setShowAuditModal(false)}
        title={t('سجل تعديلات العطلات الرسمية', 'Official Holidays Audit Log', isAr)}
        maxWidth="max-w-2xl"
      >
        {mergedAuditLogs.length === 0 ? (
          <p className="text-xs text-text-muted">
            {t('لا توجد عمليات مسجلة في السجل بعد.', 'No audit entries recorded yet.', isAr)}
          </p>
        ) : (
          <div className="space-y-2 text-xs">
            {mergedAuditLogs.map((log) => (
              <div key={log.id} className="rounded-2xl border border-border bg-bg p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-black text-text-main">
                    {log.holidayName} ({log.holidayDate})
                  </span>
                  <span className="rounded-lg bg-surface-variant px-2 py-0.5 text-[10px] font-extrabold text-primary">
                    {log.action}
                  </span>
                </div>
                {log.details && <div className="mt-1 text-text-main">{log.details}</div>}
                <div className="mt-1 flex items-center justify-between text-[10px] text-text-muted">
                  <span>{t('بواسطة:', 'By:', isAr)} {log.adminName}</span>
                  <span>{formatTs(log.timestamp)}</span>
                </div>
              </div>
            ))}
          </div>
        )}
      </Modal>
    </div>
  );
}
