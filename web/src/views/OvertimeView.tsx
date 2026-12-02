import React from 'react';
import { Calculator, Clock, Coffee, Moon, Sparkles } from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudDayRecord,
  CloudEmployeeAccount,
  MonthlyEmployeeSummary,
  MonthlySalarySnapshot,
  SalaryItem,
  SalaryProfile
} from '../types/models';
import { salaryScopeCodeForEmployee } from '../lib/crypto';
import {
  calculateMonthlyPayroll,
  DEFAULT_SYMBOLS,
  resolveSalaryProfileForCode
} from '../lib/payroll';
import { formatEgp, t } from '../lib/i18n';
import { MonthYearSelector, StatCard } from '../components/UiPrimitives';

export function OvertimeView({
  isAr,
  isAdmin,
  employeeCode,
  accounts,
  months,
  policy,
  salaryProfiles,
  salaryItems,
  salarySnapshots,
  selectedMonth,
  onSelectMonth,
  summaries,
  onOpenCalculator
}: {
  isAr: boolean;
  isAdmin: boolean;
  employeeCode: string;
  accounts: CloudEmployeeAccount[];
  months: Array<{ employeeCode: string; month: string; records: CloudDayRecord[] }>;
  policy: CloudCompanyPolicy | null;
  salaryProfiles: SalaryProfile[];
  salaryItems: SalaryItem[];
  salarySnapshots: MonthlySalarySnapshot[];
  selectedMonth: string;
  onSelectMonth: (m: string) => void;
  summaries: MonthlyEmployeeSummary[];
  onOpenCalculator: (code: string) => void;
}) {
  const activeSymbols = policy?.symbols?.length ? policy.symbols : DEFAULT_SYMBOLS;
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkOutStd = policy?.standardCheckOutTime || '17:00';

  const visibleAccounts = isAdmin
    ? accounts
    : accounts.filter((a) => salaryScopeCodeForEmployee(a.employeeCode) === salaryScopeCodeForEmployee(employeeCode));

  const rows = visibleAccounts.map((acc) => {
    const scope = salaryScopeCodeForEmployee(acc.employeeCode);
    const records =
      months.find((m) => salaryScopeCodeForEmployee(m.employeeCode) === scope && m.month === selectedMonth)?.records || [];
    const profile = resolveSalaryProfileForCode(acc.employeeCode, salaryProfiles, 0);
    const snap = salarySnapshots.find(
      (s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === selectedMonth
    );
    const breakdown = calculateMonthlyPayroll({
      month: selectedMonth,
      profile,
      records,
      customItems: salaryItems,
      holidays,
      weeklyRestDays,
      standardCheckOutTime: checkOutStd,
      snapshot: snap || null,
      symbols: activeSymbols
    });
    const summary = summaries.find((s) => s.account.employeeCode === acc.employeeCode);
    return { acc, breakdown, summary };
  });

  const totals = rows.reduce(
    (acc, r) => ({
      hours: acc.hours + r.breakdown.totalOvertimeHours,
      nightCount: acc.nightCount + r.breakdown.nightShiftCount,
      meals: acc.meals + r.breakdown.overtimeMealsAmount,
      pay: acc.pay + r.breakdown.totalOvertimePayIncludingMeals
    }),
    { hours: 0, nightCount: 0, meals: 0, pay: 0 }
  );

  return (
    <div className="space-y-4">
      <MonthYearSelector month={selectedMonth} onChange={onSelectMonth} isAr={isAr} />

      <div className="rounded-2xl border border-indigo-200 bg-indigo-50/70 p-4 text-xs font-semibold text-indigo-950 dark:border-indigo-900 dark:bg-indigo-950/30 dark:text-indigo-100">
        <div className="mb-1 flex items-center gap-1.5 font-extrabold">
          <Sparkles className="h-4 w-4 text-indigo-600 dark:text-indigo-300" />
          <span>{t('قواعد الحساب المعتمدة المطابقة لتطبيق Android:', 'Active Overtime Rules (Synced with Android):', isAr)}</span>
        </div>
        <div className="flex flex-wrap gap-x-4 gap-y-1 opacity-90">
          <span>• {t('السهرة: 3 ساعات (1.7 + 1.35 + 1.35 = 4.40) + وجبة 85 ج', 'Night Shift: 3h (1.7 + 1.35 + 1.35 = 4.40) + 85 EGP meal', isAr)}</span>
          <span>• {t('السبت: 16 ساعة + وجبة 85 ج', 'Saturday: 16h + 85 EGP meal', isAr)}</span>
          <span>• {t('السبت + سهرة: 22 ساعة + وجبة واحدة 85 ج', 'Sat + Night: 22h + single 85 EGP meal', isAr)}</span>
          <span>• {t('البيات (Ns): 25.5 ساعة بدون وجبة', 'Overnight (Ns): 25.5h without meal', isAr)}</span>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        <StatCard
          label={t('إجمالي ساعات الإضافي', 'Total Overtime Hours', isAr)}
          value={totals.hours.toFixed(1)}
          accentClass="text-secondary"
          icon={<Clock className="h-4 w-4" />}
        />
        <StatCard
          label={t('عدد السهرات', 'Night Shifts', isAr)}
          value={totals.nightCount}
          accentClass="text-indigo-600 dark:text-indigo-400"
          icon={<Moon className="h-4 w-4" />}
        />
        <StatCard
          label={t('إجمالي بدل الوجبات', 'Total Meals Allowance', isAr)}
          value={formatEgp(totals.meals, isAr, 0)}
          accentClass="text-amber-600 dark:text-amber-400"
          icon={<Coffee className="h-4 w-4" />}
        />
        <StatCard
          label={t('قيمة الإضافي + الوجبات', 'OT + Meals Pay', isAr)}
          value={formatEgp(totals.pay, isAr, 0)}
          accentClass="text-emerald-600 dark:text-emerald-400"
          icon={<Calculator className="h-4 w-4" />}
        />
      </div>

      <div className="space-y-3">
        {rows.map(({ acc, breakdown }) => (
          <div key={acc.employeeCode} className="rounded-3xl border border-border bg-surface p-4 shadow-sm">
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border pb-3">
              <div>
                <div className="flex items-center gap-2">
                  <span className="rounded-lg bg-primary px-2 py-0.5 text-xs font-black text-on-primary">{acc.employeeCode}</span>
                  <h3 className="text-sm font-extrabold text-text-main">{acc.employeeName}</h3>
                </div>
                <p className="mt-0.5 text-[11px] text-text-muted">
                  {t('سعر الساعة:', 'Hourly:', isAr)} {breakdown.hourlyRate.toFixed(2)} {isAr ? 'ج.م' : 'EGP'} •{' '}
                  {t('الأيام الفعلية:', 'Working days:', isAr)} {breakdown.actualWorkingDays}
                </p>
              </div>
              <button
                type="button"
                onClick={() => onOpenCalculator(acc.employeeCode)}
                className="inline-flex items-center gap-1.5 rounded-xl bg-secondary px-3 py-1.5 text-xs font-bold text-on-secondary"
              >
                <Calculator className="h-3.5 w-3.5" />
                <span>{t('تفاصيل المرتب', 'Salary Details', isAr)}</span>
              </button>
            </div>

            <div className="mt-3 grid grid-cols-2 gap-2 text-xs sm:grid-cols-3 lg:grid-cols-6">
              <div className="rounded-xl bg-surface-variant p-2.5">
                <div className="text-[10px] text-text-muted">{t('السهرات (3 س)', 'Night (3h)', isAr)}</div>
                <div className="font-extrabold text-text-main">
                  {breakdown.nightShiftCount} {t('يوم', 'd', isAr)} • {breakdown.nightShiftHours.toFixed(1)}h
                </div>
                <div className="text-[11px] font-bold text-indigo-600">{formatEgp(breakdown.nightShiftPay, isAr, 0)}</div>
              </div>
              <div className="rounded-xl bg-surface-variant p-2.5">
                <div className="text-[10px] text-text-muted">{t('السبت (16 س)', 'Sat (16h)', isAr)}</div>
                <div className="font-extrabold text-text-main">
                  {breakdown.saturdayCount} {t('يوم', 'd', isAr)} • {breakdown.saturdayHours.toFixed(1)}h
                </div>
                <div className="text-[11px] font-bold text-emerald-600">{formatEgp(breakdown.saturdayPay, isAr, 0)}</div>
              </div>
              <div className="rounded-xl bg-surface-variant p-2.5">
                <div className="text-[10px] text-text-muted">{t('السبت+سهرة (22 س)', 'Sat+Night (22h)', isAr)}</div>
                <div className="font-extrabold text-text-main">
                  {breakdown.saturdayWithNightCount} {t('يوم', 'd', isAr)} • {breakdown.saturdayWithNightHours.toFixed(1)}h
                </div>
                <div className="text-[11px] font-bold text-teal-600">{formatEgp(breakdown.saturdayWithNightPay, isAr, 0)}</div>
              </div>
              <div className="rounded-xl bg-surface-variant p-2.5">
                <div className="text-[10px] text-text-muted">{t('البيات (25.5 س)', 'Overnight (25.5h)', isAr)}</div>
                <div className="font-extrabold text-text-main">
                  {breakdown.overnightCount} {t('يوم', 'd', isAr)} • {breakdown.overnightHours.toFixed(1)}h
                </div>
                <div className="text-[11px] font-bold text-purple-600">{formatEgp(breakdown.overnightPay, isAr, 0)}</div>
              </div>
              <div className="rounded-xl bg-surface-variant p-2.5">
                <div className="text-[10px] text-text-muted">{t('بدل الوجبات', 'Meals', isAr)}</div>
                <div className="font-extrabold text-text-main">
                  {breakdown.overtimeMealsCount} × {breakdown.profile.overtimeMealAmount}
                </div>
                <div className="text-[11px] font-bold text-amber-600">{formatEgp(breakdown.overtimeMealsAmount, isAr, 0)}</div>
              </div>
              <div className="rounded-xl bg-emerald-50 p-2.5 dark:bg-emerald-950/30">
                <div className="text-[10px] text-emerald-700 dark:text-emerald-300">{t('إجمالي الإضافي', 'Total OT', isAr)}</div>
                <div className="font-black text-text-main">{breakdown.totalOvertimeHours.toFixed(1)}h</div>
                <div className="text-xs font-black text-emerald-600 dark:text-emerald-400">
                  {formatEgp(breakdown.totalOvertimePayIncludingMeals, isAr, 0)}
                </div>
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
