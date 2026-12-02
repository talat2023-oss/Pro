import React from 'react';
import { ChevronLeft, ChevronRight, X } from 'lucide-react';
import type { CloudEmployeeAccount, CloudSymbolItem } from '../types/models';
import { ADMIN_CODE } from '../lib/crypto';
import { DEFAULT_SYMBOLS } from '../lib/payroll';
import { formatMonthLabel, shiftMonth, t } from '../lib/i18n';

export function AttendanceBadge({
  code,
  symbols = DEFAULT_SYMBOLS,
  compact = false
}: {
  code: string;
  symbols?: CloudSymbolItem[];
  compact?: boolean;
}) {
  const trimmed = code.trim();
  const sym = symbols.find((s) => s.code.toUpperCase() === trimmed.toUpperCase());
  const isOtherLeave = !sym && (trimmed === 'أخرى' || trimmed.toUpperCase() === 'OTHER');
  const color = sym?.colorHex || (isOtherLeave ? '#3B82F6' : '#64748B');
  return (
    <span
      className={`inline-flex items-center justify-center rounded-lg font-extrabold text-white shadow-sm ${
        compact ? 'px-1.5 py-0.5 text-[10px]' : 'px-2.5 py-1 text-xs'
      }`}
      style={{ backgroundColor: color }}
      title={sym ? `${sym.titleAr} (${sym.code})` : isOtherLeave ? 'إجازة أخرى' : code}
    >
      {code}
    </span>
  );
}

export function MonthYearSelector({
  month,
  onChange,
  isAr
}: {
  month: string;
  onChange: (nextMonth: string) => void;
  isAr: boolean;
}) {
  return (
    <div className="flex items-center justify-between gap-2 rounded-2xl border border-border bg-surface px-3 py-2 shadow-sm">
      <button
        type="button"
        onClick={() => onChange(shiftMonth(month, -1))}
        className="flex h-10 w-10 items-center justify-center rounded-xl bg-surface-variant text-text-main hover:opacity-80"
        aria-label={t('الشهر السابق', 'Previous Month', isAr)}
      >
        {isAr ? <ChevronRight className="h-5 w-5" /> : <ChevronLeft className="h-5 w-5" />}
      </button>
      <div className="flex flex-col items-center">
        <span className="text-sm font-extrabold text-text-main">{formatMonthLabel(month, isAr)}</span>
        <input
          type="month"
          value={month}
          onChange={(e) => e.target.value && onChange(e.target.value)}
          className="mt-0.5 cursor-pointer bg-transparent text-center text-[11px] font-semibold text-text-muted outline-none"
        />
      </div>
      <button
        type="button"
        onClick={() => onChange(shiftMonth(month, 1))}
        className="flex h-10 w-10 items-center justify-center rounded-xl bg-surface-variant text-text-main hover:opacity-80"
        aria-label={t('الشهر التالي', 'Next Month', isAr)}
      >
        {isAr ? <ChevronLeft className="h-5 w-5" /> : <ChevronRight className="h-5 w-5" />}
      </button>
    </div>
  );
}

export function EmployeeSelectorStrip({
  employees,
  selectedCode,
  onSelect,
  includeAdmin = true,
  isAr
}: {
  employees: CloudEmployeeAccount[];
  selectedCode: string;
  onSelect: (code: string) => void;
  includeAdmin?: boolean;
  isAr: boolean;
}) {
  return (
    <div className="flex items-center gap-2 overflow-x-auto pb-1">
      {includeAdmin && (
        <button
          type="button"
          onClick={() => onSelect(ADMIN_CODE)}
          className={`shrink-0 rounded-full border px-3.5 py-2 text-xs font-bold transition ${
            selectedCode === ADMIN_CODE
              ? 'border-primary bg-primary text-on-primary shadow-sm'
              : 'border-border bg-surface text-text-main hover:bg-surface-variant'
          }`}
        >
          {t(`مرتبي (الأدمن ${ADMIN_CODE})`, `My Salary (Admin ${ADMIN_CODE})`, isAr)}
        </button>
      )}
      {employees.map((emp) => {
        const active = selectedCode === emp.employeeCode;
        return (
          <button
            key={emp.employeeCode}
            type="button"
            onClick={() => onSelect(emp.employeeCode)}
            className={`flex shrink-0 flex-col items-start rounded-2xl border px-3.5 py-1.5 text-start transition ${
              active
                ? 'border-secondary bg-secondary text-on-secondary shadow-sm'
                : 'border-border bg-surface text-text-main hover:bg-surface-variant'
            }`}
          >
            <span className="text-xs font-bold leading-tight">{emp.employeeName}</span>
            <span className={`text-[10px] font-semibold leading-tight ${active ? 'opacity-90' : 'text-text-muted'}`}>
              {emp.employeeCode}
            </span>
          </button>
        );
      })}
    </div>
  );
}

export function StatCard({
  label,
  value,
  subValue,
  accentClass = 'text-primary',
  icon
}: {
  label: string;
  value: string | number;
  subValue?: string;
  accentClass?: string;
  icon?: React.ReactNode;
}) {
  return (
    <div className="rounded-2xl border border-border bg-surface p-4 shadow-sm">
      <div className="flex items-center justify-between">
        <span className="text-xs font-semibold text-text-muted">{label}</span>
        {icon && <div className="text-text-muted">{icon}</div>}
      </div>
      <div className={`mt-1.5 text-xl font-black ${accentClass}`}>{value}</div>
      {subValue && <div className="mt-0.5 text-[11px] font-medium text-text-muted">{subValue}</div>}
    </div>
  );
}

export function Modal({
  open,
  onClose,
  title,
  children,
  maxWidth = 'max-w-lg'
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  maxWidth?: string;
}) {
  if (!open) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 p-4 backdrop-blur-sm">
      <div
        className={`flex max-h-[90vh] w-full ${maxWidth} flex-col overflow-hidden rounded-3xl border border-border bg-surface shadow-2xl`}
      >
        <div className="flex items-center justify-between border-b border-border px-5 py-4">
          <h3 className="text-base font-extrabold text-text-main">{title}</h3>
          <button
            type="button"
            onClick={onClose}
            className="flex h-9 w-9 items-center justify-center rounded-full bg-surface-variant text-text-main hover:opacity-80"
          >
            <X className="h-4 w-4" />
          </button>
        </div>
        <div className="overflow-y-auto p-5">{children}</div>
      </div>
    </div>
  );
}
