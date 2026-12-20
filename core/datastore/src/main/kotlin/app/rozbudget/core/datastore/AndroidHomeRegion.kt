package app.rozbudget.core.datastore

import android.content.Context
import android.telephony.TelephonyManager
import app.rozbudget.core.domain.money.HomeRegion
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

/**
 * Where the phone is, for a fresh install's currency (T79): the SIM's country, then the mobile
 * network's, then the phone's region. The SIM comes first because many phones run English (US)
 * while their owner pays in another currency. No permission is needed, and nothing leaves the phone.
 */
class AndroidHomeRegion @Inject constructor(@param:ApplicationContext private val context: Context) : HomeRegion {
    override fun countries(): List<String> {
        val phone = runCatching { context.getSystemService(TelephonyManager::class.java) }.getOrNull()
        return listOfNotNull(
            runCatching { phone?.simCountryIso }.getOrNull(),
            runCatching { phone?.networkCountryIso }.getOrNull(),
            Locale.getDefault().country,
        ).map { it.trim().uppercase(Locale.ROOT) }.filter { it.length == 2 }.distinct()
    }
}
