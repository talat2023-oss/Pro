import type {
  CloudCompanyPolicy,
  CloudDayComment,
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  CloudLeaveAdjustment,
  CloudLeaveBalance,
  CloudLeaveRequest,
  CloudSymbolItem,
  MonthlySalarySnapshot,
  RoleType,
  SalaryItem,
  SalaryProfile
} from '../types/models';
import { normalizeEmployeeCode } from './crypto';
import { expandDateRange, resolveAttendanceStatusForLeaveType } from './leaves';
import { DEFAULT_SYMBOLS, ensureDefaultSymbols } from './payroll';

export const LS_NOTIF_KEY = 'attpro_notifications_v1';
const MAX_NOTIFICATIONS = 60;
const RECENT_WINDOW_MS = 24 * 60 * 60 * 1000;

export type WebNotificationCategory =
  | 'LEAVE'
  | 'COMMENT'
  | 'ATTENDANCE'
  | 'SALARY'
  | 'POLICY'
  | 'BALANCE'
  | 'PROFILE';

export type WebNotificationTargetTab =
  | 'leaves'
  | 'calendar'
  | 'dashboard'
  | 'salary_settings'
  | 'salary_history';

export interface WebNotificationItem {
  id: string;
  titleAr: string;
  titleEn: string;
  bodyAr: string;
  bodyEn: string;
  category: WebNotificationCategory;
  targetTab: WebNotificationTargetTab;
  targetEmployeeCode?: string;
  targetDate?: string;
  createdAtMs: number;
  isRead: boolean;
  forRole: RoleType;
}

export interface WebNotificationFeedState {
  scopeKey: string;
  baselineInitialized: boolean;
  seenSignatures: Record<string, string>;
  notifications: WebNotificationItem[];
}

export interface WebNotificationDiffOutcome {
  nextState: WebNotificationFeedState;
  newlyTriggered: WebNotificationItem[];
  autoResolvedIds: Set<string>;
}

function simpleHash(input: string): string {
  let h = 2166136261;
  for (let i = 0; i < input.length; i++) {
    h ^= input.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return (h >>> 0).toString(36);
}

export function extractTimestampMs(ts: unknown): number {
  if (!ts) return 0;
  if (typeof ts === 'number' && Number.isFinite(ts)) return ts;
  if (typeof ts === 'object') {
    const o = ts as { toMillis?: () => number; toDate?: () => Date; seconds?: number };
    if (typeof o.toMillis === 'function') {
      try {
        return o.toMillis();
      } catch {
        return 0;
      }
    }
    if (typeof o.toDate === 'function') {
      try {
        return o.toDate().getTime();
      } catch {
        return 0;
      }
    }
    if (typeof o.seconds === 'number') return o.seconds * 1000;
  }
  return 0;
}

export function createEmptyNotificationState(scopeKey = ''): WebNotificationFeedState {
  return {
    scopeKey,
    baselineInitialized: false,
    seenSignatures: {},
    notifications: []
  };
}

export function loadNotificationState(): WebNotificationFeedState {
  try {
    const raw = localStorage.getItem(LS_NOTIF_KEY);
    if (!raw) return createEmptyNotificationState();
    const parsed = JSON.parse(raw) as Partial<WebNotificationFeedState>;
    const list = Array.isArray(parsed.notifications) ? parsed.notifications : [];
    return {
      scopeKey: typeof parsed.scopeKey === 'string' ? parsed.scopeKey : '',
      baselineInitialized: Boolean(parsed.baselineInitialized),
      seenSignatures:
        parsed.seenSignatures && typeof parsed.seenSignatures === 'object'
          ? { ...parsed.seenSignatures }
          : {},
      notifications: list
        .filter((item): item is WebNotificationItem => Boolean(item && typeof item.id === 'string'))
        .sort((a, b) => b.createdAtMs - a.createdAtMs)
        .slice(0, MAX_NOTIFICATIONS)
    };
  } catch {
    return createEmptyNotificationState();
  }
}

export function saveNotificationState(state: WebNotificationFeedState): void {
  try {
    const trimmed: WebNotificationFeedState = {
      scopeKey: state.scopeKey,
      baselineInitialized: state.baselineInitialized,
      seenSignatures: state.seenSignatures,
      notifications: [...state.notifications]
        .sort((a, b) => b.createdAtMs - a.createdAtMs)
        .slice(0, MAX_NOTIFICATIONS)
    };
    localStorage.setItem(LS_NOTIF_KEY, JSON.stringify(trimmed));
  } catch {
    // Ignore storage quota errors
  }
}

export function evaluateWebAdminNotifications(params: {
  previousState: WebNotificationFeedState;
  scopeKey: string;
  leaveRequests: CloudLeaveRequest[];
  comments: CloudDayComment[];
  nowMs?: number;
}): WebNotificationDiffOutcome {
  const nowMs = params.nowMs ?? Date.now();
  const base =
    params.previousState.scopeKey === params.scopeKey
      ? params.previousState
      : createEmptyNotificationState(params.scopeKey);

  const nextSignatures: Record<string, string> = { ...base.seenSignatures };
  const notifById = new Map<string, WebNotificationItem>(
    base.notifications.map((n) => [n.id, n])
  );
  const newlyTriggered: WebNotificationItem[] = [];
  const autoResolvedIds = new Set<string>();

  const pendingLeaves = params.leaveRequests.filter((r) => r.status === 'PENDING');
  const activePendingLeaveIds = new Set(pendingLeaves.map((r) => `admin_leave_${r.id}`));

  for (const [id, existing] of notifById.entries()) {
    if (existing.category === 'LEAVE' && id.startsWith('admin_leave_') && !existing.isRead) {
      if (!activePendingLeaveIds.has(id)) {
        notifById.set(id, { ...existing, isRead: true });
        autoResolvedIds.add(id);
      }
    }
  }

  for (const req of pendingLeaves) {
    const key = `admin_leave_${req.id}`;
    const endDate = req.endDate || req.startDate;
    const days =
      req.daysCount && req.daysCount > 0
        ? req.daysCount
        : Math.max(1, expandDateRange(req.startDate, endDate).length);
    const updatedMs = Math.max(
      extractTimestampMs(req.updatedAt),
      extractTimestampMs(req.createdAt)
    );
    const sig = `PENDING|${req.employeeCode}|${req.startDate}|${endDate}|${simpleHash(req.reason || '')}|${updatedMs}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const empLabel = req.employeeName?.trim() || req.employeeCode;
      const dateText =
        !endDate || endDate === req.startDate ? req.startDate : `${req.startDate} → ${endDate}`;
      const reasonSuffixAr = req.reason?.trim() ? `\nملاحظات: ${req.reason.trim()}` : '';
      const reasonSuffixEn = req.reason?.trim() ? `\nNotes: ${req.reason.trim()}` : '';
      const item: WebNotificationItem = {
        id: key,
        titleAr: `طلب إجازة جديد من ${empLabel}`,
        titleEn: `New Leave Request from ${empLabel}`,
        bodyAr: `الفترة: ${dateText} (${days} يوم) • كود: ${req.employeeCode}${reasonSuffixAr}`,
        bodyEn: `Period: ${dateText} (${days} d) • Code: ${req.employeeCode}${reasonSuffixEn}`,
        category: 'LEAVE',
        targetTab: 'leaves',
        targetEmployeeCode: req.employeeCode,
        targetDate: req.startDate,
        createdAtMs: updatedMs > 0 ? updatedMs : nowMs,
        isRead: false,
        forRole: 'ADMIN'
      };
      notifById.set(key, item);
      newlyTriggered.push(item);
    }
  }

  const pendingComments = params.comments.filter((c) => c.status === 'PENDING');
  const activePendingCommentIds = new Set(pendingComments.map((c) => `admin_comment_${c.id}`));

  for (const [id, existing] of notifById.entries()) {
    if (existing.category === 'COMMENT' && id.startsWith('admin_comment_') && !existing.isRead) {
      if (!activePendingCommentIds.has(id)) {
        notifById.set(id, { ...existing, isRead: true });
        autoResolvedIds.add(id);
      }
    }
  }

  for (const c of pendingComments) {
    const key = `admin_comment_${c.id}`;
    const updatedMs = Math.max(
      extractTimestampMs(c.updatedAt),
      extractTimestampMs(c.createdAt)
    );
    const sig = `PENDING|${c.employeeCode}|${c.date}|${simpleHash(c.commentText || '')}|${updatedMs}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const empLabel = c.employeeName?.trim() || c.employeeCode;
      const item: WebNotificationItem = {
        id: key,
        titleAr: `استفسار جديد من ${empLabel} (${c.date})`,
        titleEn: `New Day Inquiry from ${empLabel} (${c.date})`,
        bodyAr: c.commentText || '',
        bodyEn: c.commentText || '',
        category: 'COMMENT',
        targetTab: 'calendar',
        targetEmployeeCode: c.employeeCode,
        targetDate: c.date,
        createdAtMs: updatedMs > 0 ? updatedMs : nowMs,
        isRead: false,
        forRole: 'ADMIN'
      };
      notifById.set(key, item);
      newlyTriggered.push(item);
    }
  }

  const sortedNotifs = Array.from(notifById.values())
    .sort((a, b) => b.createdAtMs - a.createdAtMs)
    .slice(0, MAX_NOTIFICATIONS);

  return {
    nextState: {
      scopeKey: params.scopeKey,
      baselineInitialized: true,
      seenSignatures: nextSignatures,
      notifications: sortedNotifs
    },
    newlyTriggered: newlyTriggered.sort((a, b) => a.createdAtMs - b.createdAtMs),
    autoResolvedIds
  };
}

export function evaluateWebEmployeeNotifications(params: {
  previousState: WebNotificationFeedState;
  scopeKey: string;
  currentUid: string;
  symbols?: CloudSymbolItem[];
  account: CloudEmployeeAccount | null;
  months: CloudEmployeeMonth[];
  policy: CloudCompanyPolicy | null;
  leaveRequests: CloudLeaveRequest[];
  leaveBalances: CloudLeaveBalance[];
  leaveAdjustments: CloudLeaveAdjustment[];
  comments: CloudDayComment[];
  salaryProfiles: SalaryProfile[];
  salaryItems: SalaryItem[];
  salarySnapshots: MonthlySalarySnapshot[];
  nowMs?: number;
}): WebNotificationDiffOutcome {
  const nowMs = params.nowMs ?? Date.now();
  const sameScope = params.previousState.scopeKey === params.scopeKey;
  const isBaselineReady = sameScope && params.previousState.baselineInitialized;
  const base = sameScope
    ? params.previousState
    : createEmptyNotificationState(params.scopeKey);

  const nextSignatures: Record<string, string> = { ...base.seenSignatures };
  const notifById = new Map<string, WebNotificationItem>(
    base.notifications.map((n) => [n.id, n])
  );
  const newlyTriggered: WebNotificationItem[] = [];
  const coveredLeaveDates = new Set<string>();
  const activeSymbols = ensureDefaultSymbols(params.symbols?.length ? params.symbols : DEFAULT_SYMBOLS);

  const recordEvent = (item: WebNotificationItem, isRecentOnColdStart: boolean) => {
    if (isBaselineReady || isRecentOnColdStart) {
      notifById.set(item.id, item);
      newlyTriggered.push(item);
    }
  };

  // 1. Leave decisions, edits, or direct leaves by Admin
  for (const req of params.leaveRequests) {
    if (req.status === 'PENDING' && req.createdByRole !== 'ADMIN') continue;
    const key = `emp_leave_${req.id}`;
    const reviewedAtMs = req.reviewedAtMs || 0;
    const lastEditedAtMs = req.lastEditedAtMs || 0;
    const sig = `${req.status}|${req.leaveType}|${req.startDate}|${req.endDate || req.startDate}|${req.adminReply || ''}|${reviewedAtMs}|${lastEditedAtMs}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const resolvedSym =
        resolveAttendanceStatusForLeaveType(req.leaveType, activeSymbols) ||
        (req.leaveType === 'OTHER' ? 'أخرى' : '');
      const symText = resolvedSym ? ` (${resolvedSym})` : '';
      const endDate = req.endDate || req.startDate;
      const dateText =
        !endDate || endDate === req.startDate ? req.startDate : `${req.startDate} → ${endDate}`;

      let titleAr = 'تحديث على طلب الإجازة';
      let titleEn = 'Leave Request Updated';
      if (req.status === 'APPROVED' && lastEditedAtMs > 0) {
        titleAr = `تعديل إجازتك المعتمدة${symText}`;
        titleEn = `Approved Leave Updated${symText}`;
      } else if (req.status === 'APPROVED' && req.createdByRole === 'ADMIN') {
        titleAr = `تم تسجيل إجازة معتمدة لك${symText}`;
        titleEn = `Direct Leave Recorded${symText}`;
      } else if (req.status === 'APPROVED') {
        titleAr = `تمت الموافقة على إجازتك${symText}`;
        titleEn = `Leave Request Approved${symText}`;
      } else if (req.status === 'REJECTED') {
        titleAr = 'تم رفض طلب الإجازة';
        titleEn = 'Leave Request Rejected';
      } else if (req.status === 'CANCELLED') {
        titleAr = 'تم إلغاء الإجازة واسترجاع الرصيد';
        titleEn = 'Leave Cancelled & Restored';
      }

      const partsAr = [`الفترة: ${dateText}`];
      const partsEn = [`Period: ${dateText}`];
      if (req.adminReply?.trim()) {
        partsAr.push(`رد الإدارة: ${req.adminReply.trim()}`);
        partsEn.push(`Admin Reply: ${req.adminReply.trim()}`);
      }
      if (req.reviewedByName?.trim()) {
        partsAr.push(`بواسطة: ${req.reviewedByName.trim()}`);
        partsEn.push(`By: ${req.reviewedByName.trim()}`);
      }

      const eventTs = Math.max(
        lastEditedAtMs,
        reviewedAtMs,
        extractTimestampMs(req.updatedAt)
      );
      const isRecent = eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS;
      if (req.status === 'APPROVED') {
        for (const d of expandDateRange(req.startDate, endDate)) {
          coveredLeaveDates.add(d);
        }
      }

      recordEvent(
        {
          id: `${key}_${req.status}_${reviewedAtMs}_${lastEditedAtMs}`,
          titleAr,
          titleEn,
          bodyAr: partsAr.join(' • '),
          bodyEn: partsEn.join(' • '),
          category: 'LEAVE',
          targetTab: 'leaves',
          targetEmployeeCode: req.employeeCode,
          targetDate: req.startDate,
          createdAtMs: eventTs > 0 ? eventTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent
      );
    }
  }

  // 2. Admin replies to employee day comments
  for (const c of params.comments) {
    if (!c.adminReply?.trim() && c.status === 'PENDING') continue;
    const key = `emp_comment_${c.id}`;
    const sig = `${c.status}|${c.adminReply || ''}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const eventTs = extractTimestampMs(c.updatedAt);
      const isRecent = eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS;
      recordEvent(
        {
          id: `${key}_${c.status}_${simpleHash(c.adminReply || '')}`,
          titleAr: `رد الإدارة على تعليق يوم ${c.date}`,
          titleEn: `Admin Reply on ${c.date}`,
          bodyAr: c.adminReply?.trim() || 'تمت مراجعة استفسارك بنجاح',
          bodyEn: c.adminReply?.trim() || 'Your day inquiry was reviewed',
          category: 'COMMENT',
          targetTab: 'calendar',
          targetEmployeeCode: c.employeeCode,
          targetDate: c.date,
          createdAtMs: eventTs > 0 ? eventTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent
      );
    }
  }

  // 3. Leave Balances & Adjustments updated by Admin
  for (const bal of params.leaveBalances) {
    const key = `emp_bal_${bal.year}`;
    const sig = `${bal.annualQuota}|${bal.casualQuota}|${bal.updatedByName || ''}|${bal.updatedAtMs || 0}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const eventTs = Math.max(bal.updatedAtMs || 0, extractTimestampMs(bal.updatedAt));
      const isRecent = eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS;
      recordEvent(
        {
          id: `${key}_${simpleHash(sig)}`,
          titleAr: `تحديث رصيد إجازات ${bal.year}`,
          titleEn: `${bal.year} Leave Quota Updated`,
          bodyAr: `الرصيد السنوي: ${bal.annualQuota} يوم • العارض: ${bal.casualQuota} يوم`,
          bodyEn: `Annual: ${bal.annualQuota} d • Casual: ${bal.casualQuota} d`,
          category: 'BALANCE',
          targetTab: 'leaves',
          targetEmployeeCode: bal.employeeCode,
          createdAtMs: eventTs > 0 ? eventTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent
      );
    }
  }

  for (const adj of params.leaveAdjustments) {
    const key = `emp_adj_${adj.id}`;
    const sig = `${adj.leaveType}|${adj.deltaDays}|${adj.reason}|${adj.adjustmentDate}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const eventTs = Math.max(
        adj.clientCreatedAt || 0,
        extractTimestampMs(adj.updatedAt),
        extractTimestampMs(adj.createdAt)
      );
      const isRecent = eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS;
      const typeAr = adj.leaveType === 'C' ? 'العارض' : 'السنوي';
      const typeEn = adj.leaveType === 'C' ? 'Casual' : 'Annual';
      const signPrefix = adj.deltaDays > 0 ? '+' : '';
      recordEvent(
        {
          id: key,
          titleAr: `تسوية يدوية لرصيد ${typeAr}`,
          titleEn: `${typeEn} Balance Adjustment`,
          bodyAr: `${signPrefix}${adj.deltaDays} يوم (${adj.reason}) • ${adj.adjustmentDate}`,
          bodyEn: `${signPrefix}${adj.deltaDays} d (${adj.reason}) • ${adj.adjustmentDate}`,
          category: 'BALANCE',
          targetTab: 'leaves',
          targetEmployeeCode: adj.employeeCode,
          createdAtMs: eventTs > 0 ? eventTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent
      );
    }
  }

  // 4. Attendance month updates by Admin
  for (const monthBundle of params.months) {
    const dateDigestMap: Record<string, string> = {};
    const sortedRecs = [...monthBundle.records].sort((a, b) => a.date.localeCompare(b.date));
    for (const rec of sortedRecs) {
      dateDigestMap[rec.date] = `${rec.status}|${rec.overtimeHours}|${rec.hasNightShift}|${rec.overnightWork}|${rec.saturdayWork}|${rec.fridayWork}|${rec.officialHolidayWork}|${rec.delayMinutes}|${rec.note}`;
    }
    const wholeSig = simpleHash(
      Object.entries(dateDigestMap)
        .map(([k, v]) => `${k}=${v}`)
        .join(';')
    );
    const monthKey = `emp_month_${monthBundle.month}`;
    const prevDatesSigKey = `emp_month_dates_${monthBundle.month}`;

    if (nextSignatures[monthKey] !== wholeSig) {
      let prevDateMap: Record<string, string> = {};
      try {
        if (nextSignatures[prevDatesSigKey]) {
          prevDateMap = JSON.parse(nextSignatures[prevDatesSigKey]) as Record<string, string>;
        }
      } catch {
        prevDateMap = {};
      }
      nextSignatures[monthKey] = wholeSig;
      nextSignatures[prevDatesSigKey] = JSON.stringify(dateDigestMap);

      const changedDates: string[] = [];
      for (const [d, v] of Object.entries(dateDigestMap)) {
        if (prevDateMap[d] !== v) changedDates.push(d);
      }
      for (const oldD of Object.keys(prevDateMap)) {
        if (!(oldD in dateDigestMap)) changedDates.push(oldD);
      }

      const nonLeaveChangedDates = changedDates.filter((d) => !coveredLeaveDates.has(d));
      const eventTs = extractTimestampMs(monthBundle.updatedAt);

      if (isBaselineReady && nonLeaveChangedDates.length > 0) {
        const sortedChanged = [...nonLeaveChangedDates].sort();
        const sampleDates = sortedChanged.slice(0, 3).join('، ');
        const extraSuffix = sortedChanged.length > 3 ? ` (+${sortedChanged.length - 3})` : '';
        recordEvent(
          {
            id: `${monthKey}_${wholeSig}`,
            titleAr: `تحديث سجل الحضور (${monthBundle.month})`,
            titleEn: `Attendance Updated (${monthBundle.month})`,
            bodyAr: `تم تعديل أيام: ${sampleDates}${extraSuffix} بواسطة الإدارة`,
            bodyEn: `Updated days: ${sampleDates}${extraSuffix} by Admin`,
            category: 'ATTENDANCE',
            targetTab: 'calendar',
            targetEmployeeCode: monthBundle.employeeCode,
            targetDate: sortedChanged[0] || `${monthBundle.month}-01`,
            createdAtMs: eventTs > 0 ? eventTs : nowMs,
            isRead: false,
            forRole: 'EMPLOYEE'
          },
          false
        );
      } else if (!isBaselineReady) {
        const isRecent =
          eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS && monthBundle.records.length > 0;
        if (isRecent && nonLeaveChangedDates.length > 0) {
          const sortedChanged = [...nonLeaveChangedDates].sort();
          const sampleDates = sortedChanged.slice(0, 3).join('، ');
          recordEvent(
            {
              id: `${monthKey}_${wholeSig}`,
              titleAr: `تحديث سجل الحضور (${monthBundle.month})`,
              titleEn: `Attendance Updated (${monthBundle.month})`,
              bodyAr: `تحديثات حضور شهر ${monthBundle.month} (${sampleDates})`,
              bodyEn: `Attendance updates for ${monthBundle.month} (${sampleDates})`,
              category: 'ATTENDANCE',
              targetTab: 'calendar',
              targetEmployeeCode: monthBundle.employeeCode,
              targetDate: `${monthBundle.month}-01`,
              createdAtMs: eventTs,
              isRead: false,
              forRole: 'EMPLOYEE'
            },
            true
          );
        }
      }
    }
  }

  // 5. Salary Profile, Custom Items & Monthly Snapshots updated by Admin
  const empCodeNorm = params.account ? normalizeEmployeeCode(params.account.employeeCode) : '';
  const salaryProfile =
    params.salaryProfiles.find((p) => normalizeEmployeeCode(p.employeeCode) === empCodeNorm) ||
    params.salaryProfiles[0] ||
    null;

  if (
    salaryProfile &&
    (!salaryProfile.updatedByUid || salaryProfile.updatedByUid !== params.currentUid)
  ) {
    const key = 'emp_sal_prof';
    const sig = `${salaryProfile.basicSalary}|${salaryProfile.socialInsurance}|${salaryProfile.fixedAllowances}|${salaryProfile.workAllowance}|${salaryProfile.mealAllowance}|${salaryProfile.specialAllowance}|${salaryProfile.attendanceBonus}|${salaryProfile.otherFixedEarnings}|${salaryProfile.otherDeductions}|${salaryProfile.monthlyWorkingHours}|${salaryProfile.settingsLocked}|${salaryProfile.clientUpdatedAt}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const eventTs =
        extractTimestampMs(salaryProfile.updatedAt) || salaryProfile.clientUpdatedAt || 0;
      const isRecent = eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS;
      recordEvent(
        {
          id: `${key}_${simpleHash(sig)}`,
          titleAr: 'تحديث بيانات وإعدادات الراتب',
          titleEn: 'Salary Settings Updated',
          bodyAr: `الأساسي: ${Math.trunc(salaryProfile.basicSalary)} ج.م${salaryProfile.settingsLocked ? ' • الإعدادات مقفلة من الإدارة' : ''}`,
          bodyEn: `Basic: ${Math.trunc(salaryProfile.basicSalary)} EGP${salaryProfile.settingsLocked ? ' • Locked by Admin' : ''}`,
          category: 'SALARY',
          targetTab: 'salary_settings',
          targetEmployeeCode: salaryProfile.employeeCode,
          createdAtMs: eventTs > 0 ? eventTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent
      );
    }
  }

  const adminSalaryItems = params.salaryItems.filter(
    (it) => !it.updatedByUid || it.updatedByUid !== params.currentUid
  );
  if (adminSalaryItems.length > 0 || 'emp_sal_items' in nextSignatures) {
    const sig = simpleHash(
      [...adminSalaryItems]
        .sort((a, b) => a.id.localeCompare(b.id))
        .map((it) => `${it.id}|${it.name}|${it.amount}|${it.category}|${it.enabled}|${it.monthScope}`)
        .join(';')
    );
    if (nextSignatures.emp_sal_items !== sig) {
      nextSignatures.emp_sal_items = sig;
      const maxTs = adminSalaryItems.reduce(
        (acc, it) => Math.max(acc, extractTimestampMs(it.updatedAt) || it.clientUpdatedAt || 0),
        0
      );
      const isRecent =
        maxTs > 0 && nowMs - maxTs <= RECENT_WINDOW_MS && adminSalaryItems.length > 0;
      if (isBaselineReady || isRecent) {
        recordEvent(
          {
            id: `emp_sal_items_${sig}`,
            titleAr: 'تحديث بنود المرتب والبدلات والخصومات',
            titleEn: 'Salary Items Updated',
            bodyAr: `قامت الإدارة بتحديث البدلات أو المكافآت أو الخصومات (${adminSalaryItems.length} بند)`,
            bodyEn: `Admin updated allowances, bonuses, or deductions (${adminSalaryItems.length} items)`,
            category: 'SALARY',
            targetTab: 'salary_settings',
            targetEmployeeCode: params.account?.employeeCode || '',
            createdAtMs: maxTs > 0 ? maxTs : nowMs,
            isRead: false,
            forRole: 'EMPLOYEE'
          },
          isRecent
        );
      }
    }
  }

  for (const snap of params.salarySnapshots) {
    if (snap.updatedByUid && snap.updatedByUid === params.currentUid) continue;
    const key = `emp_sal_snap_${snap.month}`;
    const sig = `${snap.finalized}|${snap.actualNetSalary ?? ''}|${snap.actualGrossSalary ?? ''}|${snap.actualNote || ''}|${snap.basicSalary}|${snap.clientUpdatedAt}`;
    if (nextSignatures[key] !== sig) {
      nextSignatures[key] = sig;
      const eventTs = extractTimestampMs(snap.updatedAt) || snap.clientUpdatedAt || 0;
      const isRecent = eventTs > 0 && nowMs - eventTs <= RECENT_WINDOW_MS;
      const titleAr = snap.finalized
        ? `اعتماد كشف مرتب شهر ${snap.month}`
        : `تحديث كشف مرتب شهر ${snap.month}`;
      const titleEn = snap.finalized
        ? `Payslip Finalized (${snap.month})`
        : `Payslip Updated (${snap.month})`;
      const netStr =
        typeof snap.actualNetSalary === 'number'
          ? ` • الصافي الفعلي: ${Math.trunc(snap.actualNetSalary)} ج.م`
          : '';
      const noteStr = snap.actualNote?.trim() ? ` • ${snap.actualNote.trim()}` : '';
      recordEvent(
        {
          id: `${key}_${simpleHash(sig)}`,
          titleAr,
          titleEn,
          bodyAr: `تم تحديث مفردات راتب شهر ${snap.month}${netStr}${noteStr}`,
          bodyEn: `Salary record updated for ${snap.month}${noteStr}`,
          category: 'SALARY',
          targetTab: snap.finalized ? 'salary_history' : 'salary_settings',
          targetEmployeeCode: snap.employeeCode,
          createdAtMs: eventTs > 0 ? eventTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent
      );
    }
  }

  // 6. Company Policy, Official Holidays, Work Schedule & Admin Announcements
  if (params.policy) {
    const p = params.policy;
    const policyTs = extractTimestampMs(p.updatedAt);
    const isPolicyRecent = policyTs > 0 && nowMs - policyTs <= RECENT_WINDOW_MS;

    const annText = (p.adminAnnouncement || '').trim();
    const prevAnn = nextSignatures.emp_announcement;
    if (prevAnn !== annText) {
      nextSignatures.emp_announcement = annText;
      if (annText.length > 0) {
        recordEvent(
          {
            id: `emp_ann_${simpleHash(annText)}`,
            titleAr: 'تعميم جديد من الإدارة',
            titleEn: 'New Admin Announcement',
            bodyAr: annText,
            bodyEn: annText,
            category: 'POLICY',
            targetTab: 'dashboard',
            targetEmployeeCode: params.account?.employeeCode || '',
            createdAtMs: policyTs > 0 ? policyTs : nowMs,
            isRead: false,
            forRole: 'EMPLOYEE'
          },
          isPolicyRecent
        );
      }
    }

    const policySig = simpleHash(
      `${p.companyName}|${p.standardCheckInTime}|${p.standardCheckOutTime}|${[...(p.weeklyRestDays || [])].sort().join(',')}|${[...(p.holidays || [])].sort((a, b) => a.date.localeCompare(b.date)).map((h) => `${h.date}:${h.name}`).join(',')}|${[...(p.symbols || [])].sort((a, b) => a.code.localeCompare(b.code)).map((s) => `${s.code}:${s.titleAr}:${s.category}`).join(',')}`
    );
    if (nextSignatures.emp_policy !== policySig) {
      nextSignatures.emp_policy = policySig;
      recordEvent(
        {
          id: `emp_policy_${policySig}`,
          titleAr: 'تحديث سياسة العمل والرموز والعطلات',
          titleEn: 'Work Policy & Schedule Updated',
          bodyAr: `مواعيد العمل (${p.standardCheckInTime} - ${p.standardCheckOutTime}) • ${(p.holidays || []).length} عطلة رسمية`,
          bodyEn: `Hours (${p.standardCheckInTime} - ${p.standardCheckOutTime}) • ${(p.holidays || []).length} holidays`,
          category: 'POLICY',
          targetTab: 'dashboard',
          targetEmployeeCode: params.account?.employeeCode || '',
          createdAtMs: policyTs > 0 ? policyTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isPolicyRecent
      );
    }
  }

  // 7. Employee Profile & Permissions Updated by Admin
  if (params.account) {
    const acc = params.account;
    const accSig = `${acc.employeeName}|${acc.department}|${acc.jobTitle}|${Boolean(acc.canEditSalary)}`;
    const prevAccSig = nextSignatures.emp_profile;
    if (prevAccSig !== accSig) {
      nextSignatures.emp_profile = accSig;
      const accTs = extractTimestampMs(acc.updatedAt);
      const isRecent = accTs > 0 && nowMs - accTs <= RECENT_WINDOW_MS;
      const permNoteAr = acc.canEditSalary ? 'تعديل الراتب متاح لك' : 'تم تحديث بياناتك الوظيفية';
      const permNoteEn = acc.canEditSalary ? 'Salary editing enabled' : 'Job profile updated';
      recordEvent(
        {
          id: `emp_profile_${simpleHash(accSig)}`,
          titleAr: 'تحديث بياناتك من الإدارة',
          titleEn: 'Profile Updated by Admin',
          bodyAr: `${acc.employeeName} (${acc.department || acc.jobTitle}) • ${permNoteAr}`,
          bodyEn: `${acc.employeeName} (${acc.department || acc.jobTitle}) • ${permNoteEn}`,
          category: 'PROFILE',
          targetTab: 'dashboard',
          targetEmployeeCode: acc.employeeCode,
          createdAtMs: accTs > 0 ? accTs : nowMs,
          isRead: false,
          forRole: 'EMPLOYEE'
        },
        isRecent && prevAccSig !== undefined
      );
    }
  }

  const sortedNotifs = Array.from(notifById.values())
    .sort((a, b) => b.createdAtMs - a.createdAtMs)
    .slice(0, MAX_NOTIFICATIONS);

  return {
    nextState: {
      scopeKey: params.scopeKey,
      baselineInitialized: true,
      seenSignatures: nextSignatures,
      notifications: sortedNotifs
    },
    newlyTriggered: newlyTriggered.sort((a, b) => a.createdAtMs - b.createdAtMs),
    autoResolvedIds: new Set<string>()
  };
}

export function getBrowserNotificationPermission(): NotificationPermission | 'unsupported' {
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'unsupported';
  }
  return window.Notification.permission;
}

export async function requestBrowserNotificationPermission(): Promise<
  NotificationPermission | 'unsupported'
> {
  if (typeof window === 'undefined' || !('Notification' in window)) {
    return 'unsupported';
  }
  try {
    return await window.Notification.requestPermission();
  } catch {
    return window.Notification.permission;
  }
}

export function showBrowserNotification(
  item: WebNotificationItem,
  isAr: boolean,
  onClick?: () => void
): void {
  if (typeof window === 'undefined' || !('Notification' in window)) return;
  if (window.Notification.permission !== 'granted') return;
  try {
    const title = isAr ? item.titleAr : item.titleEn;
    const body = isAr ? item.bodyAr : item.bodyEn;
    const notif = new window.Notification(title, {
      body,
      tag: item.id
    });
    notif.onclick = () => {
      window.focus();
      onClick?.();
      notif.close();
    };
  } catch {
    // Ignore browser notification errors in restricted contexts
  }
}
