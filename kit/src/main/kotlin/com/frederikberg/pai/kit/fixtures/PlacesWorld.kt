package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject

/** Alarms, which are remembered, and the weather where the sample guest is. */
internal class PlacesWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time
    private var alarms: List<JsonObject> =
        if (world.empty) {
            emptyList()
        } else {
            listOf(
                alarm(PlacesFixtures.ALARM_MORNING, "Aufstehen, Ottilies Geburtstag!", time.at(1, "06:30"), "android"),
                alarm(uuid(0xaa, 2), "Kuchen aus dem Ofen holen", time.ahead(45), "web"),
                alarm(uuid(0xaa, 3), "Medikamente", time.at(1, "08:00"), "watch"),
            )
        }
    private val ringing: List<JsonObject> =
        if (world.scenario != FixtureScenario.Ringing) {
            emptyList()
        } else {
            listOf(
                obj(
                    "id" to uuid(0xaa, 9),
                    "name" to "Kuchen aus dem Ofen holen",
                    "fire_at" to time.ago(1),
                    "started_at" to time.ago(1),
                    "ends_at" to time.ahead(4),
                ),
            )
        }
    private var next = 10

    private fun alarm(
        id: String,
        name: String,
        fireAt: String,
        source: String,
    ) = obj("id" to id, "name" to name, "fire_at" to fireAt, "created_at" to time.ago(600), "source" to source)

    fun handle(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "alarm")?.let {
            return answer(
                obj(
                    "alarms" to alarms.sortedBy { it.str("fire_at") },
                    "ringing" to ringing,
                    "server_time" to time.now(),
                ),
            )
        }
        call.match("POST", "alarm")?.let {
            val body = call.body()
            val created =
                alarm(
                    uuid(0xaa, next++),
                    body.str("name") ?: "Alarm",
                    body.str("fire_at") ?: time.ahead(60),
                    body.str("source") ?: "android",
                )
            alarms = alarms + created
            return answer(created)
        }
        call.match("POST", "alarm/dismiss")?.let {
            // The Alarm screen stops a ring by itself; the ringing state answers and keeps ringing, so the
            // ringing card and its Stop button stay up.
            return answer(obj())
        }
        call.match("DELETE", "alarm/*")?.let { (id) ->
            alarms = alarms.filterNot { it.str("id") == id }
            return answer(obj())
        }
        call.match("GET", "location")?.let { return answer(location()) }
        call.match("GET", "weather")?.let { return answer(weather()) }
        return null
    }

    private fun location() =
        obj(
            "lat" to 53.25,
            "lon" to 10.41,
            "place" to "Lüneburg",
            "recorded_at" to time.ago(8),
            "accuracy_m" to 40,
            "source" to "android",
        )

    private fun weather(): JsonObject {
        val rain = listOf(10, 15, 30, 60, 70, 55, 40, 25, 15, 10, 5, 5)
        val amounts = listOf(0.0, 0.0, 0.8, 1.5, 1.8, 1.4, 1.0, 0.6, 0.0, 0.0, 0.0, 0.0)
        val temps = listOf(9, 9, 8, 8, 7, 7, 6, 6, 6, 5, 4, 4)
        val symbols =
            listOf(
                "cloudy",
                "cloudy",
                "rain",
                "rain",
                "rain",
                "rain",
                "cloudy",
                "partly",
                "partly",
                "partly",
                "clear",
                "clear",
            )

        fun hour(index: Int) = time.ahead(index * 60L)
        return obj(
            "location" to location(),
            "computed_at" to time.now(),
            "now" to
                obj(
                    "chance" to 10,
                    "verdict" to "unlikely",
                    "raining_now" to false,
                    "starts_at" to null,
                    "ends_at" to null,
                    "nearest_km" to 9.0,
                    "direction" to "W",
                    "trend" to "approaching",
                    "method" to "radar",
                    "reason" to null,
                ),
            "later" to
                obj(
                    "chance" to 70,
                    "verdict" to "rain",
                    "at" to hour(2),
                    "method" to "radar+forecast",
                    "reason" to null,
                    "hours" to
                        rain.indices.map {
                            obj(
                                "start" to hour(it),
                                "chance" to rain[it],
                                "precipitation_mm" to amounts[it],
                                "intensity" to
                                    when {
                                        amounts[it] == 0.0 -> "none"
                                        amounts[it] < 1.1 -> "light"
                                        else -> "moderate"
                                    },
                            )
                        },
                    "heaviest_at" to hour(4),
                    "total_mm" to 7.1,
                ),
            "radar_picture_at" to null,
            "attribution" to "Radar: DWD · Forecast: Open-Meteo",
            "conditions" to
                obj(
                    "reason" to null,
                    "symbol" to "cloudy",
                    "night" to false,
                    "temp_now" to 9,
                    "temp_min" to 4,
                    "temp_max" to 11,
                    "hours" to
                        temps.indices.map {
                            obj(
                                "start" to hour(it),
                                "temp" to temps[it],
                                "symbol" to symbols[it],
                                "night" to (it > 8),
                                "uv" to if (it > 8) 0.0 else 1.0,
                            )
                        },
                    "uv" to obj("now" to 1.0, "peak" to 2.0, "peak_at" to hour(2)),
                    "days" to
                        listOf(
                            Triple("rain", 11, 4),
                            Triple("cloudy", 9, 3),
                            Triple("partly", 8, 1),
                            Triple("clear", 6, -2),
                            Triple("snow", 2, -4),
                        ).mapIndexed { index, (symbol, max, min) ->
                            obj(
                                "date" to time.day(index.toLong()),
                                "symbol" to symbol,
                                "temp_max" to max,
                                "temp_min" to min,
                                "chance" to listOf(70, 20, 5, 0, 60)[index],
                            )
                        },
                ),
        )
    }
}
