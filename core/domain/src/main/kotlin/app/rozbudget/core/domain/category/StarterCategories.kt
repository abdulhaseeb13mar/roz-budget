package app.rozbudget.core.domain.category

/** One starter category. A group has no [parentId]; its categories share its colour. */
data class StarterCategory(val id: String, val parentId: String?, val name: String, val iconKey: String, val colorKey: String, val sortOrder: Int)

/**
 * The categories "Start fresh" creates: ten everyday groups and their categories. Ids are fixed,
 * so a backup made from a fresh start always lines up with another fresh start when merged.
 */
object StarterCategories {
    private class GroupBuilder(val id: String, val name: String, val icon: String, val color: String, val order: Int) {
        val children = ArrayList<StarterCategory>()

        fun child(id: String, name: String, icon: String, order: Int) {
            children += StarterCategory(id, this.id, name, icon, color, order)
        }

        fun build(): List<StarterCategory> = listOf(StarterCategory(id, null, name, icon, color, order)) + children
    }

    private fun group(id: String, name: String, icon: String, color: String, order: Int, body: GroupBuilder.() -> Unit) =
        GroupBuilder(id, name, icon, color, order).apply(body).build()

    private val all: List<StarterCategory> = listOf(
        group("0e7a9480-9ee1-5540-b1fa-6a0c4228898d", "Food & Drinks", "restaurant", "cat_orange", 1) {
            child("a3f02015-e1d4-529b-a459-d6285905ffe3", "Restaurants", "restaurant_menu", 0)
            child("92a38cb9-23a0-532c-8135-33a858862f22", "Office lunch", "lunch_dining", 1)
            child("1abf7b81-fb67-5c89-88f2-a19dc2712f86", "Home food", "soup_kitchen", 2)
        },
        group("8c2055d1-02cd-525c-ae3e-35ad524655f8", "Shopping", "shopping_bag", "cat_sky", 2) {
            child("0eaa3096-20ed-5437-aa11-8d66b354056b", "Clothes & shoes", "checkroom", 0)
            child("0146958a-cd8b-5bb1-9100-2ca496e8e597", "Health and beauty", "spa", 2)
            child("3b02f966-6a6c-5a63-a7eb-620e1cca73c6", "Kids", "child_care", 3)
            child("02fbd192-2644-560a-92a5-e3a288797e92", "Home, garden", "yard", 4)
            child("0aed7b07-e1d4-5b6b-b2f0-4223cc851581", "Supermarkets", "grocery", 5)
            child("6b5a843d-e70b-5075-b82e-27eb58c49ecf", "Electronics, accessories", "devices", 6)
            child("6b33f7cb-78d4-5c94-b80e-e3f91668ae75", "Gifts, joy", "redeem", 7)
            child("fdf3ad65-cde3-5e0a-9ce3-621359b140b6", "Online", "shopping_cart_checkout", 9)
            child("e3599887-6f08-5988-9b5e-50e871d2c992", "Pharmacy", "local_pharmacy", 11)
        },
        group("b8716824-6031-5024-b5f3-57a211920c06", "Housing", "home", "cat_amber", 3) {
            child("ab521005-5e91-5f0a-b807-137d0406279a", "Rent", "key", 0)
            child("38a086d4-43c3-5caa-bef9-51bad1b50de6", "Energy, utilities", "bolt", 2)
            child("43513157-f535-59db-b055-5e2de1d5e76e", "Services", "home_repair_service", 3)
            child("fad544cf-5dfc-5ccb-8ca8-b1dc8ec3a80b", "Maintenance, repairs", "build", 4)
        },
        group("dab09fb4-bbf4-5674-bec1-23c2d1da57fb", "Transportation", "commute", "cat_indigo", 4) {
            child("75470b6a-ada1-55cc-84d2-b98a96d75d2d", "Public transport", "directions_bus", 0)
            child("c7697397-98d2-58ec-9347-75deb33d16a9", "Taxi", "local_taxi", 1)
            child("aa4893e2-da14-52ac-95ef-5425c33147fb", "Long distance", "flight", 2)
        },
        group("41ecb83d-03f9-51f0-945e-8038c4787ac2", "Vehicle", "directions_car", "cat_violet", 5) {
            child("c57fa47d-29ca-5c4c-956c-d549912e7919", "Fuel", "local_gas_station", 0)
            child("487afd46-3045-57af-a541-4a00191addaa", "Parking", "local_parking", 1)
            child("353c6407-0444-5d23-b952-639e0cda300e", "Vehicle maintenance", "car_repair", 2)
            child("25429665-ce03-55f7-b6fe-10b02a71b132", "Vehicle insurance", "shield", 10)
        },
        group("2ad862a1-e617-5f01-aacc-f3838d9f2d0c", "Life & Entertainment", "celebration", "cat_green", 6) {
            child("ff4ec4c1-bad9-56ee-9f3d-24ef74cd1f27", "Health care, doctor", "medical_services", 0)
            child("fb707a53-874c-5805-8994-06eafa8bee70", "Active sport, fitness", "fitness_center", 2)
            child("49933405-28e0-540c-82c6-b7ddf274896b", "Life events", "cake", 4)
            child("dd84496b-900c-53d7-99bb-4d3f1db95794", "Education, development", "school", 6)
            child("6fd84614-1c9a-59f4-b38e-a11838d56dd3", "TV, Streaming", "live_tv", 8)
            child("edb4349e-7850-569e-a83e-97534d8ca17e", "Holiday, trips, hotels", "luggage", 9)
            child("78de7154-00d2-5699-a88d-7471fa2a0b33", "Charity", "volunteer_activism", 10)
            child("c561cf1f-d135-59fe-8ad9-8fe311e51023", "Movies", "movie", 11)
        },
        group("7342cadc-4425-5487-8882-538c540746cc", "Communication, PC", "computer", "cat_cyan", 7) {
            child("79ea3d20-832f-5ea1-9fbd-b6d43853294f", "Phone, cell phone", "smartphone", 1)
            child("eb1fa8b9-8467-53c1-bc7b-f4286985e175", "Internet", "wifi", 2)
            child("3d24e4e9-38cf-563b-91e6-979bee532dba", "Online subscriptions", "subscriptions", 3)
        },
        group("383a633c-b2bb-5e1c-b944-ba5ca7c021a8", "Financial expenses", "account_balance", "cat_red", 8) {
            child("4269a91d-cb65-5b4f-9ffe-92afc4c1855e", "Taxes", "receipt_long", 0)
            child("89a0f4df-b2af-5302-8a84-e6ba9dfedaac", "Charges, Fees", "request_quote", 5)
        },
        group("d648459b-bbde-56b5-ab91-a8914f4d7cf0", "Investments", "trending_up", "cat_lime", 9) {
            child("e1c35fe8-192e-5534-88d1-6fbe66b97c54", "Savings", "savings", 3)
        },
    ).flatten()

    fun all(): List<StarterCategory> = all
}
