import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  writeBatch,
  type Unsubscribe
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import { getFirebaseServices } from './config';
import {
  ADMIN_CODE,
  ADMIN_PASSWORD_SHA256,
  ALL_SCOPE_CODE,
  BOOTSTRAPPED_ADMIN_EMAIL,
  ROLE_ADMIN,
  ROLE_EMPLOYEE,
  isValidEmployeeCodeFormat,
  normalizeEmployeeCode,
  salaryScopeCodeForEmployee,
  sha256Password
} from '../lib/crypto';
import type {
  CloudCompanyPolicy,
  CloudDayComment,
  CloudDayRecord,
  CloudEmployeeAccount,
  CloudEmployeeMonth,
  CloudHolidayItem,
  CloudLeaveAdjustment,
  CloudLeaveBalance,
  CloudLeaveRequest,
  CloudUserLink,
  CommentStatus,
  HolidayAuditLogItem,
  LeaveRequestStatus,
  LeaveType,
  MonthlySalarySnapshot,
  SalaryItem,
  SalaryProfile
} from '../types/models';

export interface CloudAuthResult {
  role: 'ADMIN' | 'EMPLOYEE';
  employeeCode: string;
  displayName: string;
  resetVersion: number;
}

function getDbAndUser(): { db: NonNullable<ReturnType<typeof getFirebaseServices>>['db']; user: User } {
  const svc = getFirebaseServices();
  if (!svc) throw new Error('Firebase Web config missing');
  const user = svc.auth.currentUser;
  if (!user) throw new Error('Not signed in');
  return { db: svc.db, user };
}

export async function fetchUserLink(uid: string): Promise<CloudUserLink | null> {
  const svc = getFirebaseServices();
  if (!svc) return null;
  const snap = await getDoc(doc(svc.db, 'user_links', uid));
  return snap.exists() ? (snap.data() as CloudUserLink) : null;
}

export async function verifyActiveEmployeeBinding(
  employeeCode: string,
  uid: string
): Promise<CloudEmployeeAccount | null> {
  const svc = getFirebaseServices();
  if (!svc) return null;
  const code = normalizeEmployeeCode(employeeCode);
  const snap = await getDoc(doc(svc.db, 'employee_accounts', code));
  if (!snap.exists()) return null;
  const acc = snap.data() as CloudEmployeeAccount;
  if (acc.active && acc.claimedUid === uid && acc.passwordHash) return acc;
  return null;
}

async function upsertUserLink(uid: string, role: 'ADMIN' | 'EMPLOYEE', code: string) {
  const { db } = getDbAndUser();
  const ref = doc(db, 'user_links', uid);
  const existing = await getDoc(ref);
  if (existing.exists() && existing.data()?.createdAt) {
    await updateDoc(ref, {
      role,
      employeeCode: code,
      updatedAt: serverTimestamp()
    });
    return;
  }
  await setDoc(ref, {
    userId: uid,
    role,
    employeeCode: code,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function ensureAdminCode1001AndUnbind441(): Promise<void> {
  const { db, user } = getDbAndUser();

  // 1. Ensure admins/{uid} points to Admin code 1001
  const adminRef = doc(db, 'admins', user.uid);
  const existingAdmin = await getDoc(adminRef);
  const existingAdminData = existingAdmin.exists() ? existingAdmin.data() : null;
  if (
    !existingAdmin.exists() ||
    existingAdminData?.adminCode !== ADMIN_CODE ||
    existingAdminData?.passwordHash !== ADMIN_PASSWORD_SHA256
  ) {
    const createdAt =
      existingAdminData?.createdAt ? existingAdminData.createdAt : serverTimestamp();
    await setDoc(adminRef, {
      email: user.email || BOOTSTRAPPED_ADMIN_EMAIL,
      adminCode: ADMIN_CODE,
      displayName: user.displayName || existingAdminData?.displayName || 'Admin',
      passwordHash: ADMIN_PASSWORD_SHA256,
      createdAt,
      updatedAt: serverTimestamp()
    });
  }

  // 2. Ensure user_links/{uid} points to ADMIN + 1001
  const linkRef = doc(db, 'user_links', user.uid);
  const existingLink = await getDoc(linkRef);
  const existingLinkData = existingLink.exists() ? existingLink.data() : null;
  if (
    !existingLink.exists() ||
    existingLinkData?.role !== ROLE_ADMIN ||
    existingLinkData?.employeeCode !== ADMIN_CODE
  ) {
    await upsertUserLink(user.uid, ROLE_ADMIN, ADMIN_CODE);
  }

  // 3. Unbind code 441 if it was previously claimed by this admin UID
  try {
    const emp441Ref = doc(db, 'employee_accounts', '441');
    const emp441Snap = await getDoc(emp441Ref);
    if (emp441Snap.exists() && emp441Snap.data()?.claimedUid === user.uid) {
      const prevVer = Number(emp441Snap.data()?.resetVersion || 0);
      await updateDoc(emp441Ref, {
        claimedUid: '',
        resetVersion: prevVer + 1,
        updatedAt: serverTimestamp()
      });
    }
  } catch (err) {
    console.warn('Unbind 441 check skipped:', err);
  }
}

export async function registerAdminSession(enteredCode: string, password: string): Promise<CloudAuthResult> {
  if (enteredCode.trim() !== ADMIN_CODE) {
    throw new Error('الكود أو كلمة المرور غير صحيحة / Invalid admin code');
  }
  const enteredHash = await sha256Password(ADMIN_CODE, password.trim());
  if (enteredHash !== ADMIN_PASSWORD_SHA256) {
    throw new Error('كلمة المرور غير صحيحة / Incorrect password');
  }
  const { user } = getDbAndUser();
  await ensureAdminCode1001AndUnbind441();

  return {
    role: ROLE_ADMIN,
    employeeCode: ADMIN_CODE,
    displayName: user.displayName || 'Admin',
    resetVersion: 0
  };
}

export async function loginOrClaimEmployee(rawCode: string, password: string): Promise<CloudAuthResult> {
  const code = normalizeEmployeeCode(rawCode);
  if (!isValidEmployeeCodeFormat(code)) {
    throw new Error('كود الموظف غير صالح أو محجوز للأدمن');
  }
  if (password.length < 4) {
    throw new Error('كلمة المرور يجب أن لا تقل عن 4 أحرف أو أرقام');
  }
  const { db, user } = getDbAndUser();
  if (
    code === '441' &&
    (user.email || '').trim().toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL.toLowerCase()
  ) {
    throw new Error(
      `تم فك ارتباط كود 441 بحساب ${BOOTSTRAPPED_ADMIN_EMAIL}. استخدم كود الأدمن (${ADMIN_CODE}) للدخول كأدمن.`
    );
  }
  const accRef = doc(db, 'employee_accounts', code);
  const snap = await getDoc(accRef);
  if (!snap.exists()) {
    throw new Error(`الكود (${code}) غير موجود في النظام. تأكد أن الأدمن أضافك وقام بالمزامنة السحابية.`);
  }
  const acc = snap.data() as CloudEmployeeAccount;
  if (!acc.active) {
    throw new Error('تم إيقاف هذا الموظف من قبل الأدمن');
  }

  const enteredHash = await sha256Password(code, password);

  if (!acc.claimedUid && !acc.passwordHash) {
    await updateDoc(accRef, {
      claimedUid: user.uid,
      passwordHash: enteredHash,
      updatedAt: serverTimestamp()
    });
  } else if (!acc.claimedUid && acc.passwordHash) {
    if (enteredHash !== acc.passwordHash) {
      throw new Error('كلمة المرور المؤقتة غير صحيحة. راجع الأدمن لمعرفة كلمة المرور المؤقتة.');
    }
    await updateDoc(accRef, {
      claimedUid: user.uid,
      passwordHash: enteredHash,
      updatedAt: serverTimestamp()
    });
  } else if (acc.claimedUid === user.uid) {
    if (!acc.passwordHash) {
      await updateDoc(accRef, {
        passwordHash: enteredHash,
        updatedAt: serverTimestamp()
      });
    } else if (enteredHash !== acc.passwordHash) {
      throw new Error('كلمة المرور غير صحيحة. إذا نسيتها اطلب من الأدمن إعادة ضبطها.');
    }
  } else {
    throw new Error('هذا الكود مرتبط بحساب Google آخر. اطلب من الأدمن إعادة ضبط الحساب.');
  }

  await upsertUserLink(user.uid, ROLE_EMPLOYEE, code);

  return {
    role: ROLE_EMPLOYEE,
    employeeCode: code,
    displayName: acc.employeeName || code,
    resetVersion: acc.resetVersion || 0
  };
}

// ==================== OBSERVERS ====================

function extractTimestampMs(ts: unknown): number {
  if (!ts) return 0;
  if (typeof ts === 'number' && Number.isFinite(ts)) return ts;
  if (typeof ts === 'object') {
    const obj = ts as { toMillis?: () => number; seconds?: number };
    if (typeof obj.toMillis === 'function') {
      try {
        return obj.toMillis();
      } catch {
        return 0;
      }
    }
    if (typeof obj.seconds === 'number') return obj.seconds * 1000;
  }
  return 0;
}

function sortCommentsNewestFirst(list: CloudDayComment[]): CloudDayComment[] {
  return [...list].sort((a, b) => {
    const tA = Math.max(extractTimestampMs(a.updatedAt), extractTimestampMs(a.createdAt));
    const tB = Math.max(extractTimestampMs(b.updatedAt), extractTimestampMs(b.createdAt));
    if (tB !== tA) return tB - tA;
    return b.date.localeCompare(a.date);
  });
}

export function observeAllEmployeeAccounts(cb: (accounts: CloudEmployeeAccount[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'employee_accounts'),
    (snap) => {
      const list = snap.docs
        .map((d) => d.data() as CloudEmployeeAccount)
        .sort((a, b) => a.employeeCode.localeCompare(b.employeeCode));
      cb(list);
    },
    (err) => console.error('observeAllEmployeeAccounts error:', err)
  );
}

export function observeMyEmployeeAccount(
  code: string,
  cb: (acc: CloudEmployeeAccount | null) => void
): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  return onSnapshot(
    doc(svc.db, 'employee_accounts', norm),
    (snap) => {
      cb(snap.exists() ? (snap.data() as CloudEmployeeAccount) : null);
    },
    (err) => console.error('observeMyEmployeeAccount error:', err)
  );
}

export function observeAllEmployeeMonths(cb: (months: CloudEmployeeMonth[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'employee_months'),
    (snap) => {
      cb(snap.docs.map((d) => ({ id: d.id, ...(d.data() as CloudEmployeeMonth) })));
    },
    (err) => console.error('observeAllEmployeeMonths error:', err)
  );
}

export function observeMyAllMonths(code: string, cb: (months: CloudEmployeeMonth[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  const q = query(collection(svc.db, 'employee_months'), where('employeeCode', '==', norm));
  return onSnapshot(
    q,
    (snap) => {
      cb(snap.docs.map((d) => ({ id: d.id, ...(d.data() as CloudEmployeeMonth) })));
    },
    (err) => console.error('observeMyAllMonths error:', err)
  );
}

export function observeCompanyPolicy(cb: (policy: CloudCompanyPolicy | null) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    doc(svc.db, 'company_policies', 'default'),
    (snap) => {
      cb(snap.exists() ? (snap.data() as CloudCompanyPolicy) : null);
    },
    (err) => console.error('observeCompanyPolicy error:', err)
  );
}

export function observeHolidayAuditLogs(cb: (logs: HolidayAuditLogItem[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'holiday_audit_logs'),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ ...(d.data() as Omit<HolidayAuditLogItem, 'id'>), id: d.id }))
        .sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0));
      cb(list);
    },
    (err) => console.error('observeHolidayAuditLogs error:', err)
  );
}

export function observeAllComments(cb: (comments: CloudDayComment[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'day_comments'),
    (snap) => {
      const list = sortCommentsNewestFirst(
        snap.docs.map((d) => ({ ...(d.data() as Omit<CloudDayComment, 'id'>), id: d.id }))
      );
      cb(list);
    },
    (err) => console.error('observeAllComments error:', err)
  );
}

export function observeMyComments(uid: string, cb: (comments: CloudDayComment[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const q = query(collection(svc.db, 'day_comments'), where('employeeUid', '==', uid));
  return onSnapshot(
    q,
    (snap) => {
      const list = sortCommentsNewestFirst(
        snap.docs.map((d) => ({ ...(d.data() as Omit<CloudDayComment, 'id'>), id: d.id }))
      );
      cb(list);
    },
    (err) => console.error('observeMyComments error:', err)
  );
}

export function observeAllSalaryProfiles(cb: (profiles: SalaryProfile[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'salary_profiles_cloud'),
    (snap) => {
      cb(snap.docs.map((d) => d.data() as SalaryProfile));
    },
    (err) => console.error('observeAllSalaryProfiles error:', err)
  );
}

export function observeMySalaryProfile(
  code: string,
  cb: (prof: SalaryProfile | null) => void
): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  return onSnapshot(
    doc(svc.db, 'salary_profiles_cloud', norm),
    (snap) => {
      cb(snap.exists() ? (snap.data() as SalaryProfile) : null);
    },
    (err) => console.error('observeMySalaryProfile error:', err)
  );
}

export function observeAllSalaryItems(cb: (items: SalaryItem[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'salary_items_cloud'),
    (snap) => {
      const list = snap.docs.map((d) => ({ ...(d.data() as Omit<SalaryItem, 'id'>), id: d.id }));
      cb(list);
    },
    (err) => console.error('observeAllSalaryItems error:', err)
  );
}

export function observeMySalaryItems(code: string, cb: (items: SalaryItem[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  const q = query(
    collection(svc.db, 'salary_items_cloud'),
    where('employeeCode', 'in', [ALL_SCOPE_CODE, norm])
  );
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs.map((d) => ({ ...(d.data() as Omit<SalaryItem, 'id'>), id: d.id }));
      cb(list);
    },
    (err) => console.error('observeMySalaryItems error:', err)
  );
}

export function observeAllSalarySnapshots(cb: (snaps: MonthlySalarySnapshot[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'salary_snapshots_cloud'),
    (snap) => {
      cb(snap.docs.map((d) => d.data() as MonthlySalarySnapshot));
    },
    (err) => console.error('observeAllSalarySnapshots error:', err)
  );
}

export function observeMySalarySnapshots(
  code: string,
  cb: (snaps: MonthlySalarySnapshot[]) => void
): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  const q = query(collection(svc.db, 'salary_snapshots_cloud'), where('employeeCode', '==', norm));
  return onSnapshot(
    q,
    (snap) => {
      cb(snap.docs.map((d) => d.data() as MonthlySalarySnapshot));
    },
    (err) => console.error('observeMySalarySnapshots error:', err)
  );
}

function sortLeaveRequests(list: CloudLeaveRequest[]): CloudLeaveRequest[] {
  return [...list].sort((a, b) => {
    const aPend = a.status === 'PENDING' ? 0 : 1;
    const bPend = b.status === 'PENDING' ? 0 : 1;
    if (aPend !== bPend) return aPend - bPend;
    const tA = Math.max(extractTimestampMs(a.updatedAt), extractTimestampMs(a.createdAt));
    const tB = Math.max(extractTimestampMs(b.updatedAt), extractTimestampMs(b.createdAt));
    if (tB !== tA) return tB - tA;
    return b.startDate.localeCompare(a.startDate);
  });
}

export function observeAllLeaveRequests(cb: (requests: CloudLeaveRequest[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'leave_requests'),
    (snap) => {
      const list = sortLeaveRequests(
        snap.docs.map((d) => ({ ...(d.data() as Omit<CloudLeaveRequest, 'id'>), id: d.id }))
      );
      cb(list);
    },
    (err) => console.error('observeAllLeaveRequests error:', err)
  );
}

export function observeMyLeaveRequests(employeeCode: string, cb: (requests: CloudLeaveRequest[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const code = normalizeEmployeeCode(employeeCode);
  const q = query(collection(svc.db, 'leave_requests'), where('employeeCode', '==', code));
  return onSnapshot(
    q,
    (snap) => {
      const list = sortLeaveRequests(
        snap.docs.map((d) => ({ ...(d.data() as Omit<CloudLeaveRequest, 'id'>), id: d.id }))
      );
      cb(list);
    },
    (err) => console.error('observeMyLeaveRequests error:', err)
  );
}

export function observeAllLeaveBalances(cb: (balances: CloudLeaveBalance[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'leave_balances'),
    (snap) => {
      cb(snap.docs.map((d) => ({ ...(d.data() as CloudLeaveBalance), balanceKey: d.id })));
    },
    (err) => console.error('observeAllLeaveBalances error:', err)
  );
}

export function observeMyLeaveBalances(code: string, cb: (balances: CloudLeaveBalance[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  const q = query(collection(svc.db, 'leave_balances'), where('employeeCode', '==', norm));
  return onSnapshot(
    q,
    (snap) => {
      cb(snap.docs.map((d) => ({ ...(d.data() as CloudLeaveBalance), balanceKey: d.id })));
    },
    (err) => console.error('observeMyLeaveBalances error:', err)
  );
}

export function observeAllLeaveAdjustments(cb: (adjustments: CloudLeaveAdjustment[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  return onSnapshot(
    collection(svc.db, 'leave_adjustments'),
    (snap) => {
      const list = snap.docs
        .map((d) => ({ ...(d.data() as Omit<CloudLeaveAdjustment, 'id'>), id: d.id }))
        .sort((a, b) => b.adjustmentDate.localeCompare(a.adjustmentDate));
      cb(list);
    },
    (err) => console.error('observeAllLeaveAdjustments error:', err)
  );
}

export function observeMyLeaveAdjustments(code: string, cb: (adjustments: CloudLeaveAdjustment[]) => void): Unsubscribe {
  const svc = getFirebaseServices();
  if (!svc) return () => {};
  const norm = normalizeEmployeeCode(code);
  const q = query(collection(svc.db, 'leave_adjustments'), where('employeeCode', '==', norm));
  return onSnapshot(
    q,
    (snap) => {
      const list = snap.docs
        .map((d) => ({ ...(d.data() as Omit<CloudLeaveAdjustment, 'id'>), id: d.id }))
        .sort((a, b) => b.adjustmentDate.localeCompare(a.adjustmentDate));
      cb(list);
    },
    (err) => console.error('observeMyLeaveAdjustments error:', err)
  );
}

// ==================== WRITES (ADMIN & PERMITTED EMPLOYEES) ====================

export async function saveEmployeeAccountToCloud(account: {
  employeeCode: string;
  employeeName: string;
  department: string;
  jobTitle: string;
  active: boolean;
  localEmployeeId?: number;
  canEditSalary?: boolean;
  photoBase64?: string;
}) {
  const { db } = getDbAndUser();
  const code = normalizeEmployeeCode(account.employeeCode);
  if (!isValidEmployeeCodeFormat(code)) throw new Error('كود الموظف غير صالح');
  const ref = doc(db, 'employee_accounts', code);
  const existing = await getDoc(ref);
  const prev = existing.exists() ? (existing.data() as CloudEmployeeAccount) : null;
  await setDoc(ref, {
    employeeCode: code,
    localEmployeeId: prev?.localEmployeeId ?? account.localEmployeeId ?? Date.now(),
    employeeName: account.employeeName.trim().slice(0, 100) || code,
    department: account.department.trim().slice(0, 80),
    jobTitle: account.jobTitle.trim().slice(0, 80),
    active: account.active,
    claimedUid: prev?.claimedUid ?? '',
    passwordHash: prev?.passwordHash ?? '',
    resetVersion: prev?.resetVersion ?? 0,
    canEditSalary: account.canEditSalary ?? prev?.canEditSalary ?? false,
    photoBase64: account.photoBase64 ?? prev?.photoBase64 ?? '',
    createdAt: prev?.createdAt ?? serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function setEmployeeCanEditSalary(employeeCode: string, allowed: boolean) {
  const { db } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  await updateDoc(doc(db, 'employee_accounts', code), {
    canEditSalary: allowed,
    updatedAt: serverTimestamp()
  });
}

export async function resetEmployeePasswordInCloud(employeeCode: string, tempPassword?: string) {
  const { db } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  const ref = doc(db, 'employee_accounts', code);
  const snap = await getDoc(ref);
  if (!snap.exists()) throw new Error('الموظف غير موجود');
  const prevVer = Number(snap.data()?.resetVersion || 0);
  const cleanTemp = (tempPassword || '').trim();
  if (cleanTemp && cleanTemp.length < 4) {
    throw new Error('كلمة المرور المؤقتة يجب أن لا تقل عن 4 أحرف');
  }
  const passwordHash = cleanTemp ? await sha256Password(code, cleanTemp) : '';
  await updateDoc(ref, {
    claimedUid: '',
    passwordHash,
    resetVersion: prevVer + 1,
    updatedAt: serverTimestamp()
  });
}

export async function unbindEmployeeInCloud(employeeCode: string) {
  const { db } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  const ref = doc(db, 'employee_accounts', code);
  const snap = await getDoc(ref);
  if (!snap.exists()) throw new Error('الموظف غير موجود');
  const prevVer = Number(snap.data()?.resetVersion || 0);
  await updateDoc(ref, {
    claimedUid: '',
    resetVersion: prevVer + 1,
    updatedAt: serverTimestamp()
  });
}

export async function deleteEmployeeFromCloud(employeeCode: string) {
  const { db } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  await deleteDoc(doc(db, 'employee_accounts', code));
}

export async function pushEmployeeMonthToCloud(
  employeeCode: string,
  employeeName: string,
  month: string,
  records: CloudDayRecord[]
) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  if (!isValidEmployeeCodeFormat(code)) throw new Error('كود الموظف غير صالح');
  const docId = `${code}_${month}`;
  const ref = doc(db, 'employee_months', docId);
  const existing = await getDoc(ref);
  const sortedRecords = [...records].sort((a, b) => a.date.localeCompare(b.date)).slice(0, 35);
  await setDoc(ref, {
    employeeCode: code,
    employeeName: employeeName.trim().slice(0, 100) || code,
    month,
    records: sortedRecords,
    updatedByAdminUid: user.uid,
    createdAt: existing.exists() && existing.data()?.createdAt ? existing.data()?.createdAt : serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

function sanitizeHolidayForCloud(h: CloudHolidayItem): Record<string, unknown> {
  const out: Record<string, unknown> = {
    date: String(h.date || '').trim().slice(0, 16),
    name: String(h.name || '').trim().slice(0, 120)
  };
  if (h.endDate) out.endDate = String(h.endDate).trim().slice(0, 16);
  if (h.nameEn) out.nameEn = String(h.nameEn).trim().slice(0, 120);
  if (h.holidayType) out.holidayType = String(h.holidayType).trim().slice(0, 32);
  if (h.status) out.status = String(h.status).trim().slice(0, 24);
  if (h.sourceName) out.sourceName = String(h.sourceName).trim().slice(0, 120);
  if (h.sourceUrl) out.sourceUrl = String(h.sourceUrl).trim().slice(0, 300);
  if (h.originalDate) out.originalDate = String(h.originalDate).trim().slice(0, 16);
  if (typeof h.isManuallyModified === 'boolean') out.isManuallyModified = h.isManuallyModified;
  if (typeof h.isCompanyException === 'boolean') out.isCompanyException = h.isCompanyException;
  if (h.uidKey) out.uidKey = String(h.uidKey).trim().slice(0, 128);
  if (h.notes) out.notes = String(h.notes).trim().slice(0, 300);
  if (h.lastUpdatedByName) out.lastUpdatedByName = String(h.lastUpdatedByName).trim().slice(0, 100);
  if (typeof h.lastUpdatedAt === 'number' && Number.isFinite(h.lastUpdatedAt)) {
    out.lastUpdatedAt = Math.max(0, Math.trunc(h.lastUpdatedAt));
  }
  return out;
}

export async function pushCompanyPolicyToCloud(policy: Omit<CloudCompanyPolicy, 'updatedByAdminUid' | 'createdAt' | 'updatedAt'>) {
  const { db, user } = getDbAndUser();
  const ref = doc(db, 'company_policies', 'default');
  const existing = await getDoc(ref);
  const payload: Record<string, unknown> = {
    companyName: policy.companyName.trim().slice(0, 120),
    standardCheckInTime: policy.standardCheckInTime.trim().slice(0, 10),
    standardCheckOutTime: policy.standardCheckOutTime.trim().slice(0, 10),
    weeklyRestDays: [...policy.weeklyRestDays].sort((a, b) => a - b).slice(0, 7),
    holidays: policy.holidays.slice(0, 250).map(sanitizeHolidayForCloud),
    symbols: policy.symbols.slice(0, 50),
    adminAnnouncement: (policy.adminAnnouncement || '').trim().slice(0, 500),
    updatedByAdminUid: user.uid,
    createdAt: existing.exists() && existing.data()?.createdAt ? existing.data()?.createdAt : serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (Array.isArray(policy.dismissedHolidayKeys)) {
    payload.dismissedHolidayKeys = policy.dismissedHolidayKeys
      .map((k) => String(k || '').trim())
      .filter(Boolean)
      .slice(0, 200);
  }
  if (typeof policy.lastHolidaySyncMs === 'number' && Number.isFinite(policy.lastHolidaySyncMs) && policy.lastHolidaySyncMs >= 0) {
    payload.lastHolidaySyncMs = Math.trunc(policy.lastHolidaySyncMs);
  }
  await setDoc(ref, payload);
}

export async function pushHolidayAuditLogToCloud(entry: Omit<HolidayAuditLogItem, 'id'> & { id?: string }) {
  const { db } = getDbAndUser();
  const rawId = entry.id?.trim()
    ? entry.id.trim().replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 120)
    : `hol_log_${entry.timestamp || Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
  const payload: Record<string, unknown> = {
    holidayUidKey: String(entry.holidayUidKey || '').slice(0, 128),
    holidayName: String(entry.holidayName || '').slice(0, 160),
    holidayDate: String(entry.holidayDate || '').slice(0, 32),
    action: String(entry.action || 'UPDATED').slice(0, 32),
    adminName: String(entry.adminName || 'Admin').slice(0, 120),
    details: String(entry.details || '').slice(0, 500),
    timestamp: Math.max(0, Math.trunc(entry.timestamp || Date.now())),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (entry.previousValue) payload.previousValue = String(entry.previousValue).slice(0, 500);
  if (entry.newValue) payload.newValue = String(entry.newValue).slice(0, 500);
  await setDoc(doc(db, 'holiday_audit_logs', rawId), payload);
}

export async function submitDayCommentToCloud(
  employeeCode: string,
  employeeName: string,
  date: string,
  commentText: string
) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  const cleanText = commentText.trim();
  if (!cleanText || cleanText.length > 500) {
    throw new Error('التعليق يجب أن يكون بين 1 و 500 حرف');
  }
  const month = date.slice(0, 7);
  const suffix = Math.random().toString(36).slice(2, 10);
  const docId = `${code}_${date}_${suffix}`;
  await setDoc(doc(db, 'day_comments', docId), {
    employeeCode: code,
    employeeName: employeeName.trim().slice(0, 100) || code,
    employeeUid: user.uid,
    date,
    month,
    commentText: cleanText,
    adminReply: '',
    status: 'PENDING',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function replyToCommentInCloud(commentId: string, adminReply: string, status: CommentStatus = 'RESOLVED') {
  const { db } = getDbAndUser();
  await updateDoc(doc(db, 'day_comments', commentId), {
    adminReply: adminReply.trim().slice(0, 500),
    status,
    updatedAt: serverTimestamp()
  });
}

export async function deleteCommentInCloud(commentId: string) {
  const { db } = getDbAndUser();
  await deleteDoc(doc(db, 'day_comments', commentId));
}

export async function pushSalaryProfileToCloud(employeeCode: string, profile: SalaryProfile) {
  const { db, user } = getDbAndUser();
  const scope = salaryScopeCodeForEmployee(employeeCode);
  const ref = doc(db, 'salary_profiles_cloud', scope);
  const existing = await getDoc(ref);
  await setDoc(ref, {
    employeeCode: scope,
    basicSalary: Math.max(0, profile.basicSalary),
    socialInsurance: Math.max(0, profile.socialInsurance),
    fixedAllowances: profile.fixedAllowances,
    workAllowance: profile.workAllowance,
    mealAllowance: profile.mealAllowance,
    specialAllowance: profile.specialAllowance,
    attendanceBonus: profile.attendanceBonus,
    otherFixedEarnings: profile.otherFixedEarnings,
    otherDeductions: profile.otherDeductions,
    monthlyWorkingHours: profile.monthlyWorkingHours > 0 ? profile.monthlyWorkingHours : 240,
    nightShiftHours: profile.nightShiftHours > 0 ? Math.trunc(profile.nightShiftHours) : 3,
    nightShiftMultipliers: profile.nightShiftMultipliers || '1.70,1.35,1.35',
    overtimeMealAmount: profile.overtimeMealAmount,
    saturdayHours: profile.saturdayHours,
    saturdayNightHours: profile.saturdayNightHours,
    overnightHours: profile.overnightHours,
    fridayCalcMode: profile.fridayCalcMode || 'HOURS_MULTIPLIER',
    fridayHours: profile.fridayHours,
    fridayMultiplier: profile.fridayMultiplier,
    fridayIncludeMeal: Boolean(profile.fridayIncludeMeal),
    officialHolidayCalcMode: profile.officialHolidayCalcMode || 'HOURS_MULTIPLIER',
    officialHolidayHours: profile.officialHolidayHours,
    officialHolidayMultiplier: profile.officialHolidayMultiplier,
    officialHolidayIncludeMeal: Boolean(profile.officialHolidayIncludeMeal),
    taxYear: Math.trunc(profile.taxYear),
    personalExemptionAnnual: profile.personalExemptionAnnual,
    customTaxBracketsJson: profile.customTaxBracketsJson || '',
    mealAllowanceTaxExempt: Boolean(profile.mealAllowanceTaxExempt),
    specialAllowanceTaxExempt: Boolean(profile.specialAllowanceTaxExempt),
    sickLeaveDeductionRate:
      typeof profile.sickLeaveDeductionRate === 'number' && Number.isFinite(profile.sickLeaveDeductionRate)
        ? Math.min(1, Math.max(0, profile.sickLeaveDeductionRate))
        : 0.75,
    settingsLocked: Boolean(profile.settingsLocked),
    clientUpdatedAt: Date.now(),
    updatedByUid: user.uid,
    createdAt: existing.exists() && existing.data()?.createdAt ? existing.data()?.createdAt : serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function pushSalaryItemToCloud(item: Omit<SalaryItem, 'id'> & { id?: string }) {
  const { db, user } = getDbAndUser();
  const scope = item.employeeCode === ALL_SCOPE_CODE ? ALL_SCOPE_CODE : normalizeEmployeeCode(item.employeeCode);
  const docId =
    item.id && item.id.trim()
      ? item.id.trim().replace(/[^a-zA-Z0-9_-]/g, '_')
      : `${scope}_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
  const ref = doc(db, 'salary_items_cloud', docId);
  const existing = await getDoc(ref);
  await setDoc(ref, {
    employeeCode: scope,
    name: item.name.trim().slice(0, 120) || 'بند مرتب',
    amount: Math.max(0, item.amount),
    fixedItem: Boolean(item.fixedItem),
    taxable: Boolean(item.taxable),
    insurable: Boolean(item.insurable),
    deduction: Boolean(item.deduction),
    category: item.category,
    calculationMethod: item.calculationMethod,
    monthScope: (item.monthScope || '').trim().slice(0, 10),
    enabled: Boolean(item.enabled),
    clientCreatedAt: item.clientCreatedAt || Date.now(),
    clientUpdatedAt: Date.now(),
    updatedByUid: user.uid,
    createdAt: existing.exists() && existing.data()?.createdAt ? existing.data()?.createdAt : serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function deleteSalaryItemFromCloud(itemId: string) {
  const { db } = getDbAndUser();
  await deleteDoc(doc(db, 'salary_items_cloud', itemId));
}

export async function pushSalarySnapshotToCloud(snapshot: MonthlySalarySnapshot) {
  const { db, user } = getDbAndUser();
  const scope = salaryScopeCodeForEmployee(snapshot.employeeCode);
  const docId = `${scope}_${snapshot.month}`;
  const ref = doc(db, 'salary_snapshots_cloud', docId);
  const existing = await getDoc(ref);
  const payload: Record<string, unknown> = {
    employeeCode: scope,
    month: snapshot.month,
    basicSalary: Math.max(0, snapshot.basicSalary),
    socialInsurance: Math.max(0, snapshot.socialInsurance),
    fixedAllowances: snapshot.fixedAllowances,
    workAllowance: snapshot.workAllowance,
    mealAllowance: snapshot.mealAllowance,
    specialAllowance: snapshot.specialAllowance,
    attendanceBonus: snapshot.attendanceBonus,
    otherFixedEarnings: snapshot.otherFixedEarnings,
    otherDeductions: snapshot.otherDeductions,
    monthlyWorkingHours: snapshot.monthlyWorkingHours > 0 ? snapshot.monthlyWorkingHours : 240,
    nightShiftHours: snapshot.nightShiftHours > 0 ? Math.trunc(snapshot.nightShiftHours) : 3,
    nightShiftMultipliers: snapshot.nightShiftMultipliers || '1.70,1.35,1.35',
    overtimeMealAmount: snapshot.overtimeMealAmount,
    saturdayHours: snapshot.saturdayHours,
    saturdayNightHours: snapshot.saturdayNightHours,
    overnightHours: snapshot.overnightHours,
    fridayCalcMode: snapshot.fridayCalcMode || 'HOURS_MULTIPLIER',
    fridayHours: snapshot.fridayHours,
    fridayMultiplier: snapshot.fridayMultiplier,
    fridayIncludeMeal: Boolean(snapshot.fridayIncludeMeal),
    officialHolidayCalcMode: snapshot.officialHolidayCalcMode || 'HOURS_MULTIPLIER',
    officialHolidayHours: snapshot.officialHolidayHours,
    officialHolidayMultiplier: snapshot.officialHolidayMultiplier,
    officialHolidayIncludeMeal: Boolean(snapshot.officialHolidayIncludeMeal),
    taxYear: Math.trunc(snapshot.taxYear),
    personalExemptionAnnual: snapshot.personalExemptionAnnual,
    customTaxBracketsJson: snapshot.customTaxBracketsJson || '',
    mealAllowanceTaxExempt: Boolean(snapshot.mealAllowanceTaxExempt),
    specialAllowanceTaxExempt: Boolean(snapshot.specialAllowanceTaxExempt),
    sickLeaveDeductionRate:
      typeof snapshot.sickLeaveDeductionRate === 'number' && Number.isFinite(snapshot.sickLeaveDeductionRate)
        ? Math.min(1, Math.max(0, snapshot.sickLeaveDeductionRate))
        : 0.75,
    finalized: Boolean(snapshot.finalized),
    actualNote: (snapshot.actualNote || '').slice(0, 500),
    clientUpdatedAt: Date.now(),
    updatedByUid: user.uid,
    createdAt: existing.exists() && existing.data()?.createdAt ? existing.data()?.createdAt : serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (typeof snapshot.actualGrossSalary === 'number' && Number.isFinite(snapshot.actualGrossSalary)) {
    payload.actualGrossSalary = snapshot.actualGrossSalary;
  }
  if (typeof snapshot.actualSocialInsurance === 'number' && Number.isFinite(snapshot.actualSocialInsurance)) {
    payload.actualSocialInsurance = snapshot.actualSocialInsurance;
  }
  if (typeof snapshot.actualTax === 'number' && Number.isFinite(snapshot.actualTax)) {
    payload.actualTax = snapshot.actualTax;
  }
  if (typeof snapshot.actualNetSalary === 'number' && Number.isFinite(snapshot.actualNetSalary)) {
    payload.actualNetSalary = snapshot.actualNetSalary;
  }
  await setDoc(ref, payload);
}

export async function changeOwnEmployeePassword(employeeCode: string, newPassword: string) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(employeeCode);
  if (newPassword.length < 4) throw new Error('كلمة المرور يجب أن لا تقل عن 4 أحرف');
  const passwordHash = await sha256Password(code, newPassword);
  await updateDoc(doc(db, 'employee_accounts', code), {
    claimedUid: user.uid,
    passwordHash,
    updatedAt: serverTimestamp()
  });
}

export async function submitLeaveRequestToCloud(params: {
  employeeCode: string;
  employeeName: string;
  startDate: string;
  endDate: string;
  daysCount?: number;
  deductedDays?: number;
  weekendDaysCount?: number;
  officialHolidayDaysCount?: number;
  notes?: string;
  attachmentImageBase64?: string;
}) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(params.employeeCode);
  const cleanNotes = (params.notes || '').trim().slice(0, 500);
  const cleanAttachment = (params.attachmentImageBase64 || '').trim();
  if (cleanAttachment.length > 400000) {
    throw new Error('حجم الصورة المرفقة يتجاوز الحد المسموح به');
  }
  const end = params.endDate >= params.startDate ? params.endDate : params.startDate;
  const daysCount = params.daysCount && params.daysCount > 0 ? Math.trunc(params.daysCount) : 1;
  const suffix = Math.random().toString(36).slice(2, 10);
  const docId = `${code}_${params.startDate}_${suffix}`;
  const payload: Record<string, unknown> = {
    employeeCode: code,
    employeeName: params.employeeName.trim().slice(0, 100) || code,
    employeeUid: user.uid,
    startDate: params.startDate,
    endDate: end,
    daysCount,
    leaveType: 'UNASSIGNED',
    reason: cleanNotes,
    status: 'PENDING',
    adminReply: '',
    reviewedByUid: '',
    reviewedByName: '',
    reviewedAtMs: 0,
    exceptionOverride: false,
    lastEditedByName: '',
    lastEditedAtMs: 0,
    editHistory: '',
    createdByRole: 'EMPLOYEE',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (typeof params.deductedDays === 'number' && params.deductedDays >= 0) {
    payload.deductedDays = Math.trunc(params.deductedDays);
  }
  if (typeof params.weekendDaysCount === 'number' && params.weekendDaysCount >= 0) {
    payload.weekendDaysCount = Math.trunc(params.weekendDaysCount);
  }
  if (typeof params.officialHolidayDaysCount === 'number' && params.officialHolidayDaysCount >= 0) {
    payload.officialHolidayDaysCount = Math.trunc(params.officialHolidayDaysCount);
  }
  if (cleanAttachment) {
    payload.attachmentImageBase64 = cleanAttachment;
  }
  await setDoc(doc(db, 'leave_requests', docId), payload);
}

export async function createDirectAdminLeaveInCloud(params: {
  employeeCode: string;
  employeeName: string;
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  daysCount: number;
  deductedDays?: number;
  weekendDaysCount?: number;
  officialHolidayDaysCount?: number;
  notes?: string;
  adminName: string;
  exceptionOverride?: boolean;
}) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(params.employeeCode);
  const end = params.endDate >= params.startDate ? params.endDate : params.startDate;
  const suffix = Math.random().toString(36).slice(2, 10);
  const docId = `${code}_${params.startDate}_ADM_${suffix}`;
  const nowMs = Date.now();
  const payload: Record<string, unknown> = {
    employeeCode: code,
    employeeName: params.employeeName.trim().slice(0, 100) || code,
    employeeUid: '',
    startDate: params.startDate,
    endDate: end,
    daysCount: Math.max(1, Math.trunc(params.daysCount)),
    leaveType: params.leaveType,
    reason: (params.notes || '').trim().slice(0, 500),
    status: 'APPROVED',
    adminReply: 'إضافة مباشرة بواسطة المسؤول',
    reviewedByUid: user.uid,
    reviewedByName: params.adminName.trim().slice(0, 100) || `المسؤول (${ADMIN_CODE})`,
    reviewedAtMs: nowMs,
    exceptionOverride: Boolean(params.exceptionOverride),
    lastEditedByName: '',
    lastEditedAtMs: 0,
    editHistory: '',
    createdByRole: 'ADMIN',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  };
  if (typeof params.deductedDays === 'number' && params.deductedDays >= 0) {
    payload.deductedDays = Math.trunc(params.deductedDays);
  }
  if (typeof params.weekendDaysCount === 'number' && params.weekendDaysCount >= 0) {
    payload.weekendDaysCount = Math.trunc(params.weekendDaysCount);
  }
  if (typeof params.officialHolidayDaysCount === 'number' && params.officialHolidayDaysCount >= 0) {
    payload.officialHolidayDaysCount = Math.trunc(params.officialHolidayDaysCount);
  }
  await setDoc(doc(db, 'leave_requests', docId), payload);
}

export async function respondToLeaveRequestInCloud(params: {
  requestId: string;
  status: LeaveRequestStatus;
  adminReply: string;
  assignedLeaveType?: LeaveType;
  reviewedByName: string;
  exceptionOverride?: boolean;
  startDate?: string;
  endDate?: string;
  daysCount?: number;
  deductedDays?: number;
  weekendDaysCount?: number;
  officialHolidayDaysCount?: number;
  reason?: string;
  editHistoryAppend?: string;
}) {
  const { db, user } = getDbAndUser();
  const nowMs = Date.now();
  const updates: Record<string, unknown> = {
    status: params.status,
    adminReply: params.adminReply.trim().slice(0, 500),
    reviewedByUid: user.uid,
    reviewedByName: params.reviewedByName.trim().slice(0, 100) || `المسؤول (${ADMIN_CODE})`,
    reviewedAtMs: nowMs,
    exceptionOverride: Boolean(params.exceptionOverride),
    updatedAt: serverTimestamp()
  };
  if (params.assignedLeaveType) updates.leaveType = params.assignedLeaveType;
  if (params.startDate) updates.startDate = params.startDate;
  if (params.endDate) updates.endDate = params.endDate;
  if (typeof params.daysCount === 'number' && params.daysCount > 0) updates.daysCount = Math.trunc(params.daysCount);
  if (typeof params.deductedDays === 'number' && params.deductedDays >= 0) {
    updates.deductedDays = Math.trunc(params.deductedDays);
  }
  if (typeof params.weekendDaysCount === 'number' && params.weekendDaysCount >= 0) {
    updates.weekendDaysCount = Math.trunc(params.weekendDaysCount);
  }
  if (typeof params.officialHolidayDaysCount === 'number' && params.officialHolidayDaysCount >= 0) {
    updates.officialHolidayDaysCount = Math.trunc(params.officialHolidayDaysCount);
  }
  if (typeof params.reason === 'string') updates.reason = params.reason.trim().slice(0, 500);
  if (params.editHistoryAppend) {
    updates.lastEditedByName = params.reviewedByName.trim().slice(0, 100) || `المسؤول (${ADMIN_CODE})`;
    updates.lastEditedAtMs = nowMs;
    updates.editHistory = params.editHistoryAppend.slice(-1000);
  }
  await updateDoc(doc(db, 'leave_requests', params.requestId), updates);
}

export async function deleteLeaveRequestInCloud(requestId: string) {
  const { db } = getDbAndUser();
  await deleteDoc(doc(db, 'leave_requests', requestId));
}

export async function pushLeaveBalanceToCloud(params: {
  employeeCode: string;
  year: number;
  annualQuota: number;
  casualQuota: number;
  adminName: string;
}) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(params.employeeCode);
  const key = `${code}_${params.year}`;
  const ref = doc(db, 'leave_balances', key);
  const existing = await getDoc(ref);
  await setDoc(ref, {
    employeeCode: code,
    year: params.year,
    annualQuota: Math.max(0, Math.min(365, params.annualQuota)),
    casualQuota: Math.max(0, Math.min(365, params.casualQuota)),
    updatedByAdminUid: user.uid,
    updatedByAdminName: params.adminName.trim().slice(0, 100) || `المسؤول (${ADMIN_CODE})`,
    createdAt: existing.exists() && existing.data()?.createdAt ? existing.data()?.createdAt : serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function pushLeaveAdjustmentToCloud(adj: {
  id: string;
  employeeCode: string;
  year: number;
  leaveType: string;
  deltaDays: number;
  reason: string;
  adjustmentDate: string;
  adminName: string;
}) {
  const { db, user } = getDbAndUser();
  const code = normalizeEmployeeCode(adj.employeeCode);
  await setDoc(doc(db, 'leave_adjustments', adj.id), {
    employeeCode: code,
    year: adj.year,
    leaveType: adj.leaveType.trim().slice(0, 16) || 'V',
    deltaDays: adj.deltaDays,
    reason: adj.reason.trim().slice(0, 300),
    adjustmentDate: adj.adjustmentDate,
    adminUid: user.uid,
    adminName: adj.adminName.trim().slice(0, 100) || `المسؤول (${ADMIN_CODE})`,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function deleteLeaveAdjustmentInCloud(adjustmentId: string) {
  const { db } = getDbAndUser();
  await deleteDoc(doc(db, 'leave_adjustments', adjustmentId));
}

export async function renameLeaveTypeInCloud(oldCode: string, newCode: string) {
  const cleanOld = oldCode.trim();
  const cleanNew = newCode.trim().slice(0, 16);
  if (!cleanOld || !cleanNew || cleanOld === cleanNew) return;
  const { db } = getDbAndUser();
  const reqSnap = await getDocs(collection(db, 'leave_requests'));
  const matchingReqs = reqSnap.docs.filter((d) => {
    const lt = String(d.data()?.leaveType || '').trim();
    return lt.toUpperCase() === cleanOld.toUpperCase();
  });
  for (let i = 0; i < matchingReqs.length; i += 400) {
    const batch = writeBatch(db);
    for (const d of matchingReqs.slice(i, i + 400)) {
      batch.update(d.ref, { leaveType: cleanNew, updatedAt: serverTimestamp() });
    }
    await batch.commit();
  }

  const adjSnap = await getDocs(collection(db, 'leave_adjustments'));
  const matchingAdjs = adjSnap.docs.filter((d) => {
    const lt = String(d.data()?.leaveType || '').trim();
    return lt.toUpperCase() === cleanOld.toUpperCase();
  });
  for (let i = 0; i < matchingAdjs.length; i += 400) {
    const batch = writeBatch(db);
    for (const d of matchingAdjs.slice(i, i + 400)) {
      batch.update(d.ref, { leaveType: cleanNew, updatedAt: serverTimestamp() });
    }
    await batch.commit();
  }
}

