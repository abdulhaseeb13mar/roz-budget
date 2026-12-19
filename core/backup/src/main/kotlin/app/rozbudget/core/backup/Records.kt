package app.rozbudget.core.backup

import app.rozbudget.core.database.entity.CategoryEntity
import app.rozbudget.core.database.entity.ImportBatchEntity
import app.rozbudget.core.database.entity.TransactionEntity
import app.rozbudget.core.model.DigitGrouping
import app.rozbudget.core.model.UserSettings
import java.time.DayOfWeek
import java.time.Month

internal fun CategoryEntity.toRecord() = CategoryRecord(
    id, parentId, name, iconKey, colorKey, sortOrder, archivedAt, mergedIntoId, origin, originRef, createdAt, updatedAt, deletedAt,
)

internal fun CategoryRecord.toEntity() = CategoryEntity(
    id, parentId, name, iconKey, colorKey, sortOrder, archivedAt, mergedIntoId, origin, originRef, createdAt, updatedAt, deletedAt,
)

internal fun TransactionEntity.toRecord() = TransactionRecord(
    id, type, amountMinor, currency, categoryId, occurredAt, utcOffsetMin, localDate, note, source, importBatchId, originRef,
    createdAt, updatedAt, deletedAt,
)

internal fun TransactionRecord.toEntity() = TransactionEntity(
    id, type, amountMinor, currency, categoryId, occurredAt, utcOffsetMin, localDate, note, source, importBatchId, originRef,
    createdAt, updatedAt, deletedAt,
)

internal fun ImportBatchEntity.toRecord() = ImportBatchRecord(
    id, source, fileName, fileSha256, startedAt, finishedAt, rowsRead, inserted, updated, skipped, failed, status, reportJson,
)

internal fun ImportBatchRecord.toEntity() = ImportBatchEntity(
    id, source, fileName, fileSha256, startedAt, finishedAt, rowsRead, inserted, updated, skipped, failed, status, reportJson,
)

internal fun UserSettings.toRecord() = SettingsRecord(
    themeMode = themeMode.name,
    currencyCode = moneyFormat.currencyCode,
    currencySymbol = moneyFormat.symbol,
    showDecimals = moneyFormat.showDecimals,
    digitGrouping = moneyFormat.grouping.name,
    weekStart = periodConfig.weekStart.name,
    weekendDays = periodConfig.weekendDays.map { it.name }.sorted(),
    monthStartDay = periodConfig.monthStartDay,
    yearStartMonth = periodConfig.yearStartMonth.name,
    keypadLayout = keypadLayout.name,
)

private inline fun <reified E : Enum<E>> String?.enumOr(default: E): E = this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

/** Applies a backup's settings over [current]; unknown or missing values keep the current ones. */
internal fun SettingsRecord.applyTo(current: UserSettings): UserSettings {
    val money = current.moneyFormat
    val period = current.periodConfig
    return current.copy(
        themeMode = themeMode.enumOr(current.themeMode),
        keypadLayout = keypadLayout.enumOr(current.keypadLayout),
        moneyFormat = money.copy(
            currencyCode = currencyCode?.takeIf { it.isNotBlank() } ?: money.currencyCode,
            symbol = currencySymbol?.takeIf { it.isNotBlank() }?.take(4) ?: money.symbol,
            showDecimals = showDecimals ?: money.showDecimals,
            grouping = digitGrouping.enumOr<DigitGrouping>(money.grouping),
        ),
        periodConfig = period.copy(
            weekStart = weekStart.enumOr<DayOfWeek>(period.weekStart),
            weekendDays = weekendDays?.mapNotNull { n -> DayOfWeek.entries.firstOrNull { it.name == n } }?.toSet() ?: period.weekendDays,
            monthStartDay = monthStartDay?.takeIf { it in 1..31 } ?: period.monthStartDay,
            yearStartMonth = yearStartMonth.enumOr<Month>(period.yearStartMonth),
        ),
    )
}
