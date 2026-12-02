import type { CloudHolidayItem, HolidayAuditLogItem } from '../types/models';

const LS_HOLIDAYS = 'attpro_egypt_holidays_v1';
const LS_HOLIDAY_AUDITS = 'attpro_egypt_holiday_audit_v1';
const LS_HOLIDAY_AUTOSYNC = 'attpro_holiday_autosync_v1';
const LS_HOLIDAY_DISMISSED = 'attpro_holiday_dismissed_v1';
const LS_HOLIDAY_LAST_SYNC = 'attpro_holiday_last_sync_v1';

const ISO_DATE_RE = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;

const ARABIC_MONTHS: Record<string, number> = {
  يناير: 1,
  'كانون الثاني': 1,
  فبراير: 2,
  شباط: 2,
  مارس: 3,
  آذار: 3,
  أبريل: 4,
  ابريل: 4,
  إبريل: 4,
  نيسان: 4,
  مايو: 5,
  أيار: 5,
  يونيو: 6,
  حزيران: 6,
  يونية: 6,
  يوليو: 7,
  تموز: 7,
  يولية: 7,
  أغسطس: 8,
  اغسطس: 8,
  آب: 8,
  سبتمبر: 9,
  أيلول: 9,
  أكتوبر: 10,
  اكتوبر: 10,
  'تشرين الأول': 10,
  نوفمبر: 11,
  'تشرين الثاني': 11,
  ديسمبر: 12,
  'كانون الأول': 12
};

const EGYPT_ISLAMIC_HOLIDAYS = [
  { hijriMonth: 1, hijriDay: 1, spanDays: 1, nameAr: 'رأس السنة الهجرية', nameEn: 'Islamic New Year', uidSuffix: 'islamic_new_year' },
  { hijriMonth: 3, hijriDay: 12, spanDays: 1, nameAr: 'المولد النبوي الشريف', nameEn: "Prophet Muhammad's Birthday", uidSuffix: 'mawlid' },
  { hijriMonth: 10, hijriDay: 1, spanDays: 3, nameAr: 'عيد الفطر المبارك', nameEn: 'Eid al-Fitr', uidSuffix: 'eid_fitr' },
  { hijriMonth: 12, hijriDay: 9, spanDays: 1, nameAr: 'وقفة عرفات', nameEn: 'Day of Arafat', uidSuffix: 'arafat' },
  { hijriMonth: 12, hijriDay: 10, spanDays: 4, nameAr: 'عيد الأضحى المبارك', nameEn: 'Eid al-Adha', uidSuffix: 'eid_adha' }
] as const;

const KNOWN_AR_HOLIDAY_NAMES: Record<string, string> = {
  'coptic christmas day': 'عيد الميلاد المجيد',
  'coptic christmas': 'عيد الميلاد المجيد',
  'revolution day 2011': 'ثورة 25 يناير وعيد الشرطة',
  'january 25 revolution': 'ثورة 25 يناير وعيد الشرطة',
  'sham el-nessim': 'شم النسيم',
  'sham el nessim': 'شم النسيم',
  'sinai liberation day': 'عيد تحرير سيناء',
  'labour day': 'عيد العمال',
  'labor day': 'عيد العمال',
  'june 30 revolution': 'ثورة 30 يونيو',
  'revolution day': 'ثورة 23 يوليو',
  'armed forces day': 'عيد القوات المسلحة (نصر 6 أكتوبر)',
  'eid al-fitr': 'عيد الفطر المبارك',
  'eid al-adha': 'عيد الأضحى المبارك',
  'islamic new year': 'رأس السنة الهجرية',
  "prophet muhammad's birthday": 'المولد النبوي الشريف'
};

export function isValidHolidayIsoDate(s: string): boolean {
  if (!ISO_DATE_RE.test(s)) return false;
  const d = new Date(`${s}T00:00:00Z`);
  return !Number.isNaN(d.getTime()) && d.toISOString().slice(0, 10) === s;
}

export function effectiveEndDate(h: CloudHolidayItem): string {
  const e = (h.endDate || '').trim();
  return e && e >= h.date ? e : h.date;
}

export function isHolidayConfirmed(h: CloudHolidayItem): boolean {
  return (h.status || 'CONFIRMED').trim().toUpperCase() === 'CONFIRMED';
}

export function isHolidayExpected(h: CloudHolidayItem): boolean {
  return !isHolidayConfirmed(h);
}

export function isHolidayShifted(h: CloudHolidayItem): boolean {
  return (h.holidayType || '').trim().toUpperCase() === 'SHIFTED' || Boolean((h.originalDate || '').trim());
}

export function holidayCoversDate(h: CloudHolidayItem, dateStr: string): boolean {
  const end = effectiveEndDate(h);
  return dateStr >= h.date && dateStr <= end;
}

export function normalizeHolidayName(raw: string): string {
  return raw
    .trim()
    .toLowerCase()
    .replace(/[أإآ]/g, 'ا')
    .replace(/ة/g, 'ه')
    .replace(/ى/g, 'ي')
    .replace(/\s+/g, ' ');
}

export function holidayUidKey(h: CloudHolidayItem): string {
  if (h.uidKey && h.uidKey.trim()) return h.uidKey.trim();
  return `${h.date}_${normalizeHolidayName(h.name).replace(/\s+/g, '_')}`;
}

// ---------- Offline Browser Persistence ----------

export function loadCachedHolidays(): CloudHolidayItem[] {
  try {
    const raw = localStorage.getItem(LS_HOLIDAYS);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveCachedHolidays(list: CloudHolidayItem[]): void {
  try {
    localStorage.setItem(LS_HOLIDAYS, JSON.stringify(list));
  } catch {
    // Ignore storage quota errors
  }
}

export function loadCachedAuditLogs(): HolidayAuditLogItem[] {
  try {
    const raw = localStorage.getItem(LS_HOLIDAY_AUDITS);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function saveCachedAuditLogs(list: HolidayAuditLogItem[]): void {
  try {
    localStorage.setItem(LS_HOLIDAY_AUDITS, JSON.stringify(list.slice(0, 200)));
  } catch {
    // Ignore
  }
}

export function isHolidayAutoSyncEnabled(): boolean {
  try {
    return localStorage.getItem(LS_HOLIDAY_AUTOSYNC) !== 'false';
  } catch {
    return true;
  }
}

export function setHolidayAutoSyncEnabled(enabled: boolean): void {
  try {
    localStorage.setItem(LS_HOLIDAY_AUTOSYNC, enabled ? 'true' : 'false');
  } catch {
    // Ignore
  }
}

export function loadDismissedHolidayKeys(): string[] {
  try {
    const raw = localStorage.getItem(LS_HOLIDAY_DISMISSED);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((x) => typeof x === 'string') : [];
  } catch {
    return [];
  }
}

export function saveDismissedHolidayKeys(keys: string[]): void {
  try {
    localStorage.setItem(LS_HOLIDAY_DISMISSED, JSON.stringify(Array.from(new Set(keys)).slice(0, 200)));
  } catch {
    // Ignore
  }
}

export function getLastHolidaySyncMs(): number {
  try {
    return Number(localStorage.getItem(LS_HOLIDAY_LAST_SYNC) || '0') || 0;
  } catch {
    return 0;
  }
}

export function setLastHolidaySyncMs(ms: number): void {
  try {
    localStorage.setItem(LS_HOLIDAY_LAST_SYNC, String(ms));
  } catch {
    // Ignore
  }
}

// ---------- Parsers ----------

function ddmmyyyyDashToIso(raw: string): string | null {
  const m = /^(\d{2})-(\d{2})-(\d{4})$/.exec(raw.trim());
  if (!m) return null;
  const iso = `${m[3]}-${m[2]}-${m[1]}`;
  return isValidHolidayIsoDate(iso) ? iso : null;
}

function addDaysIso(iso: string, days: number): string {
  if (days <= 0 || !isValidHolidayIsoDate(iso)) return iso;
  const dt = new Date(`${iso}T00:00:00Z`);
  dt.setUTCDate(dt.getUTCDate() + days);
  return dt.toISOString().slice(0, 10);
}

export function parseFlexibleEgyptianDate(raw: string): string | null {
  const clean = raw.trim();
  if (isValidHolidayIsoDate(clean)) return clean;

  const slashMatch = /^(\d{1,2})\/(\d{1,2})\/(\d{4})$/.exec(clean);
  if (slashMatch) {
    const iso = `${slashMatch[3]}-${slashMatch[2].padStart(2, '0')}-${slashMatch[1].padStart(2, '0')}`;
    if (isValidHolidayIsoDate(iso)) return iso;
  }

  const arMatch = /^(\d{1,2})\s+([\u0600-\u06FF\s]{3,18}?)\s+(\d{4})$/.exec(clean);
  if (arMatch) {
    const d = Number(arMatch[1]);
    const mo = ARABIC_MONTHS[arMatch[2].trim()];
    const y = Number(arMatch[3]);
    if (d && mo && y) {
      const iso = `${String(y).padStart(4, '0')}-${String(mo).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
      if (isValidHolidayIsoDate(iso)) return iso;
    }
  }
  return null;
}

export function parseNagerDateJson(
  rawJson: unknown,
  nowMs = Date.now()
): CloudHolidayItem[] {
  try {
    const arr = typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson;
    if (!Array.isArray(arr)) return [];
    const out: CloudHolidayItem[] = [];
    arr.forEach((obj: Record<string, unknown>, idx: number) => {
      const date = String(obj?.date || '').trim();
      const enName = String(obj?.name || '').trim();
      const localName = String(obj?.localName || '').trim();
      if (!isValidHolidayIsoDate(date) || (!enName && !localName)) return;

      const isFixed = Boolean(obj?.fixed);
      const typesArr = Array.isArray(obj?.types) ? obj.types.map((x) => String(x)) : [];
      const enLow = enName.toLowerCase();
      const hasReligiousHint =
        enLow.includes('eid') ||
        enLow.includes('islamic') ||
        enLow.includes('muhammad') ||
        enLow.includes('mawlid') ||
        enLow.includes('arafat') ||
        enLow.includes('coptic') ||
        enLow.includes('christmas');
      const isIslamicMovable =
        !isFixed &&
        (enLow.includes('eid') ||
          enLow.includes('islamic') ||
          enLow.includes('muhammad') ||
          enLow.includes('mawlid') ||
          enLow.includes('arafat'));

      const hasArabicLocal = /[\u0600-\u06FF]/.test(localName);
      const arName = KNOWN_AR_HOLIDAY_NAMES[enLow] || (hasArabicLocal ? localName : enName);
      const holidayType =
        hasReligiousHint || isIslamicMovable
          ? 'RELIGIOUS'
          : typesArr.some((t) => t.toLowerCase().includes('public'))
            ? 'NATIONAL'
            : 'NATIONAL';
      const status = isFixed && !isIslamicMovable ? 'CONFIRMED' : 'EXPECTED';
      const slug =
        normalizeHolidayName(enName || arName)
          .replace(/[^a-z0-9]+/g, '_')
          .replace(/^_+|_+$/g, '') || `eg_hol_${idx}`;

      out.push({
        date,
        endDate: date,
        name: arName,
        nameEn: enName,
        holidayType,
        status,
        sourceName:
          status === 'CONFIRMED'
            ? 'Nager.Date EG / عطلة وطنية ثابتة'
            : 'Nager.Date EG (تاريخ متوقع)',
        sourceUrl: `https://date.nager.at/api/v3/PublicHolidays/${date.slice(0, 4)}/EG`,
        uidKey: `nager_eg_${date.slice(0, 4)}_${slug}`,
        isManuallyModified: false,
        isCompanyException: false,
        lastUpdatedAt: nowMs
      });
    });
    return out;
  } catch {
    return [];
  }
}

export function parseAladhanHToGCalendarJson(params: {
  rawJson: unknown;
  targetHijriDay: number;
  spanDays: number;
  holidayNameAr: string;
  holidayNameEn: string;
  uidSuffix: string;
  hijriYear: number;
  nowMs?: number;
}): CloudHolidayItem[] {
  const { rawJson, targetHijriDay, spanDays, holidayNameAr, holidayNameEn, uidSuffix, hijriYear, nowMs = Date.now() } =
    params;
  try {
    const root = (typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson) as {
      data?: Array<{ hijri?: { day?: string | number }; gregorian?: { date?: string } }>;
    };
    const data = root?.data;
    if (!Array.isArray(data)) return [];
    for (const entry of data) {
      const hDay = Number(entry?.hijri?.day);
      if (hDay !== targetHijriDay) continue;
      const gDateRaw = String(entry?.gregorian?.date || '');
      const startIso = ddmmyyyyDashToIso(gDateRaw);
      if (!startIso) continue;
      const endIso = addDaysIso(startIso, Math.max(0, spanDays - 1));
      return [
        {
          date: startIso,
          endDate: endIso,
          name: holidayNameAr,
          nameEn: holidayNameEn,
          holidayType: 'RELIGIOUS',
          status: 'EXPECTED',
          sourceName: 'دار الإفتاء / تقويم هجري فلكي (غير مؤكد حتى الرؤية)',
          sourceUrl: 'https://api.aladhan.com/',
          uidKey: `hijri_${hijriYear}_${uidSuffix}`,
          isManuallyModified: false,
          isCompanyException: false,
          lastUpdatedAt: nowMs,
          notes: 'متوقعة وفق الحساب الفلكي لدار الإفتاء وبانتظار القرار الرسمي'
        }
      ];
    }
    return [];
  } catch {
    return [];
  }
}

export function parseEgyptOfficialAnnouncementsHtml(
  html: string,
  sourceUrl: string,
  sourceLabel: string,
  nowMs = Date.now()
): CloudHolidayItem[] {
  if (!html.trim()) return [];
  const plain = html
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ');

  const results: CloudHolidayItem[] = [];
  const segments = plain.split(/[.،؛\n]|<\/item>|<item>/);
  const shiftRe =
    /(?:ترحيل|تأجيل|نقل)\s+إجازة\s+([^،.]{4,60}?)\s+(?:من\s+يوم\s+[^\d]{3,35}?(\d{1,2}\s+[^\d]{3,18}\s+\d{4}|\d{4}-\d{2}-\d{2}|\d{1,2}\/\d{1,2}\/\d{4})\s+)?(?:لتكون|إلى|ليكون|ليوم)\s+(?:يوم\s+)?(?:الخميس|الأحد|السبت|الإثنين|الاثنين|الثلاثاء|الأربعاء)?\s*(?:الموافق)?\s*(\d{1,2}\s+[^\d]{3,18}\s+\d{4}|\d{4}-\d{2}-\d{2}|\d{1,2}\/\d{1,2}\/\d{4})/;

  for (const rawSeg of segments) {
    const seg = rawSeg.trim();
    if (seg.length < 12) continue;

    const m = shiftRe.exec(seg);
    if (m) {
      const holTitle = m[1].trim();
      const origRaw = (m[2] || '').trim();
      const newRaw = (m[3] || '').trim();
      const newIso = parseFlexibleEgyptianDate(newRaw);
      const origIso = origRaw ? parseFlexibleEgyptianDate(origRaw) || '' : '';
      if (newIso && holTitle) {
        results.push({
          date: newIso,
          endDate: newIso,
          name: holTitle,
          holidayType: 'SHIFTED',
          status: 'CONFIRMED',
          sourceName: `${sourceLabel} (قرار ترحيل رسمي)`,
          sourceUrl,
          originalDate: origIso,
          uidKey: `cabinet_shift_${newIso.slice(0, 4)}_${normalizeHolidayName(holTitle).replace(/\s+/g, '_')}`,
          lastUpdatedAt: nowMs,
          notes: 'ترحيل إجازة رسمية بقرار مجلس الوزراء'
        });
        continue;
      }
    }

    if (
      (seg.includes('إجازة رسمية') || seg.includes('عطلة رسمية')) &&
      (seg.includes('قرار') || seg.includes('رئيس مجلس الوزراء') || seg.includes('وزارة العمل'))
    ) {
      const dateRe = /(\d{4}-\d{2}-\d{2}|\d{1,2}\/\d{1,2}\/\d{4}|\d{1,2}\s+[\u0600-\u06FF]{3,18}\s+\d{4})/g;
      const matches: string[] = [];
      let dm: RegExpExecArray | null;
      while ((dm = dateRe.exec(seg)) !== null) {
        const parsed = parseFlexibleEgyptianDate(dm[1]);
        if (parsed) matches.push(parsed);
      }
      if (matches.length > 0) {
        const startIso = matches[0];
        const endIso = matches.length >= 2 && matches[1] >= startIso ? matches[1] : startIso;
        const afterOccasion = seg.includes('بمناسبة') ? seg.split('بمناسبة').slice(1).join('بمناسبة') : seg;
        const title = afterOccasion.split('الموافق')[0].trim().slice(0, 70) || 'عطلة رسمية بقرار مجلس الوزراء';
        results.push({
          date: startIso,
          endDate: endIso,
          name: title,
          holidayType: 'NATIONAL',
          status: 'CONFIRMED',
          sourceName: `${sourceLabel} (قرار رسمي)`,
          sourceUrl,
          uidKey: `cabinet_${startIso}_${endIso}`,
          lastUpdatedAt: nowMs
        });
      }
    }
  }
  return results;
}

// ---------- Non-Destructive Merge ----------

export interface HolidayMergeOutcome {
  mergedHolidays: CloudHolidayItem[];
  auditLogs: Array<Omit<HolidayAuditLogItem, 'id'>>;
  addedCount: number;
  updatedCount: number;
  shiftedCount: number;
}

function findMatchingHolidayIndex(list: CloudHolidayItem[], candidate: CloudHolidayItem): number {
  const candUid = (candidate.uidKey || '').trim().toLowerCase();
  const candName = normalizeHolidayName(candidate.name);
  const candEn = normalizeHolidayName(candidate.nameEn || '');

  if (candUid) {
    const byUid = list.findIndex((x) => (x.uidKey || '').trim().toLowerCase() === candUid);
    if (byUid >= 0) return byUid;
  }

  if (candidate.originalDate && candidate.originalDate.trim()) {
    const orig = candidate.originalDate.trim();
    const byOrig = list.findIndex((x) => x.date === orig || x.originalDate === orig);
    if (byOrig >= 0) return byOrig;
  }

  return list.findIndex((existing) => {
    const sameYear = existing.date.slice(0, 4) === candidate.date.slice(0, 4);
    const exName = normalizeHolidayName(existing.name);
    const exEn = normalizeHolidayName(existing.nameEn || '');
    const namesRelated =
      (exName && candName && (exName === candName || exName.includes(candName) || candName.includes(exName))) ||
      (exEn && candEn && (exEn === candEn || exEn.includes(candEn) || candEn.includes(exEn)));
    return holidayCoversDate(existing, candidate.date) || (sameYear && Boolean(namesRelated));
  });
}

export function mergeEgyptHolidays(params: {
  existing: CloudHolidayItem[];
  remote: CloudHolidayItem[];
  dismissedKeys: string[];
  nowMs?: number;
  syncSourceSummary?: string;
  adminName?: string;
}): HolidayMergeOutcome {
  const {
    existing,
    remote,
    dismissedKeys,
    nowMs = Date.now(),
    syncSourceSummary = 'المزامنة التلقائية',
    adminName = 'النظام التلقائي'
  } = params;

  const dismissedSet = new Set(dismissedKeys);
  const working = existing.map((h) => ({ ...h }));
  const auditLogs: Array<Omit<HolidayAuditLogItem, 'id'>> = [];
  let addedCount = 0;
  let updatedCount = 0;
  let shiftedCount = 0;

  const orderedRemote = [...remote]
    .filter((it) => isValidHolidayIsoDate(it.date) && it.name.trim().length > 0)
    .sort((a, b) => {
      const confDiff = Number(isHolidayConfirmed(b)) - Number(isHolidayConfirmed(a));
      if (confDiff !== 0) return confDiff;
      const shiftDiff = Number(isHolidayShifted(b)) - Number(isHolidayShifted(a));
      if (shiftDiff !== 0) return shiftDiff;
      return effectiveEndDate(b).localeCompare(effectiveEndDate(a));
    });

  for (const inc of orderedRemote) {
    const incKey = holidayUidKey(inc);
    const incAltKey = `${inc.date}_${normalizeHolidayName(inc.name)}`;
    if (dismissedSet.has(incKey) || dismissedSet.has(incAltKey)) continue;

    const matchIdx = findMatchingHolidayIndex(working, inc);
    if (matchIdx < 0) {
      working.push({ ...inc, lastUpdatedAt: nowMs });
      addedCount++;
      const endStr = effectiveEndDate(inc);
      auditLogs.push({
        holidayUidKey: incKey,
        holidayName: inc.name,
        holidayDate: inc.date,
        action: isHolidayShifted(inc) ? 'SHIFTED' : 'AUTO_SYNC_ADD',
        adminName,
        details: `${inc.date}${endStr !== inc.date ? ` → ${endStr}` : ''} (${inc.status || 'CONFIRMED'}) • ${syncSourceSummary}`,
        timestamp: nowMs
      });
    } else {
      const cur = working[matchIdx];
      if (cur.isManuallyModified || cur.isCompanyException) continue;

      const isShiftUpgrade =
        (isHolidayShifted(inc) && inc.date !== cur.date) ||
        (isHolidayConfirmed(inc) && !isHolidayConfirmed(cur)) ||
        (effectiveEndDate(inc) > effectiveEndDate(cur) && isHolidayConfirmed(inc));

      if (isShiftUpgrade) {
        const prevDate = cur.date;
        const newOrig = inc.originalDate?.trim()
          ? inc.originalDate.trim()
          : inc.date !== cur.date
            ? cur.date
            : cur.originalDate || '';
        const merged: CloudHolidayItem = {
          ...cur,
          date: inc.date,
          endDate: effectiveEndDate(inc),
          name: cur.name.trim() ? cur.name : inc.name,
          nameEn: inc.nameEn?.trim() || cur.nameEn || '',
          holidayType: isHolidayShifted(inc) ? 'SHIFTED' : cur.holidayType || inc.holidayType,
          status: isHolidayConfirmed(inc) ? 'CONFIRMED' : cur.status || inc.status,
          sourceName: inc.sourceName?.trim() || cur.sourceName || '',
          sourceUrl: inc.sourceUrl?.trim() || cur.sourceUrl || '',
          originalDate: newOrig,
          lastUpdatedAt: nowMs,
          notes: inc.notes?.trim() || cur.notes || ''
        };
        working[matchIdx] = merged;
        if (inc.date !== prevDate) {
          shiftedCount++;
          auditLogs.push({
            holidayUidKey: holidayUidKey(merged),
            holidayName: merged.name,
            holidayDate: merged.date,
            action: 'SHIFTED',
            adminName,
            details: `ترحيل من ${prevDate} إلى ${merged.date} (${inc.sourceName || syncSourceSummary})`,
            previousValue: prevDate,
            newValue: merged.date,
            timestamp: nowMs
          });
        } else {
          updatedCount++;
          auditLogs.push({
            holidayUidKey: holidayUidKey(merged),
            holidayName: merged.name,
            holidayDate: merged.date,
            action: 'AUTO_SYNC_UPDATE',
            adminName,
            details: `تحديث الحالة إلى ${merged.status} (${inc.sourceName || syncSourceSummary})`,
            timestamp: nowMs
          });
        }
      }
    }
  }

  const seen = new Set<string>();
  const deduplicated: CloudHolidayItem[] = [];
  for (const h of working) {
    const key = `${h.date}_${effectiveEndDate(h)}_${normalizeHolidayName(h.name)}`;
    if (!seen.has(key)) {
      seen.add(key);
      deduplicated.push(h);
    }
  }
  deduplicated.sort((a, b) => a.date.localeCompare(b.date));

  return {
    mergedHolidays: deduplicated,
    auditLogs,
    addedCount,
    updatedCount,
    shiftedCount
  };
}

// ---------- Live External Sync ----------

async function fetchTextWithTimeout(url: string, timeoutMs = 8500): Promise<string | null> {
  const ctrl = new AbortController();
  const timer = globalThis.setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const resp = await fetch(url, {
      signal: ctrl.signal,
      headers: { Accept: 'application/json, text/html, application/xml;q=0.9' }
    });
    if (!resp.ok) return null;
    return await resp.text();
  } catch {
    return null;
  } finally {
    globalThis.clearTimeout(timer);
  }
}

export interface WebHolidaySyncResult {
  outcome: HolidayMergeOutcome;
  sourcesSucceeded: string[];
  sourceErrors: string[];
  fetchedCount: number;
  syncedAtMs: number;
}

function estimateHijriYearsFor(gregYears: number[]): number[] {
  const out = new Set<number>();
  for (const gy of gregYears) {
    const approx = Math.floor(((gy - 622) * 33) / 32);
    for (const y of [approx - 1, approx, approx + 1]) {
      if (y >= 1440 && y <= 1500) out.add(y);
    }
  }
  return Array.from(out);
}

export async function syncEgyptHolidaysFromWeb(params: {
  existingHolidays: CloudHolidayItem[];
  dismissedKeys: string[];
  targetYears?: number[];
  adminName?: string;
}): Promise<WebHolidaySyncResult> {
  const curYr = new Date().getFullYear();
  const targetYears = params.targetYears?.length ? params.targetYears : [curYr, curYr + 1];
  const nowMs = Date.now();
  const fetched: CloudHolidayItem[] = [];
  const sourcesSucceeded: string[] = [];
  const sourceErrors: string[] = [];

  // 1. Nager.Date Public Holidays API (EG)
  await Promise.all(
    targetYears.map(async (yr) => {
      const txt = await fetchTextWithTimeout(`https://date.nager.at/api/v3/PublicHolidays/${yr}/EG`);
      if (txt) {
        const parsed = parseNagerDateJson(txt, nowMs);
        if (parsed.length > 0) {
          fetched.push(...parsed);
          if (!sourcesSucceeded.includes('Nager.Date API (EG)')) {
            sourcesSucceeded.push('Nager.Date API (EG)');
          }
          return;
        }
      }
      sourceErrors.push(`Nager.Date (${yr}) unreachable`);
    })
  );

  // 2. Aladhan Egyptian Survey Islamic Hijri Calendar (EXPECTED until Cabinet decree / confirmation)
  const hijriYears = estimateHijriYearsFor(targetYears);
  let aladhanOk = false;
  await Promise.all(
    hijriYears.flatMap((hYear) =>
      EGYPT_ISLAMIC_HOLIDAYS.map(async (spec) => {
        const txt = await fetchTextWithTimeout(
          `https://api.aladhan.com/v1/hToGCalendar/${spec.hijriMonth}/${hYear}?adjustment=0`
        );
        if (txt) {
          const parsed = parseAladhanHToGCalendarJson({
            rawJson: txt,
            targetHijriDay: spec.hijriDay,
            spanDays: spec.spanDays,
            holidayNameAr: spec.nameAr,
            holidayNameEn: spec.nameEn,
            uidSuffix: spec.uidSuffix,
            hijriYear: hYear,
            nowMs
          });
          if (parsed.length > 0) {
            aladhanOk = true;
            fetched.push(...parsed);
          }
        }
      })
    )
  );
  if (aladhanOk) {
    sourcesSucceeded.push('Aladhan Hijri (دار الإفتاء)');
  } else {
    sourceErrors.push('Aladhan Hijri API unreachable');
  }

  // 3. Official SIS / Cabinet Announcements (attempted live; graceful fallback if CORS blocked in browser)
  const sisUrls = [
    { label: 'الهيئة العامة للاستعلامات (مصر)', url: 'https://www.sis.gov.eg/Rss/RssFeed?lang=ar&catid=1' }
  ];
  let cabinetOk = false;
  for (const src of sisUrls) {
    const html = await fetchTextWithTimeout(src.url, 6000);
    if (html) {
      cabinetOk = true;
      fetched.push(...parseEgyptOfficialAnnouncementsHtml(html, src.url, src.label, nowMs));
    }
  }
  if (cabinetOk) {
    sourcesSucceeded.push('الهيئة العامة للاستعلامات / مجلس الوزراء');
  }

  const outcome = mergeEgyptHolidays({
    existing: params.existingHolidays,
    remote: fetched,
    dismissedKeys: params.dismissedKeys,
    nowMs,
    syncSourceSummary: sourcesSucceeded.join(' + ') || 'Offline Cache',
    adminName: params.adminName || 'المزامنة التلقائية'
  });

  saveCachedHolidays(outcome.mergedHolidays);
  if (sourcesSucceeded.length > 0) {
    setLastHolidaySyncMs(nowMs);
  }

  return {
    outcome,
    sourcesSucceeded,
    sourceErrors,
    fetchedCount: fetched.length,
    syncedAtMs: nowMs
  };
}
