export type RoleType = 'ADMIN' | 'EMPLOYEE';
export type SymbolCategory =
  | 'PRESENT'
  | 'ABSENT'
  | 'LEAVE_ANNUAL'
  | 'LEAVE_CASUAL'
  | 'LEAVE_SICK'
  | 'LEAVE_FACTORY'
  | 'NIGHT_SHIFT'
  | 'OVERNIGHT'
  | 'LATE'
  | 'HALF_DAY'
  | 'REST'
  | 'CUSTOM_WORK';

export type FridayHolidayCalcMode = 'HOURS_MULTIPLIER' | 'FIXED_HOURS' | 'DAY_MULTIPLE' | 'NONE';
export type SalaryItemCategory = 'EARNING' | 'BONUS' | 'PRIOR_DUES' | 'DEDUCTION';
export type SalaryCalculationMethod = 'FIXED_AMOUNT' | 'PERCENT_OF_BASIC' | 'PER_ATTENDED_DAY' | 'PER_HOUR';
export type CommentStatus = 'PENDING' | 'REVIEWED' | 'RESOLVED';
export type LeaveType = string;
export type LeaveRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface CloudLeaveRequest {
  id: string;
  employeeCode: string;
  employeeName: string;
  employeeUid: string;
  startDate: string; // YYYY-MM-DD
  endDate: string; // YYYY-MM-DD
  daysCount?: number;
  deductedDays?: number;
  weekendDaysCount?: number;
  officialHolidayDaysCount?: number;
  leaveType: LeaveType;
  reason: string;
  attachmentImageBase64?: string;
  status: LeaveRequestStatus;
  adminReply: string;
  reviewedByUid?: string;
  reviewedByName?: string;
  reviewedAtMs?: number;
  exceptionOverride?: boolean;
  lastEditedByName?: string;
  lastEditedAtMs?: number;
  editHistory?: string;
  createdByRole?: 'EMPLOYEE' | 'ADMIN';
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudLeaveBalance {
  balanceKey?: string;
  employeeCode: string;
  year: number;
  annualQuota: number;
  casualQuota: number;
  updatedByName?: string;
  updatedAtMs?: number;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudLeaveAdjustment {
  id: string;
  employeeCode: string;
  year: number;
  leaveType: string;
  deltaDays: number;
  reason: string;
  adjustmentDate: string;
  adminName: string;
  clientCreatedAt?: number;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudEmployeeAccount {
  employeeCode: string;
  localEmployeeId: number;
  employeeName: string;
  department: string;
  jobTitle: string;
  active: boolean;
  claimedUid: string;
  passwordHash: string;
  resetVersion: number;
  canEditSalary?: boolean;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudUserLink {
  userId: string;
  role: RoleType;
  employeeCode: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudDayRecord {
  date: string; // YYYY-MM-DD
  status: string;
  checkInTime: string;
  checkOutTime: string;
  holidayDay: boolean;
  hasOvertime: boolean;
  overtimeHours: number;
  overtimeDaysCount: number;
  hasNightShift: boolean;
  nightShiftHours: number;
  nightShiftDaysCount: number;
  overnightWork: boolean;
  saturdayWork: boolean;
  fridayWork: boolean;
  officialHolidayWork: boolean;
  delayMinutes: number;
  note: string;
  updatedAt: number;
}

export interface CloudEmployeeMonth {
  id?: string;
  employeeCode: string;
  employeeName: string;
  month: string; // YYYY-MM
  records: CloudDayRecord[];
  updatedByAdminUid: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudDayComment {
  id: string;
  employeeCode: string;
  employeeName: string;
  employeeUid: string;
  date: string;
  month: string;
  commentText: string;
  adminReply: string;
  status: CommentStatus;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export type HolidayType = 'NATIONAL' | 'RELIGIOUS' | 'COMPANY_EXCEPTIONAL' | 'SHIFTED';
export type HolidayStatus = 'CONFIRMED' | 'EXPECTED';

export interface CloudHolidayItem {
  date: string;
  name: string;
  endDate?: string;
  nameEn?: string;
  holidayType?: HolidayType | string;
  status?: HolidayStatus | string;
  sourceName?: string;
  sourceUrl?: string;
  originalDate?: string;
  isManuallyModified?: boolean;
  isCompanyException?: boolean;
  uidKey?: string;
  notes?: string;
  lastUpdatedByName?: string;
  lastUpdatedAt?: number;
}

export interface HolidayAuditLogItem {
  id: string;
  holidayUidKey: string;
  holidayName: string;
  holidayDate: string;
  action: string;
  adminName: string;
  details: string;
  previousValue?: string;
  newValue?: string;
  timestamp: number;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface CloudSymbolItem {
  code: string;
  titleAr: string;
  titleEn: string;
  description: string;
  colorHex: string;
  systemDefault: boolean;
  sortOrder: number;
  category: string;
}

export interface CloudCompanyPolicy {
  companyName: string;
  standardCheckInTime: string;
  standardCheckOutTime: string;
  weeklyRestDays: number[]; // Java Calendar.DAY_OF_WEEK (1=Sun..7=Sat; default [6,7]=Fri,Sat)
  holidays: CloudHolidayItem[];
  symbols: CloudSymbolItem[];
  adminAnnouncement?: string;
  dismissedHolidayKeys?: string[];
  lastHolidaySyncMs?: number;
  updatedByAdminUid: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface SalaryProfile {
  employeeCode: string; // "1001" for Admin/default, or employee code
  basicSalary: number;
  socialInsurance: number;
  fixedAllowances: number;
  workAllowance: number;
  mealAllowance: number;
  specialAllowance: number;
  attendanceBonus: number;
  otherFixedEarnings: number;
  otherDeductions: number;
  monthlyWorkingHours: number;
  nightShiftHours: number;
  nightShiftMultipliers: string;
  overtimeMealAmount: number;
  saturdayHours: number;
  saturdayNightHours: number;
  overnightHours: number;
  fridayCalcMode: FridayHolidayCalcMode;
  fridayHours: number;
  fridayMultiplier: number;
  fridayIncludeMeal: boolean;
  officialHolidayCalcMode: FridayHolidayCalcMode;
  officialHolidayHours: number;
  officialHolidayMultiplier: number;
  officialHolidayIncludeMeal: boolean;
  taxYear: number;
  personalExemptionAnnual: number;
  customTaxBracketsJson: string;
  mealAllowanceTaxExempt: boolean;
  specialAllowanceTaxExempt: boolean;
  sickLeaveDeductionRate?: number; // Default 0.75 (75% of daily basic deducted on working sick days)
  settingsLocked: boolean;
  clientUpdatedAt: number;
  updatedByUid?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface SalaryItem {
  id: string; // Firestore doc id
  employeeCode: string; // "ALL" or employeeCode (or "1001")
  name: string;
  amount: number;
  fixedItem: boolean;
  taxable: boolean;
  insurable: boolean;
  deduction: boolean;
  category: SalaryItemCategory;
  calculationMethod: SalaryCalculationMethod;
  monthScope: string; // "" or YYYY-MM
  enabled: boolean;
  clientCreatedAt: number;
  clientUpdatedAt: number;
  updatedByUid?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface MonthlySalarySnapshot {
  employeeCode: string;
  month: string; // YYYY-MM
  basicSalary: number;
  socialInsurance: number;
  fixedAllowances: number;
  workAllowance: number;
  mealAllowance: number;
  specialAllowance: number;
  attendanceBonus: number;
  otherFixedEarnings: number;
  otherDeductions: number;
  monthlyWorkingHours: number;
  nightShiftHours: number;
  nightShiftMultipliers: string;
  overtimeMealAmount: number;
  saturdayHours: number;
  saturdayNightHours: number;
  overnightHours: number;
  fridayCalcMode: FridayHolidayCalcMode;
  fridayHours: number;
  fridayMultiplier: number;
  fridayIncludeMeal: boolean;
  officialHolidayCalcMode: FridayHolidayCalcMode;
  officialHolidayHours: number;
  officialHolidayMultiplier: number;
  officialHolidayIncludeMeal: boolean;
  taxYear: number;
  personalExemptionAnnual: number;
  customTaxBracketsJson: string;
  mealAllowanceTaxExempt: boolean;
  specialAllowanceTaxExempt: boolean;
  sickLeaveDeductionRate?: number;
  finalized: boolean;
  actualGrossSalary?: number | null;
  actualSocialInsurance?: number | null;
  actualTax?: number | null;
  actualNetSalary?: number | null;
  actualNote: string;
  clientUpdatedAt: number;
  updatedByUid?: string;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export interface TaxBracketRule {
  fromAmount: number;
  toAmount: number | null;
  rate: number;
}

export interface TaxBracketLine {
  bracketLabel: string;
  taxableAmountInBracket: number;
  rate: number;
  annualTaxForBracket: number;
}

export interface TaxCalculationDetail {
  taxYear: number;
  lawNameAr: string;
  lawNameEn: string;
  monthlyGrossIncome: number;
  monthlyTaxableEarnings: number;
  monthlyTaxExemptEarnings: number;
  monthlyDeductibleInsurance: number;
  monthlyIncomeAfterInsurance: number;
  annualProjectedIncome: number;
  annualPersonalExemption: number;
  annualTaxablePool: number;
  monthlyTaxablePool: number;
  annualTax: number;
  monthlyTax: number;
  effectiveTaxRatePercent: number;
  bracketLines: TaxBracketLine[];
  cumulativeMonthsCount: number;
  ytdTaxableIncomeBeforeExemption: number;
  ytdCumulativeTaxDue: number;
  ytdPriorMonthsTaxPaid: number;
  cumulativeAdjustmentThisMonth: number;
}

export interface MonthlyPayrollBreakdown {
  month: string;
  profile: SalaryProfile;
  hourlyRate: number;
  presentDays: number;
  absentDays: number;
  annualLeaveDays: number;
  casualLeaveDays: number;
  sickDays: number;
  factoryHolidayDays: number;
  lateDays: number;
  lateMinutesTotal: number;
  actualWorkingDays: number;
  nightShiftCount: number;
  nightShiftHours: number;
  nightShiftPay: number;
  saturdayCount: number;
  saturdayHours: number;
  saturdayPay: number;
  saturdayWithNightCount: number;
  saturdayWithNightHours: number;
  saturdayWithNightPay: number;
  overnightCount: number;
  overnightHours: number;
  overnightPay: number;
  fridayWorkCount: number;
  fridayWorkHours: number;
  fridayWorkPay: number;
  officialHolidayWorkCount: number;
  officialHolidayWorkHours: number;
  officialHolidayWorkPay: number;
  regularOvertimeHours: number;
  regularOvertimePay: number;
  totalOvertimeHours: number;
  totalOvertimePayExcludingMeals: number;
  overtimeMealsCount: number;
  overtimeMealsAmount: number;
  totalOvertimePayIncludingMeals: number;
  basicSalary: number;
  fixedAllowances: number;
  workAllowance: number;
  fixedMealAllowance: number;
  specialAllowance: number;
  attendanceBonus: number;
  otherFixedEarnings: number;
  customTaxableEarnings: number;
  customExemptEarnings: number;
  bonusesTotal: number;
  priorDuesTotal: number;
  grossSalary: number;
  socialInsurance: number;
  customDeductionsTotal: number;
  otherDeductions: number;
  taxDetail: TaxCalculationDetail;
  monthlyTax: number;
  totalDeductions: number;
  netSalary: number;
  dailyBaseRate: number;
  absenceDeduction: number;
  lateDeduction: number;
  halfDays: number;
  halfDayMissedMinutesTotal: number;
  halfDayDeduction: number;
  sickBillableDays: number;
  sickNonDeductibleDays: number;
  sickDeductionRatePercent: number;
  sickDeduction: number;
  isSnapshotFinalized: boolean;
  actualGrossSalary?: number | null;
  actualSocialInsurance?: number | null;
  actualTax?: number | null;
  actualNetSalary?: number | null;
}

export interface MonthlyEmployeeSummary {
  account: CloudEmployeeAccount;
  month: string;
  presentDays: number;
  absentDays: number;
  sickDays: number;
  vacationDays: number;
  casualLeaveDays: number;
  factoryHolidayDays: number;
  lateDays: number;
  lateMinutesTotal: number;
  nightShiftDays: number;
  nightShiftHoursTotal: number;
  overtimeDays: number;
  overtimeHoursTotal: number;
  actualWorkingDays: number;
  totalRecordedDays: number;
  estimatedOvertimePay: number;
  estimatedNightShiftPay: number;
  overnightDays: number;
  saturdayDays: number;
  saturdayWithNightDays: number;
  fridayWorkDays: number;
  officialHolidayWorkDays: number;
  totalMealsAmount: number;
  halfDays: number;
  halfDayMissedMinutesTotal: number;
}
