// src/lib/egyptianTax.ts
var TAX_YEAR_CUSTOM = -1;
function getDefaultPersonalExemption(taxYear) {
  return taxYear === 2023 ? 15e3 : 2e4;
}
function parseBrackets(json) {
  if (!json || !json.trim()) return [];
  try {
    const parsed = JSON.parse(json);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (b) => typeof b?.fromAmount === "number" && typeof b?.rate === "number"
    );
  } catch {
    return [];
  }
}
function getLegalBrackets(taxYear, annualTaxablePool, customJson = "") {
  if (taxYear === TAX_YEAR_CUSTOM && customJson.trim()) {
    const parsed = parseBrackets(customJson);
    if (parsed.length > 0) return parsed;
  }
  if (taxYear === 2023) {
    if (annualTaxablePool <= 6e5) {
      return [
        { fromAmount: 0, toAmount: 21e3, rate: 0 },
        { fromAmount: 21e3, toAmount: 3e4, rate: 0.025 },
        { fromAmount: 3e4, toAmount: 45e3, rate: 0.1 },
        { fromAmount: 45e3, toAmount: 6e4, rate: 0.15 },
        { fromAmount: 6e4, toAmount: 2e5, rate: 0.2 },
        { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
        { fromAmount: 4e5, toAmount: null, rate: 0.25 }
      ];
    }
    return [
      { fromAmount: 0, toAmount: 45e3, rate: 0.1 },
      { fromAmount: 45e3, toAmount: 6e4, rate: 0.15 },
      { fromAmount: 6e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: 12e5, rate: 0.25 },
      { fromAmount: 12e5, toAmount: null, rate: 0.275 }
    ];
  }
  if (annualTaxablePool <= 6e5) {
    return [
      { fromAmount: 0, toAmount: 4e4, rate: 0 },
      { fromAmount: 4e4, toAmount: 55e3, rate: 0.1 },
      { fromAmount: 55e3, toAmount: 7e4, rate: 0.15 },
      { fromAmount: 7e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 7e5) {
    return [
      { fromAmount: 0, toAmount: 55e3, rate: 0.1 },
      { fromAmount: 55e3, toAmount: 7e4, rate: 0.15 },
      { fromAmount: 7e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 8e5) {
    return [
      { fromAmount: 0, toAmount: 7e4, rate: 0.15 },
      { fromAmount: 7e4, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 9e5) {
    return [
      { fromAmount: 0, toAmount: 2e5, rate: 0.2 },
      { fromAmount: 2e5, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  if (annualTaxablePool <= 12e5) {
    return [
      { fromAmount: 0, toAmount: 4e5, rate: 0.225 },
      { fromAmount: 4e5, toAmount: null, rate: 0.25 }
    ];
  }
  return [
    { fromAmount: 0, toAmount: 12e5, rate: 0.25 },
    { fromAmount: 12e5, toAmount: null, rate: 0.275 }
  ];
}
function calculateMonthlyPayrollTax(params) {
  const taxYear = params.taxYear ?? 2025;
  const annualPersonalExemption = params.annualPersonalExemption ?? getDefaultPersonalExemption(taxYear);
  const customBracketsJson = params.customBracketsJson ?? "";
  const priorMonthsIncomeAfterInsurance = params.priorMonthsIncomeAfterInsurance ?? [];
  const priorMonthsTaxPaid = params.priorMonthsTaxPaid ?? 0;
  const monthlyAfterInsurance = Math.max(
    0,
    params.monthlyTaxableEarnings - params.monthlyDeductibleInsurance
  );
  const annualProjectedIncome = monthlyAfterInsurance * 12;
  const annualTaxablePool = Math.max(0, annualProjectedIncome - annualPersonalExemption);
  const monthlyTaxablePool = annualTaxablePool / 12;
  const brackets = getLegalBrackets(taxYear, annualTaxablePool, customBracketsJson);
  const bracketLines = [];
  let annualTax = 0;
  for (const b of brackets) {
    if (annualTaxablePool <= b.fromAmount) break;
    const upper = b.toAmount ?? Number.MAX_VALUE;
    const amountInBracket = Math.max(0, Math.min(annualTaxablePool, upper) - b.fromAmount);
    if (amountInBracket > 0) {
      const taxForBracket = amountInBracket * b.rate;
      annualTax += taxForBracket;
      const toLabel = b.toAmount === null ? "+" : `${Math.trunc(b.toAmount)}`;
      bracketLines.push({
        bracketLabel: `${Math.trunc(b.fromAmount)} - ${toLabel}`,
        taxableAmountInBracket: amountInBracket,
        rate: b.rate,
        annualTaxForBracket: taxForBracket
      });
    }
  }
  const monthlyTax = annualTax / 12;
  const effectiveTaxRatePercent = params.monthlyGrossIncome > 0 ? monthlyTax / params.monthlyGrossIncome * 100 : 0;
  const monthsCount = priorMonthsIncomeAfterInsurance.length + 1;
  const ytdIncomeAfterInsurance = priorMonthsIncomeAfterInsurance.reduce((acc, v) => acc + v, 0) + monthlyAfterInsurance;
  const cumulativeTaxDueYtd = (() => {
    if (monthsCount <= 0) return monthlyTax;
    const avgMonthly = ytdIncomeAfterInsurance / monthsCount;
    const avgAnnualProjected = avgMonthly * 12;
    const avgPool = Math.max(0, avgAnnualProjected - annualPersonalExemption);
    const ytdBrackets = getLegalBrackets(taxYear, avgPool, customBracketsJson);
    let avgAnnualTax = 0;
    for (const b of ytdBrackets) {
      if (avgPool <= b.fromAmount) break;
      const upper = b.toAmount ?? Number.MAX_VALUE;
      const amountInBracket = Math.max(0, Math.min(avgPool, upper) - b.fromAmount);
      if (amountInBracket > 0) {
        avgAnnualTax += amountInBracket * b.rate;
      }
    }
    return avgAnnualTax / 12 * monthsCount;
  })();
  const cumulativeAdjustmentThisMonth = Math.max(0, cumulativeTaxDueYtd - priorMonthsTaxPaid);
  const lawNameAr = taxYear === TAX_YEAR_CUSTOM ? "\u0634\u0631\u0627\u0626\u062D \u0636\u0631\u064A\u0628\u064A\u0629 \u0645\u062E\u0635\u0635\u0629" : taxYear === 2023 ? "\u0642\u0627\u0646\u0648\u0646 \u0627\u0644\u0636\u0631\u0627\u0626\u0628 \u0627\u0644\u0645\u0635\u0631\u064A 30 \u0644\u0633\u0646\u0629 2023" : `\u0642\u0627\u0646\u0648\u0646 \u0627\u0644\u0636\u0631\u0627\u0626\u0628 \u0627\u0644\u0645\u0635\u0631\u064A 7 \u0644\u0633\u0646\u0629 2024 (${taxYear})`;
  const lawNameEn = taxYear === TAX_YEAR_CUSTOM ? "Custom Tax Brackets" : taxYear === 2023 ? "Egyptian Tax Law 30/2023" : `Egyptian Tax Law 7/2024 (${taxYear})`;
  return {
    taxYear,
    lawNameAr,
    lawNameEn,
    monthlyGrossIncome: params.monthlyGrossIncome,
    monthlyTaxableEarnings: params.monthlyTaxableEarnings,
    monthlyTaxExemptEarnings: params.monthlyTaxExemptEarnings,
    monthlyDeductibleInsurance: params.monthlyDeductibleInsurance,
    monthlyIncomeAfterInsurance: monthlyAfterInsurance,
    annualProjectedIncome,
    annualPersonalExemption,
    annualTaxablePool,
    monthlyTaxablePool,
    annualTax,
    monthlyTax,
    effectiveTaxRatePercent,
    bracketLines,
    cumulativeMonthsCount: monthsCount,
    ytdTaxableIncomeBeforeExemption: ytdIncomeAfterInsurance,
    ytdCumulativeTaxDue: cumulativeTaxDueYtd,
    ytdPriorMonthsTaxPaid: priorMonthsTaxPaid,
    cumulativeAdjustmentThisMonth
  };
}
export {
  TAX_YEAR_CUSTOM,
  calculateMonthlyPayrollTax,
  getDefaultPersonalExemption,
  getLegalBrackets,
  parseBrackets
};
