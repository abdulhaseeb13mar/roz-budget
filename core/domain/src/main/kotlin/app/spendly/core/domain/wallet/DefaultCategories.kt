package app.spendly.core.domain.wallet

/**
 * Starter categories for "Start fresh": Wallet's standard structure (PLAN.md Appendix A) without
 * the personal Income group. Ids match what a Wallet import would create, so importing a Wallet
 * file later merges into these instead of duplicating them.
 */
object DefaultCategories {
    private val children: List<Pair<Int, String>> = listOf(
        1000 to "Restaurants", 1001 to "Office lunch", 1002 to "Home food",
        2000 to "Clothes & shoes", 2002 to "Health and beauty", 2003 to "Kids", 2004 to "Home, garden",
        2005 to "Supermarkets", 2006 to "Electronics, accessories", 2007 to "Gifts, joy", 2009 to "Online", 2011 to "Pharmacy",
        3000 to "Rent", 3002 to "Energy, utilities", 3003 to "Services", 3004 to "Maintenance, repairs",
        4000 to "Public transport", 4001 to "Taxi", 4002 to "Long distance",
        5000 to "Fuel", 5001 to "Parking", 5002 to "Vehicle maintenance", 5010 to "Vehicle insurance",
        6000 to "Health care, doctor", 6002 to "Active sport, fitness", 6004 to "Life events", 6006 to "Education, development",
        6008 to "TV, Streaming", 6009 to "Holiday, trips, hotels", 6010 to "Charity", 6011 to "Movies",
        7001 to "Phone, cell phone", 7002 to "Internet", 7003 to "Online subscriptions",
        8000 to "Taxes", 8005 to "Charges, Fees",
        9003 to "Savings",
    )

    fun all(): List<PlannedCategory> {
        val groups = WalletCatalog.groups.filter { it.number != 10 }.map(WalletImportPlanner::groupCategoryFor)
        return groups + children.map { (env, name) -> WalletImportPlanner.childCategoryFor(env, name) }
    }
}
