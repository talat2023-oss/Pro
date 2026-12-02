import React, { useState } from 'react';
import {
  CheckCircle2,
  Edit3,
  KeyRound,
  Plus,
  Search,
  Trash2,
  Unlink,
  UserX,
  Wallet
} from 'lucide-react';
import type {
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  MonthlySalarySnapshot,
  SalaryProfile
} from '../types/models';
import { isValidEmployeeCodeFormat, normalizeEmployeeCode, salaryScopeCodeForEmployee } from '../lib/crypto';
import { resolveSalaryProfileForCode } from '../lib/payroll';
import { t, todayIsoDate } from '../lib/i18n';
import { Modal } from '../components/UiPrimitives';
import {
  deleteEmployeeFromCloud,
  pushEmployeeMonthToCloud,
  pushSalaryProfileToCloud,
  pushSalarySnapshotToCloud,
  resetEmployeePasswordInCloud,
  saveEmployeeAccountToCloud,
  setEmployeeCanEditSalary,
  unbindEmployeeInCloud
} from '../firebase/syncService';

export function EmployeesView({
  isAr,
  accounts,
  months,
  selectedMonth,
  salaryProfiles = [],
  salarySnapshots = []
}: {
  isAr: boolean;
  accounts: CloudEmployeeAccount[];
  months: CloudEmployeeMonth[];
  selectedMonth: string;
  salaryProfiles?: SalaryProfile[];
  salarySnapshots?: MonthlySalarySnapshot[];
}) {
  const [search, setSearch] = useState('');
  const [showEmpModal, setShowEmpModal] = useState(false);
  const [editingCode, setEditingCode] = useState<string | null>(null);
  const [codeInput, setCodeInput] = useState('');
  const [nameInput, setNameInput] = useState('');
  const [deptInput, setDeptInput] = useState('عام');
  const [jobInput, setJobInput] = useState('موظف');
  const [basicSalaryInput, setBasicSalaryInput] = useState('');
  const [activeInput, setActiveInput] = useState(true);
  const [canEditSalaryInput, setCanEditSalaryInput] = useState(false);

  const [resetModalEmp, setResetModalEmp] = useState<CloudEmployeeAccount | null>(null);
  const [tempPasswordInput, setTempPasswordInput] = useState('');

  const [showBulkDeleteModal, setShowBulkDeleteModal] = useState(false);
  const [deleteTargetEmpCode, setDeleteTargetEmpCode] = useState<string>('ALL');
  const [deleteSpecificDate, setDeleteSpecificDate] = useState<string>(todayIsoDate());
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const filtered = accounts.filter(
    (a) =>
      a.employeeCode.toLowerCase().includes(search.toLowerCase()) ||
      a.employeeName.toLowerCase().includes(search.toLowerCase()) ||
      a.department.toLowerCase().includes(search.toLowerCase())
  );

  const openAdd = () => {
    setEditingCode(null);
    setCodeInput('');
    setNameInput('');
    setDeptInput(isAr ? 'الإنتاج' : 'Operations');
    setJobInput(isAr ? 'فني' : 'Staff');
    setBasicSalaryInput('0');
    setActiveInput(true);
    setCanEditSalaryInput(false);
    setErrorMsg(null);
    setShowEmpModal(true);
  };

  const openEdit = (acc: CloudEmployeeAccount) => {
    const scope = salaryScopeCodeForEmployee(acc.employeeCode);
    const existingProf = salaryProfiles.find((p) => normalizeEmployeeCode(p.employeeCode) === scope);
    setEditingCode(acc.employeeCode);
    setCodeInput(acc.employeeCode);
    setNameInput(acc.employeeName);
    setDeptInput(acc.department);
    setJobInput(acc.jobTitle);
    setBasicSalaryInput(existingProf ? String(existingProf.basicSalary) : '0');
    setActiveInput(acc.active);
    setCanEditSalaryInput(Boolean(acc.canEditSalary));
    setErrorMsg(null);
    setShowEmpModal(true);
  };

  const handleSaveEmployee = async (e: React.FormEvent) => {
    e.preventDefault();
    const norm = normalizeEmployeeCode(codeInput);
    if (!isValidEmployeeCodeFormat(norm)) {
      setErrorMsg(t('كود الموظف غير صالح أو محجوز للأدمن', 'Invalid or reserved admin code', isAr));
      return;
    }
    const parsedBasic = Number(basicSalaryInput);
    if (Number.isNaN(parsedBasic) || parsedBasic < 0) {
      setErrorMsg(t('الراتب الأساسي غير صالح', 'Invalid basic salary', isAr));
      return;
    }
    try {
      setErrorMsg(null);
      await saveEmployeeAccountToCloud({
        employeeCode: norm,
        employeeName: nameInput.trim() || norm,
        department: deptInput.trim() || 'عام',
        jobTitle: jobInput.trim() || 'موظف',
        active: activeInput,
        canEditSalary: canEditSalaryInput
      });

      const scope = salaryScopeCodeForEmployee(norm);
      const existingSpecific = salaryProfiles.find((p) => normalizeEmployeeCode(p.employeeCode) === scope);
      if (parsedBasic > 0 || existingSpecific) {
        const baseProfile = existingSpecific ?? resolveSalaryProfileForCode(norm, salaryProfiles, 0);
        const updatedProfile: SalaryProfile = {
          ...baseProfile,
          employeeCode: scope,
          basicSalary: Math.max(0, parsedBasic),
          clientUpdatedAt: Date.now()
        };
        await pushSalaryProfileToCloud(scope, updatedProfile);

        // Refresh non-finalized snapshots for this employee so monthly salary updates immediately
        const nonFinalizedSnaps = salarySnapshots.filter(
          (s) => salaryScopeCodeForEmployee(s.employeeCode) === scope && !s.finalized
        );
        for (const snap of nonFinalizedSnaps) {
          await pushSalarySnapshotToCloud({
            ...snap,
            employeeCode: scope,
            basicSalary: Math.max(0, parsedBasic)
          });
        }
      }

      setShowEmpModal(false);
      setStatusMsg(t('تم حفظ بيانات الموظف والراتب ومزامنتها سحابياً', 'Employee & salary saved & synced to cloud', isAr));
    } catch (err) {
      setErrorMsg((err as Error).message || t('فشل الحفظ السحابي', 'Cloud save failed', isAr));
    }
  };

  const runBulkDelete = async (mode: 'EMP_MONTH' | 'EMP_ALL' | 'ALL_MONTH' | 'ALL_DATE' | 'ALL_TIME') => {
    try {
      setErrorMsg(null);
      if (mode === 'EMP_MONTH' && deleteTargetEmpCode !== 'ALL') {
        const emp = accounts.find((a) => a.employeeCode === deleteTargetEmpCode);
        if (!emp) return;
        await pushEmployeeMonthToCloud(emp.employeeCode, emp.employeeName, selectedMonth, []);
      } else if (mode === 'EMP_ALL' && deleteTargetEmpCode !== 'ALL') {
        const emp = accounts.find((a) => a.employeeCode === deleteTargetEmpCode);
        if (!emp) return;
        const empMonths = Array.from(
          new Set(months.filter((m) => m.employeeCode === emp.employeeCode).map((m) => m.month).concat(selectedMonth))
        );
        for (const m of empMonths) {
          await pushEmployeeMonthToCloud(emp.employeeCode, emp.employeeName, m, []);
        }
      } else if (mode === 'ALL_MONTH') {
        for (const emp of accounts) {
          await pushEmployeeMonthToCloud(emp.employeeCode, emp.employeeName, selectedMonth, []);
        }
      } else if (mode === 'ALL_DATE') {
        const d = deleteSpecificDate.trim();
        if (!/^\d{4}-\d{2}-\d{2}$/.test(d)) return;
        const m = d.slice(0, 7);
        for (const emp of accounts) {
          const bundle = months.find((x) => x.employeeCode === emp.employeeCode && x.month === m);
          if (bundle) {
            const remaining = bundle.records.filter((r) => r.date !== d);
            await pushEmployeeMonthToCloud(emp.employeeCode, emp.employeeName, m, remaining);
          }
        }
      } else if (mode === 'ALL_TIME') {
        for (const mBundle of months) {
          await pushEmployeeMonthToCloud(mBundle.employeeCode, mBundle.employeeName, mBundle.month, []);
        }
      }
      setShowBulkDeleteModal(false);
      setStatusMsg(t('تم تنفيذ حذف السجلات المحددة بنجاح', 'Selected attendance records cleared', isAr));
    } catch (err) {
      setErrorMsg((err as Error).message || t('فشل حذف السجلات', 'Delete failed', isAr));
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-3xl border border-border bg-surface p-4 shadow-sm">
        <div>
          <h2 className="text-lg font-black text-text-main">
            {t('إدارة الموظفين وصلاحيات الحسابات', 'Employees & Cloud Permissions', isAr)}
          </h2>
          <p className="text-xs text-text-muted">
            {t('تحكم في صلاحية تعديل المرتب، إعادة ضبط كلمات المرور، ومسح السجلات', 'Manage salary edit access, password resets, and bulk attendance cleanup', isAr)}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => setShowBulkDeleteModal(true)}
            className="inline-flex items-center gap-1.5 rounded-xl border border-rose-300 bg-rose-50 px-3 py-2 text-xs font-bold text-rose-700"
          >
            <Trash2 className="h-4 w-4" />
            <span>{t('مسح سجل الحضور', 'Bulk Delete Attendance', isAr)}</span>
          </button>
          <button
            type="button"
            onClick={openAdd}
            className="inline-flex items-center gap-1.5 rounded-xl bg-primary px-4 py-2 text-xs font-bold text-on-primary shadow-sm"
          >
            <Plus className="h-4 w-4" />
            <span>{t('إضافة موظف', 'Add Employee', isAr)}</span>
          </button>
        </div>
      </div>

      {errorMsg && (
        <div className="flex items-center justify-between rounded-2xl border border-rose-300 bg-rose-50 px-4 py-2.5 text-xs font-bold text-rose-900">
          <span>{errorMsg}</span>
          <button type="button" onClick={() => setErrorMsg(null)} className="underline">OK</button>
        </div>
      )}

      {statusMsg && (
        <div className="flex items-center justify-between rounded-2xl border border-emerald-300 bg-emerald-50 px-4 py-2.5 text-xs font-bold text-emerald-900">
          <span>{statusMsg}</span>
          <button type="button" onClick={() => setStatusMsg(null)} className="underline">OK</button>
        </div>
      )}

      <div className="relative">
        <Search className={`absolute top-1/2 h-4 w-4 -translate-y-1/2 text-text-muted ${isAr ? 'right-3.5' : 'left-3.5'}`} />
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder={t('بحث بالاسم أو الكود أو القسم...', 'Search by name, code, or department...', isAr)}
          className={`w-full rounded-2xl border border-border bg-surface py-3 text-sm outline-none focus:border-secondary ${isAr ? 'pr-10 pl-4' : 'pl-10 pr-4'}`}
        />
      </div>

      <div className="grid gap-3 md:grid-cols-2">
        {filtered.map((emp) => {
          const scope = salaryScopeCodeForEmployee(emp.employeeCode);
          const specificProf = salaryProfiles.find((p) => normalizeEmployeeCode(p.employeeCode) === scope);
          const resolvedProf = resolveSalaryProfileForCode(emp.employeeCode, salaryProfiles, 0);
          const displayBasic = specificProf ? specificProf.basicSalary : resolvedProf.basicSalary;
          const dailyBasic = displayBasic > 0 ? displayBasic / 30 : 0;
          return (
          <div key={emp.employeeCode} className="rounded-3xl border border-border bg-surface p-4 shadow-sm">
            <div className="flex items-start justify-between gap-2">
              <div>
                <div className="flex items-center gap-2">
                  <span className="rounded-lg bg-primary px-2.5 py-0.5 text-xs font-black text-on-primary">
                    {emp.employeeCode}
                  </span>
                  <h3 className="text-sm font-extrabold text-text-main">{emp.employeeName}</h3>
                  {!emp.active && (
                    <span className="rounded-full bg-rose-100 px-2 py-0.5 text-[10px] font-bold text-rose-700">
                      {t('موقوف', 'Inactive', isAr)}
                    </span>
                  )}
                </div>
                <p className="mt-1 text-xs text-text-muted">
                  {emp.department} • {emp.jobTitle}
                </p>
                {displayBasic > 0 && (
                  <div className="mt-1.5 flex flex-wrap items-center gap-1.5 text-[11px] font-bold">
                    <span className="rounded-lg bg-emerald-50 px-2 py-0.5 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300">
                      {t(`الأساسي: ${displayBasic.toLocaleString()} ج.م`, `Basic: ${displayBasic.toLocaleString()} EGP`, isAr)}
                    </span>
                    <span className="rounded-lg bg-surface-variant px-2 py-0.5 text-text-muted">
                      {t(`اليومي (/30): ${dailyBasic.toFixed(1)} ج.م`, `Daily: ${dailyBasic.toFixed(1)} EGP`, isAr)}
                    </span>
                  </div>
                )}
                <p className="mt-1 text-[11px] font-semibold">
                  {emp.claimedUid ? (
                    <span className="inline-flex items-center gap-1 text-emerald-600">
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      {t('مربوط بحساب Google للموظف', 'Linked to Google account', isAr)}
                    </span>
                  ) : (
                    <span className="inline-flex items-center gap-1 text-amber-600">
                      <UserX className="h-3.5 w-3.5" />
                      {t('بانتظار التفعيل من الموظف', 'Awaiting employee claim', isAr)}
                    </span>
                  )}
                </p>
              </div>
              <div className="flex gap-1">
                <button
                  type="button"
                  onClick={() => openEdit(emp)}
                  className="rounded-xl bg-surface-variant p-2 text-text-main hover:opacity-80"
                  title={t('تعديل', 'Edit', isAr)}
                >
                  <Edit3 className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    if (confirm(t(`حذف الموظف ${emp.employeeName}؟`, `Delete ${emp.employeeName}?`, isAr))) {
                      try {
                        setErrorMsg(null);
                        await deleteEmployeeFromCloud(emp.employeeCode);
                      } catch (err) {
                        setErrorMsg((err as Error).message || t('فشل حذف الموظف', 'Delete failed', isAr));
                      }
                    }
                  }}
                  className="rounded-xl bg-rose-50 p-2 text-rose-600 hover:bg-rose-100"
                  title={t('حذف', 'Delete', isAr)}
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>

            <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-border pt-3">
              <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-bold text-text-main">
                <input
                  type="checkbox"
                  checked={Boolean(emp.canEditSalary)}
                  onChange={async (e) => {
                    const allowed = e.target.checked;
                    try {
                      setErrorMsg(null);
                      await setEmployeeCanEditSalary(emp.employeeCode, allowed);
                      if (allowed && specificProf?.settingsLocked) {
                        await pushSalaryProfileToCloud(scope, { ...specificProf, settingsLocked: false });
                      }
                    } catch (err) {
                      setErrorMsg((err as Error).message || t('فشل تحديث الصلاحية', 'Permission update failed', isAr));
                    }
                  }}
                  className="h-4 w-4 rounded accent-secondary"
                />
                <Wallet className="h-3.5 w-3.5 text-secondary" />
                <span>{t('السماح بتعديل مرتبه', 'Can Edit Own Salary', isAr)}</span>
              </label>
              <div className="flex gap-1.5">
                <button
                  type="button"
                  onClick={() => {
                    setResetModalEmp(emp);
                    setTempPasswordInput('');
                  }}
                  className="inline-flex items-center gap-1 rounded-xl border border-border px-2.5 py-1.5 text-[11px] font-bold text-text-main hover:bg-surface-variant"
                >
                  <KeyRound className="h-3 w-3" />
                  <span>{t('ضبط الباسورد', 'Reset Pass', isAr)}</span>
                </button>
                <button
                  type="button"
                  onClick={async () => {
                    try {
                      setErrorMsg(null);
                      await unbindEmployeeInCloud(emp.employeeCode);
                      setStatusMsg(t('تم فك الارتباط بنجاح', 'Account unbound', isAr));
                    } catch (err) {
                      setErrorMsg((err as Error).message || t('فشل فك الارتباط', 'Unbind failed', isAr));
                    }
                  }}
                  className="inline-flex items-center gap-1 rounded-xl border border-border px-2.5 py-1.5 text-[11px] font-bold text-amber-700 hover:bg-amber-50"
                >
                  <Unlink className="h-3 w-3" />
                  <span>{t('فك الارتباط', 'Unbind', isAr)}</span>
                </button>
              </div>
            </div>
          </div>
        );})}
      </div>

      {/* Add/Edit Employee Modal */}
      <Modal
        open={showEmpModal}
        onClose={() => setShowEmpModal(false)}
        title={editingCode ? t('تعديل بيانات الموظف', 'Edit Employee', isAr) : t('إضافة موظف جديد', 'Add New Employee', isAr)}
      >
        <form onSubmit={handleSaveEmployee} className="space-y-3">
          <div>
            <label className="mb-1 block text-xs font-bold text-text-muted">{t('كود الموظف (غير كود الإدارة)', 'Employee Code', isAr)}</label>
            <input
              type="text"
              required
              disabled={Boolean(editingCode)}
              value={codeInput}
              onChange={(e) => setCodeInput(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm font-bold disabled:opacity-60"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-bold text-text-muted">{t('اسم الموظف', 'Full Name', isAr)}</label>
            <input
              type="text"
              required
              value={nameInput}
              onChange={(e) => setNameInput(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm"
            />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">{t('القسم', 'Department', isAr)}</label>
              <input
                type="text"
                value={deptInput}
                onChange={(e) => setDeptInput(e.target.value)}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-bold text-text-muted">{t('المسمى الوظيفي', 'Job Title', isAr)}</label>
              <input
                type="text"
                value={jobInput}
                onChange={(e) => setJobInput(e.target.value)}
                className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm"
              />
            </div>
          </div>
          <div>
            <label className="mb-1 block text-xs font-bold text-text-muted">
              {t('الراتب الأساسي الشهري (ج.م) — يتزامن تلقائياً مع الموظف', 'Monthly Basic Salary (EGP) — Syncs to Employee', isAr)}
            </label>
            <input
              type="number"
              min="0"
              step="0.01"
              value={basicSalaryInput}
              onChange={(e) => setBasicSalaryInput(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm font-bold"
            />
          </div>
          <div className="flex flex-wrap gap-4 pt-1">
            <label className="inline-flex items-center gap-2 text-xs font-bold">
              <input type="checkbox" checked={activeInput} onChange={(e) => setActiveInput(e.target.checked)} className="h-4 w-4" />
              <span>{t('موظف نشط', 'Active', isAr)}</span>
            </label>
            <label className="inline-flex items-center gap-2 text-xs font-bold">
              <input
                type="checkbox"
                checked={canEditSalaryInput}
                onChange={(e) => setCanEditSalaryInput(e.target.checked)}
                className="h-4 w-4"
              />
              <span>{t('السماح بتعديل إعدادات مرتبه', 'Allow editing own salary', isAr)}</span>
            </label>
          </div>
          <button type="submit" className="w-full rounded-xl bg-primary py-3 text-sm font-bold text-on-primary">
            {t('حفظ ومزامنة في السحابة', 'Save & Sync to Cloud', isAr)}
          </button>
        </form>
      </Modal>

      {/* Reset Temp Password Modal */}
      <Modal
        open={Boolean(resetModalEmp)}
        onClose={() => setResetModalEmp(null)}
        title={t('إعادة ضبط كلمة المرور وفك الجهاز', 'Reset Employee Password', isAr)}
      >
        {resetModalEmp && (
          <div className="space-y-3">
            <p className="text-xs text-text-muted">
              {t(
                `عند ترك الخانة فارغة سيتمكن الموظف (${resetModalEmp.employeeName}) من اختيار كلمة مرور جديدة عند أول دخول. أو اكتب كلمة مرور مؤقتة:`,
                `Leave empty to let ${resetModalEmp.employeeName} set a new password, or enter a temporary password:`,
                isAr
              )}
            </p>
            <input
              type="text"
              value={tempPasswordInput}
              onChange={(e) => setTempPasswordInput(e.target.value)}
              placeholder={t('كلمة مرور مؤقتة (اختياري، 4 أحرف+)', 'Temp password (optional, 4+ chars)', isAr)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm"
            />
            <button
              type="button"
              onClick={async () => {
                try {
                  setErrorMsg(null);
                  await resetEmployeePasswordInCloud(resetModalEmp.employeeCode, tempPasswordInput);
                  setResetModalEmp(null);
                  setStatusMsg(t('تمت إعادة ضبط الحساب بنجاح', 'Password/binding reset succeeded', isAr));
                } catch (err) {
                  setErrorMsg((err as Error).message || t('فشلت إعادة الضبط', 'Reset failed', isAr));
                }
              }}
              className="w-full rounded-xl bg-secondary py-2.5 text-sm font-bold text-on-secondary"
            >
              {t('تأكيد إعادة الضبط', 'Confirm Reset', isAr)}
            </button>
          </div>
        )}
      </Modal>

      {/* Bulk Attendance Delete Modal */}
      <Modal
        open={showBulkDeleteModal}
        onClose={() => setShowBulkDeleteModal(false)}
        title={t('مسح سجلات الحضور المجمع', 'Bulk Clear Attendance Records', isAr)}
      >
        <div className="space-y-3 text-xs">
          <div>
            <label className="mb-1 block font-bold text-text-muted">{t('اختر الموظف', 'Select Employee', isAr)}</label>
            <select
              value={deleteTargetEmpCode}
              onChange={(e) => setDeleteTargetEmpCode(e.target.value)}
              className="w-full rounded-xl border border-border bg-bg px-3 py-2.5 text-sm font-bold"
            >
              <option value="ALL">{t('جميع الموظفين', 'All Employees', isAr)}</option>
              {accounts.map((a) => (
                <option key={a.employeeCode} value={a.employeeCode}>
                  {a.employeeName} ({a.employeeCode})
                </option>
              ))}
            </select>
          </div>

          {deleteTargetEmpCode !== 'ALL' && (
            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => runBulkDelete('EMP_MONTH')}
                className="rounded-xl border border-rose-300 bg-rose-50 py-2.5 font-bold text-rose-700"
              >
                {t(`مسح شهر ${selectedMonth} للموظف`, `Clear ${selectedMonth} for Emp`, isAr)}
              </button>
              <button
                type="button"
                onClick={() => runBulkDelete('EMP_ALL')}
                className="rounded-xl bg-rose-600 py-2.5 font-bold text-white"
              >
                {t('مسح كل شهور الموظف', 'Clear All Months for Emp', isAr)}
              </button>
            </div>
          )}

          <div className="border-t border-border pt-3">
            <label className="mb-1 block font-bold text-text-muted">{t('مسح يوم محدد لجميع الموظفين', 'Clear Specific Date (All Employees)', isAr)}</label>
            <div className="flex gap-2">
              <input
                type="date"
                value={deleteSpecificDate}
                onChange={(e) => setDeleteSpecificDate(e.target.value)}
                className="flex-1 rounded-xl border border-border bg-bg px-3 py-2 text-sm"
              />
              <button
                type="button"
                onClick={() => runBulkDelete('ALL_DATE')}
                className="rounded-xl bg-amber-600 px-4 py-2 font-bold text-white"
              >
                {t('مسح اليوم', 'Clear Date', isAr)}
              </button>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2 border-t border-border pt-3">
            <button
              type="button"
              onClick={() => runBulkDelete('ALL_MONTH')}
              className="rounded-xl border border-rose-400 py-2.5 font-bold text-rose-700"
            >
              {t(`مسح شهر ${selectedMonth} للجميع`, `Clear ${selectedMonth} (All)`, isAr)}
            </button>
            <button
              type="button"
              onClick={() => {
                if (confirm(t('هل أنت متأكد من مسح كل سجلات الحضور للجميع نهائياً؟', 'Clear ALL attendance for ALL employees?', isAr))) {
                  runBulkDelete('ALL_TIME');
                }
              }}
              className="rounded-xl bg-rose-700 py-2.5 font-bold text-white"
            >
              {t('مسح السجل بالكامل للجميع', 'Clear All History (All)', isAr)}
            </button>
          </div>
        </div>
      </Modal>
    </div>
  );
}
