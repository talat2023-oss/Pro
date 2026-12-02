import { test } from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import esbuild from 'esbuild';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const outDir = path.join(__dirname, '.tmp-bundle');

await esbuild.build({
  entryPoints: [
    path.resolve(__dirname, '../src/lib/payroll.ts'),
    path.resolve(__dirname, '../src/lib/egyptianTax.ts'),
    path.resolve(__dirname, '../src/lib/crypto.ts'),
    path.resolve(__dirname, '../src/lib/leaves.ts'),
    path.resolve(__dirname, '../src/lib/egyptHolidays.ts')
  ],
  outdir: outDir,
  bundle: true,
  format: 'esm',
  platform: 'node'
});

const payrollMod = await import(pathToFileURL(path.join(outDir, 'payroll.js')).href);
const taxMod = await import(pathToFileURL(path.join(outDir, 'egyptianTax.js')).href);
const cryptoMod = await import(pathToFileURL(path.join(outDir, 'crypto.js')).href);
const leavesMod = await import(pathToFileURL(path.join(outDir, 'leaves.js')).href);
const holidaysMod = await import(pathToFileURL(path.join(outDir, 'egyptHolidays.js')).href);

const {
  calculateMonthlyPayroll,
  createDefaultSalaryProfile,
  DEFAULT_SYMBOLS,
  resolveSalaryProfileForCode
} = payrollMod;
const { calculateMonthlyPayrollTax } = taxMod;
const { sha256Password } = cryptoMod;
const {
  computeLeaveDayBreakdown,
  calculateSickLeaveDeduction,
  DEFAULT_WEEKLY_REST_DAYS
} = leavesMod;
const {
  parseNagerDateJson,
  parseAladhanHToGCalendarJson,
  parseEgyptOfficialAnnouncementsHtml,
  mergeEgyptHolidays
} = holidaysMod;

function baseRec(overrides) {
  return {
    date: '2026-01-05',
    status: '1',
    checkInTime: '08:00',
    checkOutTime: '17:00',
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
    updatedAt: 1,
    ...overrides
  };
}

test('Night shift: 3h (1.70 + 1.35 + 1.35 = 4.40x) + 85 EGP meal', () => {
  const profile = { ...createDefaultSalaryProfile('101'), basicSalary: 4800 }; // hourly = 20 EGP
  const res = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [baseRec({ date: '2026-01-05', status: 'O', hasNightShift: true })]
  });
  assert.equal(res.hourlyRate, 20);
  assert.equal(res.nightShiftCount, 1);
  assert.equal(res.nightShiftHours, 3);
  assert.ok(Math.abs(res.nightShiftPay - 88.0) < 0.001); // 20 * 4.40
  assert.equal(res.overtimeMealsCount, 1);
  assert.equal(res.overtimeMealsAmount, 85);
});

test('Saturday (16h + 85), Sat+Night (22h + single 85), Overnight (25.5h + 0 meal)', () => {
  const profile = { ...createDefaultSalaryProfile('101'), basicSalary: 4800 }; // 20 EGP/h
  // 2026-01-03 is Saturday, 2026-01-10 is Saturday
  const res = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [
      baseRec({ date: '2026-01-03', status: '1' }), // Saturday -> 16h * 20 = 320 + 85
      baseRec({ date: '2026-01-10', status: 'O', hasNightShift: true }), // Sat + Night -> 22h * 20 = 440 + 85 once
      baseRec({ date: '2026-01-12', status: 'Ns', overnightWork: true }) // Overnight -> 25.5h * 20 = 510 + 0 meal
    ]
  });
  assert.equal(res.saturdayCount, 1);
  assert.equal(res.saturdayHours, 16);
  assert.equal(res.saturdayPay, 320);

  assert.equal(res.saturdayWithNightCount, 1);
  assert.equal(res.saturdayWithNightHours, 22);
  assert.equal(res.saturdayWithNightPay, 440);

  assert.equal(res.overnightCount, 1);
  assert.equal(res.overnightHours, 25.5);
  assert.equal(res.overnightPay, 510);

  // Meals: Sat(1) + Sat+Night(1) + Overnight(0) = 2 meals * 85 = 170
  assert.equal(res.overtimeMealsCount, 2);
  assert.equal(res.overtimeMealsAmount, 170);
});

test('Custom renamed leave symbol preserves payroll category behavior', () => {
  const customSymbols = DEFAULT_SYMBOLS.map((s) =>
    s.code === '0' ? { ...s, code: 'ABS', titleAr: 'غياب مخصص' } : s
  );
  const profile = { ...createDefaultSalaryProfile('101'), basicSalary: 4800 };
  const res = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [
      baseRec({ date: '2026-01-03', status: 'ABS' }) // Saturday marked Absent via custom code -> NO Sat overtime
    ],
    symbols: customSymbols
  });
  assert.equal(res.absentDays, 1);
  assert.equal(res.saturdayCount, 0);
  assert.equal(res.overtimeMealsCount, 0);
});

test('Egyptian Tax Law 7/2024 & Cumulative YTD Settlement match Kotlin engine', () => {
  // Monthly taxable after insurance = 10,000 => Annual 120,000 - 20,000 exemption = 100,000 pool
  // Brackets <=600k: 0..40k @0%, 40k..55k (15k @10%=1500), 55k..70k (15k @15%=2250), 70k..100k (30k @20%=6000)
  // Annual tax = 9,750 => Monthly tax = 812.50
  const detail = calculateMonthlyPayrollTax({
    taxYear: 2025,
    monthlyGrossIncome: 11000,
    monthlyTaxableEarnings: 11000,
    monthlyTaxExemptEarnings: 0,
    monthlyDeductibleInsurance: 1000,
    annualPersonalExemption: 20000
  });
  assert.equal(detail.annualTaxablePool, 100000);
  assert.equal(detail.annualTax, 9750);
  assert.ok(Math.abs(detail.monthlyTax - 812.5) < 0.001);
});

test('SHA-256 password digest format is deterministic lowercase 64-hex', async () => {
  const digest = await sha256Password('e101', 'pass1234');
  const digest2 = await sha256Password('E101', 'pass1234');
  assert.equal(digest, digest2);
  assert.match(digest, /^[0-9a-f]{64}$/);
});

test('Profile inheritance uses 1001 admin template and treats 441 as normal employee', () => {
  const adminProfile = { ...createDefaultSalaryProfile('1001'), basicSalary: 6000, overtimeMealAmount: 85 };
  const resolved = resolveSalaryProfileForCode('105', [adminProfile], 0);
  assert.equal(resolved.employeeCode, '105');
  assert.equal(resolved.basicSalary, 6000);
  assert.equal(resolved.overtimeMealAmount, 85);

  const emp441Profile = { ...createDefaultSalaryProfile('441'), basicSalary: 5500, overtimeMealAmount: 85 };
  const resolved441 = resolveSalaryProfileForCode('441', [adminProfile, emp441Profile], 0);
  assert.equal(resolved441.employeeCode, '441');
  assert.equal(resolved441.basicSalary, 5500);
});

test('Absent days and late minutes deduct accurately while paid leaves keep full pay', () => {
  const { parseTimeMinutes } = payrollMod;
  const profile = { ...createDefaultSalaryProfile('101'), basicSalary: 6000, socialInsurance: 0 };
  // dailyBaseRate = 6000 / 30 = 200; hourlyRate = 6000 / 240 = 25

  const baseNoDeduct = calculateMonthlyPayroll({ month: '2026-01', profile, records: [] });
  const withAbsent = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [baseRec({ date: '2026-01-05', status: '0' })]
  });
  assert.equal(withAbsent.absentDays, 1);
  assert.equal(withAbsent.absenceDeduction, 200);
  assert.ok(withAbsent.netSalary < baseNoDeduct.netSalary);

  const withLate = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [baseRec({ date: '2026-01-06', status: 'L', delayMinutes: 120 })]
  });
  assert.equal(withLate.lateMinutesTotal, 120);
  assert.equal(withLate.lateDeduction, 50); // (120/60) * 25
  assert.ok(withLate.netSalary < baseNoDeduct.netSalary);

  const withPaidLeaves = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [
      baseRec({ date: '2026-01-07', status: 'V' }),
      baseRec({ date: '2026-01-08', status: 'C' }),
      baseRec({ date: '2026-01-09', status: 'S' }),
      baseRec({ date: '2026-01-10', status: 'FH' })
    ]
  });
  assert.equal(withPaidLeaves.absenceDeduction, 0);
  assert.equal(withPaidLeaves.lateDeduction, 0);
  assert.equal(withPaidLeaves.netSalary, baseNoDeduct.netSalary);

  // Unfinalized snapshot must NOT override live profile edits
  const unfinalizedSnap = { ...profile, basicSalary: 4000, month: '2026-01', finalized: false, actualNote: '', clientUpdatedAt: 1 };
  const liveCalc = calculateMonthlyPayroll({ month: '2026-01', profile, records: [], snapshot: unfinalizedSnap });
  assert.equal(liveCalc.basicSalary, 6000);

  // Numeric time parsing avoids "9:00" > "17:00" bug
  assert.ok(parseTimeMinutes('9:00') < parseTimeMinutes('17:00'));
  assert.ok(parseTimeMinutes('17:30') > parseTimeMinutes('17:00'));
});

test('Half Day (HD) and Late (L) time windows deduct missing hours automatically', () => {
  const profile = { ...createDefaultSalaryProfile('101'), basicSalary: 6000, socialInsurance: 0 };
  // hourlyRate = 6000 / 240 = 25 EGP/h, standard daily = 8h (480 mins)
  const hdHalf = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [baseRec({ date: '2026-01-05', status: 'HD', checkInTime: '08:00', checkOutTime: '12:00' })]
  });
  assert.equal(hdHalf.halfDays, 1);
  assert.equal(hdHalf.halfDayMissedMinutesTotal, 240);
  assert.equal(hdHalf.halfDayDeduction, 100); // 4h * 25 = 100 EGP (half daily rate)

  const hdShort = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    records: [baseRec({ date: '2026-01-05', status: 'HD', checkInTime: '08:00', checkOutTime: '15:00' })]
  });
  assert.equal(hdShort.halfDayMissedMinutesTotal, 60);
  assert.equal(hdShort.halfDayDeduction, 25); // 1h missed * 25

  const lateFromTimes = calculateMonthlyPayroll({
    month: '2026-01',
    profile,
    standardCheckInTime: '08:00',
    standardCheckOutTime: '17:00',
    records: [baseRec({ date: '2026-01-06', status: 'L', checkInTime: '09:30', checkOutTime: '16:30', delayMinutes: 0 })]
  });
  assert.equal(lateFromTimes.lateDays, 1);
  assert.equal(lateFromTimes.lateMinutesTotal, 120); // 90m late + 30m early = 120m = 2h
  assert.equal(lateFromTimes.lateDeduction, 50);
});

test('SHINSHIN leave calculation excludes Fri/Sat and CONFIRMED holidays only', () => {
  // Mandatory Example 1: Tuesday (2026-01-06) -> Saturday (2026-01-10) = 5 total days, 2 weekend days, 3 deductible
  const tueToSat = computeLeaveDayBreakdown('2026-01-06', '2026-01-10', DEFAULT_WEEKLY_REST_DAYS, []);
  assert.equal(tueToSat.totalDays, 5);
  assert.equal(tueToSat.weekendDays, 2);
  assert.equal(tueToSat.officialHolidayDays, 0);
  assert.equal(tueToSat.workingDeductibleDays, 3);

  // Mandatory Example 2: Sunday (2026-01-11) -> Wednesday (2026-01-14) with Confirmed Monday Holiday (2026-01-12)
  // Plus an EXPECTED (unconfirmed) holiday on Tuesday (2026-01-13) which must NOT be excluded,
  // Plus a confirmed holiday falling on Friday (2026-01-09) which must NOT be double-excluded.
  const holidays = [
    { date: '2026-01-12', endDate: '2026-01-12', name: 'عطلة مؤكدة', status: 'CONFIRMED' },
    { date: '2026-01-13', endDate: '2026-01-13', name: 'عطلة متوقعة', status: 'EXPECTED' },
    { date: '2026-01-09', endDate: '2026-01-09', name: 'جمعة رسمية', status: 'CONFIRMED' }
  ];
  const sunToWed = computeLeaveDayBreakdown('2026-01-11', '2026-01-14', DEFAULT_WEEKLY_REST_DAYS, holidays);
  assert.equal(sunToWed.totalDays, 4);
  assert.equal(sunToWed.weekendDays, 0);
  assert.equal(sunToWed.officialHolidayDays, 1);
  assert.equal(sunToWed.workingDeductibleDays, 3);

  // Confirmed holiday falling on Friday inside Tue->Sat range must not double-count
  const tueToSatWithFriHol = computeLeaveDayBreakdown('2026-01-06', '2026-01-10', DEFAULT_WEEKLY_REST_DAYS, holidays);
  assert.equal(tueToSatWithFriHol.weekendDays, 2);
  assert.equal(tueToSatWithFriHol.officialHolidayDays, 0);
  assert.equal(tueToSatWithFriHol.workingDeductibleDays, 3);
});

test('Sick leave (S) deducts configurable daily rate on working days only, excluding rest & confirmed holidays', () => {
  // basicSalary = 6000 => dailyBaseRate = 200 EGP
  const defaultProfile = { ...createDefaultSalaryProfile('101'), basicSalary: 6000, socialInsurance: 0 };
  const customProfile = { ...defaultProfile, sickLeaveDeductionRate: 0.5 };
  const holidays = [
    { date: '2026-01-12', endDate: '2026-01-12', name: 'إثنين عطلة', status: 'CONFIRMED' }
  ];

  // 2026-01-09 is Friday (rest), 2026-01-10 is Saturday (rest), 2026-01-12 is Confirmed Holiday, 2026-01-13 is Tuesday (working)
  const records = [
    baseRec({ date: '2026-01-09', status: 'S' }),
    baseRec({ date: '2026-01-10', status: 'S' }),
    baseRec({ date: '2026-01-12', status: 'S' }),
    baseRec({ date: '2026-01-13', status: 'S' })
  ];

  const defaultRes = calculateMonthlyPayroll({
    month: '2026-01',
    profile: defaultProfile,
    holidays,
    records
  });
  assert.equal(defaultRes.sickDays, 4);
  assert.equal(defaultRes.sickBillableDays, 1);
  assert.equal(defaultRes.sickDeductionRatePercent, 75);
  assert.equal(defaultRes.sickDeduction, 150); // 1 * 200 * 0.75

  const customRes = calculateMonthlyPayroll({
    month: '2026-01',
    profile: customProfile,
    holidays,
    records
  });
  assert.equal(customRes.sickBillableDays, 1);
  assert.equal(customRes.sickDeductionRatePercent, 50);
  assert.equal(customRes.sickDeduction, 100); // 1 * 200 * 0.50

  assert.equal(calculateSickLeaveDeduction(2, 6000, 0.75), 300);
});

test('Egypt smart holiday parsers and non-destructive merge preserve manual edits & dismissed keys', () => {
  const nager = parseNagerDateJson([
    { date: '2026-01-07', name: 'Coptic Christmas Day', localName: 'عيد الميلاد المجيد', fixed: true, types: ['Public'] },
    { date: '2026-03-20', name: 'Eid al-Fitr', localName: 'عيد الفطر', fixed: false, types: ['Public'] }
  ]);
  assert.equal(nager.length, 2);
  assert.equal(nager[0].status, 'CONFIRMED');
  assert.equal(nager[1].status, 'EXPECTED'); // Islamic movable stays EXPECTED

  const aladhan = parseAladhanHToGCalendarJson({
    rawJson: {
      data: [{ hijri: { day: '1' }, gregorian: { date: '20-03-2026' } }]
    },
    targetHijriDay: 1,
    spanDays: 3,
    holidayNameAr: 'عيد الفطر المبارك',
    holidayNameEn: 'Eid al-Fitr',
    uidSuffix: 'eid_fitr',
    hijriYear: 1447
  });
  assert.equal(aladhan.length, 1);
  assert.equal(aladhan[0].date, '2026-03-20');
  assert.equal(aladhan[0].endDate, '2026-03-22');
  assert.equal(aladhan[0].status, 'EXPECTED');

  const cabinet = parseEgyptOfficialAnnouncementsHtml(
    '<item>قرر رئيس مجلس الوزراء ترحيل إجازة عيد تحرير سيناء من يوم 25 أبريل 2026 لتكون يوم الخميس الموافق 30 أبريل 2026.</item>',
    'https://www.sis.gov.eg',
    'رئاسة مجلس الوزراء'
  );
  assert.equal(cabinet.length, 1);
  assert.equal(cabinet[0].holidayType, 'SHIFTED');
  assert.equal(cabinet[0].status, 'CONFIRMED');
  assert.equal(cabinet[0].originalDate, '2026-04-25');
  assert.equal(cabinet[0].date, '2026-04-30');

  const mergeRes = mergeEgyptHolidays({
    existing: [
      {
        date: '2026-01-07',
        endDate: '2026-01-07',
        name: 'عيد الميلاد (تعديل يدوي)',
        status: 'CONFIRMED',
        isManuallyModified: true,
        uidKey: 'nager_eg_2026_coptic_christmas_day'
      },
      {
        date: '2026-04-25',
        endDate: '2026-04-25',
        name: 'عيد تحرير سيناء',
        status: 'CONFIRMED',
        holidayType: 'NATIONAL',
        uidKey: 'sinai_2026'
      }
    ],
    remote: [...nager, ...cabinet],
    dismissedKeys: ['nager_eg_2026_eid_al_fitr']
  });

  // Dismissed holiday is NOT re-added
  assert.ok(!mergeRes.mergedHolidays.some((h) => h.uidKey === 'nager_eg_2026_eid_al_fitr'));
  // Manual edit on Jan 7 is preserved untouched
  const jan7 = mergeRes.mergedHolidays.find((h) => h.date === '2026-01-07');
  assert.equal(jan7?.name, 'عيد الميلاد (تعديل يدوي)');
  // Sinai liberation was shifted cleanly to Apr 30 with originalDate recorded
  const sinai = mergeRes.mergedHolidays.find((h) => h.originalDate === '2026-04-25');
  assert.equal(sinai?.date, '2026-04-30');
  assert.equal(sinai?.holidayType, 'SHIFTED');
  assert.equal(mergeRes.shiftedCount, 1);
});

