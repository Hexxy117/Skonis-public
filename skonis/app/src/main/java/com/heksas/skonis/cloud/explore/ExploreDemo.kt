package com.heksas.skonis.cloud

/** Demo data stays out of the diary and server. */
internal object ExploreDemo {
    private val ratings = listOf(listOf(9, 8, 9, 10, 8, 9), listOf(8, 9, 8, 8, 9), listOf(8, 7, 9, 8), listOf(7, 8, 7, 8), listOf(7, 6, 8))
    private val names = listOf("Demo: Senamiescio stalas", "Demo: Nemuno virtuve", "Demo: Zalias kiemas", "Demo: Pietu pertrauka", "Demo: Kavos kampas")
    private val baseline = ratings.flatten().average()
    val restaurants = ratings.mapIndexed { index, scores ->
        PublicRestaurant("demo:kaunas:$index", names[index], "Kaunas",
            (scores.sum() + 5 * baseline) / (scores.size + 5), scores.average(), scores.size.toLong())
    }.sortedByDescending { it.score }
    fun reviews(id: String? = null): List<CityReview> = restaurants.filter { id == null || it.id == id }.flatMap { restaurant ->
        val index = restaurant.id.substringAfterLast(':').toInt()
        ratings[index].mapIndexed { person, score ->
            val time = 1795550400000L - (person * 86400000L) - index * 3600000L
            CityReview(restaurant.name, score,
                listOf("Friendly service and a relaxed lunch.", "Good food, with a little wait at lunchtime.", "A pleasant visit. I would come back.")[person % 3],
                time, restaurant.id, time,
                dishes = listOf(PublicDish(listOf("Soup of the day", "Grilled vegetables", "Lunch special")[person % 3], score,
                    "Fictional sample meal.", 650L + person * 125L, null, "")))
        }
    }.sortedByDescending { it.publishedAt }
}
