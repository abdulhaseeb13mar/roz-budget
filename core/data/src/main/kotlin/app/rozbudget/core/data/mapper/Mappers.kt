package app.rozbudget.core.data.mapper

import app.rozbudget.core.database.entity.CategoryEntity
import app.rozbudget.core.database.entity.CategoryTotalRow
import app.rozbudget.core.database.entity.DailyTotalRow
import app.rozbudget.core.database.entity.TransactionEntity
import app.rozbudget.core.database.entity.UsageRow
import app.rozbudget.core.domain.suggest.UsageSample
import app.rozbudget.core.model.Category
import app.rozbudget.core.model.CategoryId
import app.rozbudget.core.model.CategoryOrigin
import app.rozbudget.core.model.CategoryTotal
import app.rozbudget.core.model.DailyCategoryTotal
import app.rozbudget.core.model.Transaction
import app.rozbudget.core.model.TransactionId
import app.rozbudget.core.model.TransactionSource
import app.rozbudget.core.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

private fun Long.toInstant(): Instant = Instant.ofEpochMilli(this)

fun CategoryEntity.toModel() = Category(
    id = CategoryId(id),
    parentId = parentId?.let(::CategoryId),
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    sortOrder = sortOrder,
    archivedAt = archivedAt?.toInstant(),
    mergedIntoId = mergedIntoId?.let(::CategoryId),
    origin = CategoryOrigin.entries.firstOrNull { it.name == origin } ?: CategoryOrigin.USER,
    originRef = originRef,
    createdAt = createdAt.toInstant(),
    updatedAt = updatedAt.toInstant(),
    deletedAt = deletedAt?.toInstant(),
)

fun Category.toEntity() = CategoryEntity(
    id = id.value,
    parentId = parentId?.value,
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    sortOrder = sortOrder,
    archivedAt = archivedAt?.toEpochMilli(),
    mergedIntoId = mergedIntoId?.value,
    origin = origin.name,
    originRef = originRef,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    deletedAt = deletedAt?.toEpochMilli(),
)

fun TransactionEntity.toModel() = Transaction(
    id = TransactionId(id),
    type = if (type == TransactionType.INCOME.name) TransactionType.INCOME else TransactionType.EXPENSE,
    amountMinor = amountMinor,
    currency = currency,
    categoryId = CategoryId(categoryId),
    occurredAt = occurredAt.toInstant(),
    utcOffsetMinutes = utcOffsetMin,
    localDate = LocalDate.ofEpochDay(localDate),
    note = note,
    source = TransactionSource.entries.firstOrNull { it.name == source } ?: TransactionSource.APP,
    importBatchId = importBatchId,
    originRef = originRef,
    createdAt = createdAt.toInstant(),
    updatedAt = updatedAt.toInstant(),
    deletedAt = deletedAt?.toInstant(),
)

fun Transaction.toEntity() = TransactionEntity(
    id = id.value,
    type = type.name,
    amountMinor = amountMinor,
    currency = currency,
    categoryId = categoryId.value,
    occurredAt = occurredAt.toEpochMilli(),
    utcOffsetMin = utcOffsetMinutes,
    localDate = localDate.toEpochDay(),
    note = note,
    source = source.name,
    importBatchId = importBatchId,
    originRef = originRef,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    deletedAt = deletedAt?.toEpochMilli(),
)

fun DailyTotalRow.toModel() = DailyCategoryTotal(LocalDate.ofEpochDay(localDate), CategoryId(categoryId), totalMinor, txCount)

fun CategoryTotalRow.toModel() = CategoryTotal(CategoryId(categoryId), totalMinor, txCount)

fun UsageRow.toSample() = UsageSample(
    categoryId = CategoryId(categoryId),
    at = LocalDateTime.ofEpochSecond(
        Math.floorDiv(occurredAt, 1000L),
        (Math.floorMod(occurredAt, 1000L) * 1_000_000).toInt(),
        ZoneOffset.ofTotalSeconds(utcOffsetMin * 60),
    ),
    amountMinor = amountMinor,
)
