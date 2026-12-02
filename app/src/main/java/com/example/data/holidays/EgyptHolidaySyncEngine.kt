package com.example.data.holidays

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.model.Holiday
import com.example.data.model.HolidayAuditLogEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

data class HolidayMergeOutcome(
    val mergedHolidays: List<Holiday>,
    val auditLogs: List<HolidayAuditLogEntity>,
    val addedCount: Int,
    val updatedCount: Int,
    val shiftedCount: Int
)

data class HolidaySyncResult(
    val outcome: HolidayMergeOutcome,
    val sourcesSucceeded: List<String>,
    val sourceErrors: List<String>,
    val fetchedCount: Int,
    val syncedAtMs: Long
)

/**
 * Smart multi-source sync engine for Official Egyptian Holidays (EG):
 * 1. Cabinet / State Information Service (SIS Egypt) announcements & Thursday shifts
 * 2. Nager.Date Public Holidays API v3 (/api/v3/PublicHolidays/{year}/EG)
 * 3. Aladhan Egyptian Survey Islamic Hijri Calendar API (method=5) — strictly marked EXPECTED
 *    until verified by Cabinet decree or confirmed manually by Admin.
 */
object EgyptHolidaySyncEngine {

    private val moshi: Moshi by lazy { Moshi.Builder().build() }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val ARABIC_MONTHS = mapOf(
        "يناير" to 1, "كانون الثاني" to 1,
        "فبراير" to 2, "شباط" to 2,
        "مارس" to 3, "آذار" to 3,
        "أبريل" to 4, "ابريل" to 4, "إبريل" to 4, "نيسان" to 4,
        "مايو" to 5, "أيار" to 5,
        "يونيو" to 6, "حزيران" to 6, "يونية" to 6,
        "يوليو" to 7, "تموز" to 7, "يولية" to 7,
        "أغسطس" to 8, "اغسطس" to 8, "آب" to 8,
        "سبتمبر" to 9, "أيلول" to 9,
        "أكتوبر" to 10, "اكتوبر" to 10, "تشرين الأول" to 10,
        "نوفمبر" to 11, "تشرين الثاني" to 11,
        "ديسمبر" to 12, "كانون الأول" to 12
    )

    private data class IslamicHolidaySpec(
        val hijriMonth: Int,
        val hijriDay: Int,
        val spanDays: Int,
        val nameAr: String,
        val nameEn: String,
        val uidSuffix: String
    )

    private val EGYPT_ISLAMIC_HOLIDAYS = listOf(
        IslamicHolidaySpec(1, 1, 1, "رأس السنة الهجرية", "Islamic New Year", "islamic_new_year"),
        IslamicHolidaySpec(3, 12, 1, "المولد النبوي الشريف", "Prophet Muhammad's Birthday", "mawlid"),
        IslamicHolidaySpec(10, 1, 3, "عيد الفطر المبارك", "Eid al-Fitr", "eid_fitr"),
        IslamicHolidaySpec(12, 9, 1, "وقفة عرفات", "Day of Arafat", "arafat"),
        IslamicHolidaySpec(12, 10, 4, "عيد الأضحى المبارك", "Eid al-Adha", "eid_adha")
    )

    private val KNOWN_AR_HOLIDAY_NAMES = mapOf(
        "coptic christmas day" to "عيد الميلاد المجيد",
        "coptic christmas" to "عيد الميلاد المجيد",
        "revolution day 2011" to "ثورة 25 يناير وعيد الشرطة",
        "january 25 revolution" to "ثورة 25 يناير وعيد الشرطة",
        "sham el-nessim" to "شم النسيم",
        "sham el nessim" to "شم النسيم",
        "sinai liberation day" to "عيد تحرير سيناء",
        "labour day" to "عيد العمال",
        "labor day" to "عيد العمال",
        "june 30 revolution" to "ثورة 30 يونيو",
        "revolution day" to "ثورة 23 يوليو",
        "armed forces day" to "عيد القوات المسلحة (نصر 6 أكتوبر)",
        "eid al-fitr" to "عيد الفطر المبارك",
        "eid al-adha" to "عيد الأضحى المبارك",
        "islamic new year" to "رأس السنة الهجرية",
        "prophet muhammad's birthday" to "المولد النبوي الشريف"
    )

    fun isNetworkAvailable(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            // If network capabilities check isn't supported cleanly, allow HTTP call attempt
            true
        }
    }

    suspend fun syncWithExternalSources(
        existingHolidays: List<Holiday>,
        dismissedKeys: Set<String>,
        targetYears: List<Int> = currentAndNextYear(),
        adminName: String = "المزامنة التلقائية"
    ): HolidaySyncResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fetched = mutableListOf<Holiday>()
        val succeeded = mutableListOf<String>()
        val errors = mutableListOf<String>()

        // 1. Nager.Date Public Holidays API (EG)
        for (yr in targetYears.distinct()) {
            val url = "https://date.nager.at/api/v3/PublicHolidays/$yr/EG"
            val body = httpGetString(url)
            if (body != null) {
                val parsed = parseNagerDateJson(body, now)
                if (parsed.isNotEmpty()) {
                    fetched.addAll(parsed)
                    if ("Nager.Date API (EG)" !in succeeded) {
                        succeeded.add("Nager.Date API (EG)")
                    }
                }
            } else {
                errors.add("Nager.Date ($yr) unavailable")
            }
        }

        // 2. Aladhan Egyptian Dar Al-Ifta Hijri Calendar API (movable Islamic lunar holidays -> EXPECTED)
        val hijriYears = estimateHijriYearsFor(targetYears)
        var aladhanOk = false
        for (hYear in hijriYears) {
            for (spec in EGYPT_ISLAMIC_HOLIDAYS) {
                val url = "https://api.aladhan.com/v1/hToGCalendar/${spec.hijriMonth}/$hYear?adjustment=0"
                val body = httpGetString(url)
                if (body != null) {
                    val parsed = parseAladhanHToGCalendarJson(
                        json = body,
                        targetHijriDay = spec.hijriDay,
                        spanDays = spec.spanDays,
                        holidayNameAr = spec.nameAr,
                        holidayNameEn = spec.nameEn,
                        uidSuffix = spec.uidSuffix,
                        hijriYear = hYear,
                        nowMs = now
                    )
                    if (parsed.isNotEmpty()) {
                        aladhanOk = true
                        fetched.addAll(parsed)
                    }
                }
            }
        }
        if (aladhanOk) {
            succeeded.add("Aladhan Hijri (دار الإفتاء)")
        } else {
            errors.add("Aladhan Hijri API unavailable")
        }

        // 3. Egyptian Cabinet & State Information Service (SIS Egypt) announcements for decrees & shifts
        val officialUrls = listOf(
            "رئاسة مجلس الوزراء / الهيئة العامة للاستعلامات" to "https://www.sis.gov.eg/Rss/RssFeed?lang=ar&catid=1",
            "الهيئة العامة للاستعلامات (مصر)" to "https://www.sis.gov.eg/Search?q=%D8%A5%D8%AC%D8%A7%D8%B2%D8%A9%20%D8%B1%D8%B3%D9%85%D9%8A%D8%A9",
            "مجلس الوزراء المصري" to "https://www.cabinet.gov.eg/ar/MediaCenter/News/Pages/default.aspx"
        )
        var cabinetOk = false
        for ((label, url) in officialUrls) {
            val html = httpGetString(url)
            if (!html.isNullOrBlank()) {
                cabinetOk = true
                val announcements = parseEgyptOfficialAnnouncementsHtml(html, url, label, now)
                fetched.addAll(announcements)
            }
        }
        if (cabinetOk) {
            succeeded.add("بيانات مجلس الوزراء / SIS مصر")
        } else {
            errors.add("Cabinet/SIS Egypt unreachable")
        }

        val outcome = mergeHolidays(
            existing = existingHolidays,
            remote = fetched,
            dismissedKeys = dismissedKeys,
            nowMs = now,
            syncSourceSummary = succeeded.joinToString(" + ").ifBlank { "Offline Cache" },
            adminName = adminName
        )

        HolidaySyncResult(
            outcome = outcome,
            sourcesSucceeded = succeeded,
            sourceErrors = errors,
            fetchedCount = fetched.size,
            syncedAtMs = now
        )
    }

    private fun httpGetString(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AttendancePro-EgyptHolidays/1.0 (Android)")
                .header("Accept", "application/json, text/html, application/xml;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun currentAndNextYear(): List<Int> {
        val cal = Calendar.getInstance()
        val yr = cal.get(Calendar.YEAR)
        return listOf(yr, yr + 1)
    }

    private fun estimateHijriYearsFor(gregorianYears: List<Int>): List<Int> {
        return gregorianYears.flatMap { gy ->
            val approx = ((gy - 622) * 33) / 32
            listOf(approx - 1, approx, approx + 1)
        }.distinct().filter { it in 1440..1500 }
    }

    fun normalizeHolidayName(raw: String): String {
        return raw.trim()
            .lowercase(Locale.US)
            .replace(Regex("[أإآ]"), "ا")
            .replace("ة", "ه")
            .replace("ى", "ي")
            .replace(Regex("\\s+"), " ")
    }

    @Suppress("UNCHECKED_CAST")
    fun parseNagerDateJson(json: String, nowMs: Long = System.currentTimeMillis()): List<Holiday> {
        return try {
            val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            val listType = Types.newParameterizedType(List::class.java, mapType)
            val adapter = moshi.adapter<List<Map<String, Any?>>>(listType)
            val arr = adapter.fromJson(json) ?: return emptyList()
            val result = mutableListOf<Holiday>()
            arr.forEachIndexed { i, obj ->
                val date = (obj["date"] as? String).orEmpty().trim()
                val enName = (obj["name"] as? String).orEmpty().trim()
                val localName = (obj["localName"] as? String).orEmpty().trim()
                if (!isValidIsoDate(date) || (enName.isBlank() && localName.isBlank())) return@forEachIndexed

                val isFixed = (obj["fixed"] as? Boolean) ?: false
                val typesList = (obj["types"] as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                val hasReligiousHint = enName.lowercase(Locale.US).let {
                    it.contains("eid") || it.contains("islamic") || it.contains("muhammad") ||
                        it.contains("mawlid") || it.contains("arafat") || it.contains("coptic") ||
                        it.contains("christmas")
                }
                val isIslamicMovable = !isFixed && enName.lowercase(Locale.US).let {
                    it.contains("eid") || it.contains("islamic") || it.contains("muhammad") ||
                        it.contains("mawlid") || it.contains("arafat")
                }
                val arName = KNOWN_AR_HOLIDAY_NAMES[enName.lowercase(Locale.US)]
                    ?: localName.takeIf { it.any { ch -> ch in '\u0600'..'\u06FF' } }
                    ?: enName
                val hType = when {
                    hasReligiousHint || isIslamicMovable -> Holiday.TYPE_RELIGIOUS
                    typesList.any { it.contains("Public", ignoreCase = true) } -> Holiday.TYPE_NATIONAL
                    else -> Holiday.TYPE_NATIONAL
                }
                val status = if (isFixed && !isIslamicMovable) {
                    Holiday.STATUS_CONFIRMED
                } else {
                    Holiday.STATUS_EXPECTED
                }
                val slug = normalizeHolidayName(enName.ifBlank { arName })
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "eg_hol_$i" }
                result.add(
                    Holiday(
                        date = date,
                        endDate = date,
                        name = arName,
                        nameEn = enName,
                        holidayType = hType,
                        status = status,
                        sourceName = if (status == Holiday.STATUS_CONFIRMED) {
                            "Nager.Date EG / عطلة وطنية ثابتة"
                        } else {
                            "Nager.Date EG (تاريخ متوقع)"
                        },
                        sourceUrl = "https://date.nager.at/api/v3/PublicHolidays/${date.take(4)}/EG",
                        uidKey = "nager_eg_${date.take(4)}_$slug",
                        lastUpdatedAt = nowMs
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseAladhanHToGCalendarJson(
        json: String,
        targetHijriDay: Int,
        spanDays: Int,
        holidayNameAr: String,
        holidayNameEn: String,
        uidSuffix: String,
        hijriYear: Int,
        nowMs: Long = System.currentTimeMillis()
    ): List<Holiday> {
        return try {
            val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            val adapter = moshi.adapter<Map<String, Any?>>(mapType)
            val root = adapter.fromJson(json) ?: return emptyList()
            val data = (root["data"] as? List<*>) ?: return emptyList()
            for (rawEntry in data) {
                val entry = rawEntry as? Map<*, *> ?: continue
                val hijri = entry["hijri"] as? Map<*, *> ?: continue
                val hDay = hijri["day"]?.toString()?.toDoubleOrNull()?.toInt() ?: continue
                if (hDay != targetHijriDay) continue

                val greg = entry["gregorian"] as? Map<*, *> ?: continue
                val gDateRaw = greg["date"]?.toString().orEmpty() // "DD-MM-YYYY"
                val startIso = ddmmyyyyDashToIso(gDateRaw) ?: continue
                val endIso = addDaysIso(startIso, (spanDays - 1).coerceAtLeast(0))
                return listOf(
                    Holiday(
                        date = startIso,
                        endDate = endIso,
                        name = holidayNameAr,
                        nameEn = holidayNameEn,
                        holidayType = Holiday.TYPE_RELIGIOUS,
                        status = Holiday.STATUS_EXPECTED,
                        sourceName = "دار الإفتاء / تقويم هجري فلكي (غير مؤكد حتى الرؤية)",
                        sourceUrl = "https://api.aladhan.com/",
                        uidKey = "hijri_${hijriYear}_$uidSuffix",
                        lastUpdatedAt = nowMs,
                        notes = "متوقعة وفق الحساب الفلكي لدار الإفتاء وبانتظار القرار الرسمي"
                    )
                )
            }
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Parses HTML/RSS announcements from Egyptian Cabinet / State Information Service (SIS)
     * detecting official holiday decrees and Thursday shifts ("ترحيل إجازة ... ليوم الخميس ...").
     */
    fun parseEgyptOfficialAnnouncementsHtml(
        html: String,
        sourceUrl: String,
        sourceLabel: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<Holiday> {
        if (html.isBlank()) return emptyList()
        val plain = html
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")

        val results = mutableListOf<Holiday>()
        val sentenceSplits = plain.split(Regex("[.،؛\n]|</item>|<item>"))

        // Pattern: "ترحيل إجازة <name> لتكون يوم الخميس الموافق <dd month yyyy>"
        val shiftRegex = Regex(
            "(?:ترحيل|تأجيل|نقل)\\s+إجازة\\s+([^،.]{4,60}?)\\s+(?:من\\s+يوم\\s+[^\\d]{3,35}?(\\d{1,2}\\s+[^\\d]{3,18}\\s+\\d{4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}/\\d{1,2}/\\d{4})\\s+)?(?:لتكون|إلى|ليكون|ليوم)\\s+(?:يوم\\s+)?(?:الخميس|الأحد|السبت|الإثنين|الاثنين|الثلاثاء|الأربعاء)?\\s*(?:الموافق)?\\s*(\\d{1,2}\\s+[^\\d]{3,18}\\s+\\d{4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}/\\d{1,2}/\\d{4})"
        )
        for (segment in sentenceSplits) {
            val cleanSeg = segment.trim()
            if (cleanSeg.length < 12) continue

            shiftRegex.find(cleanSeg)?.let { m ->
                val holTitle = m.groupValues[1].trim()
                val origRaw = m.groupValues[2].trim()
                val newRaw = m.groupValues[3].trim()
                val newIso = parseFlexibleEgyptianDate(newRaw)
                val origIso = if (origRaw.isNotBlank()) parseFlexibleEgyptianDate(origRaw).orEmpty() else ""
                if (newIso != null && holTitle.isNotBlank()) {
                    results.add(
                        Holiday(
                            date = newIso,
                            endDate = newIso,
                            name = holTitle,
                            holidayType = Holiday.TYPE_SHIFTED,
                            status = Holiday.STATUS_CONFIRMED,
                            sourceName = "$sourceLabel (قرار ترحيل رسمي)",
                            sourceUrl = sourceUrl,
                            originalDate = origIso,
                            uidKey = "cabinet_shift_${newIso.take(4)}_${normalizeHolidayName(holTitle).replace(" ", "_")}",
                            lastUpdatedAt = nowMs,
                            notes = "ترحيل إجازة رسمية بقرار مجلس الوزراء"
                        )
                    )
                    return@let
                }
            }

            // General decree pattern: "إجازة رسمية ... بمناسبة <holiday> ... يوم <date>"
            if ((cleanSeg.contains("إجازة رسمية") || cleanSeg.contains("عطلة رسمية")) &&
                (cleanSeg.contains("قرار") || cleanSeg.contains("رئيس مجلس الوزراء") || cleanSeg.contains("وزارة العمل"))
            ) {
                val dateMatch = Regex("(\\d{4}-\\d{2}-\\d{2}|\\d{1,2}/\\d{1,2}/\\d{4}|\\d{1,2}\\s+[\\u0600-\\u06FF]{3,18}\\s+\\d{4})")
                    .findAll(cleanSeg)
                    .mapNotNull { parseFlexibleEgyptianDate(it.value) }
                    .toList()
                if (dateMatch.isNotEmpty()) {
                    val startIso = dateMatch.first()
                    val endIso = if (dateMatch.size >= 2 && dateMatch[1] >= startIso) dateMatch[1] else startIso
                    val title = cleanSeg
                        .substringAfter("بمناسبة", cleanSeg)
                        .substringBefore("الموافق")
                        .trim()
                        .take(70)
                        .ifBlank { "عطلة رسمية بقرار مجلس الوزراء" }
                    results.add(
                        Holiday(
                            date = startIso,
                            endDate = endIso,
                            name = title,
                            holidayType = Holiday.TYPE_NATIONAL,
                            status = Holiday.STATUS_CONFIRMED,
                            sourceName = "$sourceLabel (قرار رسمي)",
                            sourceUrl = sourceUrl,
                            uidKey = "cabinet_${startIso}_$endIso",
                            lastUpdatedAt = nowMs
                        )
                    )
                }
            }
        }
        return results
    }

    /**
     * Non-destructive smart merge:
     * - Keeps all Admin manual edits (`isManuallyModified`) and company exceptional holidays (`isCompanyException`) untouched.
     * - Respects `dismissedKeys` (Admin deleted auto-synced holidays do not come back).
     * - Upgrades `EXPECTED` entries only when a `CONFIRMED` / `SHIFTED` Cabinet decree arrives.
     * - Deduplicates by `uidKey`, `originalDate`, or overlapping date + normalized name.
     * - Records audit logs for every automatic change.
     */
    fun mergeHolidays(
        existing: List<Holiday>,
        remote: List<Holiday>,
        dismissedKeys: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        syncSourceSummary: String = "المزامنة التلقائية",
        adminName: String = "النظام التلقائي"
    ): HolidayMergeOutcome {
        val working = existing.toMutableList()
        val logs = mutableListOf<HolidayAuditLogEntity>()
        var added = 0
        var updated = 0
        var shifted = 0

        // Deduplicate incoming remote list first, giving priority to CONFIRMED / SHIFTED cabinet sources
        val orderedRemote = remote
            .filter { isValidIsoDate(it.date) && it.name.isNotBlank() }
            .sortedWith(
                compareByDescending<Holiday> { it.isConfirmed() }
                    .thenByDescending { it.isShifted() }
                    .thenByDescending { it.endDate.ifBlank { it.date } }
            )

        for (inc in orderedRemote) {
            val incKey = inc.normalizedUidKey()
            val incAltKey = "${inc.date}_${normalizeHolidayName(inc.name)}"
            if (incKey in dismissedKeys || incAltKey in dismissedKeys) continue

            val matchIdx = findMatchingHolidayIndex(working, inc)
            if (matchIdx < 0) {
                working.add(inc.copy(id = 0L, lastUpdatedAt = nowMs))
                added++
                logs.add(
                    HolidayAuditLogEntity(
                        holidayUidKey = incKey,
                        holidayName = inc.name,
                        holidayDate = inc.date,
                        action = if (inc.isShifted()) HolidayAuditLogEntity.ACTION_SHIFTED else HolidayAuditLogEntity.ACTION_AUTO_SYNC_ADD,
                        adminName = adminName,
                        details = "${inc.date}${if (inc.effectiveEndDate() != inc.date) " → ${inc.effectiveEndDate()}" else ""} (${inc.status}) • $syncSourceSummary",
                        timestamp = nowMs
                    )
                )
            } else {
                val cur = working[matchIdx]
                // Never override Admin's manual edits or company exceptional holidays!
                if (cur.isManuallyModified || cur.isCompanyException) continue

                val isShiftUpgrade = (inc.isShifted() && inc.date != cur.date) ||
                    (inc.isConfirmed() && !cur.isConfirmed()) ||
                    (inc.effectiveEndDate() > cur.effectiveEndDate() && inc.isConfirmed())

                if (isShiftUpgrade) {
                    val prevDate = cur.date
                    val newOrig = when {
                        inc.originalDate.isNotBlank() -> inc.originalDate
                        inc.date != cur.date -> cur.date
                        else -> cur.originalDate
                    }
                    val merged = cur.copy(
                        date = inc.date,
                        endDate = inc.effectiveEndDate(),
                        name = cur.name.ifBlank { inc.name },
                        nameEn = inc.nameEn.ifBlank { cur.nameEn },
                        holidayType = if (inc.isShifted()) Holiday.TYPE_SHIFTED else cur.holidayType,
                        status = if (inc.isConfirmed()) Holiday.STATUS_CONFIRMED else cur.status,
                        sourceName = inc.sourceName.ifBlank { cur.sourceName },
                        sourceUrl = inc.sourceUrl.ifBlank { cur.sourceUrl },
                        originalDate = newOrig,
                        lastUpdatedAt = nowMs,
                        notes = inc.notes.ifBlank { cur.notes }
                    )
                    working[matchIdx] = merged
                    if (inc.date != prevDate) {
                        shifted++
                        logs.add(
                            HolidayAuditLogEntity(
                                holidayUidKey = merged.normalizedUidKey(),
                                holidayName = merged.name,
                                holidayDate = merged.date,
                                action = HolidayAuditLogEntity.ACTION_SHIFTED,
                                adminName = adminName,
                                details = "ترحيل من $prevDate إلى ${merged.date} (${inc.sourceName})",
                                timestamp = nowMs
                            )
                        )
                    } else {
                        updated++
                        logs.add(
                            HolidayAuditLogEntity(
                                holidayUidKey = merged.normalizedUidKey(),
                                holidayName = merged.name,
                                holidayDate = merged.date,
                                action = HolidayAuditLogEntity.ACTION_AUTO_SYNC_UPDATE,
                                adminName = adminName,
                                details = "تحديث الحالة إلى ${merged.status} (${inc.sourceName})",
                                timestamp = nowMs
                            )
                        )
                    }
                }
            }
        }

        val deduplicated = working
            .distinctBy { "${it.date}_${it.effectiveEndDate()}_${normalizeHolidayName(it.name)}" }
            .sortedBy { it.date }

        return HolidayMergeOutcome(
            mergedHolidays = deduplicated,
            auditLogs = logs,
            addedCount = added,
            updatedCount = updated,
            shiftedCount = shifted
        )
    }

    private fun findMatchingHolidayIndex(list: List<Holiday>, candidate: Holiday): Int {
        val candUid = candidate.uidKey.trim()
        val candName = normalizeHolidayName(candidate.name)
        val candEn = normalizeHolidayName(candidate.nameEn)

        // 1. Exact uidKey
        if (candUid.isNotBlank()) {
            val byUid = list.indexOfFirst { it.uidKey.equals(candUid, ignoreCase = true) }
            if (byUid >= 0) return byUid
        }
        // 2. Original date postponement match
        if (candidate.originalDate.isNotBlank()) {
            val byOrig = list.indexOfFirst {
                it.date == candidate.originalDate || it.originalDate == candidate.originalDate
            }
            if (byOrig >= 0) return byOrig
        }
        // 3. Exact date overlap + same/similar name OR exact UID key (never collide distinct holidays or company exceptions on same date)
        val candNormKey = candidate.normalizedUidKey()
        val byDateAndName = list.indexOfFirst { existing ->
            val sameYear = existing.date.take(4) == candidate.date.take(4)
            val exName = normalizeHolidayName(existing.name)
            val exEn = normalizeHolidayName(existing.nameEn)
            val namesRelated = (exName.isNotBlank() && candName.isNotBlank() &&
                (exName == candName || exName.contains(candName) || candName.contains(exName))) ||
                (exEn.isNotBlank() && candEn.isNotBlank() &&
                    (exEn == candEn || exEn.contains(candEn) || candEn.contains(exEn)))
            val exactNonCompanyOverlap = existing.coversDate(candidate.date) &&
                !existing.isCompanyException &&
                existing.normalizedUidKey() == candNormKey
            (sameYear && namesRelated) || exactNonCompanyOverlap
        }
        return byDateAndName
    }

    data class UpcomingHolidayInfo(
        val holiday: Holiday,
        val daysUntil: Int,
        val isOngoingToday: Boolean
    )

    fun computeNextConfirmedHoliday(
        holidays: List<Holiday>,
        todayIso: String
    ): UpcomingHolidayInfo? {
        if (!isValidIsoDate(todayIso)) return null
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val todayDate = sdf.parse(todayIso) ?: return null
        val dayMs = 24L * 60L * 60L * 1000L

        val upcoming = holidays
            .filter { it.isConfirmed() && isValidIsoDate(it.date) && it.effectiveEndDate() >= todayIso }
            .sortedBy { it.date }
            .firstOrNull() ?: return null

        if (upcoming.coversDate(todayIso)) {
            return UpcomingHolidayInfo(holiday = upcoming, daysUntil = 0, isOngoingToday = true)
        }
        val startDt = sdf.parse(upcoming.date) ?: return null
        val diffDays = ((startDt.time - todayDate.time + (dayMs / 2)) / dayMs).toInt().coerceAtLeast(0)
        return UpcomingHolidayInfo(holiday = upcoming, daysUntil = diffDays, isOngoingToday = diffDays == 0)
    }

    fun isValidIsoDate(dateStr: String): Boolean {
        if (!Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) return false
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            sdf.parse(dateStr) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun ddmmyyyyDashToIso(raw: String): String? {
        val m = Regex("^(\\d{2})-(\\d{2})-(\\d{4})$").matchEntire(raw.trim()) ?: return null
        val iso = "${m.groupValues[3]}-${m.groupValues[2]}-${m.groupValues[1]}"
        return if (isValidIsoDate(iso)) iso else null
    }

    private fun addDaysIso(isoDate: String, days: Int): String {
        if (days <= 0) return isoDate
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val dt = sdf.parse(isoDate) ?: return isoDate
            val cal = Calendar.getInstance(Locale.US).apply {
                time = dt
                add(Calendar.DAY_OF_MONTH, days)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun parseFlexibleEgyptianDate(raw: String): String? {
        val clean = raw.trim()
        if (isValidIsoDate(clean)) return clean

        Regex("(\\d{1,2})/(\\d{1,2})/(\\d{4})").matchEntire(clean)?.let { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            val y = m.groupValues[3]
            val iso = "$y-$mo-$d"
            if (isValidIsoDate(iso)) return iso
        }

        Regex("(\\d{1,2})\\s+([\\u0600-\\u06FF\\s]{3,18}?)\\s+(\\d{4})").matchEntire(clean)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return null
            val moName = m.groupValues[2].trim()
            val y = m.groupValues[3].toIntOrNull() ?: return null
            val mo = ARABIC_MONTHS[moName] ?: return null
            val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
            if (isValidIsoDate(iso)) return iso
        }
        return null
    }
}
