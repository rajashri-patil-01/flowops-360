export function getCurrencySymbol(code = 'INR') {
  switch (String(code || 'INR').toUpperCase()) {
    case 'INR':
      return '₹';
    case 'USD':
      return '$';
    case 'EUR':
      return '€';
    case 'GBP':
      return '£';
    case 'AED':
      return 'AED ';
    default:
      return `${String(code).toUpperCase()} `;
  }
}

export function formatCurrency(amount, currency = 'INR', decimals = 2) {
  const num = Number(amount || 0);
  return `${getCurrencySymbol(currency)}${num.toFixed(decimals)}`;
}

export function formatLocalizedCurrency(amount, currency = 'INR', decimals = 2) {
  const num = Number(amount || 0);
  const code = String(currency || 'INR').toUpperCase();
  const locale = code === 'INR' ? 'en-IN' : 'en-US';
  return `${getCurrencySymbol(code)}${num.toLocaleString(locale, {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  })}`;
}
