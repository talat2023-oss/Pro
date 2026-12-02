import React, { useState } from 'react';
import { Download, FileSpreadsheet, Printer } from 'lucide-react';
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
import { calculateMonthlyPayroll, DEFAULT_SYMBOLS, ensureDefaultSymbols, resolveSalaryProfileForCode } from '../lib/payroll';
import {
  exportDailyMatrixCsv,
  exportMonthlySummaryCsv,
  exportPayrollCsv
} from '../lib/exportHelpers';
import { formatEgp, t } from '../lib/i18n';
import { MonthYearSelector } from '../components/UiPrimitives';

export function ReportsView({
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
  summaries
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
}) {
  const [reportMode, setReportMode] = useState<'MONTHLY' | 'ANNUAL'>('MONTHLY');

  const companyName = policy?.companyName || 'Attendance Pro';
  const activeSymbols = ensureDefaultSymbols(policy?.symbols);
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkInStd = policy?.standardCheckInTime || '08:00';
  const checkOutStd = policy?.standardCheckOutTime || '17:00';

  const selectedYear = selectedMonth.slice(0, 4);
  const visibleAccounts = isAdmin
    ? accounts
    : accounts.filter((a) => salaryScopeCodeForEmployee(a.employeeCode) === salaryScopeCodeForEmployee(employeeCode));
  const visibleSummaries = isAdmin
    ? summaries
    : summaries.filter((s) => salaryScopeCodeForEmployee(s.account.employeeCode) === salaryScopeCodeForEmployee(employeeCode));

  const [yNum, mNum] = selectedMonth.split('-').map(Number);
  const daysInMonth = new Date(yNum || 2026, mNum || 1, 0).getDate();

  const recordsByEmpCode: Record<string, Record<string, CloudDayRecord>> = {};
  visibleAccounts.forEach((emp) => {
    const recs = months.find((m) => m.employeeCode === emp.employeeCode && m.month === selectedMonth)?.records || [];
    recordsByEmpCode[emp.employeeCode] = Object.fromEntries(recs.map((r) => [r.date, r]));
  });

  const monthlyPayrolls = visibleAccounts.map((emp) => {
    const scope = salaryScopeCodeForEmployee(emp.employeeCode);
    const recs = months.find((m) => salaryScopeCodeForEmployee(m.employeeCode) === scope && m.month === selectedMonth)?.records || [];
    const profile = resolveSalaryProfileForCode(emp.employeeCode, salaryProfiles, 0);
    const snap = salarySnapshots.find((s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === selectedMonth);
    return {
      account: emp,
      breakdown: calculateMonthlyPayroll({
        month: selectedMonth,
        profile,
        records: recs,
        customItems: salaryItems,
        holidays,
        weeklyRestDays,
        standardCheckInTime: checkInStd,
        standardCheckOutTime: checkOutStd,
        snapshot: snap || null,
        symbols: activeSymbols
      })
    };
  });

  const annualRows = Array.from({ length: 12 }, (_, idx) => {
    const mStr = `${selectedYear}-${String(idx + 1).padStart(2, '0')}`;
    const targetEmp = visibleAccounts[0];
    const scope = targetEmp ? salaryScopeCodeForEmployee(targetEmp.employeeCode) : salaryScopeCodeForEmployee(employeeCode);
    const recs = months.find((m) => salaryScopeCodeForEmployee(m.employeeCode) === scope && m.month === mStr)?.records || [];
    const profile = resolveSalaryProfileForCode(scope, salaryProfiles, 0);
    const snap = salarySnapshots.find((s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === mStr);
    return calculateMonthlyPayroll({
      month: mStr,
      profile,
      records: recs,
      customItems: salaryItems,
      holidays,
      weeklyRestDays,
      standardCheckInTime: checkInStd,
      standardCheckOutTime: checkOutStd,
      snapshot: snap || null,
      symbols: activeSymbols
    });
  });

  return (
    <div className="space-y-4">
      <div className="no-print flex flex-wrap items-center justify-between gap-3">
        <MonthYearSelector month={selectedMonth} onChange={onSelectMonth} isAr={isAr} />
        <div className="flex rounded-2xl border border-border bg-surface p-1 shadow-sm">
          <button
            type="button"
            onClick={() => setReportMode('MONTHLY')}
            className={`rounded-xl px-4 py-2 text-xs font-bold ${reportMode === 'MONTHLY' ? 'bg-primary text-on-primary' : 'text-text-muted'}`}
          >
            {t('التقرير الشهري', 'Monthly Report', isAr)}
          </button>
          <button
            type="button"
            onClick={() => setReportMode('ANNUAL')}
            className={`rounded-xl px-4 py-2 text-xs font-bold ${reportMode === 'ANNUAL' ? 'bg-primary text-on-primary' : 'text-text-muted'}`}
          >
            {t(`التقرير السنوي (${selectedYear})`, `Annual Report (${selectedYear})`, isAr)}
          </button>
        </div>
      </div>

      {/* Export Bar */}
      <div className="no-print flex flex-wrap gap-2 rounded-3xl border border-border bg-surface p-4 shadow-sm">
        <button
          type="button"
          onClick={() => window.print()}
          className="inline-flex items-center gap-1.5 rounded-xl bg-primary px-4 py-2 text-xs font-bold text-on-primary"
        >
          <Printer className="h-4 w-4" />
          <span>{t('طباعة / حفظ PDF', 'Print / Save PDF', isAr)}</span>
        </button>
        <button
          type="button"
          onClick={() => exportMonthlySummaryCsv(selectedMonth, companyName, visibleSummaries, isAr)}
          className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3.5 py-2 text-xs font-bold text-text-main"
        >
          <FileSpreadsheet className="h-4 w-4 text-emerald-600" />
          <span>{t('تصدير ملخص الحضور CSV', 'Export Summary CSV', isAr)}</span>
        </button>
        <button
          type="button"
          onClick={() => exportDailyMatrixCsv(selectedMonth, daysInMonth, visibleAccounts, recordsByEmpCode)}
          className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3.5 py-2 text-xs font-bold text-text-main"
        >
          <Download className="h-4 w-4 text-secondary" />
          <span>{t('تصدير مصفوفة الأيام CSV', 'Export Daily Matrix CSV', isAr)}</span>
        </button>
        <button
          type="button"
          onClick={() =>
            exportPayrollCsv(
              reportMode === 'MONTHLY' ? selectedMonth : selectedYear,
              companyName,
              reportMode === 'MONTHLY' ? monthlyPayrolls.map((x) => x.breakdown) : annualRows,
              isAr
            )
          }
          className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface-variant px-3.5 py-2 text-xs font-bold text-text-main"
        >
          <Download className="h-4 w-4 text-teal-600" />
          <span>{t('تصدير كشف الرواتب CSV', 'Export Payroll CSV', isAr)}</span>
        </button>
      </div>

      {reportMode === 'MONTHLY' ? (
        <div className="overflow-hidden rounded-3xl border border-border bg-surface shadow-sm">
          <div className="border-b border-border px-5 py-4">
            <h3 className="text-sm font-black text-text-main">
              {companyName} — {t(`تقرير الحضور والرواتب لشهر ${selectedMonth}`, `Attendance & Payroll Report (${selectedMonth})`, isAr)}
            </h3>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-start text-xs">
              <thead className="bg-surface-variant text-text-muted">
                <tr>
                  <th className="px-4 py-3 text-start">{t('الموظف', 'Employee', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('حضور', 'Present', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('غياب', 'Absent', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('نص يوم', 'Half Day', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('إجازات', 'Leaves', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('السهرات', 'Night', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('ساعات إضافي', 'OT Hrs', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('الإضافي + الوجبات', 'OT + Meals', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('الضريبة', 'Tax', isAr)}</th>
                  <th className="px-4 py-3 text-end">{t('صافي المرتب', 'Net Pay', isAr)}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {monthlyPayrolls.map(({ account, breakdown }) => {
                  const leaves =
                    breakdown.annualLeaveDays +
                    breakdown.casualLeaveDays +
                    breakdown.sickDays +
                    breakdown.factoryHolidayDays;
                  return (
                    <tr key={account.employeeCode} className="hover:bg-surface-variant/40">
                      <td className="px-4 py-3 font-extrabold text-text-main">
                        {account.employeeName} <span className="text-text-muted">({account.employeeCode})</span>
                      </td>
                      <td className="px-3 py-3 text-center font-bold text-emerald-600">{breakdown.presentDays}</td>
                      <td className="px-3 py-3 text-center font-bold text-rose-600">{breakdown.absentDays}</td>
                      <td className="px-3 py-3 text-center font-bold text-pink-600">
                        {breakdown.halfDays}
                        {breakdown.halfDays > 0 && breakdown.halfDayMissedMinutesTotal > 0
                          ? ` (${breakdown.halfDayMissedMinutesTotal}د)`
                          : ''}
                      </td>
                      <td className="px-3 py-3 text-center">{leaves}</td>
                      <td className="px-3 py-3 text-center font-bold text-indigo-600">{breakdown.nightShiftCount}</td>
                      <td className="px-3 py-3 text-center font-bold">{breakdown.totalOvertimeHours.toFixed(1)}h</td>
                      <td className="px-3 py-3 text-center font-bold text-teal-600">
                        {formatEgp(breakdown.totalOvertimePayIncludingMeals, isAr, 0)}
                      </td>
                      <td className="px-3 py-3 text-center text-rose-600">{formatEgp(breakdown.monthlyTax, isAr, 0)}</td>
                      <td className="px-4 py-3 text-end font-black text-emerald-700 dark:text-emerald-400">
                        {formatEgp(breakdown.netSalary, isAr)}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        <div className="overflow-hidden rounded-3xl border border-border bg-surface shadow-sm">
          <div className="border-b border-border px-5 py-4">
            <h3 className="text-sm font-black text-text-main">
              {t(
                `الملخص السنوي لعام ${selectedYear} — ${visibleAccounts[0]?.employeeName || employeeCode}`,
                `Annual Summary ${selectedYear} — ${visibleAccounts[0]?.employeeName || employeeCode}`,
                isAr
              )}
            </h3>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-start text-xs">
              <thead className="bg-surface-variant text-text-muted">
                <tr>
                  <th className="px-4 py-3 text-start">{t('الشهر', 'Month', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('أيام العمل', 'Working', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('ساعات إضافي', 'OT Hrs', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('وجبات', 'Meals', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('الإجمالي', 'Gross', isAr)}</th>
                  <th className="px-3 py-3 text-center">{t('الضريبة + التأمين', 'Tax + Ins.', isAr)}</th>
                  <th className="px-4 py-3 text-end">{t('الصافي', 'Net', isAr)}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {annualRows.map((row) => (
                  <tr key={row.month} className="hover:bg-surface-variant/40">
                    <td className="px-4 py-2.5 font-extrabold text-text-main">{row.month}</td>
                    <td className="px-3 py-2.5 text-center">{row.actualWorkingDays}</td>
                    <td className="px-3 py-2.5 text-center font-bold">{row.totalOvertimeHours.toFixed(1)}h</td>
                    <td className="px-3 py-2.5 text-center">{formatEgp(row.overtimeMealsAmount, isAr, 0)}</td>
                    <td className="px-3 py-2.5 text-center">{formatEgp(row.grossSalary, isAr, 0)}</td>
                    <td className="px-3 py-2.5 text-center text-rose-600">
                      {formatEgp(row.monthlyTax + row.socialInsurance, isAr, 0)}
                    </td>
                    <td className="px-4 py-2.5 text-end font-black text-emerald-700 dark:text-emerald-400">
                      {formatEgp(row.netSalary, isAr)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
