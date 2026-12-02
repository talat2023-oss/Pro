// src/lib/crypto.ts
var ADMIN_CODE = "6792";
var LEGACY_ADMIN_CODE = "441";
function normalizeEmployeeCode(rawCode) {
  return rawCode.trim().toUpperCase();
}
function salaryScopeCodeForEmployee(employeeCode) {
  const clean = (employeeCode ?? "").trim();
  if (!clean || clean === ADMIN_CODE || clean === LEGACY_ADMIN_CODE) return ADMIN_CODE;
  return normalizeEmployeeCode(clean);
}

// src/lib/egyptianTax.ts
var TAX_YEAR_CUSTOM = -1;
function getDefaultPersonalExemption(taxYear) {
  return taxYear === 2023 ? 15e3 : 2e4;
}
function parseBrackets(json) {
  if (!json || !json.trim()) return [];
  try {
    const parsed = JSON.parse(json);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (b) => typeof b?.fromAmount === "number" && typeof b?.rate === "number"
    );
  } catch {
    return [];
  }
}
function getLegalBrackets(taxYear, annualTaxablePool, customJson = "") {
  if (taxYear === TAX_YEAR_CUSTOM && customJson.trim()) {
    const parsed = parseBrackets(customJson);
    if (parsed.length > 0) return parsed;
  }
  if (taxYear === 2023) {
    if (annualTaxablePool <= 6e5) {
      return [
        { fromAmount: 0, toAmount: 21e3, rate: 0 },
        { fromAmount: 21e3, toAmount: 3e4, rate: 0.025 },
        { fromAmount: 3e4, toAmount: 45e3, rate: 0.1 },
        { fromAmount: 45e3, toAmount: 6e4, rate: 0.15 },
        { fromAmount: 6e4, toAmount: 2e5, rate: 0.2 },
        { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
        { fromAmount: 4e5, toAmount: null, rate: 0.25 }
      ];
    }
    return [
      { fromAmount: 0, toAmount: 45e3, rate: 0.1 },
      { fromAmount: 45e3, toAmount: 6e4, rate: 0.15 },
      { fromAmount: 6e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: 12e5, rate: 0.25 },
      { fromAmount: 12e5, toAmount: null, rate: 0.275 }
    ];
  }
  if (annualTaxablePool <= 6e5) {
    return [
      { fromAmount: 0, toAmount: 4e4, rate: 0 },
      { fromAmount: 4e4, toAmount: 55e3, rate: 0.1 },
      { fromAmount: 55e3, toAmount: 7e4, rate: 0.15 },
      { fromAmount: 7e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 7e5) {
    return [
      { fromAmount: 0, toAmount: 55e3, rate: 0.1 },
      { fromAmount: 55e3, toAmount: 7e4, rate: 0.15 },
      { fromAmount: 7e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 8e5) {
    return [
      { fromAmount: 0, toAmount: 7e4, rate: 0.15 },
      { fromAmount: 7e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 9e5) {
    return [
      { fromAmount: 0, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 12e5) {
    return [
      { fromAmount: 0, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  return [
    { fromAmount: 0, toAmount: 12e5, rate: 0.25 },
    { fromAmount: 12e5, toAmount: null, rate: 0.275 }
  ];
}
function calculateMonthlyPayrollTax(params) {
  const taxYear = params.taxYear ?? 2025;
  const annualPersonalExemption = params.annualPersonalExemption ?? getDefaultPersonalExemption(taxYear);
  const customBracketsJson = params.customBracketsJson ?? "";
  const priorMonthsIncomeAfterInsurance = params.priorMonthsIncomeAfterInsurance ?? [];
  const priorMonthsTaxPaid = params.priorMonthsTaxPaid ?? 0;
  const monthlyAfterInsurance = Math.max(
    0,
    params.monthlyTaxableEarnings - params.monthlyDeductibleInsurance
  );
  const annualProjectedIncome = monthlyAfterInsurance * 12;
  const annualTaxablePool = Math.max(0, annualProjectedIncome - annualPersonalExemption);
  const monthlyTaxablePool = annualTaxablePool / 12;
  const brackets = getLegalBrackets(taxYear, annualTaxablePool, customBracketsJson);
  const bracketLines = [];
  let annualTax = 0;
  for (const b of brackets) {
    if (annualTaxablePool <= b.fromAmount) break;
    const upper = b.toAmount ?? Number.MAX_VALUE;
    const amountInBracket = Math.max(0, Math.min(annualTaxablePool, upper) - b.fromAmount);
    if (amountInBracket > 0) {
      const taxForBracket = amountInBracket * b.rate;
      annualTax += taxForBracket;
      const toLabel = b.toAmount === null ? "+" : `${Math.trunc(b.toAmount)}`;
      bracketLines.push({
        bracketLabel: `${Math.trunc(b.fromAmount)} - ${toLabel}`,
        taxableAmountInBracket: amountInBracket,
        rate: b.rate,
        annualTaxForBracket: taxForBracket
      });
    }
  }
  const monthlyTax = annualTax / 12;
  const effectiveTaxRatePercent = params.monthlyGrossIncome > 0 ? monthlyTax / params.monthlyGrossIncome * 100 : 0;
  const monthsCount = priorMonthsIncomeAfterInsurance.length + 1;
  const ytdIncomeAfterInsurance = priorMonthsIncomeAfterInsurance.reduce((acc, v) => acc + v, 0) + monthlyAfterInsurance;
  const cumulativeTaxDueYtd = (() => {
    if (monthsCount <= 0) return monthlyTax;
    const avgMonthly = ytdIncomeAfterInsurance / monthsCount;
    const avgAnnualProjected = avgMonthly * 12;
    const avgPool = Math.max(0, avgAnnualProjected - annualPersonalExemption);
    const ytdBrackets = getLegalBrackets(taxYear, avgPool, customBracketsJson);
    let avgAnnualTax = 0;
    for (const b of ytdBrackets) {
      if (avgPool <= b.fromAmount) break;
      const upper = b.toAmount ?? Number.MAX_VALUE;
      const amountInBracket = Math.max(0, Math.min(avgPool, upper) - b.fromAmount);
      if (amountInBracket > 0) {
        avgAnnualTax += amountInBracket * b.rate;
      }
    }
    return avgAnnualTax / 12 * monthsCount;
  })();
  const cumulativeAdjustmentThisMonth = Math.max(0, cumulativeTaxDueYtd - priorMonthsTaxPaid);
  const lawNameAr = taxYear === TAX_YEAR_CUSTOM ? "\u0634\u0631\u0627\u0626\u062D \u0636\u0631\u064A\u0628\u064A\u0629 \u0645\u062E\u0635\u0635\u0629" : taxYear === 2023 ? "\u0642\u0627\u0646\u0648\u0646 \u0627\u0644\u0636\u0631\u0627\u0626\u0628 \u0627\u0644\u0645\u0635\u0631\u064A 30 \u0644\u0633\u0646\u0629 2023" : `\u0642\u0627\u0646\u0648\u0646 \u0627\u0644\u0636\u0631\u0627\u0626\u0628 \u0627\u0644\u0645\u0635\u0631\u064A 7 \u0644\u0633\u0646\u0629 2024 (${taxYear})`;
  const lawNameEn = taxYear === TAX_YEAR_CUSTOM ? "Custom Tax Brackets" : taxYear === 2023 ? "Egyptian Tax Law 30/2023" : `Egyptian Tax Law 7/2024 (${taxYear})`;
  return {
    taxYear,
    lawNameAr,
    lawNameEn,
    monthlyGrossIncome: params.monthlyGrossIncome,
    monthlyTaxableEarnings: params.monthlyTaxableEarnings,
    monthlyTaxExemptEarnings: params.monthlyTaxExemptEarnings,
    monthlyDeductibleInsurance: params.monthlyDeductibleInsurance,
    monthlyIncomeAfterInsurance: monthlyAfterInsurance,
    annualProjectedIncome,
    annualPersonalExemption,
    annualTaxablePool,
    monthlyTaxablePool,
    annualTax,
    monthlyTax,
    effectiveTaxRatePercent,
    bracketLines,
    cumulativeMonthsCount: monthsCount,
    ytdTaxableIncomeBeforeExemption: ytdIncomeAfterInsurance,
    ytdCumulativeTaxDue: cumulativeTaxDueYtd,
    ytdPriorMonthsTaxPaid: priorMonthsTaxPaid,
    cumulativeAdjustmentThisMonth
  };
}

// src/lib/payroll.ts
var ABSENT_OR_LEAVE_CATEGORIES = /* @__PURE__ */ new Set([
  "ABSENT",
  "LEAVE_ANNUAL",
  "LEAVE_CASUAL",
  "LEAVE_SICK",
  "LEAVE_FACTORY",
  "REST"
]);
var CATEGORY_OPTIONS = [
  { key: "PRESENT", titleAr: "\u062D\u0636\u0648\u0631 / \u0639\u0645\u0644 \u0639\u0627\u062F\u064A", titleEn: "Present / Regular Work" },
  { key: "ABSENT", titleAr: "\u063A\u064A\u0627\u0628", titleEn: "Absent" },
  { key: "LEAVE_ANNUAL", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0633\u0646\u0648\u064A\u0629", titleEn: "Annual Leave" },
  { key: "LEAVE_CASUAL", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0639\u0627\u0631\u0636\u0629 / \u0637\u0627\u0631\u0626\u0629", titleEn: "Casual Leave" },
  { key: "LEAVE_SICK", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0645\u0631\u0636\u064A\u0629", titleEn: "Sick Leave" },
  { key: "LEAVE_FACTORY", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0631\u0633\u0645\u064A\u0629 / \u0645\u0635\u0646\u0639", titleEn: "Official / Factory Holiday" },
  { key: "REST", titleAr: "\u0631\u0627\u062D\u0629 \u0623\u0633\u0628\u0648\u0639\u064A\u0629 / \u0639\u0637\u0644\u0629", titleEn: "Weekly Rest / Off" },
  { key: "LATE", titleAr: "\u062A\u0623\u062E\u064A\u0631", titleEn: "Late" },
  { key: "NIGHT_SHIFT", titleAr: "\u0633\u0647\u0631\u0629 / \u0648\u0631\u062F\u064A\u0629 \u0644\u064A\u0644\u064A\u0629", titleEn: "Night Shift" },
  { key: "OVERNIGHT", titleAr: "\u0628\u064A\u0627\u062A", titleEn: "Overnight Work" },
  { key: "CUSTOM_WORK", titleAr: "\u0645\u0623\u0645\u0648\u0631\u064A\u0629 / \u062F\u0648\u0627\u0645 \u062E\u0627\u0635", titleEn: "Custom Work / Mission" }
];
var DEFAULT_SYMBOLS = [
  { code: "1", titleAr: "\u062D\u0636\u0648\u0631 \u0639\u0627\u062F\u064A", titleEn: "Present", description: "\u062D\u0627\u0636\u0631 \u0641\u064A \u0627\u0644\u062F\u0648\u0627\u0645 (\u064A\u064F\u062D\u0633\u0628 \u0625\u0636\u0627\u0641\u064A \u062A\u0644\u0642\u0627\u0626\u064A\u0627\u064B \u0641\u064A \u0627\u0644\u0633\u0628\u062A \u0648\u0627\u0644\u062C\u0645\u0639\u0629 \u0648\u0627\u0644\u0625\u062C\u0627\u0632\u0627\u062A)", colorHex: "#10B981", systemDefault: true, sortOrder: 1, category: "PRESENT" },
  { code: "0", titleAr: "\u063A\u064A\u0627\u0628", titleEn: "Absent", description: "\u063A\u0627\u0626\u0628 \u0628\u062F\u0648\u0646 \u0625\u0630\u0646 \u0645\u0633\u0628\u0642", colorHex: "#EF4444", systemDefault: true, sortOrder: 2, category: "ABSENT" },
  { code: "V", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0633\u0646\u0648\u064A\u0629", titleEn: "Annual Leave", description: "\u0625\u062C\u0627\u0632\u0629 \u0633\u0646\u0648\u064A\u0629 \u0645\u062F\u0641\u0648\u0639\u0629", colorHex: "#3B82F6", systemDefault: true, sortOrder: 3, category: "LEAVE_ANNUAL" },
  { code: "C", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0639\u0627\u0631\u0636\u0629", titleEn: "Casual Leave", description: "\u0625\u062C\u0627\u0632\u0629 \u0639\u0627\u0631\u0636\u0629 \u0637\u0627\u0631\u0626\u0629", colorHex: "#0EA5E9", systemDefault: true, sortOrder: 4, category: "LEAVE_CASUAL" },
  { code: "S", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0645\u0631\u0636\u064A\u0629", titleEn: "Sick Leave", description: "\u0625\u062C\u0627\u0632\u0629 \u0628\u0639\u0630\u0631 \u0637\u0628\u064A \u0645\u0639\u062A\u0645\u062F", colorHex: "#F59E0B", systemDefault: true, sortOrder: 5, category: "LEAVE_SICK" },
  { code: "FH", titleAr: "\u0625\u062C\u0627\u0632\u0629 \u0645\u0635\u0646\u0639", titleEn: "Factory Holiday", description: "\u0625\u062C\u0627\u0632\u0629 \u0631\u0633\u0645\u064A\u0629 \u062E\u0627\u0635\u0629 \u0628\u0627\u0644\u0645\u0635\u0646\u0639/\u0627\u0644\u0634\u0631\u0643\u0629", colorHex: "#64748B", systemDefault: true, sortOrder: 6, category: "LEAVE_FACTORY" },
  { code: "O", titleAr: "\u0633\u0647\u0631\u0629", titleEn: "Night Shift", description: "\u0633\u0647\u0631\u0629 3 \u0633\u0627\u0639\u0627\u062A (1.70 + 1.35 + 1.35) + \u0648\u062C\u0628\u0629", colorHex: "#6366F1", systemDefault: true, sortOrder: 7, category: "NIGHT_SHIFT" },
  { code: "Ns", titleAr: "\u0628\u064A\u0627\u062A", titleEn: "Overnight Work", description: "\u0628\u064A\u0627\u062A 25.5 \u0633\u0627\u0639\u0629 \u0625\u0636\u0627\u0641\u064A\u0629 \u0628\u062F\u0648\u0646 \u0648\u062C\u0628\u0629", colorHex: "#7C3AED", systemDefault: true, sortOrder: 8, category: "OVERNIGHT" },
  { code: "L", titleAr: "\u062A\u0623\u062E\u064A\u0631", titleEn: "Late", description: "\u062A\u0623\u062E\u0631 \u0639\u0646 \u0645\u0648\u0639\u062F \u0627\u0644\u062D\u0636\u0648\u0631", colorHex: "#EA580C", systemDefault: true, sortOrder: 9, category: "LATE" },
  { code: "OFF", titleAr: "\u0631\u0627\u062D\u0629 \u0623\u0633\u0628\u0648\u0639\u064A\u0629", titleEn: "Rest Day", description: "\u0639\u0637\u0644\u0629 \u0623\u0633\u0628\u0648\u0639\u064A\u0629 \u063A\u064A\u0631 \u0645\u062F\u0641\u0648\u0639\u0629 \u0643\u0625\u0636\u0627\u0641\u064A", colorHex: "#94A3B8", systemDefault: true, sortOrder: 10, category: "REST" }
];
function createDefaultSalaryProfile(employeeCode = ADMIN_CODE) {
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
    nightShiftMultipliers: "1.70,1.35,1.35",
    overtimeMealAmount: 85,
    saturdayHours: 16,
    saturdayNightHours: 22,
    overnightHours: 25.5,
    fridayCalcMode: "HOURS_MULTIPLIER",
    fridayHours: 0,
    fridayMultiplier: 0,
    fridayIncludeMeal: false,
    officialHolidayCalcMode: "HOURS_MULTIPLIER",
    officialHolidayHours: 0,
    officialHolidayMultiplier: 0,
    officialHolidayIncludeMeal: false,
    taxYear: 2025,
    personalExemptionAnnual: 2e4,
    customTaxBracketsJson: "",
    mealAllowanceTaxExempt: false,
    specialAllowanceTaxExempt: false,
    settingsLocked: false,
    clientUpdatedAt: 0
  };
}
function defaultCategoryForCode(code) {
  const c = code.trim();
  if (c === "1") return "PRESENT";
  if (c === "0") return "ABSENT";
  if (c === "V") return "LEAVE_ANNUAL";
  if (c === "C") return "LEAVE_CASUAL";
  if (c === "S") return "LEAVE_SICK";
  if (c === "FH") return "LEAVE_FACTORY";
  if (c === "O") return "NIGHT_SHIFT";
  if (c.toUpperCase() === "NS" || c === "ON") return "OVERNIGHT";
  if (c === "L") return "LATE";
  if (c === "OFF") return "REST";
  return "CUSTOM_WORK";
}
function resolveCategoryForCode(code, symbols) {
  const target = code.trim().toUpperCase();
  const matched = symbols?.find((s) => s.code.trim().toUpperCase() === target);
  if (matched && matched.category && matched.category.trim()) {
    return matched.category;
  }
  return defaultCategoryForCode(code);
}
function getDayOfWeek(dateStr) {
  const parts = dateStr.split("-").map(Number);
  if (parts.length !== 3 || parts.some((n) => !Number.isFinite(n))) return null;
  const [y, m, d] = parts;
  const dt = new Date(y, m - 1, d);
  if (Number.isNaN(dt.getTime())) return null;
  return dt.getDay() + 1;
}
function isDateSaturday(dateStr) {
  return getDayOfWeek(dateStr) === 7;
}
function isHolidayOrRestDay(dateStr, weeklyRestDays, holidays) {
  if (holidays.some((h) => h.date === dateStr)) return true;
  const dow = getDayOfWeek(dateStr);
  return dow !== null && weeklyRestDays.includes(dow);
}
function applyAutoOvertimeAndNightShift(record, weeklyRestDays = [6, 7], holidays = [], standardCheckOutTime = "17:00", symbols = DEFAULT_SYMBOLS) {
  const isRestOrHoliday = isHolidayOrRestDay(record.date, weeklyRestDays, holidays);
  const dow = getDayOfWeek(record.date);
  const isSaturdayCalendar = dow === 7;
  const isFridayCalendar = dow === 6;
  const isOfficialHolidayCalendar = holidays.some((h) => h.date === record.date);
  const symCat = resolveCategoryForCode(record.status, symbols);
  const isAbsentOrLeave = ABSENT_OR_LEAVE_CATEGORIES.has(symCat) || ["0", "OFF", "S", "V", "C", "FH"].includes(record.status);
  const isAttended = !isAbsentOrLeave && record.status.trim().length > 0;
  const isOvernight = !isAbsentOrLeave && (symCat === "OVERNIGHT" || record.status.trim().toLowerCase() === "ns" || record.status === "ON" || record.overnightWork);
  const isSaturday = !isAbsentOrLeave && !isOvernight && (record.status === "SAT" || record.saturdayWork || isSaturdayCalendar && isAttended && record.status !== "FRI" && record.status !== "OH");
  const isOfficialHoliday = !isAbsentOrLeave && !isOvernight && !isSaturday && (record.status === "OH" || record.officialHolidayWork || isOfficialHolidayCalendar && isAttended && record.status !== "FRI");
  const isFriday = !isAbsentOrLeave && !isOvernight && !isSaturday && !isOfficialHoliday && (record.status === "FRI" || record.fridayWork || isFridayCalendar && isAttended);
  const isAfterCheckOut = isAttended && record.checkOutTime.trim().length > 0 && standardCheckOutTime.trim().length > 0 && record.checkOutTime > standardCheckOutTime;
  const autoNightShift = !isOvernight && !isAbsentOrLeave && (isAfterCheckOut || record.hasNightShift || record.nightShiftHours > 0 || symCat === "NIGHT_SHIFT" || record.status === "O");
  const nightDaysCount = autoNightShift ? 1 : 0;
  let autoOvertime = false;
  if (isAbsentOrLeave) autoOvertime = false;
  else if (isOvernight || isSaturday || isFriday || isOfficialHoliday) autoOvertime = true;
  else if (isRestOrHoliday && isAttended) autoOvertime = true;
  else autoOvertime = record.hasOvertime || record.overtimeHours > 0 || record.status === "OT";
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
function parseNightShiftMultipliers(profile) {
  const parsed = (profile.nightShiftMultipliers || "").split(",").map((s) => Number(s.trim())).filter((n) => Number.isFinite(n) && n > 0);
  if (parsed.length > 0) {
    return parsed.slice(0, Math.max(1, profile.nightShiftHours || 3));
  }
  return [1.7, 1.35, 1.35];
}
function calculateConfigurableSpecialDayPay(hourlyRate, dailyBaseRate, mode, hours, multiplier) {
  if (mode === "HOURS_MULTIPLIER") {
    return [hours, hourlyRate * hours * multiplier];
  }
  if (mode === "FIXED_HOURS") {
    return [hours, hourlyRate * hours];
  }
  if (mode === "DAY_MULTIPLE") {
    return [hours, dailyBaseRate * multiplier];
  }
  return [0, 0];
}
function snapshotToProfile(snap) {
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
    settingsLocked: false,
    clientUpdatedAt: snap.clientUpdatedAt
  };
}
function resolveSalaryProfileForCode(targetCode, profiles, fallbackBasicSalary = 0) {
  const scope = salaryScopeCodeForEmployee(targetCode);
  const template = profiles.find((p) => p.employeeCode === ADMIN_CODE) ?? profiles.find((p) => p.employeeCode === LEGACY_ADMIN_CODE) ?? createDefaultSalaryProfile(ADMIN_CODE);
  if (scope === ADMIN_CODE) return template;
  const specific = profiles.find((p) => normalizeEmployeeCode(p.employeeCode) === scope);
  if (specific) return specific;
  return {
    ...template,
    employeeCode: scope,
    basicSalary: fallbackBasicSalary > 0 ? fallbackBasicSalary : template.basicSalary
  };
}
function calculateMonthlyPayroll(params) {
  const {
    month,
    profile,
    records,
    customItems = [],
    holidays = [],
    weeklyRestDays = [6, 7],
    standardCheckOutTime = "17:00",
    snapshot = null,
    priorMonthsIncomeAfterInsurance = [],
    priorMonthsTaxPaid = 0,
    symbols = DEFAULT_SYMBOLS
  } = params;
  const activeProfile = snapshot ? snapshotToProfile(snapshot) : profile;
  const workingHours = activeProfile.monthlyWorkingHours > 0 ? activeProfile.monthlyWorkingHours : 240;
  const hourlyRate = activeProfile.basicSalary > 0 ? activeProfile.basicSalary / workingHours : 0;
  const dailyBaseRate = activeProfile.basicSalary / 30;
  const nightMultipliers = parseNightShiftMultipliers(activeProfile);
  const nightWeightSum = nightMultipliers.reduce((a, b) => a + b, 0);
  const nightHoursPerShift = nightMultipliers.length;
  let presentDays = 0;
  let absentDays = 0;
  let annualLeaveDays = 0;
  let casualLeaveDays = 0;
  let sickDays = 0;
  let factoryHolidayDays = 0;
  let lateDays = 0;
  let lateMinutesTotal = 0;
  let actualWorkingDays = 0;
  let nightShiftCount = 0;
  let nightShiftHours = 0;
  let nightShiftPay = 0;
  let saturdayCount = 0;
  let saturdayHours = 0;
  let saturdayPay = 0;
  let saturdayWithNightCount = 0;
  let saturdayWithNightHours = 0;
  let saturdayWithNightPay = 0;
  let overnightCount = 0;
  let overnightHours = 0;
  let overnightPay = 0;
  let fridayWorkCount = 0;
  let fridayWorkHours = 0;
  let fridayWorkPay = 0;
  let officialHolidayWorkCount = 0;
  let officialHolidayWorkHours = 0;
  let officialHolidayWorkPay = 0;
  let regularOvertimeHours = 0;
  let regularOvertimePay = 0;
  let overtimeMealsCount = 0;
  const byDate = /* @__PURE__ */ new Map();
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
    const isAbsentOrLeave = ABSENT_OR_LEAVE_CATEGORIES.has(symCat) || ["0", "OFF", "S", "V", "C", "FH"].includes(rec.status);
    switch (symCat) {
      case "PRESENT":
        presentDays++;
        actualWorkingDays++;
        break;
      case "ABSENT":
        absentDays++;
        break;
      case "LEAVE_ANNUAL":
        annualLeaveDays++;
        break;
      case "LEAVE_CASUAL":
        casualLeaveDays++;
        break;
      case "LEAVE_SICK":
        sickDays++;
        break;
      case "LEAVE_FACTORY":
        factoryHolidayDays++;
        break;
      case "LATE":
        lateDays++;
        lateMinutesTotal += rec.delayMinutes;
        actualWorkingDays++;
        break;
      case "REST":
        break;
      default:
        if (!isAbsentOrLeave) actualWorkingDays++;
        break;
    }
    const isOvernight = !isAbsentOrLeave && (symCat === "OVERNIGHT" || rec.status.trim().toLowerCase() === "ns" || rec.status === "ON" || rec.overnightWork);
    const isSaturdayWork = !isAbsentOrLeave && !isOvernight && (rec.status === "SAT" || rec.saturdayWork || isDateSaturday(rec.date) && (["PRESENT", "NIGHT_SHIFT", "LATE"].includes(symCat) || ["1", "OT", "O", "L"].includes(rec.status)));
    const isFridayWork = !isAbsentOrLeave && !isOvernight && !isSaturdayWork && (rec.status === "FRI" || rec.fridayWork);
    const isOfficialHolidayWork = !isAbsentOrLeave && !isOvernight && !isSaturdayWork && (rec.status === "OH" || rec.officialHolidayWork);
    const hasNight = !isAbsentOrLeave && (symCat === "NIGHT_SHIFT" || rec.status === "O" || rec.hasNightShift);
    if (isOvernight) {
      overnightCount++;
      const hrs = activeProfile.overnightHours;
      overnightHours += hrs;
      overnightPay += hourlyRate * hrs;
    } else if (isSaturdayWork) {
      if (hasNight) {
        saturdayWithNightCount++;
        const hrs = activeProfile.saturdayNightHours;
        saturdayWithNightHours += hrs;
        saturdayWithNightPay += hourlyRate * hrs;
        overtimeMealsCount++;
      } else {
        saturdayCount++;
        const hrs = activeProfile.saturdayHours;
        saturdayHours += hrs;
        saturdayPay += hourlyRate * hrs;
        overtimeMealsCount++;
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
      if (rec.hasOvertime && rec.overtimeHours > 0 && rec.status !== "OT") {
        regularOvertimeHours += rec.overtimeHours;
        regularOvertimePay += hourlyRate * rec.overtimeHours;
      }
    } else if (rec.hasOvertime || rec.status === "OT") {
      const hrs = rec.overtimeHours > 0 ? rec.overtimeHours : 0;
      if (hrs > 0) {
        regularOvertimeHours += hrs;
        regularOvertimePay += hourlyRate * hrs;
      }
    }
  }
  const overtimeMealsAmount = overtimeMealsCount * activeProfile.overtimeMealAmount;
  const totalOvertimeHours = nightShiftHours + saturdayHours + saturdayWithNightHours + overnightHours + fridayWorkHours + officialHolidayWorkHours + regularOvertimeHours;
  const totalOvertimePayExcludingMeals = nightShiftPay + saturdayPay + saturdayWithNightPay + overnightPay + fridayWorkPay + officialHolidayWorkPay + regularOvertimePay;
  const totalOvertimePayIncludingMeals = totalOvertimePayExcludingMeals + overtimeMealsAmount;
  const targetScope = salaryScopeCodeForEmployee(activeProfile.employeeCode);
  const applicableItems = customItems.filter((item) => {
    const itemScope = (item.employeeCode || "ALL").trim().toUpperCase();
    const matchesEmployee = itemScope === "ALL" || targetScope === ADMIN_CODE || itemScope === targetScope;
    const matchesMonth = !item.monthScope?.trim() || item.monthScope === month;
    return item.enabled && matchesEmployee && matchesMonth;
  });
  const evaluateItemAmount = (item) => {
    switch (item.calculationMethod) {
      case "PERCENT_OF_BASIC":
        return activeProfile.basicSalary * (item.amount / 100);
      case "PER_ATTENDED_DAY":
        return item.amount * actualWorkingDays;
      case "PER_HOUR":
        return item.amount * totalOvertimeHours;
      default:
        return item.amount;
    }
  };
  let customTaxableEarnings = 0;
  let customExemptEarnings = 0;
  let bonusesTotal = 0;
  let priorDuesTotal = 0;
  let customDeductionsTotal = 0;
  for (const item of applicableItems) {
    const valAmount = evaluateItemAmount(item);
    if (item.deduction || item.category === "DEDUCTION") {
      customDeductionsTotal += valAmount;
    } else {
      if (item.category === "BONUS") bonusesTotal += valAmount;
      else if (item.category === "PRIOR_DUES") priorDuesTotal += valAmount;
      if (item.taxable) customTaxableEarnings += valAmount;
      else customExemptEarnings += valAmount;
    }
  }
  const coreFixedTaxable = activeProfile.basicSalary + activeProfile.fixedAllowances + activeProfile.workAllowance + activeProfile.attendanceBonus + activeProfile.otherFixedEarnings + (!activeProfile.mealAllowanceTaxExempt ? activeProfile.mealAllowance : 0) + (!activeProfile.specialAllowanceTaxExempt ? activeProfile.specialAllowance : 0);
  const coreFixedExempt = (activeProfile.mealAllowanceTaxExempt ? activeProfile.mealAllowance : 0) + (activeProfile.specialAllowanceTaxExempt ? activeProfile.specialAllowance : 0);
  const grossSalary = activeProfile.basicSalary + activeProfile.fixedAllowances + activeProfile.workAllowance + activeProfile.mealAllowance + activeProfile.specialAllowance + activeProfile.attendanceBonus + activeProfile.otherFixedEarnings + totalOvertimePayIncludingMeals + customTaxableEarnings + customExemptEarnings;
  const totalTaxableEarnings = coreFixedTaxable + totalOvertimePayIncludingMeals + customTaxableEarnings;
  const totalExemptEarnings = coreFixedExempt + customExemptEarnings;
  const taxDetail = calculateMonthlyPayrollTax({
    taxYear: activeProfile.taxYear,
    monthlyGrossIncome: grossSalary,
    monthlyTaxableEarnings: totalTaxableEarnings,
    monthlyTaxExemptEarnings: totalExemptEarnings,
    monthlyDeductibleInsurance: activeProfile.socialInsurance,
    annualPersonalExemption: activeProfile.personalExemptionAnnual,
    customBracketsJson: activeProfile.customTaxBracketsJson,
    priorMonthsIncomeAfterInsurance,
    priorMonthsTaxPaid
  });
  const monthlyTax = taxDetail.monthlyTax;
  const totalDeductions = activeProfile.socialInsurance + monthlyTax + activeProfile.otherDeductions + customDeductionsTotal;
  const netSalary = grossSalary - totalDeductions;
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
    isSnapshotFinalized: snapshot?.finalized ?? false,
    actualGrossSalary: snapshot?.actualGrossSalary,
    actualSocialInsurance: snapshot?.actualSocialInsurance,
    actualTax: snapshot?.actualTax,
    actualNetSalary: snapshot?.actualNetSalary
  };
}
function calculateEmployeeMonthlySummary(params) {
  const {
    account,
    month,
    records,
    weeklyRestDays = [6, 7],
    holidays = [],
    standardCheckOutTime = "17:00",
    salaryProfile = null,
    symbols = DEFAULT_SYMBOLS
  } = params;
  let presentDays = 0;
  let absentDays = 0;
  let sickDays = 0;
  let vacationDays = 0;
  let casualLeaveDays = 0;
  let factoryHolidayDays = 0;
  let lateDays = 0;
  let lateMinutesTotal = 0;
  let nightShiftDaysCount = 0;
  let nightShiftHoursTotal = 0;
  let overtimeDaysCount = 0;
  let overtimeHoursTotal = 0;
  let actualWorkingDays = 0;
  let overnightDays = 0;
  let saturdayDays = 0;
  let saturdayWithNightDays = 0;
  let fridayWorkDays = 0;
  let officialHolidayWorkDays = 0;
  const payroll = salaryProfile && salaryProfile.basicSalary > 0 ? calculateMonthlyPayroll({
    month,
    profile: salaryProfile,
    records,
    holidays,
    weeklyRestDays,
    standardCheckOutTime,
    symbols
  }) : null;
  for (const rawRecord of records) {
    const rec = applyAutoOvertimeAndNightShift(
      rawRecord,
      weeklyRestDays,
      holidays,
      standardCheckOutTime,
      symbols
    );
    const symCat = resolveCategoryForCode(rec.status, symbols);
    const isAbsentOrLeave = ABSENT_OR_LEAVE_CATEGORIES.has(symCat) || ["0", "OFF", "S", "V", "C", "FH"].includes(rec.status);
    switch (symCat) {
      case "PRESENT":
        presentDays++;
        actualWorkingDays++;
        break;
      case "ABSENT":
        absentDays++;
        break;
      case "LEAVE_SICK":
        sickDays++;
        break;
      case "LEAVE_ANNUAL":
        vacationDays++;
        break;
      case "LEAVE_CASUAL":
        casualLeaveDays++;
        break;
      case "LEAVE_FACTORY":
        factoryHolidayDays++;
        break;
      case "LATE":
        lateDays++;
        lateMinutesTotal += rec.delayMinutes;
        actualWorkingDays++;
        break;
      case "REST":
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
        overtimeHoursTotal += salaryProfile?.saturdayNightHours ?? 22;
      } else {
        saturdayDays++;
        overtimeHoursTotal += salaryProfile?.saturdayHours ?? 16;
      }
    } else if (rec.fridayWork) {
      fridayWorkDays++;
      overtimeDaysCount++;
      overtimeHoursTotal += salaryProfile?.fridayHours ?? 0;
      if (rec.hasNightShift) {
        nightShiftDaysCount++;
        nightShiftHoursTotal += salaryProfile?.nightShiftHours ?? 3;
      }
    } else if (rec.officialHolidayWork) {
      officialHolidayWorkDays++;
      overtimeDaysCount++;
      overtimeHoursTotal += salaryProfile?.officialHolidayHours ?? 0;
      if (rec.hasNightShift) {
        nightShiftDaysCount++;
        nightShiftHoursTotal += salaryProfile?.nightShiftHours ?? 3;
      }
    } else {
      if (rec.hasOvertime || rec.overtimeDaysCount > 0 || rec.status === "OT") {
        overtimeDaysCount++;
        overtimeHoursTotal += rec.overtimeHours > 0 ? rec.overtimeHours : 8;
      }
      if (rec.hasNightShift || rec.nightShiftDaysCount > 0 || rec.status === "O") {
        nightShiftDaysCount++;
        nightShiftHoursTotal += rec.nightShiftHours > 0 ? rec.nightShiftHours : 3;
      }
    }
  }
  const estOvertimePay = payroll ? payroll.totalOvertimePayExcludingMeals - payroll.nightShiftPay : 0;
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
    totalMealsAmount: payroll?.overtimeMealsAmount ?? 0
  };
}
export {
  ABSENT_OR_LEAVE_CATEGORIES,
  CATEGORY_OPTIONS,
  DEFAULT_SYMBOLS,
  applyAutoOvertimeAndNightShift,
  calculateEmployeeMonthlySummary,
  calculateMonthlyPayroll,
  createDefaultSalaryProfile,
  defaultCategoryForCode,
  getDayOfWeek,
  isDateSaturday,
  isHolidayOrRestDay,
  parseNightShiftMultipliers,
  resolveCategoryForCode,
  resolveSalaryProfileForCode,
  snapshotToProfile
};
