package app.spendly.core.domain.wallet

/**
 * Wallet (BudgetBakers) envelope structure and the icons/colours Spendly gives each category
 * (PLAN.md Appendix A). Envelope group = envelope_id / 1000.
 */
object WalletCatalog {
    data class Group(val number: Int, val name: String, val icon: String, val color: String)

    val groups: List<Group> = listOf(
        Group(1, "Food & Drinks", "restaurant", "cat_orange"),
        Group(2, "Shopping", "shopping_bag", "cat_sky"),
        Group(3, "Housing", "home", "cat_amber"),
        Group(4, "Transportation", "commute", "cat_indigo"),
        Group(5, "Vehicle", "directions_car", "cat_violet"),
        Group(6, "Life & Entertainment", "celebration", "cat_green"),
        Group(7, "Communication, PC", "computer", "cat_cyan"),
        Group(8, "Financial expenses", "account_balance", "cat_red"),
        Group(9, "Investments", "trending_up", "cat_lime"),
        Group(10, "Income", "payments", "cat_pink"),
    )

    val other = Group(0, "Other", "category", "cat_slate")

    fun groupFor(envelopeId: Int?): Group =
        envelopeId?.let { env -> groups.firstOrNull { it.number == env / 1000 } } ?: other

    /** Icon per known Wallet category name (lower-case). Unknown names get [DEFAULT_ICON]. */
    private val icons: Map<String, String> = mapOf(
        "restaurants" to "restaurant_menu", "office lunch" to "lunch_dining", "home food" to "soup_kitchen",
        "food delivery" to "delivery_dining", "groceries" to "local_grocery_store", "bar, cafe" to "local_cafe",
        "clothes & shoes" to "checkroom", "jewels, accessories" to "diamond", "health and beauty" to "spa",
        "kids" to "child_care", "home, garden" to "yard", "supermarkets" to "local_grocery_store",
        "electronics, accessories" to "devices", "gifts, joy" to "redeem", "stationery, tools" to "design_services",
        "online" to "shopping_cart_checkout", "pharmacy" to "local_pharmacy", "pets, animals" to "pets",
        "rent" to "key", "mortgage" to "real_estate_agent", "energy, utilities" to "bolt", "services" to "home_repair_service",
        "maintenance, repairs" to "build", "property insurance" to "shield",
        "public transport" to "directions_bus", "taxi" to "local_taxi", "long distance" to "flight",
        "shipping" to "local_shipping", "business trips" to "work",
        "fuel" to "local_gas_station", "parking" to "local_parking", "vehicle maintenance" to "car_repair",
        "rentals" to "car_rental", "vehicle insurance" to "shield", "leasing" to "car_rental",
        "health care, doctor" to "medical_services", "wellness, beauty" to "self_improvement",
        "active sport, fitness" to "fitness_center", "culture, sport events" to "stadium", "life events" to "cake",
        "hobbies" to "palette", "education, development" to "school", "books, audio, subscriptions" to "menu_book",
        "tv, streaming" to "live_tv", "holiday, trips, hotels" to "luggage", "charity" to "volunteer_activism",
        "movies" to "movie", "alcohol, tobacco" to "smoking_rooms", "lottery, gambling" to "casino",
        "phone, cell phone" to "smartphone", "internet" to "wifi", "online subscriptions" to "subscriptions",
        "postal services" to "local_post_office", "software, apps, games" to "apps",
        "taxes" to "receipt_long", "insurances" to "shield", "loan, interests" to "percent", "fines" to "gavel",
        "advisory" to "support_agent", "charges, fees" to "request_quote", "child support" to "family_restroom",
        "realty" to "apartment", "vehicles, chattels" to "directions_car", "financial investments" to "show_chart",
        "savings" to "savings", "collections" to "collections_bookmark",
        "pocket money" to "account_balance_wallet", "tani support income" to "family_restroom",
    )

    const val DEFAULT_ICON = "category"

    fun iconFor(categoryName: String, group: Group): String =
        if (categoryName.equals(group.name, ignoreCase = true)) group.icon
        else icons[categoryName.trim().lowercase()] ?: DEFAULT_ICON
}
