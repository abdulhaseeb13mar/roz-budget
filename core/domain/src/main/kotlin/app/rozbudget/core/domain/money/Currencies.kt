package app.rozbudget.core.domain.money

import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.MoneyFormat
import java.util.Currency
import java.util.Locale

/** Where the phone is: two-letter country codes, most telling first (SIM, network, the phone's region). */
fun interface HomeRegion {
    fun countries(): List<String>
}

/**
 * The currencies a user can pick (current ISO 4217), each with a short symbol for amounts and
 * whether its minor unit is in everyday use. The app keeps one currency and never converts: picking
 * another relabels every amount (T79). Amounts are stored in hundredths whatever the currency, so
 * three-decimal currencies show two.
 */
object Currencies {
    data class Info(val code: String, val symbol: String, val everydayDecimals: Boolean, val grouping: DigitGrouping)

    /** For a phone whose region isn't known or has no currency of its own. */
    const val FALLBACK = "USD"

    // CODE|symbol|1 = decimals shown by default. Symbols stay within the app's four-character limit
    // and avoid right-to-left scripts, which would reorder "symbol amount".
    private val TABLE = """
        AED|AED|1 AFN|Af|0 ALL|Lek|0 AMD|֏|0 AOA|Kz|1 ARS|$|0 AUD|$|1 AWG|Afl|1 AZN|₼|1 BAM|KM|1
        BBD|$|1 BDT|৳|0 BHD|BHD|1 BIF|FBu|0 BMD|$|1 BND|$|1 BOB|Bs|1 BRL|R$|1 BSD|$|1 BTN|Nu|0
        BWP|P|1 BYN|Br|1 BZD|$|1 CAD|$|1 CDF|FC|0 CHF|CHF|1 CLP|$|0 CNY|¥|1 COP|$|0 CRC|₡|0
        CUP|$|0 CVE|Esc|0 CZK|Kč|0 DJF|Fdj|0 DKK|kr|1 DOP|RD$|1 DZD|DA|0 EGP|E£|1 ERN|Nfk|0 ETB|Br|1
        EUR|€|1 FJD|$|1 FKP|£|1 GBP|£|1 GEL|₾|1 GHS|GH₵|1 GIP|£|1 GMD|D|0 GNF|FG|0 GTQ|Q|1
        GYD|$|0 HKD|$|1 HNL|L|1 HTG|G|0 HUF|Ft|0 IDR|Rp|0 ILS|₪|1 INR|₹|0 IQD|IQD|0 IRR|IRR|0
        ISK|kr|0 JMD|$|1 JOD|JOD|1 JPY|¥|0 KES|KSh|0 KGS|som|0 KHR|៛|0 KMF|CF|0 KPW|₩|0 KRW|₩|0
        KWD|KWD|1 KYD|$|1 KZT|₸|0 LAK|₭|0 LBP|LBP|0 LKR|Rs|0 LRD|$|0 LSL|L|1 LYD|LD|1 MAD|MAD|1
        MDL|L|1 MGA|Ar|0 MKD|den|0 MMK|K|0 MNT|₮|0 MOP|MOP$|1 MRU|UM|0 MUR|Rs|0 MVR|Rf|1 MWK|MK|0
        MXN|$|1 MYR|RM|1 MZN|MT|0 NAD|$|1 NGN|₦|0 NIO|C$|1 NOK|kr|1 NPR|Rs|0 NZD|$|1 OMR|OMR|1
        PAB|B/.|1 PEN|S/|1 PGK|K|1 PHP|₱|1 PKR|Rs|0 PLN|zł|1 PYG|₲|0 QAR|QAR|1 RON|lei|1 RSD|din|0
        RUB|₽|0 RWF|FRw|0 SAR|SAR|1 SBD|$|1 SCR|Rs|0 SDG|SDG|0 SEK|kr|1 SGD|$|1 SHP|£|1 SLE|Le|0
        SOS|Sh|0 SRD|$|1 SSP|SSP|0 STN|Db|0 SVC|₡|1 SYP|SYP|0 SZL|E|1 THB|฿|1 TJS|SM|1 TMT|m|1
        TND|DT|1 TOP|T$|1 TRY|₺|1 TTD|$|1 TWD|$|0 TZS|TSh|0 UAH|₴|1 UGX|USh|0 USD|$|1 UYU|$|0
        UZS|UZS|0 VES|Bs|1 VND|₫|0 VUV|VT|0 WST|T|1 XAF|FCFA|0 XCD|$|1 XCG|Cg|1 XOF|CFA|0 XPF|F|0
        YER|YER|0 ZAR|R|1 ZMW|K|1 ZWG|ZiG|1
    """

    /** Lakh grouping (12,50,000) is the everyday style for these. */
    private val SOUTH_ASIAN = setOf("INR", "BDT", "NPR")

    /** Codes an older phone may still report for a country, and what replaced them. */
    private val REPLACED = mapOf(
        "ANG" to "XCG", "BGN" to "EUR", "BYR" to "BYN", "CUC" to "CUP", "HRK" to "EUR", "MRO" to "MRU",
        "SLL" to "SLE", "STD" to "STN", "VEF" to "VES", "VED" to "VES", "ZWL" to "ZWG",
    )

    private val byCode: Map<String, Info> = TABLE.trim().split(Regex("\\s+")).associate { entry ->
        val (code, symbol, decimals) = entry.split('|')
        code to Info(code, symbol, decimals == "1", if (code in SOUTH_ASIAN) DigitGrouping.SOUTH_ASIAN else DigitGrouping.WESTERN)
    }

    val all: List<Info> = byCode.values.sortedBy { it.code }

    fun info(code: String): Info? = byCode[code.uppercase(Locale.ROOT)]

    /** The currency used in [country] (ISO 3166 two-letter code), if the app knows it. */
    fun forCountry(country: String): String? {
        val region = country.trim().uppercase(Locale.ROOT).takeIf { it.length == 2 && it.all(Char::isLetter) } ?: return null
        val code = runCatching { Currency.getInstance(Locale.Builder().setRegion(region).build())?.currencyCode }.getOrNull() ?: return null
        val current = REPLACED[code] ?: code
        return current.takeIf { it in byCode }
    }

    /** A fresh install's money format: the first of [countries] with a known currency, else US dollars. */
    fun defaultFormat(countries: List<String>): MoneyFormat {
        val code = countries.firstNotNullOfOrNull(::forCountry) ?: FALLBACK
        val info = byCode.getValue(code)
        return MoneyFormat(currencyCode = code, symbol = info.symbol, showDecimals = info.everydayDecimals, grouping = info.grouping)
    }

    /**
     * Picking [code]: its symbol and decimals come along, so the amounts read naturally at once.
     * Re-picking the current currency keeps the user's own symbol and decimals. Grouping is the user's.
     */
    fun switchTo(current: MoneyFormat, code: String): MoneyFormat {
        val info = info(code) ?: return current
        if (info.code == current.currencyCode) return current
        return current.copy(currencyCode = info.code, symbol = info.symbol, showDecimals = info.everydayDecimals)
    }

    /** "Pakistani Rupee", in the phone's language where Android knows the name; else the code. */
    fun displayName(code: String, locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrNull()?.takeIf { it.isNotBlank() } ?: code

    /** Case-insensitive search over name, code and symbol; the current currency comes first. */
    fun search(query: String, current: String?, locale: Locale = Locale.getDefault()): List<Info> {
        val q = query.trim().lowercase(locale)
        val named = all.map { it to displayName(it.code, locale) }
        return named
            .filter { (info, name) ->
                q.isEmpty() || name.lowercase(locale).contains(q) || info.code.lowercase(Locale.ROOT).contains(q) ||
                    info.symbol.lowercase(locale) == q
            }
            .sortedWith(compareBy<Pair<Info, String>> { it.first.code != current }.thenBy { it.second.lowercase(locale) })
            .map { it.first }
    }
}
