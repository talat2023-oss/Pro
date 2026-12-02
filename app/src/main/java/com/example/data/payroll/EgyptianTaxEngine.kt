package com.example.data.payroll

import com.example.data.model.TaxBracketLine
import com.example.data.model.TaxBracketRule
import com.example.data.model.TaxCalculationDetail
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlin.math.max
import kotlin.math.min

/**
 * محرك ضرائب المرتبات المصرية وفق القواعد القانونية المصرية السارية
 * - قانون رقم 7 لسنة 2024 (الساري من مرتب مارس 2024 وحتى 2025/2026)
 * - قانون رقم 30 لسنة 2023 (مرجعي)
 * - مع دعم التعديل المخصص للشرائح والإعفاء الشخصي والتسوية التراكمية
 */
object EgyptianTaxEngine {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val bracketListType = Types.newParameterizedType(List::class.java, TaxBracketRule::class.java)
    private val bracketAdapter = moshi.adapter<List<TaxBracketRule>>(bracketListType)

    const val TAX_YEAR_CUSTOM = -1

    fun getDefaultPersonalExemption(taxYear: Int): Double {
        return when (taxYear) {
            2023 -> 15000.0
            else -> 20000.0 // قانون 7 لسنة 2024 (المطبق 2024، 2025، 2026)
        }
    }

    /**
     * تحديد الشرائح القانونية المصرية بناءً على السنة الضريبية وصافي الدخل السنوي الخاضع للشرائح
     * (تطبق المادة 8 من قانون الضريبة على الدخل وتعديلاته بالقانون 7 لسنة 2024)
     */
    fun getLegalBrackets(taxYear: Int, annualTaxablePool: Double, customJson: String = ""): List<TaxBracketRule> {
        if (taxYear == TAX_YEAR_CUSTOM && customJson.isNotBlank()) {
            try {
                val parsed = bracketAdapter.fromJson(customJson)
                if (!parsed.isNullOrEmpty()) return parsed
            } catch (_: Exception) {
            }
        }

        if (taxYear == 2023) {
            // قانون رقم 30 لسنة 2023
            return when {
                annualTaxablePool <= 600000.0 -> listOf(
                    TaxBracketRule(0.0, 21000.0, 0.0),
                    TaxBracketRule(21000.0, 30000.0, 0.025),
                    TaxBracketRule(30000.0, 45000.0, 0.10),
                    TaxBracketRule(45000.0, 60000.0, 0.15),
                    TaxBracketRule(60000.0, 200000.0, 0.20),
                    TaxBracketRule(200000.0, 400000.0, 0.225),
                    TaxBracketRule(400000.0, null, 0.25)
                )
                else -> listOf(
                    TaxBracketRule(0.0, 45000.0, 0.10),
                    TaxBracketRule(45000.0, 60000.0, 0.15),
                    TaxBracketRule(60000.0, 200000.0, 0.20),
                    TaxBracketRule(200000.0, 400000.0, 0.225),
                    TaxBracketRule(400000.0, 1200000.0, 0.25),
                    TaxBracketRule(1200000.0, null, 0.275)
                )
            }
        }

        // قانون رقم 7 لسنة 2024 (الساري في 2024 - 2026)
        return when {
            annualTaxablePool <= 600000.0 -> listOf(
                TaxBracketRule(0.0, 40000.0, 0.0),
                TaxBracketRule(40000.0, 55000.0, 0.10),
                TaxBracketRule(55000.0, 70000.0, 0.15),
                TaxBracketRule(70000.0, 200000.0, 0.20),
                TaxBracketRule(200000.0, 400000.0, 0.225),
                TaxBracketRule(400000.0, null, 0.25)
            )
            annualTaxablePool <= 700000.0 -> listOf(
                TaxBracketRule(0.0, 55000.0, 0.10),
                TaxBracketRule(55000.0, 70000.0, 0.15),
                TaxBracketRule(70000.0, 200000.0, 0.20),
                TaxBracketRule(200000.0, 400000.0, 0.225),
                TaxBracketRule(400000.0, null, 0.25)
            )
            annualTaxablePool <= 800000.0 -> listOf(
                TaxBracketRule(0.0, 70000.0, 0.15),
                TaxBracketRule(70000.0, 200000.0, 0.20),
                TaxBracketRule(200000.0, 400000.0, 0.225),
                TaxBracketRule(400000.0, null, 0.25)
            )
            annualTaxablePool <= 900000.0 -> listOf(
                TaxBracketRule(0.0, 200000.0, 0.20),
                TaxBracketRule(200000.0, 400000.0, 0.225),
                TaxBracketRule(400000.0, null, 0.25)
            )
            annualTaxablePool <= 1200000.0 -> listOf(
                TaxBracketRule(0.0, 400000.0, 0.225),
                TaxBracketRule(400000.0, null, 0.25)
            )
            else -> listOf(
                TaxBracketRule(0.0, 1200000.0, 0.25),
                TaxBracketRule(1200000.0, null, 0.275)
            )
        }
    }

    fun serializeBrackets(brackets: List<TaxBracketRule>): String {
        return bracketAdapter.toJson(brackets)
    }

    fun parseBrackets(json: String): List<TaxBracketRule> {
        if (json.isBlank()) return emptyList()
        return try {
            bracketAdapter.fromJson(json).orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * حساب الضريبة السنوية والشهرية وتفاصيل الشرائح + التسوية التراكمية
     */
    fun calculateMonthlyPayrollTax(
        taxYear: Int = 2025,
        monthlyGrossIncome: Double,
        monthlyTaxableEarnings: Double,
        monthlyTaxExemptEarnings: Double,
        monthlyDeductibleInsurance: Double,
        annualPersonalExemption: Double = getDefaultPersonalExemption(taxYear),
        customBracketsJson: String = "",
        // للتسوية التراكمية عند اختلاف المرتب من شهر لآخر داخل نفس السنة:
        priorMonthsIncomeAfterInsurance: List<Double> = emptyList(),
        priorMonthsTaxPaid: Double = 0.0
    ): TaxCalculationDetail {
        val monthlyAfterInsurance = max(0.0, monthlyTaxableEarnings - monthlyDeductibleInsurance)
        val annualProjectedIncome = monthlyAfterInsurance * 12.0
        val annualTaxablePool = max(0.0, annualProjectedIncome - annualPersonalExemption)
        val monthlyTaxablePool = annualTaxablePool / 12.0

        val brackets = getLegalBrackets(taxYear, annualTaxablePool, customBracketsJson)
        val lines = mutableListOf<TaxBracketLine>()
        var annualTax = 0.0

        for (b in brackets) {
            if (annualTaxablePool <= b.fromAmount) break
            val upper = b.toAmount ?: Double.MAX_VALUE
            val amountInBracket = max(0.0, min(annualTaxablePool, upper) - b.fromAmount)
            if (amountInBracket > 0.0) {
                val taxForBracket = amountInBracket * b.rate
                annualTax += taxForBracket
                val toLabel = if (b.toAmount == null) "+" else "${b.toAmount.toLong()}"
                lines.add(
                    TaxBracketLine(
                        bracketLabel = "${b.fromAmount.toLong()} - $toLabel",
                        taxableAmountInBracket = amountInBracket,
                        rate = b.rate,
                        annualTaxForBracket = taxForBracket
                    )
                )
            }
        }

        val monthlyTax = annualTax / 12.0
        val effectiveRate = if (monthlyGrossIncome > 0) (monthlyTax / monthlyGrossIncome) * 100.0 else 0.0

        // التسوية التراكمية (Cumulative YTD Settlement)
        val monthsCount = priorMonthsIncomeAfterInsurance.size + 1
        val ytdIncomeAfterInsurance = priorMonthsIncomeAfterInsurance.sum() + monthlyAfterInsurance
        val cumulativeTaxDueYtd = if (monthsCount > 0) {
            val avgMonthly = ytdIncomeAfterInsurance / monthsCount
            val avgAnnualProjected = avgMonthly * 12.0
            val avgPool = max(0.0, avgAnnualProjected - annualPersonalExemption)
            val ytdBrackets = getLegalBrackets(taxYear, avgPool, customBracketsJson)
            var avgAnnualTax = 0.0
            for (b in ytdBrackets) {
                if (avgPool <= b.fromAmount) break
                val upper = b.toAmount ?: Double.MAX_VALUE
                val amountInBracket = max(0.0, min(avgPool, upper) - b.fromAmount)
                if (amountInBracket > 0.0) {
                    avgAnnualTax += amountInBracket * b.rate
                }
            }
            (avgAnnualTax / 12.0) * monthsCount
        } else {
            monthlyTax
        }

        val cumulativeAdjustmentThisMonth = max(0.0, cumulativeTaxDueYtd - priorMonthsTaxPaid)

        val (lawAr, lawEn) = when (taxYear) {
            TAX_YEAR_CUSTOM -> "شرائح ضريبية مخصصة" to "Custom Tax Brackets"
            2023 -> "قانون الضرائب المصري 30 لسنة 2023" to "Egyptian Tax Law 30/2023"
            else -> "قانون الضرائب المصري 7 لسنة 2024 ($taxYear)" to "Egyptian Tax Law 7/2024 ($taxYear)"
        }

        return TaxCalculationDetail(
            taxYear = taxYear,
            lawNameAr = lawAr,
            lawNameEn = lawEn,
            monthlyGrossIncome = monthlyGrossIncome,
            monthlyTaxableEarnings = monthlyTaxableEarnings,
            monthlyTaxExemptEarnings = monthlyTaxExemptEarnings,
            monthlyDeductibleInsurance = monthlyDeductibleInsurance,
            monthlyIncomeAfterInsurance = monthlyAfterInsurance,
            annualProjectedIncome = annualProjectedIncome,
            annualPersonalExemption = annualPersonalExemption,
            annualTaxablePool = annualTaxablePool,
            monthlyTaxablePool = monthlyTaxablePool,
            annualTax = annualTax,
            monthlyTax = monthlyTax,
            effectiveTaxRatePercent = effectiveRate,
            bracketLines = lines,
            cumulativeMonthsCount = monthsCount,
            ytdTaxableIncomeBeforeExemption = ytdIncomeAfterInsurance,
            ytdCumulativeTaxDue = cumulativeTaxDueYtd,
            ytdPriorMonthsTaxPaid = priorMonthsTaxPaid,
            cumulativeAdjustmentThisMonth = cumulativeAdjustmentThisMonth
        )
    }
}
