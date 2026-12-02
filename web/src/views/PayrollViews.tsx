import React, { useEffect, useState } from 'react';
import {
  CheckCircle2,
  FileCheck2,
  Lock,
  Plus,
  Printer,
  Save,
  ShieldAlert,
  Sliders,
  Trash2,
  TrendingUp
} from 'lucide-react';
import type {
  CloudCompanyPolicy,
  CloudDayRecord,
  CloudEmployeeAccount,
  FridayHolidayCalcMode,
  MonthlySalarySnapshot,
  SalaryCalculationMethod,
  SalaryItem,
  SalaryItemCategory,
  SalaryProfile,
  TaxBracketRule
} from '../types/models';
import { ADMIN_CODE, ALL_SCOPE_CODE, salaryScopeCodeForEmployee } from '../lib/crypto';
import {
  calculateMonthlyPayroll,
  createDefaultSalaryProfile,
  DEFAULT_SYMBOLS,
  ensureDefaultSymbols,
  resolveSalaryProfileForCode
} from '../lib/payroll';
import { getDefaultPersonalExemption, parseBrackets, TAX_YEAR_CUSTOM } from '../lib/egyptianTax';
import { exportPayrollCsv } from '../lib/exportHelpers';
import { formatEgp, t } from '../lib/i18n';
import { EmployeeSelectorStrip, Modal, MonthYearSelector } from '../components/UiPrimitives';
import {
  deleteSalaryItemFromCloud,
  pushSalaryItemToCloud,
  pushSalaryProfileToCloud,
  pushSalarySnapshotToCloud
} from '../firebase/syncService';

function NumberField({
  label,
  value,
  onChange,
  disabled = false,
  step = 'any'
}: {
  label: string;
  value: number;
  onChange: (n: number) => void;
  disabled?: boolean;
  step?: string;
}) {
  return (
    <div>
      <label className="mb-1 block text-[11px] font-bold text-text-muted">{label}</label>
      <input
        type="number"
        step={step}
        disabled={disabled}
        value={Number.isFinite(value) ? value : 0}
        onChange={(e) => onChange(parseFloat(e.target.value) || 0)}
        className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold text-text-main outline-none focus:border-secondary disabled:opacity-60"
      />
    </div>
  );
}

// ======================== 1. SALARY SETTINGS VIEW ========================
export function SalarySettingsView({
  isAr,
  isAdmin,
  employeeCode,
  canEditSalary,
  accounts,
  salaryProfiles,
  salaryItems,
  targetCode,
  onSelectTargetCode
}: {
  isAr: boolean;
  isAdmin: boolean;
  employeeCode: string;
  canEditSalary: boolean;
  accounts: CloudEmployeeAccount[];
  salaryProfiles: SalaryProfile[];
  salaryItems: SalaryItem[];
  targetCode: string;
  onSelectTargetCode: (code: string) => void;
}) {
  const effectiveCode = isAdmin ? targetCode : salaryScopeCodeForEmployee(employeeCode);
  const existingProfile = resolveSalaryProfileForCode(effectiveCode, salaryProfiles, 0);

  const [form, setForm] = useState<SalaryProfile>(existingProfile);
  const [saving, setSaving] = useState(false);
  const [savedToast, setSavedToast] = useState<string | null>(null);
  const [showBracketModal, setShowBracketModal] = useState(false);
  const [bracketsDraft, setBracketsDraft] = useState<TaxBracketRule[]>([]);

  const [showItemModal, setShowItemModal] = useState(false);
  const [itemName, setItemName] = useState('');
  const [itemAmount, setItemAmount] = useState('0');
  const [itemCategory, setItemCategory] = useState<SalaryItemCategory>('EARNING');
  const [itemMethod, setItemMethod] = useState<SalaryCalculationMethod>('FIXED_AMOUNT');
  const [itemScopeEmp, setItemScopeEmp] = useState<string>(effectiveCode === ADMIN_CODE ? ALL_SCOPE_CODE : effectiveCode);
  const [itemTaxable, setItemTaxable] = useState(true);
  const [itemDeduction, setItemDeduction] = useState(false);
  const [itemMonthScope, setItemMonthScope] = useState('');

  useEffect(() => {
    setForm(resolveSalaryProfileForCode(effectiveCode, salaryProfiles, 0));
  }, [effectiveCode, salaryProfiles]);

  const editable = isAdmin || (canEditSalary && !existingProfile.settingsLocked);

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editable) return;
    setSaving(true);
    try {
      await pushSalaryProfileToCloud(effectiveCode, form);
      setSavedToast(t('تم حفظ ومزامنة إعدادات المرتب مع Android والسحابة بنجاح', 'Salary settings saved & synced to cloud', isAr));
    } finally {
      setSaving(false);
    }
  };

  const handleUnlockByPermittedEmployee = async () => {
    if (isAdmin || !canEditSalary) return;
    setSaving(true);
    try {
      const unlocked = { ...form, settingsLocked: false };
      setForm(unlocked);
      await pushSalaryProfileToCloud(effectiveCode, unlocked);
    } finally {
      setSaving(false);
    }
  };

  const scopedItems = salaryItems.filter((i) => {
    const sc = (i.employeeCode || ALL_SCOPE_CODE).toUpperCase();
    return sc === ALL_SCOPE_CODE || sc === salaryScopeCodeForEmployee(effectiveCode) || isAdmin;
  });

  return (
    <div className="space-y-5">
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-lg font-black text-text-main">
              {t('إعدادات المرتب وقواعد الإضافي والضرائب', 'Salary, Overtime & Tax Settings', isAr)}
            </h2>
            <p className="text-xs text-text-muted">
              {t('جميع التعديلات هنا تُزامن فورياً مع تطبيق Android', 'Changes sync immediately with the Android app', isAr)}
            </p>
          </div>
          {!editable && (
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-100 px-3 py-1.5 text-xs font-bold text-amber-800">
                <Lock className="h-3.5 w-3.5" />
                <span>
                  {canEditSalary && existingProfile.settingsLocked
                    ? t('الحماية المحلية مفعلة — يمكنك فك القفل للتعديل', 'Safety lock enabled — unlock to edit', isAr)
                    : t('عرض فقط (التعديل مفعّل للأدمن فقط)', 'Read Only (Locked by Admin)', isAr)}
                </span>
              </span>
              {canEditSalary && existingProfile.settingsLocked && (
                <button
                  type="button"
                  disabled={saving}
                  onClick={handleUnlockByPermittedEmployee}
                  className="rounded-full bg-emerald-600 px-3 py-1.5 text-xs font-bold text-white hover:opacity-90"
                >
                  {t('فك القفل للتعديل', 'Unlock to Edit', isAr)}
                </button>
              )}
            </div>
          )}
        </div>

        {isAdmin && (
          <div className="mt-3">
            <EmployeeSelectorStrip
              employees={accounts}
              selectedCode={effectiveCode}
              onSelect={onSelectTargetCode}
              includeAdmin={true}
              isAr={isAr}
            />
          </div>
        )}
      </div>

      {savedToast && (
        <div className="flex items-center justify-between rounded-2xl border border-emerald-300 bg-emerald-50 px-4 py-3 text-xs font-bold text-emerald-900">
          <span className="flex items-center gap-1.5">
            <CheckCircle2 className="h-4 w-4 text-emerald-600" />
            {savedToast}
          </span>
          <button type="button" onClick={() => setSavedToast(null)} className="underline">OK</button>
        </div>
      )}

      <form onSubmit={handleSaveProfile} className="space-y-5">
        {/* Section 1: Basic & Allowances */}
        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <h3 className="mb-3 text-sm font-extrabold text-text-main">{t('1. الأجر الأساسي والبدلات الثابتة', '1. Basic Salary & Fixed Allowances', isAr)}</h3>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <NumberField label={t('المرتب الأساسي', 'Basic Salary', isAr)} value={form.basicSalary} onChange={(v) => setForm({ ...form, basicSalary: v })} disabled={!editable} />
            <NumberField label={t('التأمينات الاجتماعية', 'Social Insurance', isAr)} value={form.socialInsurance} onChange={(v) => setForm({ ...form, socialInsurance: v })} disabled={!editable} />
            <NumberField label={t('بدلات ثابتة إجمالية', 'Fixed Allowances', isAr)} value={form.fixedAllowances} onChange={(v) => setForm({ ...form, fixedAllowances: v })} disabled={!editable} />
            <NumberField label={t('بدل طبيعة عمل', 'Work Allowance', isAr)} value={form.workAllowance} onChange={(v) => setForm({ ...form, workAllowance: v })} disabled={!editable} />
            <NumberField label={t('بدل وجبة ثابت', 'Fixed Meal Allowance', isAr)} value={form.mealAllowance} onChange={(v) => setForm({ ...form, mealAllowance: v })} disabled={!editable} />
            <NumberField label={t('بدل/علاوة خاصة', 'Special Allowance', isAr)} value={form.specialAllowance} onChange={(v) => setForm({ ...form, specialAllowance: v })} disabled={!editable} />
            <NumberField label={t('حافز انتظام', 'Attendance Bonus', isAr)} value={form.attendanceBonus} onChange={(v) => setForm({ ...form, attendanceBonus: v })} disabled={!editable} />
            <NumberField label={t('ساعات العمل الشهرية (240)', 'Monthly Working Hrs (240)', isAr)} value={form.monthlyWorkingHours} onChange={(v) => setForm({ ...form, monthlyWorkingHours: v })} disabled={!editable} />
            <NumberField label={t('مستحقات ثابتة أخرى', 'Other Fixed Earnings', isAr)} value={form.otherFixedEarnings} onChange={(v) => setForm({ ...form, otherFixedEarnings: v })} disabled={!editable} />
            <NumberField label={t('خصومات ثابتة أخرى', 'Other Deductions', isAr)} value={form.otherDeductions} onChange={(v) => setForm({ ...form, otherDeductions: v })} disabled={!editable} />
          </div>
        </div>

        {/* Section 2: Overtime Equations */}
        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <h3 className="mb-3 text-sm font-extrabold text-text-main">{t('2. معادلات السهرة والسبت والبيات (ثوابت المصنع)', '2. Night Shift, Saturday & Overnight Rules', isAr)}</h3>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <NumberField label={t('ساعات السهرة (افتراضي 3)', 'Night Shift Hours (3)', isAr)} value={form.nightShiftHours} onChange={(v) => setForm({ ...form, nightShiftHours: Math.max(1, Math.trunc(v)) })} disabled={!editable} step="1" />
            <div>
              <label className="mb-1 block text-[11px] font-bold text-text-muted">{t('معاملات السهرة (1.70,1.35,1.35)', 'Night Multipliers', isAr)}</label>
              <input
                type="text"
                disabled={!editable}
                value={form.nightShiftMultipliers}
                onChange={(e) => setForm({ ...form, nightShiftMultipliers: e.target.value })}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold outline-none focus:border-secondary disabled:opacity-60"
              />
            </div>
            <NumberField label={t('بدل الوجبة (افتراضي 85 ج)', 'Overtime Meal (85 EGP)', isAr)} value={form.overtimeMealAmount} onChange={(v) => setForm({ ...form, overtimeMealAmount: v })} disabled={!editable} />
            <NumberField label={t('ساعات السبت (افتراضي 16)', 'Saturday Hours (16)', isAr)} value={form.saturdayHours} onChange={(v) => setForm({ ...form, saturdayHours: v })} disabled={!editable} />
            <NumberField label={t('ساعات السبت + سهرة (22)', 'Sat + Night Hours (22)', isAr)} value={form.saturdayNightHours} onChange={(v) => setForm({ ...form, saturdayNightHours: v })} disabled={!editable} />
            <NumberField label={t('ساعات البيات بدون وجبة (25.5)', 'Overnight Hrs No Meal (25.5)', isAr)} value={form.overnightHours} onChange={(v) => setForm({ ...form, overnightHours: v })} disabled={!editable} />
            <NumberField
              label={t('نسبة خصم الإجازة المرضية من أجر اليوم (%)', 'Sick Leave Daily Deduction Rate (%)', isAr)}
              value={Math.round(((form.sickLeaveDeductionRate ?? 0.75) * 100) * 10) / 10}
              onChange={(v) => setForm({ ...form, sickLeaveDeductionRate: Math.min(1, Math.max(0, v / 100)) })}
              disabled={!editable}
            />
          </div>
        </div>

        {/* Section 3: Friday & Official Holidays */}
        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <h3 className="mb-3 text-sm font-extrabold text-text-main">{t('3. حساب عمل الجمعة والإجازات الرسمية', '3. Friday & Official Holiday Rules', isAr)}</h3>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2.5 rounded-2xl border border-border bg-bg p-3.5">
              <div className="text-xs font-extrabold">{t('قواعد يوم الجمعة', 'Friday Work Rule', isAr)}</div>
              <select
                disabled={!editable}
                value={form.fridayCalcMode}
                onChange={(e) => setForm({ ...form, fridayCalcMode: e.target.value as FridayHolidayCalcMode })}
                className="w-full rounded-xl border border-border bg-surface px-3 py-2 text-xs font-bold"
              >
                <option value="HOURS_MULTIPLIER">{t('ساعات × معامل', 'Hours × Multiplier', isAr)}</option>
                <option value="FIXED_HOURS">{t('ساعات ثابتة بدون معامل', 'Fixed Hours', isAr)}</option>
                <option value="DAY_MULTIPLE">{t('مضاعف الأجر اليومي', 'Day Multiple', isAr)}</option>
                <option value="NONE">{t('غير مفعل', 'None', isAr)}</option>
              </select>
              <div className="grid grid-cols-2 gap-2">
                <NumberField label={t('الساعات', 'Hours', isAr)} value={form.fridayHours} onChange={(v) => setForm({ ...form, fridayHours: v })} disabled={!editable} />
                <NumberField label={t('المعامل', 'Multiplier', isAr)} value={form.fridayMultiplier} onChange={(v) => setForm({ ...form, fridayMultiplier: v })} disabled={!editable} />
              </div>
              <label className="inline-flex items-center gap-2 text-xs font-bold">
                <input type="checkbox" disabled={!editable} checked={form.fridayIncludeMeal} onChange={(e) => setForm({ ...form, fridayIncludeMeal: e.target.checked })} />
                <span>{t('شامل بدل وجبة', 'Include Meal Allowance', isAr)}</span>
              </label>
            </div>

            <div className="space-y-2.5 rounded-2xl border border-border bg-bg p-3.5">
              <div className="text-xs font-extrabold">{t('قواعد الإجازة الرسمية', 'Official Holiday Rule', isAr)}</div>
              <select
                disabled={!editable}
                value={form.officialHolidayCalcMode}
                onChange={(e) => setForm({ ...form, officialHolidayCalcMode: e.target.value as FridayHolidayCalcMode })}
                className="w-full rounded-xl border border-border bg-surface px-3 py-2 text-xs font-bold"
              >
                <option value="HOURS_MULTIPLIER">{t('ساعات × معامل', 'Hours × Multiplier', isAr)}</option>
                <option value="FIXED_HOURS">{t('ساعات ثابتة بدون معامل', 'Fixed Hours', isAr)}</option>
                <option value="DAY_MULTIPLE">{t('مضاعف الأجر اليومي', 'Day Multiple', isAr)}</option>
                <option value="NONE">{t('غير مفعل', 'None', isAr)}</option>
              </select>
              <div className="grid grid-cols-2 gap-2">
                <NumberField label={t('الساعات', 'Hours', isAr)} value={form.officialHolidayHours} onChange={(v) => setForm({ ...form, officialHolidayHours: v })} disabled={!editable} />
                <NumberField label={t('المعامل', 'Multiplier', isAr)} value={form.officialHolidayMultiplier} onChange={(v) => setForm({ ...form, officialHolidayMultiplier: v })} disabled={!editable} />
              </div>
              <label className="inline-flex items-center gap-2 text-xs font-bold">
                <input type="checkbox" disabled={!editable} checked={form.officialHolidayIncludeMeal} onChange={(e) => setForm({ ...form, officialHolidayIncludeMeal: e.target.checked })} />
                <span>{t('شامل بدل وجبة', 'Include Meal Allowance', isAr)}</span>
              </label>
            </div>
          </div>
        </div>

        {/* Section 4: Egyptian Tax Rules */}
        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-sm font-extrabold text-text-main">{t('4. قانون الضرائب المصري والإعفاءات', '4. Egyptian Tax Law & Exemptions', isAr)}</h3>
            {form.taxYear === TAX_YEAR_CUSTOM && (
              <button
                type="button"
                disabled={!editable}
                onClick={() => {
                  const parsed = parseBrackets(form.customTaxBracketsJson);
                  setBracketsDraft(parsed.length ? parsed : [{ fromAmount: 0, toAmount: 40000, rate: 0 }, { fromAmount: 40000, toAmount: null, rate: 0.1 }]);
                  setShowBracketModal(true);
                }}
                className="inline-flex items-center gap-1 rounded-xl bg-secondary px-3 py-1.5 text-xs font-bold text-on-secondary"
              >
                <Sliders className="h-3.5 w-3.5" />
                <span>{t('تعديل الشرائح المخصصة', 'Edit Custom Brackets', isAr)}</span>
              </button>
            )}
          </div>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <label className="mb-1 block text-[11px] font-bold text-text-muted">{t('السنة الضريبية', 'Tax Law / Year', isAr)}</label>
              <select
                disabled={!editable}
                value={form.taxYear}
                onChange={(e) => {
                  const y = Number(e.target.value);
                  setForm({
                    ...form,
                    taxYear: y,
                    personalExemptionAnnual: getDefaultPersonalExemption(y)
                  });
                }}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2 text-sm font-bold"
              >
                <option value={2026}>2026 — {t('قانون 7/2024', 'Law 7/2024', isAr)}</option>
                <option value={2025}>2025 — {t('قانون 7/2024', 'Law 7/2024', isAr)}</option>
                <option value={2024}>2024 — {t('قانون 7/2024', 'Law 7/2024', isAr)}</option>
                <option value={2023}>2023 — {t('قانون 30/2023', 'Law 30/2023', isAr)}</option>
                <option value={TAX_YEAR_CUSTOM}>{t('شرائح مخصصة', 'Custom Brackets', isAr)}</option>
              </select>
            </div>
            <NumberField
              label={t('الإعفاء الشخصي السنوي', 'Annual Personal Exemption', isAr)}
              value={form.personalExemptionAnnual}
              onChange={(v) => setForm({ ...form, personalExemptionAnnual: v })}
              disabled={!editable}
            />
            <label className="flex items-center gap-2 rounded-2xl border border-border p-3 text-xs font-bold">
              <input
                type="checkbox"
                disabled={!editable}
                checked={form.mealAllowanceTaxExempt}
                onChange={(e) => setForm({ ...form, mealAllowanceTaxExempt: e.target.checked })}
              />
              <span>{t('إعفاء بدل الوجبة الثابت من الضريبة', 'Exempt Fixed Meal Allowance', isAr)}</span>
            </label>
            <label className="flex items-center gap-2 rounded-2xl border border-border p-3 text-xs font-bold">
              <input
                type="checkbox"
                disabled={!editable}
                checked={form.specialAllowanceTaxExempt}
                onChange={(e) => setForm({ ...form, specialAllowanceTaxExempt: e.target.checked })}
              />
              <span>{t('إعفاء العلاوة الخاصة من الضريبة', 'Exempt Special Allowance', isAr)}</span>
            </label>
          </div>

          {isAdmin && (
            <label className="mt-3 inline-flex items-center gap-2 text-xs font-bold text-rose-700 dark:text-rose-400">
              <input
                type="checkbox"
                checked={form.settingsLocked}
                onChange={(e) => setForm({ ...form, settingsLocked: e.target.checked })}
              />
              <span>{t('قفل تعديل إعدادات المرتب للموظف', 'Lock settings against employee edits', isAr)}</span>
            </label>
          )}
        </div>

        {editable && (
          <button
            type="submit"
            disabled={saving}
            className="inline-flex w-full items-center justify-center gap-2 rounded-2xl bg-primary py-3.5 text-sm font-black text-on-primary shadow-md hover:opacity-95"
          >
            <Save className="h-4 w-4" />
            <span>{saving ? t('جاري الحفظ...', 'Saving...', isAr) : t('حفظ الإعدادات والمزامنة السحابية', 'Save Settings & Sync Cloud', isAr)}</span>
          </button>
        )}
      </form>

      {/* Custom Salary Items */}
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-extrabold text-text-main">{t('بنود ومستحقات وخصومات إضافية مخصصة', 'Custom Salary Items & Bonuses', isAr)}</h3>
            <p className="text-xs text-text-muted">{t('تسري على الجميع (ALL) أو موظف محدد وتدخل في الضريبة والتأمينات حسب التحديد', 'Apply to ALL or one employee', isAr)}</p>
          </div>
          {editable && (
            <button
              type="button"
              onClick={() => {
                setItemScopeEmp(isAdmin ? ALL_SCOPE_CODE : effectiveCode);
                setShowItemModal(true);
              }}
              className="inline-flex items-center gap-1 rounded-xl bg-secondary px-3 py-2 text-xs font-bold text-on-secondary"
            >
              <Plus className="h-4 w-4" />
              <span>{t('إضافة بند', 'Add Item', isAr)}</span>
            </button>
          )}
        </div>

        {scopedItems.length === 0 ? (
          <p className="text-xs text-text-muted">{t('لا توجد بنود مخصصة مسجلة.', 'No custom salary items yet.', isAr)}</p>
        ) : (
          <div className="space-y-2">
            {scopedItems.map((it) => (
              <div key={it.id} className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-border p-3 text-xs">
                <div>
                  <div className="font-extrabold text-text-main">
                    {it.name} — <span className={it.deduction ? 'text-rose-600' : 'text-emerald-600'}>{it.amount}</span>
                  </div>
                  <div className="text-[11px] text-text-muted">
                    Scope: {it.employeeCode} • {it.category} • {it.calculationMethod} •{' '}
                    {it.taxable ? t('خاضع للضريبة', 'Taxable', isAr) : t('معفى', 'Exempt', isAr)}
                    {it.monthScope ? ` • ${it.monthScope}` : ''}
                  </div>
                </div>
                {editable && (
                  <button
                    type="button"
                    onClick={() => deleteSalaryItemFromCloud(it.id)}
                    className="rounded-xl bg-rose-50 p-2 text-rose-600"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Add Custom Item Modal */}
      <Modal open={showItemModal} onClose={() => setShowItemModal(false)} title={t('إضافة بند مرتب مخصص', 'Add Custom Salary Item', isAr)}>
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            if (!itemName.trim()) return;
            await pushSalaryItemToCloud({
              employeeCode: isAdmin ? itemScopeEmp : effectiveCode,
              name: itemName.trim(),
              amount: Number(itemAmount) || 0,
              fixedItem: true,
              taxable: itemTaxable,
              insurable: false,
              deduction: itemDeduction || itemCategory === 'DEDUCTION',
              category: itemCategory,
              calculationMethod: itemMethod,
              monthScope: itemMonthScope.trim(),
              enabled: true,
              clientCreatedAt: Date.now(),
              clientUpdatedAt: Date.now()
            });
            setShowItemModal(false);
            setItemName('');
            setItemAmount('0');
          }}
          className="space-y-3 text-xs"
        >
          <input
            type="text"
            required
            placeholder={t('اسم البند (مثال: منحة، سلفة، حافز إنتاج)', 'Item Name', isAr)}
            value={itemName}
            onChange={(e) => setItemName(e.target.value)}
            className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm font-bold"
          />
          <div className="grid grid-cols-2 gap-2">
            <input
              type="number"
              step="any"
              required
              placeholder={t('القيمة / النسبة', 'Amount', isAr)}
              value={itemAmount}
              onChange={(e) => setItemAmount(e.target.value)}
              className="rounded-xl border border-border bg-bg px-3 py-2.5 text-sm font-bold"
            />
            <select
              value={itemCategory}
              onChange={(e) => {
                const c = e.target.value as SalaryItemCategory;
                setItemCategory(c);
                if (c === 'DEDUCTION') setItemDeduction(true);
              }}
              className="rounded-xl border border-border bg-bg px-3 py-2.5 font-bold"
            >
              <option value="EARNING">{t('مستحق / بدل', 'Earning', isAr)}</option>
              <option value="BONUS">{t('مكافأة / منحة', 'Bonus', isAr)}</option>
              <option value="PRIOR_DUES">{t('مستحقات سابقة', 'Prior Dues', isAr)}</option>
              <option value="DEDUCTION">{t('خصم / استقطاع', 'Deduction', isAr)}</option>
            </select>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <select value={itemMethod} onChange={(e) => setItemMethod(e.target.value as SalaryCalculationMethod)} className="rounded-xl border border-border bg-bg px-3 py-2.5 font-bold">
              <option value="FIXED_AMOUNT">{t('مبلغ ثابت', 'Fixed Amount', isAr)}</option>
              <option value="PERCENT_OF_BASIC">{t('نسبة % من الأساسي', '% of Basic', isAr)}</option>
              <option value="PER_ATTENDED_DAY">{t('لكل يوم حضور', 'Per Attended Day', isAr)}</option>
              <option value="PER_HOUR">{t('لكل ساعة إضافي', 'Per Overtime Hour', isAr)}</option>
            </select>
            <input
              type="month"
              value={itemMonthScope}
              onChange={(e) => setItemMonthScope(e.target.value)}
              placeholder="YYYY-MM"
              className="rounded-xl border border-border bg-bg px-3 py-2.5"
            />
          </div>
          {isAdmin && (
            <select value={itemScopeEmp} onChange={(e) => setItemScopeEmp(e.target.value)} className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 font-bold">
              <option value={ALL_SCOPE_CODE}>{t('يسري على الجميع (ALL)', 'Apply to ALL', isAr)}</option>
              <option value={ADMIN_CODE}>{t(`الأدمن (${ADMIN_CODE}) فقط`, `Admin (${ADMIN_CODE}) Only`, isAr)}</option>
              {accounts.map((a) => (
                <option key={a.employeeCode} value={a.employeeCode}>
                  {a.employeeName} ({a.employeeCode})
                </option>
              ))}
            </select>
          )}
          <div className="flex gap-4 pt-1">
            <label className="inline-flex items-center gap-2 font-bold">
              <input type="checkbox" checked={itemTaxable} onChange={(e) => setItemTaxable(e.target.checked)} />
              <span>{t('خاضع للضريبة', 'Taxable', isAr)}</span>
            </label>
            <label className="inline-flex items-center gap-2 font-bold">
              <input type="checkbox" checked={itemDeduction} onChange={(e) => setItemDeduction(e.target.checked)} />
              <span>{t('يُخصم من المرتب', 'Is Deduction', isAr)}</span>
            </label>
          </div>
          <button type="submit" className="w-full rounded-xl bg-primary py-3 text-sm font-bold text-on-primary">
            {t('حفظ البند في السحابة', 'Save Item to Cloud', isAr)}
          </button>
        </form>
      </Modal>

      {/* Custom Tax Brackets Modal */}
      <Modal open={showBracketModal} onClose={() => setShowBracketModal(false)} title={t('تعديل الشرائح الضريبية المخصصة', 'Custom Tax Brackets', isAr)}>
        <div className="space-y-3 text-xs">
          {bracketsDraft.map((b, idx) => (
            <div key={idx} className="grid grid-cols-4 items-center gap-2 rounded-xl border border-border p-2">
              <input
                type="number"
                value={b.fromAmount}
                onChange={(e) => {
                  const next = [...bracketsDraft];
                  next[idx] = { ...b, fromAmount: Number(e.target.value) || 0 };
                  setBracketsDraft(next);
                }}
                placeholder="From"
                className="rounded-lg border border-border bg-bg p-1.5"
              />
              <input
                type="number"
                value={b.toAmount ?? ''}
                onChange={(e) => {
                  const next = [...bracketsDraft];
                  next[idx] = { ...b, toAmount: e.target.value === '' ? null : Number(e.target.value) };
                  setBracketsDraft(next);
                }}
                placeholder="To (empty=+)"
                className="rounded-lg border border-border bg-bg p-1.5"
              />
              <input
                type="number"
                step="0.005"
                value={b.rate}
                onChange={(e) => {
                  const next = [...bracketsDraft];
                  next[idx] = { ...b, rate: Number(e.target.value) || 0 };
                  setBracketsDraft(next);
                }}
                placeholder="Rate (0.10)"
                className="rounded-lg border border-border bg-bg p-1.5"
              />
              <button
                type="button"
                onClick={() => setBracketsDraft(bracketsDraft.filter((_, i) => i !== idx))}
                className="rounded-lg bg-rose-50 py-1.5 font-bold text-rose-600"
              >
                {t('حذف', 'Del', isAr)}
              </button>
            </div>
          ))}
          <button
            type="button"
            onClick={() => setBracketsDraft([...bracketsDraft, { fromAmount: 0, toAmount: null, rate: 0.25 }])}
            className="w-full rounded-xl border border-border py-2 font-bold"
          >
            + {t('شريحة جديدة', 'Add Bracket', isAr)}
          </button>
          <button
            type="button"
            onClick={() => {
              setForm({ ...form, customTaxBracketsJson: JSON.stringify(bracketsDraft) });
              setShowBracketModal(false);
            }}
            className="w-full rounded-xl bg-primary py-2.5 font-bold text-on-primary"
          >
            {t('اعتماد الشرائح', 'Apply Brackets', isAr)}
          </button>
        </div>
      </Modal>
    </div>
  );
}

// ======================== 2. SALARY CALCULATOR VIEW ========================
export function SalaryCalculatorView({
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
  targetCode,
  onSelectTargetCode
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
  targetCode: string;
  onSelectTargetCode: (code: string) => void;
}) {
  const effectiveCode = isAdmin ? targetCode : salaryScopeCodeForEmployee(employeeCode);
  const scope = salaryScopeCodeForEmployee(effectiveCode);
  const activeSymbols = ensureDefaultSymbols(policy?.symbols);
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkInStd = policy?.standardCheckInTime || '08:00';
  const checkOutStd = policy?.standardCheckOutTime || '17:00';

  const yearPrefix = selectedMonth.slice(0, 4);
  const targetMonthNum = Number(selectedMonth.slice(5, 7)) || 1;
  const profile = resolveSalaryProfileForCode(effectiveCode, salaryProfiles, 0);

  // Cumulative YTD calculation matching Android 1:1
  const priorIncomeList: number[] = [];
  let priorTaxPaid = 0;
  for (let m = 1; m < targetMonthNum; m++) {
    const mStr = `${yearPrefix}-${String(m).padStart(2, '0')}`;
    const recs = months.find((x) => salaryScopeCodeForEmployee(x.employeeCode) === scope && x.month === mStr)?.records || [];
    const snap = salarySnapshots.find((s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === mStr);
    if (recs.length > 0 || snap) {
      const prevRes = calculateMonthlyPayroll({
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
      priorIncomeList.push(prevRes.taxDetail.monthlyIncomeAfterInsurance);
      priorTaxPaid += prevRes.monthlyTax;
    }
  }

  const currentRecs =
    months.find((x) => salaryScopeCodeForEmployee(x.employeeCode) === scope && x.month === selectedMonth)?.records || [];
  const currentSnap = salarySnapshots.find(
    (s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === selectedMonth
  );

  const b = calculateMonthlyPayroll({
    month: selectedMonth,
    profile,
    records: currentRecs,
    customItems: salaryItems,
    holidays,
    weeklyRestDays,
    standardCheckInTime: checkInStd,
    standardCheckOutTime: checkOutStd,
    snapshot: currentSnap || null,
    priorMonthsIncomeAfterInsurance: priorIncomeList,
    priorMonthsTaxPaid: priorTaxPaid,
    symbols: activeSymbols
  });

  const targetAccount = accounts.find((a) => salaryScopeCodeForEmployee(a.employeeCode) === scope);
  const titleName =
    scope === ADMIN_CODE
      ? t(`الأدمن (${ADMIN_CODE})`, `Admin (${ADMIN_CODE})`, isAr)
      : targetAccount
        ? `${targetAccount.employeeName} (${targetAccount.employeeCode})`
        : scope;

  return (
    <div className="space-y-4">
      <div className="no-print flex flex-wrap items-center justify-between gap-2">
        <MonthYearSelector month={selectedMonth} onChange={onSelectMonth} isAr={isAr} />
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => window.print()}
            className="inline-flex items-center gap-1.5 rounded-xl bg-primary px-3.5 py-2 text-xs font-bold text-on-primary"
          >
            <Printer className="h-4 w-4" />
            <span>{t('طباعة مفردات المرتب', 'Print Payslip', isAr)}</span>
          </button>
          <button
            type="button"
            onClick={() => exportPayrollCsv(`${scope}_${selectedMonth}`, policy?.companyName || 'Attendance Pro', [b], isAr)}
            className="inline-flex items-center gap-1.5 rounded-xl border border-border bg-surface px-3 py-2 text-xs font-bold"
          >
            <span>CSV</span>
          </button>
        </div>
      </div>

      {isAdmin && (
        <div className="no-print">
          <EmployeeSelectorStrip
            employees={accounts}
            selectedCode={effectiveCode}
            onSelect={onSelectTargetCode}
            includeAdmin={true}
            isAr={isAr}
          />
        </div>
      )}

      {/* Net Pay Hero */}
      <div className="hero-card rounded-3xl p-6 text-white shadow-lg">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <span className="text-xs font-bold text-teal-200">{titleName} • {selectedMonth}</span>
            <h2 className="mt-1 text-3xl font-black">{formatEgp(b.netSalary, isAr)}</h2>
            <p className="mt-1 text-xs text-white/80">
              {t('سعر ساعة العمل:', 'Hourly Rate:', isAr)} {b.hourlyRate.toFixed(3)} {isAr ? 'ج.م' : 'EGP'} •{' '}
              {b.isSnapshotFinalized ? t('شهر مُغلق ومحفوظ', 'Finalized Snapshot', isAr) : t('حساب مباشر حي', 'Live Calculation', isAr)}
            </p>
          </div>
          <div className="grid grid-cols-2 gap-2 text-xs sm:flex sm:gap-3">
            <div className="rounded-2xl bg-white/15 px-3.5 py-2">
              <div className="opacity-75">{t('إجمالي المستحقات', 'Gross', isAr)}</div>
              <div className="font-black">{formatEgp(b.grossSalary, isAr, 0)}</div>
            </div>
            <div className="rounded-2xl bg-rose-500/30 px-3.5 py-2">
              <div className="opacity-75">{t('إجمالي الاستقطاعات', 'Deductions', isAr)}</div>
              <div className="font-black">{formatEgp(b.totalDeductions, isAr, 0)}</div>
            </div>
          </div>
        </div>
      </div>

      {/* Overtime & Fixed Earnings Grid */}
      <div className="grid gap-4 lg:grid-cols-2">
        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <h3 className="mb-3 text-sm font-extrabold text-text-main">{t('تفاصيل الإضافي والسهرات والأيام الخاصة', 'Overtime & Special Shifts Breakdown', isAr)}</h3>
          <div className="divide-y divide-border text-xs">
            <div className="flex justify-between py-2">
              <span>{t(`السهرات (${b.nightShiftCount} يوم • ${b.nightShiftHours.toFixed(1)} س)`, `Night Shifts (${b.nightShiftCount}d • ${b.nightShiftHours.toFixed(1)}h)`, isAr)}</span>
              <span className="font-extrabold text-indigo-600">{formatEgp(b.nightShiftPay, isAr)}</span>
            </div>
            <div className="flex justify-between py-2">
              <span>{t(`أيام السبت (${b.saturdayCount} يوم • ${b.saturdayHours.toFixed(1)} س)`, `Saturday (${b.saturdayCount}d • ${b.saturdayHours.toFixed(1)}h)`, isAr)}</span>
              <span className="font-extrabold text-emerald-600">{formatEgp(b.saturdayPay, isAr)}</span>
            </div>
            <div className="flex justify-between py-2">
              <span>{t(`السبت + سهرة (${b.saturdayWithNightCount} يوم • ${b.saturdayWithNightHours.toFixed(1)} س)`, `Sat + Night (${b.saturdayWithNightCount}d • ${b.saturdayWithNightHours.toFixed(1)}h)`, isAr)}</span>
              <span className="font-extrabold text-teal-600">{formatEgp(b.saturdayWithNightPay, isAr)}</span>
            </div>
            <div className="flex justify-between py-2">
              <span>{t(`البيات (${b.overnightCount} يوم • ${b.overnightHours.toFixed(1)} س — بدون وجبة)`, `Overnight (${b.overnightCount}d • ${b.overnightHours.toFixed(1)}h — No meal)`, isAr)}</span>
              <span className="font-extrabold text-purple-600">{formatEgp(b.overnightPay, isAr)}</span>
            </div>
            {(b.fridayWorkCount > 0 || b.officialHolidayWorkCount > 0 || b.regularOvertimeHours > 0) && (
              <>
                <div className="flex justify-between py-2">
                  <span>{t(`الجمعة (${b.fridayWorkCount}) + الرسمية (${b.officialHolidayWorkCount})`, `Fri (${b.fridayWorkCount}) + Holidays (${b.officialHolidayWorkCount})`, isAr)}</span>
                  <span className="font-extrabold">{formatEgp(b.fridayWorkPay + b.officialHolidayWorkPay, isAr)}</span>
                </div>
                <div className="flex justify-between py-2">
                  <span>{t(`إضافي يدوي (${b.regularOvertimeHours.toFixed(1)} س)`, `Manual OT (${b.regularOvertimeHours.toFixed(1)}h)`, isAr)}</span>
                  <span className="font-extrabold">{formatEgp(b.regularOvertimePay, isAr)}</span>
                </div>
              </>
            )}
            <div className="flex justify-between py-2">
              <span>{t(`بدل وجبات الإضافي (${b.overtimeMealsCount} × ${b.profile.overtimeMealAmount})`, `OT Meals (${b.overtimeMealsCount})`, isAr)}</span>
              <span className="font-extrabold text-amber-600">{formatEgp(b.overtimeMealsAmount, isAr)}</span>
            </div>
            <div className="flex justify-between pt-2.5 text-sm font-black text-emerald-600">
              <span>{t('إجمالي الإضافي والوجبات', 'Total Overtime + Meals', isAr)}</span>
              <span>{formatEgp(b.totalOvertimePayIncludingMeals, isAr)}</span>
            </div>
          </div>
        </div>

        <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
          <h3 className="mb-3 text-sm font-extrabold text-text-main">{t('ملخص مفردات المستحقات والخصومات', 'Earnings & Deductions Ledger', isAr)}</h3>
          <div className="divide-y divide-border text-xs">
            <div className="flex justify-between py-2">
              <span>{t('الأساسي', 'Basic Salary', isAr)}</span>
              <span className="font-bold">{formatEgp(b.basicSalary, isAr)}</span>
            </div>
            <div className="flex justify-between py-2">
              <span>{t('البدلات الثابتة + طبيعة عمل + خاصة + انتظام + أخرى', 'Fixed Allowances & Bonuses', isAr)}</span>
              <span className="font-bold">
                {formatEgp(
                  b.fixedAllowances + b.workAllowance + b.fixedMealAllowance + b.specialAllowance + b.attendanceBonus + b.otherFixedEarnings,
                  isAr
                )}
              </span>
            </div>
            <div className="flex justify-between py-2">
              <span>{t('البنود المخصصة المضافة', 'Custom Added Items', isAr)}</span>
              <span className="font-bold">{formatEgp(b.customTaxableEarnings + b.customExemptEarnings, isAr)}</span>
            </div>
            <div className="flex justify-between py-2 font-black text-text-main">
              <span>{t('إجمالي المستحقات (Gross)', 'Gross Salary', isAr)}</span>
              <span>{formatEgp(b.grossSalary, isAr)}</span>
            </div>
            {b.absenceDeduction > 0 && (
              <div className="flex justify-between py-2 text-rose-600">
                <span>{t(`خصم الغياب (${b.absentDays} يوم)`, `Absence Deduction (${b.absentDays}d)`, isAr)}</span>
                <span className="font-bold">-{formatEgp(b.absenceDeduction, isAr)}</span>
              </div>
            )}
            {b.lateDeduction > 0 && (
              <div className="flex justify-between py-2 text-rose-600">
                <span>{t(`خصم التأخير (${b.lateMinutesTotal} د)`, `Late Deduction (${b.lateMinutesTotal}m)`, isAr)}</span>
                <span className="font-bold">-{formatEgp(b.lateDeduction, isAr)}</span>
              </div>
            )}
            {b.halfDayDeduction > 0 && (
              <div className="flex justify-between py-2 text-rose-600">
                <span>{t(`خصم نص يوم (${b.halfDays} ي • ${b.halfDayMissedMinutesTotal} د)`, `Half Day Deduction (${b.halfDays}d • ${b.halfDayMissedMinutesTotal}m)`, isAr)}</span>
                <span className="font-bold">-{formatEgp(b.halfDayDeduction, isAr)}</span>
              </div>
            )}
            {b.sickDeduction > 0 && (
              <div className="flex justify-between py-2 text-rose-600">
                <span>
                  {t(
                    `خصم إجازة مرضية (${b.sickBillableDays} يوم عمل${b.sickNonDeductibleDays > 0 ? ` من أصل ${b.sickDays}` : ''} • ${b.sickDeductionRatePercent.toFixed(0)}% أساسي)`,
                    `Sick Leave Deduction (${b.sickBillableDays} working d${b.sickNonDeductibleDays > 0 ? ` of ${b.sickDays}` : ''} • ${b.sickDeductionRatePercent.toFixed(0)}% Basic)`,
                    isAr
                  )}
                </span>
                <span className="font-bold">-{formatEgp(b.sickDeduction, isAr)}</span>
              </div>
            )}
            <div className="flex justify-between py-2 text-rose-600">
              <span>{t('التأمينات الاجتماعية', 'Social Insurance', isAr)}</span>
              <span className="font-bold">-{formatEgp(b.socialInsurance, isAr)}</span>
            </div>
            <div className="flex justify-between py-2 text-rose-600">
              <span>{t('ضريبة الدخل الشهرية', 'Monthly Income Tax', isAr)}</span>
              <span className="font-bold">-{formatEgp(b.monthlyTax, isAr)}</span>
            </div>
            <div className="flex justify-between py-2 text-rose-600">
              <span>{t('خصومات أخرى ومخصصة', 'Other & Custom Deductions', isAr)}</span>
              <span className="font-bold">-{formatEgp(b.otherDeductions + b.customDeductionsTotal, isAr)}</span>
            </div>
            <div className="flex justify-between pt-2.5 text-sm font-black text-emerald-600">
              <span>{t('صافي المرتب المستحق', 'Net Take-Home Pay', isAr)}</span>
              <span>{formatEgp(b.netSalary, isAr)}</span>
            </div>
          </div>
        </div>
      </div>

      {/* Egyptian Tax Breakdown Table */}
      <div className="rounded-3xl border border-border bg-surface p-5 shadow-sm">
        <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-sm font-extrabold text-text-main">
              {t('تفصيل ضريبة الدخل', 'Income Tax Breakdown', isAr)} — {isAr ? b.taxDetail.lawNameAr : b.taxDetail.lawNameEn}
            </h3>
            <p className="text-[11px] text-text-muted">
              {t('نسبة الضريبة الفعلية:', 'Effective Tax Rate:', isAr)} {b.taxDetail.effectiveTaxRatePercent.toFixed(2)}% •{' '}
              {t('الوعاء السنوي الخاضع:', 'Annual Taxable Pool:', isAr)} {formatEgp(b.taxDetail.annualTaxablePool, isAr, 0)}
            </p>
          </div>
          <span className="rounded-xl bg-amber-100 px-3 py-1.5 text-xs font-extrabold text-amber-800">
            {t('التسوية التراكمية (YTD):', 'Cumulative YTD:', isAr)} {formatEgp(b.taxDetail.cumulativeAdjustmentThisMonth, isAr)}
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-start text-xs">
            <thead className="bg-surface-variant text-text-muted">
              <tr>
                <th className="px-3 py-2 text-start">{t('الشريحة', 'Bracket', isAr)}</th>
                <th className="px-3 py-2 text-center">{t('المبلغ الخاضع سنوياً', 'Taxable Amount', isAr)}</th>
                <th className="px-3 py-2 text-center">{t('النسبة', 'Rate', isAr)}</th>
                <th className="px-3 py-2 text-end">{t('الضريبة السنوية', 'Annual Tax', isAr)}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {b.taxDetail.bracketLines.map((line, i) => (
                <tr key={i}>
                  <td className="px-3 py-2 font-bold">{line.bracketLabel}</td>
                  <td className="px-3 py-2 text-center">{formatEgp(line.taxableAmountInBracket, isAr, 0)}</td>
                  <td className="px-3 py-2 text-center font-bold">{(line.rate * 100).toFixed(1)}%</td>
                  <td className="px-3 py-2 text-end font-bold text-rose-600">{formatEgp(line.annualTaxForBracket, isAr)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

// ======================== 3. SALARY HISTORY & RECONCILIATION VIEW ========================
export function SalaryHistoryView({
  isAr,
  isAdmin,
  employeeCode,
  canEditSalary,
  accounts,
  months,
  policy,
  salaryProfiles,
  salaryItems,
  salarySnapshots,
  selectedMonth,
  targetCode,
  onSelectTargetCode
}: {
  isAr: boolean;
  isAdmin: boolean;
  employeeCode: string;
  canEditSalary: boolean;
  accounts: CloudEmployeeAccount[];
  months: Array<{ employeeCode: string; month: string; records: CloudDayRecord[] }>;
  policy: CloudCompanyPolicy | null;
  salaryProfiles: SalaryProfile[];
  salaryItems: SalaryItem[];
  salarySnapshots: MonthlySalarySnapshot[];
  selectedMonth: string;
  targetCode: string;
  onSelectTargetCode: (code: string) => void;
}) {
  const [year, setYear] = useState(Number(selectedMonth.slice(0, 4)) || new Date().getFullYear());
  const [reconMonth, setReconMonth] = useState<string | null>(null);
  const [actGross, setActGross] = useState('');
  const [actIns, setActIns] = useState('');
  const [actTax, setActTax] = useState('');
  const [actNet, setActNet] = useState('');
  const [actNote, setActNote] = useState('');

  const effectiveCode = isAdmin ? targetCode : salaryScopeCodeForEmployee(employeeCode);
  const scope = salaryScopeCodeForEmployee(effectiveCode);
  const profile = resolveSalaryProfileForCode(effectiveCode, salaryProfiles, 0);
  const activeSymbols = ensureDefaultSymbols(policy?.symbols);
  const weeklyRestDays = policy?.weeklyRestDays?.length ? policy.weeklyRestDays : [6, 7];
  const holidays = policy?.holidays || [];
  const checkInStd = policy?.standardCheckInTime || '08:00';
  const checkOutStd = policy?.standardCheckOutTime || '17:00';
  const editable = isAdmin || canEditSalary;

  const yearRows = Array.from({ length: 12 }, (_, i) => {
    const mStr = `${year}-${String(i + 1).padStart(2, '0')}`;
    const recs = months.find((x) => salaryScopeCodeForEmployee(x.employeeCode) === scope && x.month === mStr)?.records || [];
    const snap = salarySnapshots.find((s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === mStr);
    const breakdown = calculateMonthlyPayroll({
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
    return { mStr, snap: snap || null, breakdown };
  });

  const maxNet = Math.max(1, ...yearRows.map((r) => Math.max(r.breakdown.netSalary, r.snap?.actualNetSalary || 0)));

  const buildSnapshotFromProfile = (monthStr: string, existingSnap: MonthlySalarySnapshot | null, overrides?: Partial<MonthlySalarySnapshot>): MonthlySalarySnapshot => ({
    employeeCode: scope,
    month: monthStr,
    basicSalary: profile.basicSalary,
    socialInsurance: profile.socialInsurance,
    fixedAllowances: profile.fixedAllowances,
    workAllowance: profile.workAllowance,
    mealAllowance: profile.mealAllowance,
    specialAllowance: profile.specialAllowance,
    attendanceBonus: profile.attendanceBonus,
    otherFixedEarnings: profile.otherFixedEarnings,
    otherDeductions: profile.otherDeductions,
    monthlyWorkingHours: profile.monthlyWorkingHours,
    nightShiftHours: profile.nightShiftHours,
    nightShiftMultipliers: profile.nightShiftMultipliers,
    overtimeMealAmount: profile.overtimeMealAmount,
    saturdayHours: profile.saturdayHours,
    saturdayNightHours: profile.saturdayNightHours,
    overnightHours: profile.overnightHours,
    fridayCalcMode: profile.fridayCalcMode,
    fridayHours: profile.fridayHours,
    fridayMultiplier: profile.fridayMultiplier,
    fridayIncludeMeal: profile.fridayIncludeMeal,
    officialHolidayCalcMode: profile.officialHolidayCalcMode,
    officialHolidayHours: profile.officialHolidayHours,
    officialHolidayMultiplier: profile.officialHolidayMultiplier,
    officialHolidayIncludeMeal: profile.officialHolidayIncludeMeal,
    taxYear: profile.taxYear,
    personalExemptionAnnual: profile.personalExemptionAnnual,
    customTaxBracketsJson: profile.customTaxBracketsJson,
    mealAllowanceTaxExempt: profile.mealAllowanceTaxExempt,
    specialAllowanceTaxExempt: profile.specialAllowanceTaxExempt,
    sickLeaveDeductionRate: profile.sickLeaveDeductionRate ?? 0.75,
    finalized: existingSnap?.finalized ?? false,
    actualGrossSalary: existingSnap?.actualGrossSalary ?? null,
    actualSocialInsurance: existingSnap?.actualSocialInsurance ?? null,
    actualTax: existingSnap?.actualTax ?? null,
    actualNetSalary: existingSnap?.actualNetSalary ?? null,
    actualNote: existingSnap?.actualNote ?? '',
    clientUpdatedAt: Date.now(),
    ...overrides
  });

  // Live reference parity self-check
  const benchmarkProfile = { ...createDefaultSalaryProfile(scope), basicSalary: 4800, socialInsurance: 500 };
  const benchmarkRecs: CloudDayRecord[] = [
    { date: `${year}-01-03`, status: '1', checkInTime: '08:00', checkOutTime: '17:00', holidayDay: true, hasOvertime: true, overtimeHours: 0, overtimeDaysCount: 1, hasNightShift: false, nightShiftHours: 0, nightShiftDaysCount: 0, overnightWork: false, saturdayWork: true, fridayWork: false, officialHolidayWork: false, delayMinutes: 0, note: '', updatedAt: 0 }, // Saturday 16h + 85 meal
    { date: `${year}-01-05`, status: 'O', checkInTime: '08:00', checkOutTime: '20:00', holidayDay: false, hasOvertime: false, overtimeHours: 0, overtimeDaysCount: 0, hasNightShift: true, nightShiftHours: 3, nightShiftDaysCount: 1, overnightWork: false, saturdayWork: false, fridayWork: false, officialHolidayWork: false, delayMinutes: 0, note: '', updatedAt: 0 }, // Night shift 4.40h pay + 85 meal
    { date: `${year}-01-07`, status: 'Ns', checkInTime: '08:00', checkOutTime: '08:00', holidayDay: false, hasOvertime: true, overtimeHours: 0, overtimeDaysCount: 1, hasNightShift: false, nightShiftHours: 0, nightShiftDaysCount: 0, overnightWork: true, saturdayWork: false, fridayWork: false, officialHolidayWork: false, delayMinutes: 0, note: '', updatedAt: 0 } // Overnight 25.5h No meal
  ];
  const benchmarkRes = calculateMonthlyPayroll({ month: `${year}-01`, profile: benchmarkProfile, records: benchmarkRecs });

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2 rounded-3xl border border-border bg-surface p-4 shadow-sm">
        <div>
          <h2 className="text-lg font-black text-text-main">{t('سجل الرواتب السنوي والمقارنة بالمفردات الفعلية', 'Salary History & Payslip Reconciliation', isAr)}</h2>
          <p className="text-xs text-text-muted">{t('تثبيت الأشهر المنتهية وتسجيل أرقام القسيمة الفعلية للمقارنة', 'Freeze finalized months and compare actual vs expected payslip', isAr)}</p>
        </div>
        <div className="flex items-center gap-2">
          <button type="button" onClick={() => setYear((y) => y - 1)} className="rounded-xl border border-border px-3 py-1.5 text-xs font-bold">
            {year - 1}
          </button>
          <span className="rounded-xl bg-primary px-4 py-1.5 text-sm font-black text-on-primary">{year}</span>
          <button type="button" onClick={() => setYear((y) => y + 1)} className="rounded-xl border border-border px-3 py-1.5 text-xs font-bold">
            {year + 1}
          </button>
        </div>
      </div>

      {isAdmin && (
        <EmployeeSelectorStrip employees={accounts} selectedCode={effectiveCode} onSelect={onSelectTargetCode} includeAdmin={true} isAr={isAr} />
      )}

      {/* 12-month Cards + Visual Bar */}
      <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-3">
        {yearRows.map(({ mStr, snap, breakdown }) => {
          const pct = Math.min(100, Math.round((breakdown.netSalary / maxNet) * 100));
          const variance =
            typeof snap?.actualNetSalary === 'number' ? snap.actualNetSalary - breakdown.netSalary : null;

          return (
            <div key={mStr} className="rounded-3xl border border-border bg-surface p-4 shadow-sm">
              <div className="flex items-center justify-between">
                <span className="text-sm font-black text-text-main">{mStr}</span>
                {snap?.finalized && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-emerald-100 px-2 py-0.5 text-[10px] font-bold text-emerald-700">
                    <FileCheck2 className="h-3 w-3" />
                    {t('مغلق', 'Finalized', isAr)}
                  </span>
                )}
              </div>
              <div className="mt-2 text-lg font-black text-emerald-600 dark:text-emerald-400">
                {formatEgp(breakdown.netSalary, isAr)}
              </div>
              <div className="mt-1.5 h-2 w-full overflow-hidden rounded-full bg-surface-variant">
                <div className="h-full rounded-full bg-secondary" style={{ width: `${pct}%` }} />
              </div>
              <div className="mt-2 flex justify-between text-[11px] text-text-muted">
                <span>{t('إضافي:', 'OT:', isAr)} {breakdown.totalOvertimeHours.toFixed(1)}h</span>
                <span>{t('ضريبة:', 'Tax:', isAr)} {formatEgp(breakdown.monthlyTax, isAr, 0)}</span>
              </div>
              {variance !== null && (
                <div className={`mt-2 rounded-xl px-2.5 py-1.5 text-[11px] font-bold ${Math.abs(variance) < 1 ? 'bg-emerald-50 text-emerald-700' : 'bg-amber-50 text-amber-800'}`}>
                  {t('القبض الفعلي:', 'Actual:', isAr)} {formatEgp(snap!.actualNetSalary!, isAr)} ({variance >= 0 ? '+' : ''}
                  {variance.toFixed(2)})
                </div>
              )}
              {editable && (
                <div className="mt-3 flex gap-1.5">
                  <button
                    type="button"
                    onClick={() => {
                      setReconMonth(mStr);
                      setActGross(snap?.actualGrossSalary != null ? String(snap.actualGrossSalary) : '');
                      setActIns(snap?.actualSocialInsurance != null ? String(snap.actualSocialInsurance) : '');
                      setActTax(snap?.actualTax != null ? String(snap.actualTax) : '');
                      setActNet(snap?.actualNetSalary != null ? String(snap.actualNetSalary) : '');
                      setActNote(snap?.actualNote || '');
                    }}
                    className="flex-1 rounded-xl border border-border py-1.5 text-[11px] font-bold hover:bg-surface-variant"
                  >
                    {t('مقارنة المفردات الفعلية', 'Actual Reconciliation', isAr)}
                  </button>
                  <button
                    type="button"
                    onClick={() =>
                      pushSalarySnapshotToCloud(
                        buildSnapshotFromProfile(mStr, snap, { finalized: !(snap?.finalized ?? false) })
                      )
                    }
                    className="rounded-xl bg-primary px-3 py-1.5 text-[11px] font-bold text-on-primary"
                  >
                    {snap?.finalized ? t('فك القفل', 'Unfreeze', isAr) : t('تثبيت', 'Freeze', isAr)}
                  </button>
                </div>
              )}
            </div>
          );
        })}
      </div>

      {/* Reference Parity Verification Box */}
      <div className="rounded-3xl border border-border bg-surface-variant/60 p-4 text-xs">
        <div className="mb-1 flex items-center gap-1.5 font-extrabold text-text-main">
          <TrendingUp className="h-4 w-4 text-secondary" />
          <span>{t('فحص دقة المعادلات المرجعي (Reference Parity Check — 20 ج/ساعة)', 'Formula Parity Benchmark Check (20 EGP/h)', isAr)}</span>
        </div>
        <p className="text-text-muted">
          • {t('سهرة (3 س × [1.7+1.35+1.35]) = ', 'Night Shift: ', isAr)} <strong>{benchmarkRes.nightShiftPay.toFixed(2)}</strong> •{' '}
          {t('سبت (16 س) = ', 'Sat (16h): ', isAr)} <strong>{benchmarkRes.saturdayPay.toFixed(2)}</strong> •{' '}
          {t('بيات (25.5 س بدون وجبة) = ', 'Overnight (25.5h): ', isAr)} <strong>{benchmarkRes.overnightPay.toFixed(2)}</strong> •{' '}
          {t('وجبات (2 × 85 ج) = ', 'Meals (2×85): ', isAr)} <strong>{benchmarkRes.overtimeMealsAmount.toFixed(2)}</strong>
        </p>
      </div>

      <Modal open={Boolean(reconMonth)} onClose={() => setReconMonth(null)} title={t(`مقارنة المفردات الفعلية (${reconMonth})`, `Actual Payslip (${reconMonth})`, isAr)}>
        {reconMonth && (
          <div className="space-y-3 text-xs">
            <div className="grid grid-cols-2 gap-2">
              <input type="number" step="any" value={actGross} onChange={(e) => setActGross(e.target.value)} placeholder={t('الإجمالي الفعلي', 'Actual Gross', isAr)} className="rounded-xl border border-border bg-bg p-2.5" />
              <input type="number" step="any" value={actIns} onChange={(e) => setActIns(e.target.value)} placeholder={t('التأمين الفعلي', 'Actual Insurance', isAr)} className="rounded-xl border border-border bg-bg p-2.5" />
              <input type="number" step="any" value={actTax} onChange={(e) => setActTax(e.target.value)} placeholder={t('الضريبة الفعلية', 'Actual Tax', isAr)} className="rounded-xl border border-border bg-bg p-2.5" />
              <input type="number" step="any" value={actNet} onChange={(e) => setActNet(e.target.value)} placeholder={t('الصافي المقبوض فعلاً', 'Actual Net Pay', isAr)} className="rounded-xl border border-border bg-bg p-2.5 font-bold" />
            </div>
            <input type="text" value={actNote} onChange={(e) => setActNote(e.target.value)} placeholder={t('ملاحظات الفروقات', 'Notes', isAr)} className="w-full rounded-xl border border-border bg-bg p-2.5" />
            <button
              type="button"
              onClick={async () => {
                const existing = salarySnapshots.find(
                  (s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && s.month === reconMonth
                ) || null;
                await pushSalarySnapshotToCloud(
                  buildSnapshotFromProfile(reconMonth, existing, {
                    actualGrossSalary: actGross ? Number(actGross) : null,
                    actualSocialInsurance: actIns ? Number(actIns) : null,
                    actualTax: actTax ? Number(actTax) : null,
                    actualNetSalary: actNet ? Number(actNet) : null,
                    actualNote: actNote
                  })
                );
                setReconMonth(null);
              }}
              className="w-full rounded-xl bg-primary py-3 text-sm font-bold text-on-primary"
            >
              {t('حفظ المقارنة في السحابة', 'Save Reconciliation to Cloud', isAr)}
            </button>
          </div>
        )}
      </Modal>
    </div>
  );
}
