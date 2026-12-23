package com.zstp.campus.data.power

import java.util.Locale

/** Formats a kWh reading for display with stable, locale-independent decimals. */
fun formatKwh(value: Double): String = String.format(Locale.US, "%.2f", value)

/** Formats a kWh reading to one decimal place, as used by trend labels. */
fun formatKwhShort(value: Double): String = String.format(Locale.US, "%.1f", value)
