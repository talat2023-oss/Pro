import type {
  CloudDayRecord,
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  CloudHolidayItem,
  CloudLeaveAdjustment,
  CloudLeaveBalance,
  CloudLeaveRequest,
  CloudSymbolItem,
  SalaryProfile
} from '../types/models';
import { normalizeEmployeeCode } from './crypto';
import { holidayCoversDate, isHolidayConfirmed } from './egyptHolidays';
import { DEFAULT_SYMBOLS, getDayOfWeek, resolveCategoryForCode, resolveSalaryProfileForCode } from './payroll';

export const DEFAULT_ANNUAL_QUOTA = 21;
export const DEFAULT_CASUAL_QUOTA = 7;
export const SICK_SALARY_DEDUCTION_RATE = 0.75;
export const DEFAULT_WEEKLY_REST_DAYS: number[] = [6, 7]; // Fri (6) & Sat (7)

export const LEAVE_CATEGORIES = new Set(['LEAVE_ANNUAL', 'LEAVE_CASUAL', 'LEAVE_SICK', 'LEAVE_FACTORY']);

export interface LeaveDayBreakdown {
  startDate: string;
  endDate: string;
  totalDays: number;
  workingDeductibleDays: number;
  weekendDays: number;
  officialHolidayDays: number;
  workingDates: string[];
  weekendDates: string[];
  officialHolidayDates: string[];
}

export interface LeaveBalanceTableRow {
  typeCode: string;
  labelAr: string;
  labelEn: string;
  originalQuotaText: string;
  usedText: string;
  remainingText: string;
  noteAr: string;
  noteEn: string;
}

export interface EmployeeYearLeaveBalance {
  employeeCode: string;
  employeeName: string;
  year: number;
  annualQuota: number;
  annualAdjustments: number;
  annualEffectiveQuota: number;
  casualQuota: number;
  casualAdjustments: number;
  casualEffectiveQuota: number;
  annualUsedDays: number;
  factoryUsedDays: number;
  casualUsedDays: number;
  sickUsedDays: number;
  annualCalendarDays: number;
  casualCalendarDays: number;
  factoryCalendarDays: number;
  sickCalendarDays: number;
  sickBillableDays: number;
  excludedWeekendDays: number;
  excludedOfficialHolidayDays: number;
  annualTotalDeducted: number;
  annualRemaining: number;
  casualRemaining: number;
  totalLeaveDays: number;
  tableRows: LeaveBalanceTableRow[];
  adjustments: CloudLeaveAdjustment[];
}

export interface LeaveValidationResult {
  valid: boolean;
  daysCount: number;
  deductibleDaysCount: number;
  weekendDaysCount: number;
  officialHolidayDaysCount: number;
  overlappingDates: string[];
  insufficientAnnualBy: number;
  insufficientCasualBy: number;
  requiresExceptionOverride: boolean;
  errorMessageAr: string;
  errorMessageEn: string;
}

export interface EmployeeLeaveReportRow {
  employeeCode: string;
  employeeName: string;
  department: string;
  periodLabel: string;
  yearForBalance: number;
  annualDays: number;
  casualDays: number;
  sickDays: number;
  factoryDays: number;
  annualDeductedDays: number;
  casualDeductedDays: number;
  sickBillableDays: number;
  factoryDeductedDays: number;
  excludedWeekendDays: number;
  excludedOfficialHolidayDays: number;
  totalLeaveDays: number;
  totalDeductedDays: number;
  annualRemaining: number;
  casualRemaining: number;
  dailyBasicRate: number;
  sickSalaryDeduction: number;
}

export interface LeaveReportSummary {
  periodLabel: string;
  isAnnualMode: boolean;
  year: number;
  rows: EmployeeLeaveReportRow[];
  totalAnnualDays: number;
  totalCasualDays: number;
  totalSickDays: number;
  totalFactoryDays: number;
  totalAnnualDeductedDays: number;
  totalCasualDeductedDays: number;
  totalSickBillableDays: number;
  totalFactoryDeductedDays: number;
  totalExcludedWeekendDays: number;
  totalExcludedOfficialHolidayDays: number;
  totalAllLeaveDays: number;
  totalAllDeductedDays: number;
  totalAnnualRemaining: number;
  totalCasualRemaining: number;
  totalSickSalaryDeduction: number;
}

const DATE_RE = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;

export function isValidIsoDate(s: string): boolean {
  if (!DATE_RE.test(s)) return false;
  const d = new Date(`${s}T00:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
}

export function expandDateRange(startDate: string, endDate: string): string[] {
  if (!isValidIsoDate(startDate) || !isValidIsoDate(endDate) || endDate < startDate) return [];
  const start = new Date(`${startDate}T00:00:00Z`);
  const end = new Date(`${endDate}T00:00:00Z`);
  const out: string[] = [];
  const cur = new Date(start);
  while (cur <= end && out.length < 366) {
    out.push(cur.toISOString().slice(0, 10));
    cur.setUTCDate(cur.getUTCDate() + 1);
  }
  return out;
}

export function countDaysInclusive(startDate: string, endDate: string): number {
  return expandDateRange(startDate, endDate).length;
}

export function isWeeklyRestDate(dateStr: string, weeklyRestDays: number[] = DEFAULT_WEEKLY_REST_DAYS): boolean {
  const dow = getDayOfWeek(dateStr);
  return dow !== null && weeklyRestDays.includes(dow);
}

export function isConfirmedOfficialHolidayDate(dateStr: string, holidays: CloudHolidayItem[] = []): boolean {
  return holidays.some((h) => isHolidayConfirmed(h) && holidayCoversDate(h, dateStr));
}

export function isDeductibleWorkDate(
  dateStr: string,
  weeklyRestDays: number[] = DEFAULT_WEEKLY_REST_DAYS,
  holidays: CloudHolidayItem[] = []
): boolean {
  return !isWeeklyRestDate(dateStr, weeklyRestDays) && !isConfirmedOfficialHolidayDate(dateStr, holidays);
}

export function computeLeaveDayBreakdown(
  startDate: string,
  endDate: string,
  weeklyRestDays: number[] = DEFAULT_WEEKLY_REST_DAYS,
  holidays: CloudHolidayItem[] = []
): LeaveDayBreakdown {
  const allDates = expandDateRange(startDate, endDate);
  if (allDates.length === 0) {
    return {
      startDate,
      endDate,
      totalDays: 0,
      workingDeductibleDays: 0,
      weekendDays: 0,
      officialHolidayDays: 0,
      workingDates: [],
      weekendDates: [],
      officialHolidayDates: []
    };
  }
  const workingDates: string[] = [];
  const weekendDates: string[] = [];
  const officialHolidayDates: string[] = [];

  for (const day of allDates) {
    const isRest = isWeeklyRestDate(day, weeklyRestDays);
    const isHol = !isRest && isConfirmedOfficialHolidayDate(day, holidays);
    if (isRest) {
      weekendDates.push(day);
    } else if (isHol) {
      officialHolidayDates.push(day);
    } else {
      workingDates.push(day);
    }
  }

  return {
    startDate,
    endDate,
    totalDays: allDates.length,
    workingDeductibleDays: workingDates.length,
    weekendDays: weekendDates.length,
    officialHolidayDays: officialHolidayDates.length,
    workingDates,
    weekendDates,
    officialHolidayDates
  };
}

export function groupConsecutiveDates(dates: string[]): Array<{ startDate: string; endDate: string }> {
  const valid = Array.from(new Set(dates.filter(isValidIsoDate))).sort();
  if (valid.length === 0) return [];
  const ranges: Array<{ startDate: string; endDate: string }> = [];
  let rangeStart = valid[0];
  let prev = valid[0];
  for (let i = 1; i < valid.length; i++) {
    const cur = valid[i];
    const nextExpected = new Date(`${prev}T00:00:00Z`);
    nextExpected.setUTCDate(nextExpected.getUTCDate() + 1);
    if (nextExpected.toISOString().slice(0, 10) === cur) {
      prev = cur;
    } else {
      ranges.push({ startDate: rangeStart, endDate: prev });
      rangeStart = cur;
      prev = cur;
    }
  }
  ranges.push({ startDate: rangeStart, endDate: prev });
  return ranges;
}

export function formatDaysText(v: number): string {
  const rounded = Math.round(v * 100) / 100;
  return Math.abs(rounded - Math.trunc(rounded)) < 0.001 ? String(Math.trunc(rounded)) : rounded.toFixed(1);
}

export function calculateSickLeaveDeduction(
  sickBillableDays: number,
  basicSalary: number,
  deductionRate: number = SICK_SALARY_DEDUCTION_RATE
): number {
  if (sickBillableDays <= 0 || basicSalary <= 0) return 0;
  const safeRate = Number.isFinite(deductionRate) ? Math.min(1, Math.max(0, deductionRate)) : SICK_SALARY_DEDUCTION_RATE;
  return sickBillableDays * (basicSalary / 30.0) * safeRate;
}

export function targetCategoryForLeaveType(leaveType: string): string | null {
  const up = leaveType.trim().toUpperCase();
  if (up === 'V') return 'LEAVE_ANNUAL';
  if (up === 'C') return 'LEAVE_CASUAL';
  if (up === 'S') return 'LEAVE_SICK';
  if (up === 'FH') return 'LEAVE_FACTORY';
  return null;
}

export function resolveLeaveCategory(
  leaveType: string,
  symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS
): string | null {
  const clean = leaveType.trim();
  const up = clean.toUpperCase();
  if (!clean || up === 'UNASSIGNED' || up === 'OTHER') return null;
  const matched = symbols.find((s) => s.code.trim().toUpperCase() === up);
  if (matched) {
    const cat = matched.category || resolveCategoryForCode(matched.code, symbols);
    return LEAVE_CATEGORIES.has(cat) ? cat : null;
  }
  return targetCategoryForLeaveType(clean);
}

export function resolveCanonicalLeaveBucket(
  leaveType: string,
  symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS
): 'V' | 'C' | 'S' | 'FH' | 'OTHER' | null {
  const up = leaveType.trim().toUpperCase();
  if (up === 'OTHER') return 'OTHER';
  const cat = resolveLeaveCategory(leaveType, symbols);
  if (cat === 'LEAVE_ANNUAL') return 'V';
  if (cat === 'LEAVE_CASUAL') return 'C';
  if (cat === 'LEAVE_SICK') return 'S';
  if (cat === 'LEAVE_FACTORY') return 'FH';
  return null;
}

export function resolveDefaultLeaveTypeCode(symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS): string {
  const leaveSyms = symbols
    .filter((s) => s.code.trim() !== '' && LEAVE_CATEGORIES.has(s.category || resolveCategoryForCode(s.code, symbols)))
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  const annual = leaveSyms.find((s) => (s.category || resolveCategoryForCode(s.code, symbols)) === 'LEAVE_ANNUAL');
  return annual?.code || leaveSyms[0]?.code || 'OTHER';
}

export function resolveAttendanceStatusForLeaveType(
  leaveType: string,
  symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS
): string | null {
  const clean = leaveType.trim();
  const normalized = clean.toUpperCase();
  if (!normalized || normalized === 'OTHER' || normalized === 'UNASSIGNED') {
    return null;
  }
  const exact = symbols.find(
    (s) => s.code.trim().toUpperCase() === normalized && LEAVE_CATEGORIES.has(s.category || resolveCategoryForCode(s.code, symbols))
  );
  if (exact && !exact.systemDefault) return exact.code;

  const targetCat = resolveLeaveCategory(clean, symbols);
  if (!targetCat) return null;
  const matches = symbols
    .filter((s) => s.code.trim() !== '' && (s.category || resolveCategoryForCode(s.code, symbols)) === targetCat)
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  const customInCat = matches.find((m) => !m.systemDefault);
  if (customInCat) return customInCat.code;
  if (exact) return exact.code;
  if (matches.length > 0) return matches[0].code;
  return normalized === 'V' || normalized === 'C' || normalized === 'S' || normalized === 'FH' ? normalized : clean;
}

export function resolveAttendanceLeaveType(
  status: string,
  symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS
): 'V' | 'C' | 'S' | 'FH' | null {
  const bucket = resolveCanonicalLeaveBucket(status, symbols);
  if (bucket === 'V' || bucket === 'C' || bucket === 'S' || bucket === 'FH') return bucket;
  const cat = resolveCategoryForCode(status, symbols);
  const up = status.trim().toUpperCase();
  if (cat === 'LEAVE_ANNUAL' || up === 'V') return 'V';
  if (cat === 'LEAVE_CASUAL' || up === 'C') return 'C';
  if (cat === 'LEAVE_SICK' || up === 'S') return 'S';
  if (cat === 'LEAVE_FACTORY' || up === 'FH') return 'FH';
  return null;
}

export function collectUniqueLeaveDaysMapForPeriod(params: {
  employeeCode: string;
  periodPrefix: string; // "YYYY" or "YYYY-MM"
  leaveRequests: CloudLeaveRequest[];
  attendanceRecords: CloudDayRecord[];
  symbols?: CloudSymbolItem[];
  excludeRequestId?: string;
}): Map<string, 'V' | 'C' | 'S' | 'FH'> {
  const code = normalizeEmployeeCode(params.employeeCode);
  const symbols = params.symbols?.length ? params.symbols : DEFAULT_SYMBOLS;
  const dateToType = new Map<string, 'V' | 'C' | 'S' | 'FH'>();

  for (const rec of params.attendanceRecords) {
    if (rec.date.startsWith(`${params.periodPrefix}-`)) {
      const mapped = resolveAttendanceLeaveType(rec.status, symbols);
      if (mapped) dateToType.set(rec.date, mapped);
    }
  }

  for (const req of params.leaveRequests) {
    if (
      req.status === 'APPROVED' &&
      normalizeEmployeeCode(req.employeeCode) === code &&
      req.id !== params.excludeRequestId
    ) {
      const bucket = resolveCanonicalLeaveBucket(req.leaveType, symbols);
      if (bucket === 'V' || bucket === 'C' || bucket === 'S' || bucket === 'FH') {
        for (const d of expandDateRange(req.startDate, req.endDate || req.startDate)) {
          if (d.startsWith(`${params.periodPrefix}-`)) {
            dateToType.set(d, bucket);
          }
        }
      }
    }
  }

  return dateToType;
}

export function calculateEmployeeYearBalance(params: {
  employeeCode: string;
  employeeName: string;
  year: number;
  balances: CloudLeaveBalance[];
  adjustments: CloudLeaveAdjustment[];
  leaveRequests: CloudLeaveRequest[];
  attendanceRecords: CloudDayRecord[];
  symbols?: CloudSymbolItem[];
  excludeRequestId?: string;
  weeklyRestDays?: number[];
  holidays?: CloudHolidayItem[];
}): EmployeeYearLeaveBalance {
  const code = normalizeEmployeeCode(params.employeeCode);
  const bal = params.balances.find((b) => normalizeEmployeeCode(b.employeeCode) === code && b.year === params.year);
  const annualQuota = bal?.annualQuota ?? DEFAULT_ANNUAL_QUOTA;
  const casualQuota = bal?.casualQuota ?? DEFAULT_CASUAL_QUOTA;
  const weeklyRestDays = params.weeklyRestDays?.length ? params.weeklyRestDays : DEFAULT_WEEKLY_REST_DAYS;
  const holidays = params.holidays || [];

  const empAdj = params.adjustments
    .filter((a) => normalizeEmployeeCode(a.employeeCode) === code && a.year === params.year)
    .sort((a, b) => b.adjustmentDate.localeCompare(a.adjustmentDate));

  const symbols = params.symbols?.length ? params.symbols : DEFAULT_SYMBOLS;
  const annualAdjustments = empAdj
    .filter((a) => resolveCanonicalLeaveBucket(a.leaveType, symbols) === 'V')
    .reduce((s, a) => s + a.deltaDays, 0);
  const casualAdjustments = empAdj
    .filter((a) => resolveCanonicalLeaveBucket(a.leaveType, symbols) === 'C')
    .reduce((s, a) => s + a.deltaDays, 0);
  const annualEffectiveQuota = Math.max(0, annualQuota + annualAdjustments);
  const casualEffectiveQuota = Math.max(0, casualQuota + casualAdjustments);

  const dayMap = collectUniqueLeaveDaysMapForPeriod({
    employeeCode: code,
    periodPrefix: String(params.year),
    leaveRequests: params.leaveRequests,
    attendanceRecords: params.attendanceRecords,
    symbols,
    excludeRequestId: params.excludeRequestId
  });

  let annualCalendarDays = 0;
  let casualCalendarDays = 0;
  let sickCalendarDays = 0;
  let factoryCalendarDays = 0;

  let annualUsedDays = 0;
  let casualUsedDays = 0;
  let sickBillableDays = 0;
  let factoryUsedDays = 0;
  let excludedWeekendDays = 0;
  let excludedOfficialHolidayDays = 0;

  for (const [dayStr, t] of dayMap.entries()) {
    if (t === 'V') annualCalendarDays++;
    else if (t === 'C') casualCalendarDays++;
    else if (t === 'S') sickCalendarDays++;
    else if (t === 'FH') factoryCalendarDays++;

    const isRest = isWeeklyRestDate(dayStr, weeklyRestDays);
    const isHol = !isRest && isConfirmedOfficialHolidayDate(dayStr, holidays);
    if (isRest) {
      excludedWeekendDays++;
    } else if (isHol) {
      excludedOfficialHolidayDays++;
    } else {
      if (t === 'V') annualUsedDays++;
      else if (t === 'C') casualUsedDays++;
      else if (t === 'S') sickBillableDays++;
      else if (t === 'FH') factoryUsedDays++;
    }
  }

  const annualTotalDeducted = annualUsedDays + factoryUsedDays;
  const annualRemaining = annualEffectiveQuota - annualTotalDeducted;
  const casualRemaining = casualEffectiveQuota - casualUsedDays;

  const leaveSymbols = symbols
    .filter((s) => s.code.trim() !== '' && LEAVE_CATEGORIES.has(s.category || resolveCategoryForCode(s.code, symbols)))
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0));
  const annualSym = leaveSymbols.find((s) => (s.category || resolveCategoryForCode(s.code, symbols)) === 'LEAVE_ANNUAL');
  const casualSym = leaveSymbols.find((s) => (s.category || resolveCategoryForCode(s.code, symbols)) === 'LEAVE_CASUAL');
  const sickSym = leaveSymbols.find((s) => (s.category || resolveCategoryForCode(s.code, symbols)) === 'LEAVE_SICK');
  const factorySym = leaveSymbols.find((s) => (s.category || resolveCategoryForCode(s.code, symbols)) === 'LEAVE_FACTORY');

  const annualShort = annualSym?.titleAr?.trim() || 'سنوية';
  const factoryShort = factorySym?.titleAr?.trim() || 'مصنع';

  const tableRows: LeaveBalanceTableRow[] = [];
  if (annualSym || annualUsedDays > 0 || annualCalendarDays > 0 || annualAdjustments !== 0 || factoryUsedDays > 0) {
    const adjNoteAr = annualAdjustments !== 0 ? `تشمل تسوية ${annualAdjustments > 0 ? '+' : ''}${formatDaysText(annualAdjustments)}` : '';
    const exclCount = (annualCalendarDays - annualUsedDays) + (factoryCalendarDays - factoryUsedDays);
    const exclNoteAr = exclCount > 0 ? `استبعاد ${exclCount} يوم راحة/رسمية` : '';
    const adjNoteEn = annualAdjustments !== 0 ? `Includes adj ${annualAdjustments > 0 ? '+' : ''}${formatDaysText(annualAdjustments)}` : '';
    const exclNoteEn = exclCount > 0 ? `${exclCount} weekend/holiday days excluded` : '';

    tableRows.push({
      typeCode: annualSym?.code || 'V',
      labelAr: annualSym?.titleAr?.trim() || 'سنوية',
      labelEn: annualSym?.titleEn?.trim() || 'Annual',
      originalQuotaText: formatDaysText(annualEffectiveQuota),
      usedText:
        factoryUsedDays > 0
          ? `${annualTotalDeducted} (${annualUsedDays} ${annualShort} + ${factoryUsedDays} ${factoryShort})`
          : annualCalendarDays > annualUsedDays
            ? `${annualUsedDays} (مدة ${annualCalendarDays})`
            : String(annualUsedDays),
      remainingText: formatDaysText(annualRemaining),
      noteAr: [adjNoteAr, exclNoteAr].filter(Boolean).join(' • '),
      noteEn: [adjNoteEn, exclNoteEn].filter(Boolean).join(' • ')
    });
  }
  if (casualSym || casualUsedDays > 0 || casualCalendarDays > 0 || casualAdjustments !== 0) {
    const exclCount = casualCalendarDays - casualUsedDays;
    tableRows.push({
      typeCode: casualSym?.code || 'C',
      labelAr: casualSym?.titleAr?.trim() || 'عارضة',
      labelEn: casualSym?.titleEn?.trim() || 'Casual',
      originalQuotaText: formatDaysText(casualEffectiveQuota),
      usedText: exclCount > 0 ? `${casualUsedDays} (مدة ${casualCalendarDays})` : String(casualUsedDays),
      remainingText: formatDaysText(casualRemaining),
      noteAr: [
        casualAdjustments !== 0 ? `تشمل تسوية ${casualAdjustments > 0 ? '+' : ''}${formatDaysText(casualAdjustments)}` : '',
        exclCount > 0 ? `استبعاد ${exclCount} يوم راحة/رسمية` : ''
      ].filter(Boolean).join(' • '),
      noteEn: [
        casualAdjustments !== 0 ? `Includes adj ${casualAdjustments > 0 ? '+' : ''}${formatDaysText(casualAdjustments)}` : '',
        exclCount > 0 ? `${exclCount} weekend/holiday excluded` : ''
      ].filter(Boolean).join(' • ')
    });
  }
  if (sickSym || sickCalendarDays > 0) {
    const sickExcl = sickCalendarDays - sickBillableDays;
    tableRows.push({
      typeCode: sickSym?.code || 'S',
      labelAr: sickSym?.titleAr?.trim() || 'مرضية',
      labelEn: sickSym?.titleEn?.trim() || 'Sick',
      originalQuotaText: 'بدون رصيد',
      usedText: sickExcl > 0 ? `${sickBillableDays} مخصوم / ${sickCalendarDays}` : String(sickBillableDays),
      remainingText: 'لا ينطبق',
      noteAr: sickExcl > 0 ? `أيام عمل فقط (مستبعد ${sickExcl} راحة/رسمي)` : 'تخصم على أيام العمل الفعلية فقط',
      noteEn: sickExcl > 0 ? `Working days only (${sickExcl} rest/holiday excluded)` : 'Deducted on working days only'
    });
  }
  if (factorySym || factoryUsedDays > 0 || factoryCalendarDays > 0) {
    tableRows.push({
      typeCode: factorySym?.code || 'FH',
      labelAr: factorySym?.titleAr?.trim() || 'مصنع',
      labelEn: factorySym?.titleEn?.trim() || 'Factory',
      originalQuotaText: 'بدون رصيد مستقل',
      usedText: factoryCalendarDays > factoryUsedDays ? `${factoryUsedDays} (مدة ${factoryCalendarDays})` : String(factoryUsedDays),
      remainingText: 'تخصم من السنوي',
      noteAr: `مخصومة من السنوي (${factoryUsedDays} يوم عمل)`,
      noteEn: `Deducted from Annual (${factoryUsedDays} working d)`
    });
  }

  return {
    employeeCode: code,
    employeeName: params.employeeName,
    year: params.year,
    annualQuota,
    annualAdjustments,
    annualEffectiveQuota,
    casualQuota,
    casualAdjustments,
    casualEffectiveQuota,
    annualUsedDays,
    factoryUsedDays,
    casualUsedDays,
    sickUsedDays: sickBillableDays,
    annualCalendarDays,
    casualCalendarDays,
    factoryCalendarDays,
    sickCalendarDays,
    sickBillableDays,
    excludedWeekendDays,
    excludedOfficialHolidayDays,
    annualTotalDeducted,
    annualRemaining,
    casualRemaining,
    totalLeaveDays: annualCalendarDays + casualCalendarDays + sickCalendarDays + factoryCalendarDays,
    tableRows,
    adjustments: empAdj
  };
}

export function validateLeaveAction(params: {
  employeeCode: string;
  employeeName: string;
  startDate: string;
  endDate: string;
  assignedLeaveType: string | null | undefined;
  leaveRequests: CloudLeaveRequest[];
  balances: CloudLeaveBalance[];
  adjustments: CloudLeaveAdjustment[];
  attendanceRecords: CloudDayRecord[];
  symbols?: CloudSymbolItem[];
  excludeRequestId?: string;
  allowExceptionOverride?: boolean;
  weeklyRestDays?: number[];
  holidays?: CloudHolidayItem[];
}): LeaveValidationResult {
  if (!isValidIsoDate(params.startDate) || !isValidIsoDate(params.endDate)) {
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
      errorMessageAr: 'يرجى إدخال تاريخ بداية ونهاية صحيحين',
      errorMessageEn: 'Please enter valid start and end dates'
    };
  }
  if (params.endDate < params.startDate) {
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
      errorMessageAr: 'تاريخ النهاية يجب أن يكون نفس تاريخ البداية أو بعده',
      errorMessageEn: 'End date must be on or after start date'
    };
  }

  const weeklyRestDays = params.weeklyRestDays?.length ? params.weeklyRestDays : DEFAULT_WEEKLY_REST_DAYS;
  const holidays = params.holidays || [];
  const targetDays = expandDateRange(params.startDate, params.endDate);
  const breakdown = computeLeaveDayBreakdown(params.startDate, params.endDate, weeklyRestDays, holidays);
  const targetSet = new Set(targetDays);
  const code = normalizeEmployeeCode(params.employeeCode);

  const overlappingSet = new Set<string>();
  for (const other of params.leaveRequests) {
    if (
      normalizeEmployeeCode(other.employeeCode) === code &&
      other.id !== params.excludeRequestId &&
      (other.status === 'PENDING' || other.status === 'APPROVED')
    ) {
      for (const d of expandDateRange(other.startDate, other.endDate || other.startDate)) {
        if (targetSet.has(d)) overlappingSet.add(d);
      }
    }
  }
  if (overlappingSet.size > 0) {
    const sorted = Array.from(overlappingSet).sort();
    const preview = sorted.slice(0, 3).join('، ');
    return {
      valid: false,
      daysCount: breakdown.totalDays,
      deductibleDaysCount: breakdown.workingDeductibleDays,
      weekendDaysCount: breakdown.weekendDays,
      officialHolidayDaysCount: breakdown.officialHolidayDays,
      overlappingDates: sorted,
      insufficientAnnualBy: 0,
      insufficientCasualBy: 0,
      requiresExceptionOverride: false,
      errorMessageAr: `يوجد تداخل مع إجازة أخرى في التواريخ: ${preview}`,
      errorMessageEn: `Overlaps with existing leave on: ${preview}`
    };
  }

  const resolvedBucket = params.assignedLeaveType
    ? resolveCanonicalLeaveBucket(params.assignedLeaveType, params.symbols?.length ? params.symbols : DEFAULT_SYMBOLS)
    : null;
  if (resolvedBucket && ['V', 'C', 'FH'].includes(resolvedBucket)) {
    const byYear = new Map<number, number>();
    for (const d of breakdown.workingDates) {
      const yr = Number(d.slice(0, 4)) || 2026;
      byYear.set(yr, (byYear.get(yr) || 0) + 1);
    }
    let shortAnn = 0;
    let shortCas = 0;
    for (const [yr, needed] of byYear.entries()) {
      const bal = calculateEmployeeYearBalance({
        employeeCode: code,
        employeeName: params.employeeName,
        year: yr,
        balances: params.balances,
        adjustments: params.adjustments,
        leaveRequests: params.leaveRequests,
        attendanceRecords: params.attendanceRecords,
        symbols: params.symbols,
        excludeRequestId: params.excludeRequestId,
        weeklyRestDays,
        holidays
      });
      if (resolvedBucket === 'V' || resolvedBucket === 'FH') {
        const after = bal.annualRemaining - needed;
        if (after < -0.001) shortAnn = Math.max(shortAnn, -after);
      } else if (resolvedBucket === 'C') {
        const after = bal.casualRemaining - needed;
        if (after < -0.001) shortCas = Math.max(shortCas, -after);
      }
    }
    if ((shortAnn > 0 || shortCas > 0) && !params.allowExceptionOverride) {
      const msgAr =
        shortAnn > 0
          ? `الرصيد السنوي غير كافٍ بمقدار ${formatDaysText(shortAnn)} يوم عمل. فعّل الموافقة الاستثنائية للسماح برصيد سالب.`
          : `الرصيد العارض غير كافٍ بمقدار ${formatDaysText(shortCas)} يوم عمل. فعّل الموافقة الاستثنائية للسماح برصيد سالب.`;
      const msgEn =
        shortAnn > 0
          ? `Insufficient annual balance by ${formatDaysText(shortAnn)} working days. Enable exceptional override to allow negative balance.`
          : `Insufficient casual balance by ${formatDaysText(shortCas)} working days. Enable exceptional override to allow negative balance.`;
      return {
        valid: false,
        daysCount: breakdown.totalDays,
        deductibleDaysCount: breakdown.workingDeductibleDays,
        weekendDaysCount: breakdown.weekendDays,
        officialHolidayDaysCount: breakdown.officialHolidayDays,
        overlappingDates: [],
        insufficientAnnualBy: shortAnn,
        insufficientCasualBy: shortCas,
        requiresExceptionOverride: true,
        errorMessageAr: msgAr,
        errorMessageEn: msgEn
      };
    }
  }

  return {
    valid: true,
    daysCount: breakdown.totalDays,
    deductibleDaysCount: breakdown.workingDeductibleDays,
    weekendDaysCount: breakdown.weekendDays,
    officialHolidayDaysCount: breakdown.officialHolidayDays,
    overlappingDates: [],
    insufficientAnnualBy: 0,
    insufficientCasualBy: 0,
    requiresExceptionOverride: false,
    errorMessageAr: '',
    errorMessageEn: ''
  };
}

export function buildLeaveReport(params: {
  periodLabel: string; // "YYYY-MM" or "YYYY"
  accounts: CloudEmployeeAccount[];
  months: CloudEmployeeMonth[];
  leaveRequests: CloudLeaveRequest[];
  balances: CloudLeaveBalance[];
  adjustments: CloudLeaveAdjustment[];
  salaryProfiles: SalaryProfile[];
  symbols?: CloudSymbolItem[];
  employeeCodeFilter?: string | null;
  weeklyRestDays?: number[];
  holidays?: CloudHolidayItem[];
}): LeaveReportSummary {
  const isAnnualMode = params.periodLabel.length === 4;
  const year = Number(params.periodLabel.slice(0, 4)) || 2026;
  const filterCode = params.employeeCodeFilter ? normalizeEmployeeCode(params.employeeCodeFilter) : null;
  const weeklyRestDays = params.weeklyRestDays?.length ? params.weeklyRestDays : DEFAULT_WEEKLY_REST_DAYS;
  const holidays = params.holidays || [];

  const targetAccounts = [...params.accounts]
    .filter((a) => !filterCode || normalizeEmployeeCode(a.employeeCode) === filterCode)
    .sort((a, b) => a.employeeCode.localeCompare(b.employeeCode));

  const rows: EmployeeLeaveReportRow[] = targetAccounts.map((acc) => {
    const code = normalizeEmployeeCode(acc.employeeCode);
    const empRecords: CloudDayRecord[] = [];
    for (const m of params.months) {
      if (normalizeEmployeeCode(m.employeeCode) === code && m.month.startsWith(String(year))) {
        empRecords.push(...m.records);
      }
    }

    const periodMap = collectUniqueLeaveDaysMapForPeriod({
      employeeCode: code,
      periodPrefix: params.periodLabel,
      leaveRequests: params.leaveRequests,
      attendanceRecords: empRecords,
      symbols: params.symbols
    });

    let annualDays = 0;
    let casualDays = 0;
    let sickDays = 0;
    let factoryDays = 0;
    let annualDeductedDays = 0;
    let casualDeductedDays = 0;
    let sickBillableDays = 0;
    let factoryDeductedDays = 0;
    let excludedWeekendDays = 0;
    let excludedOfficialHolidayDays = 0;

    for (const [dayStr, t] of periodMap.entries()) {
      if (t === 'V') annualDays++;
      else if (t === 'C') casualDays++;
      else if (t === 'S') sickDays++;
      else if (t === 'FH') factoryDays++;

      const isRest = isWeeklyRestDate(dayStr, weeklyRestDays);
      const isHol = !isRest && isConfirmedOfficialHolidayDate(dayStr, holidays);
      if (isRest) {
        excludedWeekendDays++;
      } else if (isHol) {
        excludedOfficialHolidayDays++;
      } else {
        if (t === 'V') annualDeductedDays++;
        else if (t === 'C') casualDeductedDays++;
        else if (t === 'S') sickBillableDays++;
        else if (t === 'FH') factoryDeductedDays++;
      }
    }

    const yrBal = calculateEmployeeYearBalance({
      employeeCode: code,
      employeeName: acc.employeeName,
      year,
      balances: params.balances,
      adjustments: params.adjustments,
      leaveRequests: params.leaveRequests,
      attendanceRecords: empRecords,
      symbols: params.symbols,
      weeklyRestDays,
      holidays
    });

    const prof = resolveSalaryProfileForCode(code, params.salaryProfiles, 0);
    const basic = prof.basicSalary > 0 ? prof.basicSalary : 0;
    const dailyBasicRate = basic > 0 ? basic / 30.0 : 0;
    const sickRate =
      typeof prof.sickLeaveDeductionRate === 'number' && Number.isFinite(prof.sickLeaveDeductionRate)
        ? prof.sickLeaveDeductionRate
        : SICK_SALARY_DEDUCTION_RATE;
    const sickSalaryDeduction = calculateSickLeaveDeduction(sickBillableDays, basic, sickRate);

    return {
      employeeCode: code,
      employeeName: acc.employeeName,
      department: acc.department || '',
      periodLabel: params.periodLabel,
      yearForBalance: year,
      annualDays,
      casualDays,
      sickDays,
      factoryDays,
      annualDeductedDays,
      casualDeductedDays,
      sickBillableDays,
      factoryDeductedDays,
      excludedWeekendDays,
      excludedOfficialHolidayDays,
      totalLeaveDays: annualDays + casualDays + sickDays + factoryDays,
      totalDeductedDays: annualDeductedDays + casualDeductedDays + factoryDeductedDays,
      annualRemaining: yrBal.annualRemaining,
      casualRemaining: yrBal.casualRemaining,
      dailyBasicRate,
      sickSalaryDeduction
    };
  });

  return {
    periodLabel: params.periodLabel,
    isAnnualMode,
    year,
    rows,
    totalAnnualDays: rows.reduce((s, r) => s + r.annualDays, 0),
    totalCasualDays: rows.reduce((s, r) => s + r.casualDays, 0),
    totalSickDays: rows.reduce((s, r) => s + r.sickDays, 0),
    totalFactoryDays: rows.reduce((s, r) => s + r.factoryDays, 0),
    totalAnnualDeductedDays: rows.reduce((s, r) => s + r.annualDeductedDays, 0),
    totalCasualDeductedDays: rows.reduce((s, r) => s + r.casualDeductedDays, 0),
    totalSickBillableDays: rows.reduce((s, r) => s + r.sickBillableDays, 0),
    totalFactoryDeductedDays: rows.reduce((s, r) => s + r.factoryDeductedDays, 0),
    totalExcludedWeekendDays: rows.reduce((s, r) => s + r.excludedWeekendDays, 0),
    totalExcludedOfficialHolidayDays: rows.reduce((s, r) => s + r.excludedOfficialHolidayDays, 0),
    totalAllLeaveDays: rows.reduce((s, r) => s + r.totalLeaveDays, 0),
    totalAllDeductedDays: rows.reduce((s, r) => s + r.totalDeductedDays, 0),
    totalAnnualRemaining: rows.reduce((s, r) => s + r.annualRemaining, 0),
    totalCasualRemaining: rows.reduce((s, r) => s + r.casualRemaining, 0),
    totalSickSalaryDeduction: rows.reduce((s, r) => s + r.sickSalaryDeduction, 0)
  };
}

export function downloadLeaveReportCsv(companyName: string, summary: LeaveReportSummary) {
  const esc = (v: string | number) => `"${String(v ?? '').replace(/"/g, '""')}"`;
  const lines: string[] = [];
  lines.push([summary.isAnnualMode ? 'التقرير السنوي للإجازات' : 'التقرير الشهري للإجازات', companyName, summary.periodLabel].map(esc).join(','));
  lines.push([
    'كود الموظف', 'اسم الموظف', 'القسم',
    'سنوية (مدة)', 'سنوية (مخصوم)',
    'عارضة (مدة)', 'عارضة (مخصوم)',
    'مرضية (مدة)', 'مرضية (أيام عمل مخصومة)',
    'مصنع (مدة)', 'مصنع (مخصوم)',
    'راحة مستبعدة (ج/س)', 'رسمية مستبعدة',
    'إجمالي المدة', 'إجمالي المخصوم من الرصيد',
    `متبقي سنوي (${summary.year})`, `متبقي عارض (${summary.year})`,
    'أجر اليوم الأساسي', 'خصم المرضي (ج.م)'
  ].map(esc).join(','));
  for (const r of summary.rows) {
    lines.push([
      r.employeeCode, r.employeeName, r.department,
      r.annualDays, r.annualDeductedDays,
      r.casualDays, r.casualDeductedDays,
      r.sickDays, r.sickBillableDays,
      r.factoryDays, r.factoryDeductedDays,
      r.excludedWeekendDays, r.excludedOfficialHolidayDays,
      r.totalLeaveDays, r.totalDeductedDays,
      formatDaysText(r.annualRemaining), formatDaysText(r.casualRemaining),
      r.dailyBasicRate.toFixed(2), r.sickSalaryDeduction.toFixed(2)
    ].map(esc).join(','));
  }
  lines.push([
    'الإجمالي العام', '-', '-',
    summary.totalAnnualDays, summary.totalAnnualDeductedDays,
    summary.totalCasualDays, summary.totalCasualDeductedDays,
    summary.totalSickDays, summary.totalSickBillableDays,
    summary.totalFactoryDays, summary.totalFactoryDeductedDays,
    summary.totalExcludedWeekendDays, summary.totalExcludedOfficialHolidayDays,
    summary.totalAllLeaveDays, summary.totalAllDeductedDays,
    formatDaysText(summary.totalAnnualRemaining), formatDaysText(summary.totalCasualRemaining),
    '-', summary.totalSickSalaryDeduction.toFixed(2)
  ].map(esc).join(','));
  const blob = new Blob([`\uFEFF${lines.join('\n')}`], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `Leaves_Report_${summary.periodLabel.replace(/-/g, '_')}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}
