import type {
  CloudDayRecord,
  CloudEmployeeAccount,
  CloudHolidayItem,
  CloudSymbolItem,
  MonthlyEmployeeSummary,
  MonthlyPayrollBreakdown,
  MonthlySalarySnapshot,
  SalaryItem,
  SalaryProfile,
  SymbolCategory
} from '../types/models';
import { ADMIN_CODE, normalizeEmployeeCode, salaryScopeCodeForEmployee } from './crypto';
import { holidayCoversDate, isHolidayConfirmed } from './egyptHolidays';
import { calculateMonthlyPayrollTax } from './egyptianTax';

export const ABSENT_OR_LEAVE_CATEGORIES = new Set<string>([
  'ABSENT',
  'LEAVE_ANNUAL',
  'LEAVE_CASUAL',
  'LEAVE_SICK',
  'LEAVE_FACTORY',
  'REST'
]);

export const CATEGORY_OPTIONS: Array<{ key: SymbolCategory; titleAr: string; titleEn: string }> = [
  { key: 'PRESENT', titleAr: 'حضور / عمل عادي', titleEn: 'Present / Regular Work' },
  { key: 'ABSENT', titleAr: 'غياب', titleEn: 'Absent' },
  { key: 'LEAVE_ANNUAL', titleAr: 'إجازة سنوية', titleEn: 'Annual Leave' },
  { key: 'LEAVE_CASUAL', titleAr: 'إجازة عارضة / طارئة', titleEn: 'Casual Leave' },
  { key: 'LEAVE_SICK', titleAr: 'إجازة مرضية', titleEn: 'Sick Leave' },
  { key: 'LEAVE_FACTORY', titleAr: 'إجازة رسمية / مصنع', titleEn: 'Official / Factory Holiday' },
  { key: 'REST', titleAr: 'راحة أسبوعية / عطلة', titleEn: 'Weekly Rest / Off' },
  { key: 'LATE', titleAr: 'تأخير', titleEn: 'Late' },
  { key: 'HALF_DAY', titleAr: 'نص يوم (خصم ساعات)', titleEn: 'Half Day (Hours Deduction)' },
  { key: 'NIGHT_SHIFT', titleAr: 'سهرة / وردية ليلية', titleEn: 'Night Shift' },
  { key: 'OVERNIGHT', titleAr: 'بيات', titleEn: 'Overnight Work' },
  { key: 'CUSTOM_WORK', titleAr: 'مأمورية / دوام خاص', titleEn: 'Custom Work / Mission' }
];

export const DEFAULT_SYMBOLS: CloudSymbolItem[] = [
  { code: '1', titleAr: 'حضور عادي', titleEn: 'Present', description: 'حاضر في الدوام (يُحسب إضافي تلقائياً في السبت والجمعة والإجازات)', colorHex: '#10B981', systemDefault: true, sortOrder: 1, category: 'PRESENT' },
  { code: '0', titleAr: 'غياب', titleEn: 'Absent', description: 'غائب بدون إذن مسبق', colorHex: '#EF4444', systemDefault: true, sortOrder: 2, category: 'ABSENT' },
  { code: 'V', titleAr: 'إجازة سنوية', titleEn: 'Annual Leave', description: 'إجازة سنوية مدفوعة', colorHex: '#3B82F6', systemDefault: true, sortOrder: 3, category: 'LEAVE_ANNUAL' },
  { code: 'C', titleAr: 'إجازة عارضة', titleEn: 'Casual Leave', description: 'إجازة عارضة طارئة', colorHex: '#0EA5E9', systemDefault: true, sortOrder: 4, category: 'LEAVE_CASUAL' },
  { code: 'S', titleAr: 'إجازة مرضية', titleEn: 'Sick Leave', description: 'إجازة بعذر طبي معتمد', colorHex: '#F59E0B', systemDefault: true, sortOrder: 5, category: 'LEAVE_SICK' },
  { code: 'FH', titleAr: 'إجازة مصنع', titleEn: 'Factory Holiday', description: 'إجازة رسمية خاصة بالمصنع/الشركة', colorHex: '#64748B', systemDefault: true, sortOrder: 6, category: 'LEAVE_FACTORY' },
  { code: 'O', titleAr: 'سهرة', titleEn: 'Night Shift', description: 'سهرة 3 ساعات (1.70 + 1.35 + 1.35) + وجبة', colorHex: '#6366F1', systemDefault: true, sortOrder: 7, category: 'NIGHT_SHIFT' },
  { code: 'Ns', titleAr: 'بيات', titleEn: 'Overnight Work', description: 'بيات 25.5 ساعة إضافية بدون وجبة', colorHex: '#7C3AED', systemDefault: true, sortOrder: 8, category: 'OVERNIGHT' },
  { code: 'L', titleAr: 'تأخير', titleEn: 'Late', description: 'تأخر عن موعد الحضور أو انصراف مبكر (يُخصم تلقائياً)', colorHex: '#EA580C', systemDefault: true, sortOrder: 9, category: 'LATE' },
  { code: 'HD', titleAr: 'نص يوم', titleEn: 'Half Day', description: 'عمل نصف يوم أو ساعات محددة (يُخصم فرق الساعات تلقائياً)', colorHex: '#EC4899', systemDefault: true, sortOrder: 10, category: 'HALF_DAY' },
  { code: 'OFF', titleAr: 'راحة أسبوعية', titleEn: 'Rest Day', description: 'عطلة أسبوعية غير مدفوعة كإضافي', colorHex: '#94A3B8', systemDefault: true, sortOrder: 11, category: 'REST' }
];

export function ensureDefaultSymbols(symbols?: CloudSymbolItem[]): CloudSymbolItem[] {
  if (!symbols || symbols.length === 0) return DEFAULT_SYMBOLS;
  const hasHd = symbols.some(
    (s) => s.category === 'HALF_DAY' || s.code.trim().toUpperCase() === 'HD'
  );
  if (hasHd) return symbols;
  const hd = DEFAULT_SYMBOLS.find((s) => s.code === 'HD')!;
  const next = [...symbols];
  const offIdx = next.findIndex((s) => s.code.trim().toUpperCase() === 'OFF');
  if (offIdx >= 0) next.splice(offIdx, 0, hd);
  else next.push(hd);
  return next.map((s, idx) => ({ ...s, sortOrder: idx + 1 }));
}

export function createDefaultSalaryProfile(employeeCode = ADMIN_CODE): SalaryProfile {
  return {
    employeeCode,
    basicSalary: 0,
    socialInsurance: 0,
    fixedAllowances: 0,
    workAllowance: 0,
    mealAllowance: 0,
    specialAllowance: 0,
    attendanceBonus: 0,
    otherFixedEarnings: 0,
    otherDeductions: 0,
    monthlyWorkingHours: 240,
    nightShiftHours: 3,
    nightShiftMultipliers: '1.70,1.35,1.35',
    overtimeMealAmount: 85,
    saturdayHours: 16,
    saturdayNightHours: 22,
    overnightHours: 25.5,
    fridayCalcMode: 'HOURS_MULTIPLIER',
    fridayHours: 0,
    fridayMultiplier: 0,
    fridayIncludeMeal: false,
    officialHolidayCalcMode: 'HOURS_MULTIPLIER',
    officialHolidayHours: 0,
    officialHolidayMultiplier: 0,
    officialHolidayIncludeMeal: false,
    taxYear: 2025,
    personalExemptionAnnual: 20000,
    customTaxBracketsJson: '',
    mealAllowanceTaxExempt: false,
    specialAllowanceTaxExempt: false,
    sickLeaveDeductionRate: 0.75,
    settingsLocked: false,
    clientUpdatedAt: 0
  };
}

export function defaultCategoryForCode(code: string): string {
  const c = code.trim();
  if (c === '1') return 'PRESENT';
  if (c === '0') return 'ABSENT';
  if (c === 'V') return 'LEAVE_ANNUAL';
  if (c === 'C') return 'LEAVE_CASUAL';
  if (c === 'S') return 'LEAVE_SICK';
  if (c === 'FH') return 'LEAVE_FACTORY';
  if (c === 'O') return 'NIGHT_SHIFT';
  if (c.toUpperCase() === 'NS' || c === 'ON') return 'OVERNIGHT';
  if (c === 'L') return 'LATE';
  if (c.toUpperCase() === 'HD') return 'HALF_DAY';
  if (c === 'OFF') return 'REST';
  return 'CUSTOM_WORK';
}

export function resolveCategoryForCode(code: string, symbols?: CloudSymbolItem[]): string {
  const target = code.trim().toUpperCase();
  const matched = symbols?.find((s) => s.code.trim().toUpperCase() === target);
  if (matched && matched.category && matched.category.trim()) {
    return matched.category;
  }
  return defaultCategoryForCode(code);
}

// Returns Java Calendar.DAY_OF_WEEK (1=Sunday..7=Saturday) to match Android & Firestore policy 1:1
export function getDayOfWeek(dateStr: string): number | null {
  const parts = dateStr.split('-').map(Number);
  if (parts.length !== 3 || parts.some((n) => !Number.isFinite(n))) return null;
  const [y, m, d] = parts;
  const dt = new Date(y, m - 1, d);
  if (Number.isNaN(dt.getTime())) return null;
  return dt.getDay() + 1;
}

export function isDateSaturday(dateStr: string): boolean {
  return getDayOfWeek(dateStr) === 7;
}

export function isHolidayOrRestDay(
  dateStr: string,
  weeklyRestDays: number[],
  holidays: CloudHolidayItem[]
): boolean {
  if (holidays.some((h) => isHolidayConfirmed(h) && holidayCoversDate(h, dateStr))) return true;
  const dow = getDayOfWeek(dateStr);
  return dow !== null && weeklyRestDays.includes(dow);
}

export function parseTimeMinutes(timeStr: string): number | null {
  const parts = timeStr.trim().split(':');
  if (parts.length !== 2) return null;
  const h = Number(parts[0].trim());
  const m = Number(parts[1].trim());
  if (!Number.isInteger(h) || !Number.isInteger(m)) return null;
  if (h < 0 || h > 23 || m < 0 || m > 59) return null;
  return h * 60 + m;
}

export function formatMinutesAsTime(totalMinutes: number): string {
  const norm = ((Math.round(totalMinutes) % 1440) + 1440) % 1440;
  const h = Math.floor(norm / 60);
  const m = norm % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

export function standardDailyWorkingMinutes(monthlyWorkingHours = 240): number {
  const eff = monthlyWorkingHours > 0 ? monthlyWorkingHours : 240;
  return Math.max(60, Math.round((eff / 30.0) * 60.0));
}

export function computeWorkedMinutes(checkInTime: string, checkOutTime: string): number | null {
  const inMins = parseTimeMinutes(checkInTime);
  const outMins = parseTimeMinutes(checkOutTime);
  if (inMins === null || outMins === null) return null;
  return outMins >= inMins ? outMins - inMins : outMins + 1440 - inMins;
}

export function calculateHalfDayMissedMinutes(
  checkInTime: string,
  checkOutTime: string,
  monthlyWorkingHours = 240,
  explicitDelayMinutes = 0
): number {
  const dailyTarget = standardDailyWorkingMinutes(monthlyWorkingHours);
  const worked = computeWorkedMinutes(checkInTime, checkOutTime);
  if (worked !== null) {
    return Math.max(0, dailyTarget - worked);
  }
  if (explicitDelayMinutes > 0) return explicitDelayMinutes;
  return Math.floor(dailyTarget / 2);
}

export function calculateLateMissedMinutes(
  checkInTime: string,
  checkOutTime: string,
  standardCheckInTime = '08:00',
  standardCheckOutTime = '17:00'
): number {
  const stdIn = parseTimeMinutes(standardCheckInTime);
  const stdOut = parseTimeMinutes(standardCheckOutTime);
  const inMins = parseTimeMinutes(checkInTime);
  const outMins = parseTimeMinutes(checkOutTime);
  let total = 0;
  if (inMins !== null && stdIn !== null && inMins > stdIn) total += inMins - stdIn;
  if (outMins !== null && stdOut !== null && outMins < stdOut) total += stdOut - outMins;
  return Math.max(0, total);
}

export function applyAutoOvertimeAndNightShift(
  record: CloudDayRecord,
  weeklyRestDays: number[] = [6, 7],
  holidays: CloudHolidayItem[] = [],
  standardCheckOutTime = '17:00',
  symbols: CloudSymbolItem[] = DEFAULT_SYMBOLS
): CloudDayRecord {
  const isRestOrHoliday = isHolidayOrRestDay(record.date, weeklyRestDays, holidays);
  const dow = getDayOfWeek(record.date);
  const isSaturdayCalendar = dow === 7;
  const isFridayCalendar = dow === 6;
  const isOfficialHolidayCalendar = holidays.some((h) => isHolidayConfirmed(h) && holidayCoversDate(h, record.date));

  const symCat = resolveCategoryForCode(record.status, symbols);
  const isHalfDay = symCat === 'HALF_DAY' || record.status.trim().toUpperCase() === 'HD';
  const isAbsentOrLeave =
    ABSENT_OR_LEAVE_CATEGORIES.has(symCat) ||
    ['0', 'OFF', 'S', 'V', 'C', 'FH'].includes(record.status);
  const isAttended = !isAbsentOrLeave && record.status.trim().length > 0;

  const isOvernight =
    !isAbsentOrLeave &&
    !isHalfDay &&
    (symCat === 'OVERNIGHT' ||
      record.status.trim().toLowerCase() === 'ns' ||
      record.status === 'ON' ||
      record.overnightWork);
  const isSaturday =
    !isAbsentOrLeave &&
    !isHalfDay &&
    !isOvernight &&
    (record.status === 'SAT' ||
      record.saturdayWork ||
      (isSaturdayCalendar && isAttended && record.status !== 'FRI' && record.status !== 'OH'));
  const isOfficialHoliday =
    !isAbsentOrLeave &&
    !isHalfDay &&
    !isOvernight &&
    !isSaturday &&
    (record.status === 'OH' ||
      record.officialHolidayWork ||
      (isOfficialHolidayCalendar && isAttended && record.status !== 'FRI'));
  const isFriday =
    !isAbsentOrLeave &&
    !isHalfDay &&
    !isOvernight &&
    !isSaturday &&
    !isOfficialHoliday &&
    (record.status === 'FRI' || record.fridayWork || (isFridayCalendar && isAttended));

  const checkOutMins = parseTimeMinutes(record.checkOutTime);
  const standardOutMins = parseTimeMinutes(standardCheckOutTime);
  const isAfterCheckOut =
    isAttended &&
    !isHalfDay &&
    checkOutMins !== null &&
    standardOutMins !== null &&
    checkOutMins > standardOutMins;

  const autoNightShift =
    !isOvernight &&
    !isAbsentOrLeave &&
    !isHalfDay &&
    (isAfterCheckOut ||
      record.hasNightShift ||
      record.nightShiftHours > 0 ||
      symCat === 'NIGHT_SHIFT' ||
      record.status === 'O');
  const nightDaysCount = autoNightShift ? 1 : 0;

  let autoOvertime = false;
  if (isAbsentOrLeave) autoOvertime = false;
  else if (isHalfDay) autoOvertime = record.hasOvertime || record.overtimeHours > 0;
  else if (isOvernight || isSaturday || isFriday || isOfficialHoliday) autoOvertime = true;
  else if (isRestOrHoliday && isAttended) autoOvertime = true;
  else autoOvertime = record.hasOvertime || record.overtimeHours > 0 || record.status === 'OT';

  const otDaysCount = autoOvertime ? 1 : 0;

  return {
    ...record,
    holidayDay: isRestOrHoliday,
    hasOvertime: autoOvertime,
    overtimeDaysCount: otDaysCount,
    hasNightShift: autoNightShift,
    nightShiftDaysCount: nightDaysCount,
    overnightWork: isOvernight,
    saturdayWork: isSaturday,
    fridayWork: isFriday,
    officialHolidayWork: isOfficialHoliday
  };
}

export function parseNightShiftMultipliers(profile: SalaryProfile): number[] {
  const parsed = (profile.nightShiftMultipliers || '')
    .split(',')
    .map((s) => Number(s.trim()))
    .filter((n) => Number.isFinite(n) && n > 0);
  if (parsed.length > 0) {
    return parsed.slice(0, Math.max(1, profile.nightShiftHours || 3));
  }
  return [1.7, 1.35, 1.35];
}

function calculateConfigurableSpecialDayPay(
  hourlyRate: number,
  dailyBaseRate: number,
  mode: string,
  hours: number,
  multiplier: number
): [number, number] {
  if (mode === 'HOURS_MULTIPLIER') {
    return [hours, hourlyRate * hours * multiplier];
  }
  if (mode === 'FIXED_HOURS') {
    return [hours, hourlyRate * hours];
  }
  if (mode === 'DAY_MULTIPLE') {
    return [hours, dailyBaseRate * multiplier];
  }
  return [0, 0];
}

export function snapshotToProfile(snap: MonthlySalarySnapshot): SalaryProfile {
  return {
    employeeCode: snap.employeeCode,
    basicSalary: snap.basicSalary,
    socialInsurance: snap.socialInsurance,
    fixedAllowances: snap.fixedAllowances,
    workAllowance: snap.workAllowance,
    mealAllowance: snap.mealAllowance,
    specialAllowance: snap.specialAllowance,
    attendanceBonus: snap.attendanceBonus,
    otherFixedEarnings: snap.otherFixedEarnings,
    otherDeductions: snap.otherDeductions,
    monthlyWorkingHours: snap.monthlyWorkingHours,
    nightShiftHours: snap.nightShiftHours,
    nightShiftMultipliers: snap.nightShiftMultipliers,
    overtimeMealAmount: snap.overtimeMealAmount,
    saturdayHours: snap.saturdayHours,
    saturdayNightHours: snap.saturdayNightHours,
    overnightHours: snap.overnightHours,
    fridayCalcMode: snap.fridayCalcMode,
    fridayHours: snap.fridayHours,
    fridayMultiplier: snap.fridayMultiplier,
    fridayIncludeMeal: snap.fridayIncludeMeal,
    officialHolidayCalcMode: snap.officialHolidayCalcMode,
    officialHolidayHours: snap.officialHolidayHours,
    officialHolidayMultiplier: snap.officialHolidayMultiplier,
    officialHolidayIncludeMeal: snap.officialHolidayIncludeMeal,
    taxYear: snap.taxYear,
    personalExemptionAnnual: snap.personalExemptionAnnual,
    customTaxBracketsJson: snap.customTaxBracketsJson,
    mealAllowanceTaxExempt: snap.mealAllowanceTaxExempt,
    specialAllowanceTaxExempt: snap.specialAllowanceTaxExempt,
    sickLeaveDeductionRate: snap.sickLeaveDeductionRate ?? 0.75,
    settingsLocked: false,
    clientUpdatedAt: snap.clientUpdatedAt
  };
}

export function resolveSalaryProfileForCode(
  targetCode: string,
  profiles: SalaryProfile[],
  fallbackBasicSalary = 0
): SalaryProfile {
  const scope = salaryScopeCodeForEmployee(targetCode);
  const template =
    profiles.find((p) => p.employeeCode === ADMIN_CODE) ??
    createDefaultSalaryProfile(ADMIN_CODE);
  if (scope === ADMIN_CODE) return template;
  const specific = profiles.find((p) => normalizeEmployeeCode(p.employeeCode) === scope);
  if (specific) return specific;
  return {
    ...template,
    employeeCode: scope,
    basicSalary: fallbackBasicSalary > 0 ? fallbackBasicSalary : template.basicSalary
  };
}

export function calculateMonthlyPayroll(params: {
  month: string;
  profile: SalaryProfile;
  records: CloudDayRecord[];
  customItems?: SalaryItem[];
  holidays?: CloudHolidayItem[];
  weeklyRestDays?: number[];
  standardCheckOutTime?: string;
  snapshot?: MonthlySalarySnapshot | null;
  priorMonthsIncomeAfterInsurance?: number[];
  priorMonthsTaxPaid?: number;
  symbols?: CloudSymbolItem[];
  standardCheckInTime?: string;
}): MonthlyPayrollBreakdown {
  const {
    month,
    profile,
    records,
    customItems = [],
    holidays = [],
    weeklyRestDays = [6, 7],
    standardCheckOutTime = '17:00',
    snapshot = null,
    priorMonthsIncomeAfterInsurance = [],
    priorMonthsTaxPaid = 0,
    symbols = DEFAULT_SYMBOLS,
    standardCheckInTime = '08:00'
  } = params;

  const activeProfile = snapshot && snapshot.finalized ? snapshotToProfile(snapshot) : profile;
  const workingHours = activeProfile.monthlyWorkingHours > 0 ? activeProfile.monthlyWorkingHours : 240.0;
  const hourlyRate = activeProfile.basicSalary > 0 ? activeProfile.basicSalary / workingHours : 0.0;
  const dailyBaseRate = activeProfile.basicSalary > 0 ? activeProfile.basicSalary / 30.0 : 0.0;

  const nightMultipliers = parseNightShiftMultipliers(activeProfile);
  const nightWeightSum = nightMultipliers.reduce((a, b) => a + b, 0);
  const nightHoursPerShift = nightMultipliers.length;

  let presentDays = 0;
  let absentDays = 0;
  let annualLeaveDays = 0;
  let casualLeaveDays = 0;
  let sickDays = 0;
  let sickBillableDays = 0;
  let factoryHolidayDays = 0;
  let lateDays = 0;
  let lateMinutesTotal = 0;
  let halfDays = 0;
  let halfDayMissedMinutesTotal = 0;
  let actualWorkingDays = 0;

  let nightShiftCount = 0;
  let nightShiftHours = 0.0;
  let nightShiftPay = 0.0;

  let saturdayCount = 0;
  let saturdayHours = 0.0;
  let saturdayPay = 0.0;

  let saturdayWithNightCount = 0;
  let saturdayWithNightHours = 0.0;
  let saturdayWithNightPay = 0.0;

  let overnightCount = 0;
  let overnightHours = 0.0;
  let overnightPay = 0.0;

  let fridayWorkCount = 0;
  let fridayWorkHours = 0.0;
  let fridayWorkPay = 0.0;

  let officialHolidayWorkCount = 0;
  let officialHolidayWorkHours = 0.0;
  let officialHolidayWorkPay = 0.0;

  let regularOvertimeHours = 0.0;
  let regularOvertimePay = 0.0;

  let overtimeMealsCount = 0;

  // Deduplicate strictly one record per date
  const byDate = new Map<string, CloudDayRecord>();
  for (const r of records) {
    byDate.set(r.date, r);
  }

  for (const raw of byDate.values()) {
    const rec = applyAutoOvertimeAndNightShift(
      raw,
      weeklyRestDays,
      holidays,
      standardCheckOutTime,
      symbols
    );

    const symCat = resolveCategoryForCode(rec.status, symbols);
    const isHalfDay = symCat === 'HALF_DAY' || rec.status.trim().toUpperCase() === 'HD';
    const isAbsentOrLeave =
      ABSENT_OR_LEAVE_CATEGORIES.has(symCat) ||
      ['0', 'OFF', 'S', 'V', 'C', 'FH'].includes(rec.status);

    switch (symCat) {
      case 'PRESENT':
        presentDays++;
        actualWorkingDays++;
        break;
      case 'ABSENT':
        absentDays++;
        break;
      case 'LEAVE_ANNUAL':
        annualLeaveDays++;
        break;
      case 'LEAVE_CASUAL':
        casualLeaveDays++;
        break;
      case 'LEAVE_SICK':
        sickDays++;
        if (!isHolidayOrRestDay(rec.date, weeklyRestDays, holidays)) {
          sickBillableDays++;
        }
        break;
      case 'LEAVE_FACTORY':
        factoryHolidayDays++;
        break;
      case 'LATE': {
        lateDays++;
        const effLate =
          rec.delayMinutes > 0
            ? rec.delayMinutes
            : calculateLateMissedMinutes(
                rec.checkInTime,
                rec.checkOutTime,
                standardCheckInTime,
                standardCheckOutTime
              );
        lateMinutesTotal += effLate;
        actualWorkingDays++;
        break;
      }
      case 'HALF_DAY':
        halfDays++;
        halfDayMissedMinutesTotal += calculateHalfDayMissedMinutes(
          rec.checkInTime,
          rec.checkOutTime,
          workingHours,
          rec.delayMinutes
        );
        actualWorkingDays++;
        break;
      case 'REST':
        break;
      default:
        if (!isAbsentOrLeave) actualWorkingDays++;
        break;
    }

    const isOvernight =
      !isAbsentOrLeave &&
      !isHalfDay &&
      (symCat === 'OVERNIGHT' ||
        rec.status.trim().toLowerCase() === 'ns' ||
        rec.status === 'ON' ||
        rec.overnightWork);
    const isSaturdayWork =
      !isAbsentOrLeave &&
      !isHalfDay &&
      !isOvernight &&
      (rec.status === 'SAT' ||
        rec.saturdayWork ||
        (isDateSaturday(rec.date) &&
          (['PRESENT', 'NIGHT_SHIFT', 'LATE'].includes(symCat) ||
            ['1', 'OT', 'O', 'L'].includes(rec.status))));
    const isFridayWork =
      !isAbsentOrLeave && !isHalfDay && !isOvernight && !isSaturdayWork && (rec.status === 'FRI' || rec.fridayWork);
    const isOfficialHolidayWork =
      !isAbsentOrLeave &&
      !isHalfDay &&
      !isOvernight &&
      !isSaturdayWork &&
      (rec.status === 'OH' || rec.officialHolidayWork);
    const hasNight =
      !isAbsentOrLeave &&
      !isHalfDay &&
      (symCat === 'NIGHT_SHIFT' || rec.status === 'O' || rec.hasNightShift);

    if (isOvernight) {
      overnightCount++;
      const hrs = activeProfile.overnightHours;
      overnightHours += hrs;
      overnightPay += hourlyRate * hrs;
      // البيات 25.5 ساعة بدون بدل وجبة
    } else if (isSaturdayWork) {
      if (hasNight) {
        saturdayWithNightCount++;
        const hrs = activeProfile.saturdayNightHours; // 22.0
        saturdayWithNightHours += hrs;
        saturdayWithNightPay += hourlyRate * hrs;
        overtimeMealsCount++; // وجبة واحدة فقط
      } else {
        saturdayCount++;
        const hrs = activeProfile.saturdayHours; // 16.0
        saturdayHours += hrs;
        saturdayPay += hourlyRate * hrs;
        overtimeMealsCount++; // وجبة واحدة
      }
    } else if (isFridayWork) {
      fridayWorkCount++;
      const [hrs, pay] = calculateConfigurableSpecialDayPay(
        hourlyRate,
        dailyBaseRate,
        activeProfile.fridayCalcMode,
        activeProfile.fridayHours,
        activeProfile.fridayMultiplier
      );
      fridayWorkHours += hrs;
      fridayWorkPay += pay;
      if (activeProfile.fridayIncludeMeal) overtimeMealsCount++;
      if (hasNight) {
        nightShiftCount++;
        nightShiftHours += nightHoursPerShift;
        nightShiftPay += hourlyRate * nightWeightSum;
        if (!activeProfile.fridayIncludeMeal) overtimeMealsCount++;
      }
    } else if (isOfficialHolidayWork) {
      officialHolidayWorkCount++;
      const [hrs, pay] = calculateConfigurableSpecialDayPay(
        hourlyRate,
        dailyBaseRate,
        activeProfile.officialHolidayCalcMode,
        activeProfile.officialHolidayHours,
        activeProfile.officialHolidayMultiplier
      );
      officialHolidayWorkHours += hrs;
      officialHolidayWorkPay += pay;
      if (activeProfile.officialHolidayIncludeMeal) overtimeMealsCount++;
      if (hasNight) {
        nightShiftCount++;
        nightShiftHours += nightHoursPerShift;
        nightShiftPay += hourlyRate * nightWeightSum;
        if (!activeProfile.officialHolidayIncludeMeal) overtimeMealsCount++;
      }
    } else if (hasNight) {
      nightShiftCount++;
      nightShiftHours += nightHoursPerShift;
      nightShiftPay += hourlyRate * nightWeightSum;
      overtimeMealsCount++;
      if (rec.hasOvertime && rec.overtimeHours > 0 && rec.status !== 'OT') {
        regularOvertimeHours += rec.overtimeHours;
        regularOvertimePay += hourlyRate * rec.overtimeHours;
      }
    } else if (rec.hasOvertime || rec.status === 'OT') {
      const hrs = rec.overtimeHours > 0 ? rec.overtimeHours : 0.0;
      if (hrs > 0) {
        regularOvertimeHours += hrs;
        regularOvertimePay += hourlyRate * hrs;
      }
    }
  }

  const overtimeMealsAmount = overtimeMealsCount * activeProfile.overtimeMealAmount;
  const totalOvertimeHours =
    nightShiftHours +
    saturdayHours +
    saturdayWithNightHours +
    overnightHours +
    fridayWorkHours +
    officialHolidayWorkHours +
    regularOvertimeHours;
  const totalOvertimePayExcludingMeals =
    nightShiftPay +
    saturdayPay +
    saturdayWithNightPay +
    overnightPay +
    fridayWorkPay +
    officialHolidayWorkPay +
    regularOvertimePay;
  const totalOvertimePayIncludingMeals = totalOvertimePayExcludingMeals + overtimeMealsAmount;

  const targetScope = salaryScopeCodeForEmployee(activeProfile.employeeCode);
  const applicableItems = customItems.filter((item) => {
    const itemScope = (item.employeeCode || 'ALL').trim().toUpperCase();
    const matchesEmployee =
      itemScope === 'ALL' || targetScope === ADMIN_CODE || itemScope === targetScope;
    const matchesMonth = !item.monthScope?.trim() || item.monthScope === month;
    return item.enabled && matchesEmployee && matchesMonth;
  });

  const evaluateItemAmount = (item: SalaryItem): number => {
    switch (item.calculationMethod) {
      case 'PERCENT_OF_BASIC':
        return activeProfile.basicSalary * (item.amount / 100.0);
      case 'PER_ATTENDED_DAY':
        return item.amount * actualWorkingDays;
      case 'PER_HOUR':
        return item.amount * totalOvertimeHours;
      default:
        return item.amount;
    }
  };

  let customTaxableEarnings = 0.0;
  let customExemptEarnings = 0.0;
  let bonusesTotal = 0.0;
  let priorDuesTotal = 0.0;
  let customDeductionsTotal = 0.0;

  for (const item of applicableItems) {
    const valAmount = evaluateItemAmount(item);
    if (item.deduction || item.category === 'DEDUCTION') {
      customDeductionsTotal += valAmount;
    } else {
      if (item.category === 'BONUS') bonusesTotal += valAmount;
      else if (item.category === 'PRIOR_DUES') priorDuesTotal += valAmount;

      if (item.taxable) customTaxableEarnings += valAmount;
      else customExemptEarnings += valAmount;
    }
  }

  const coreFixedTaxable =
    activeProfile.basicSalary +
    activeProfile.fixedAllowances +
    activeProfile.workAllowance +
    activeProfile.attendanceBonus +
    activeProfile.otherFixedEarnings +
    (!activeProfile.mealAllowanceTaxExempt ? activeProfile.mealAllowance : 0.0) +
    (!activeProfile.specialAllowanceTaxExempt ? activeProfile.specialAllowance : 0.0);

  const coreFixedExempt =
    (activeProfile.mealAllowanceTaxExempt ? activeProfile.mealAllowance : 0.0) +
    (activeProfile.specialAllowanceTaxExempt ? activeProfile.specialAllowance : 0.0);

  const grossSalary =
    activeProfile.basicSalary +
    activeProfile.fixedAllowances +
    activeProfile.workAllowance +
    activeProfile.mealAllowance +
    activeProfile.specialAllowance +
    activeProfile.attendanceBonus +
    activeProfile.otherFixedEarnings +
    totalOvertimePayIncludingMeals +
    customTaxableEarnings +
    customExemptEarnings;

  const absenceDeduction = absentDays * dailyBaseRate;
  const lateDeduction = (lateMinutesTotal / 60.0) * hourlyRate;
  const halfDayDeduction = (halfDayMissedMinutesTotal / 60.0) * hourlyRate;
  const rawSickRate = activeProfile.sickLeaveDeductionRate;
  const sickRate =
    typeof rawSickRate === 'number' && Number.isFinite(rawSickRate)
      ? Math.min(1, Math.max(0, rawSickRate))
      : 0.75;
  const sickNonDeductibleDays = Math.max(0, sickDays - sickBillableDays);
  const sickDeductionRatePercent = sickRate * 100.0;
  const sickDeduction = sickBillableDays * dailyBaseRate * sickRate;
  const attendanceDeductions = absenceDeduction + lateDeduction + halfDayDeduction + sickDeduction;

  const totalTaxableEarnings =
    coreFixedTaxable + totalOvertimePayIncludingMeals + customTaxableEarnings;
  const totalExemptEarnings = coreFixedExempt + customExemptEarnings;

  const effectiveGrossForTax = Math.max(0.0, grossSalary - attendanceDeductions);
  const effectiveTaxableForTax = Math.max(0.0, totalTaxableEarnings - attendanceDeductions);

  const taxDetail = calculateMonthlyPayrollTax({
    taxYear: activeProfile.taxYear,
    monthlyGrossIncome: effectiveGrossForTax,
    monthlyTaxableEarnings: effectiveTaxableForTax,
    monthlyTaxExemptEarnings: totalExemptEarnings,
    monthlyDeductibleInsurance: activeProfile.socialInsurance,
    annualPersonalExemption: activeProfile.personalExemptionAnnual,
    customBracketsJson: activeProfile.customTaxBracketsJson,
    priorMonthsIncomeAfterInsurance,
    priorMonthsTaxPaid
  });

  const monthlyTax = taxDetail.monthlyTax;
  const totalDeductions =
    attendanceDeductions +
    activeProfile.socialInsurance +
    monthlyTax +
    activeProfile.otherDeductions +
    customDeductionsTotal;
  const netSalary = Math.max(0.0, grossSalary - totalDeductions);

  return {
    month,
    profile: activeProfile,
    hourlyRate,
    presentDays,
    absentDays,
    annualLeaveDays,
    casualLeaveDays,
    sickDays,
    factoryHolidayDays,
    lateDays,
    lateMinutesTotal,
    actualWorkingDays,
    nightShiftCount,
    nightShiftHours,
    nightShiftPay,
    saturdayCount,
    saturdayHours,
    saturdayPay,
    saturdayWithNightCount,
    saturdayWithNightHours,
    saturdayWithNightPay,
    overnightCount,
    overnightHours,
    overnightPay,
    fridayWorkCount,
    fridayWorkHours,
    fridayWorkPay,
    officialHolidayWorkCount,
    officialHolidayWorkHours,
    officialHolidayWorkPay,
    regularOvertimeHours,
    regularOvertimePay,
    totalOvertimeHours,
    totalOvertimePayExcludingMeals,
    overtimeMealsCount,
    overtimeMealsAmount,
    totalOvertimePayIncludingMeals,
    basicSalary: activeProfile.basicSalary,
    fixedAllowances: activeProfile.fixedAllowances,
    workAllowance: activeProfile.workAllowance,
    fixedMealAllowance: activeProfile.mealAllowance,
    specialAllowance: activeProfile.specialAllowance,
    attendanceBonus: activeProfile.attendanceBonus,
    otherFixedEarnings: activeProfile.otherFixedEarnings,
    customTaxableEarnings,
    customExemptEarnings,
    bonusesTotal,
    priorDuesTotal,
    grossSalary,
    socialInsurance: activeProfile.socialInsurance,
    customDeductionsTotal,
    otherDeductions: activeProfile.otherDeductions,
    taxDetail,
    monthlyTax,
    totalDeductions,
    netSalary,
    dailyBaseRate,
    absenceDeduction,
    lateDeduction,
    halfDays,
    halfDayMissedMinutesTotal,
    halfDayDeduction,
    sickBillableDays,
    sickNonDeductibleDays,
    sickDeductionRatePercent,
    sickDeduction,
    isSnapshotFinalized: snapshot?.finalized ?? false,
    actualGrossSalary: snapshot?.actualGrossSalary,
    actualSocialInsurance: snapshot?.actualSocialInsurance,
    actualTax: snapshot?.actualTax,
    actualNetSalary: snapshot?.actualNetSalary
  };
}

export function calculateEmployeeMonthlySummary(params: {
  account: CloudEmployeeAccount;
  month: string;
  records: CloudDayRecord[];
  weeklyRestDays?: number[];
  holidays?: CloudHolidayItem[];
  standardCheckOutTime?: string;
  salaryProfile?: SalaryProfile | null;
  symbols?: CloudSymbolItem[];
  standardCheckInTime?: string;
}): MonthlyEmployeeSummary {
  const {
    account,
    month,
    records,
    weeklyRestDays = [6, 7],
    holidays = [],
    standardCheckOutTime = '17:00',
    salaryProfile = null,
    symbols = DEFAULT_SYMBOLS,
    standardCheckInTime = '08:00'
  } = params;

  let presentDays = 0;
  let absentDays = 0;
  let sickDays = 0;
  let vacationDays = 0;
  let casualLeaveDays = 0;
  let factoryHolidayDays = 0;
  let lateDays = 0;
  let lateMinutesTotal = 0;
  let halfDays = 0;
  let halfDayMissedMinutesTotal = 0;
  let nightShiftDaysCount = 0;
  let nightShiftHoursTotal = 0.0;
  let overtimeDaysCount = 0;
  let overtimeHoursTotal = 0.0;
  let actualWorkingDays = 0;
  let overnightDays = 0;
  let saturdayDays = 0;
  let saturdayWithNightDays = 0;
  let fridayWorkDays = 0;
  let officialHolidayWorkDays = 0;

  const workingHours = salaryProfile && salaryProfile.monthlyWorkingHours > 0 ? salaryProfile.monthlyWorkingHours : 240.0;

  const payroll =
    salaryProfile && salaryProfile.basicSalary > 0
      ? calculateMonthlyPayroll({
          month,
          profile: salaryProfile,
          records,
          holidays,
          weeklyRestDays,
          standardCheckOutTime,
          symbols,
          standardCheckInTime
        })
      : null;

  for (const rawRecord of records) {
    const rec = applyAutoOvertimeAndNightShift(
      rawRecord,
      weeklyRestDays,
      holidays,
      standardCheckOutTime,
      symbols
    );
    const symCat = resolveCategoryForCode(rec.status, symbols);
    const isAbsentOrLeave =
      ABSENT_OR_LEAVE_CATEGORIES.has(symCat) ||
      ['0', 'OFF', 'S', 'V', 'C', 'FH'].includes(rec.status);

    switch (symCat) {
      case 'PRESENT':
        presentDays++;
        actualWorkingDays++;
        break;
      case 'ABSENT':
        absentDays++;
        break;
      case 'LEAVE_SICK':
        sickDays++;
        break;
      case 'LEAVE_ANNUAL':
        vacationDays++;
        break;
      case 'LEAVE_CASUAL':
        casualLeaveDays++;
        break;
      case 'LEAVE_FACTORY':
        factoryHolidayDays++;
        break;
      case 'LATE': {
        lateDays++;
        const effLate =
          rec.delayMinutes > 0
            ? rec.delayMinutes
            : calculateLateMissedMinutes(
                rec.checkInTime,
                rec.checkOutTime,
                standardCheckInTime,
                standardCheckOutTime
              );
        lateMinutesTotal += effLate;
        actualWorkingDays++;
        break;
      }
      case 'HALF_DAY':
        halfDays++;
        halfDayMissedMinutesTotal += calculateHalfDayMissedMinutes(
          rec.checkInTime,
          rec.checkOutTime,
          workingHours,
          rec.delayMinutes
        );
        actualWorkingDays++;
        break;
      case 'REST':
        break;
      default:
        if (!isAbsentOrLeave) actualWorkingDays++;
        break;
    }

    if (rec.overnightWork) {
      overnightDays++;
      overtimeDaysCount++;
      overtimeHoursTotal += salaryProfile?.overnightHours ?? 25.5;
    } else if (rec.saturdayWork) {
      overtimeDaysCount++;
      if (rec.hasNightShift) {
        saturdayWithNightDays++;
        overtimeHoursTotal += salaryProfile?.saturdayNightHours ?? 22.0;
      } else {
        saturdayDays++;
        overtimeHoursTotal += salaryProfile?.saturdayHours ?? 16.0;
      }
    } else if (rec.fridayWork) {
      fridayWorkDays++;
      overtimeDaysCount++;
      overtimeHoursTotal += salaryProfile?.fridayHours ?? 0.0;
      if (rec.hasNightShift) {
        nightShiftDaysCount++;
        nightShiftHoursTotal += salaryProfile?.nightShiftHours ?? 3.0;
      }
    } else if (rec.officialHolidayWork) {
      officialHolidayWorkDays++;
      overtimeDaysCount++;
      overtimeHoursTotal += salaryProfile?.officialHolidayHours ?? 0.0;
      if (rec.hasNightShift) {
        nightShiftDaysCount++;
        nightShiftHoursTotal += salaryProfile?.nightShiftHours ?? 3.0;
      }
    } else {
      if (rec.hasOvertime || rec.overtimeDaysCount > 0 || rec.status === 'OT') {
        const hrs = rec.overtimeHours > 0 ? rec.overtimeHours : 0.0;
        if (hrs > 0) {
          overtimeDaysCount++;
          overtimeHoursTotal += hrs;
        }
      }
      if (rec.hasNightShift || rec.nightShiftDaysCount > 0 || rec.status === 'O') {
        nightShiftDaysCount++;
        nightShiftHoursTotal += rec.nightShiftHours > 0 ? rec.nightShiftHours : 3.0;
      }
    }
  }

  const estOvertimePay = payroll
    ? payroll.totalOvertimePayExcludingMeals - payroll.nightShiftPay
    : 0;
  const estNightShiftPay = payroll ? payroll.nightShiftPay : 0;

  return {
    account,
    month,
    presentDays,
    absentDays,
    sickDays,
    vacationDays,
    casualLeaveDays,
    factoryHolidayDays,
    lateDays,
    lateMinutesTotal,
    nightShiftDays: payroll?.nightShiftCount ?? nightShiftDaysCount,
    nightShiftHoursTotal: payroll?.nightShiftHours ?? nightShiftHoursTotal,
    overtimeDays: overtimeDaysCount,
    overtimeHoursTotal: payroll?.totalOvertimeHours ?? overtimeHoursTotal,
    actualWorkingDays,
    totalRecordedDays: records.length,
    estimatedOvertimePay: estOvertimePay,
    estimatedNightShiftPay: estNightShiftPay,
    overnightDays,
    saturdayDays,
    saturdayWithNightDays,
    fridayWorkDays,
    officialHolidayWorkDays,
    totalMealsAmount: payroll?.overtimeMealsAmount ?? 0,
    halfDays: payroll?.halfDays ?? halfDays,
    halfDayMissedMinutesTotal: payroll?.halfDayMissedMinutesTotal ?? halfDayMissedMinutesTotal
  };
}
