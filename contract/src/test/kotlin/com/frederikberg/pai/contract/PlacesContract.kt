package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** The Alarm and Weather apps and the location they are answered for. */
object PlacesContract : ContractArea {
    override val file = "places"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "Alarm" to Alarm.serializer(),
            "AlarmCreate" to AlarmCreate.serializer(),
            "AlarmState" to AlarmState.serializer(),
            "LocationPointReport" to LocationPointReport.serializer(),
            "LocationPointsAnswer" to LocationPointsAnswer.serializer(),
            "LocationPointsRequest" to LocationPointsRequest.serializer(),
            "RingingAlarm" to RingingAlarm.serializer(),
            "StoredLocation" to StoredLocation.serializer(),
            "WeatherAnswer" to WeatherAnswer.serializer(),
            "WeatherConditions" to WeatherConditions.serializer(),
            "WeatherConditionsHour" to WeatherConditionsHour.serializer(),
            "WeatherDay" to WeatherDay.serializer(),
            "WeatherHour" to WeatherHour.serializer(),
            "WeatherLater" to WeatherLater.serializer(),
            "WeatherNow" to WeatherNow.serializer(),
            "WeatherUv" to WeatherUv.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "AlarmSource" to AlarmSource.known,
            "LocationPointKind" to LocationPointKind.known,
            "LocationSource" to LocationSource.known,
            "WeatherIntensity" to WeatherIntensity.known,
            "WeatherNow.direction" to WeatherDirection.known,
            "WeatherNow.trend" to WeatherTrend.known,
            "WeatherReason" to WeatherReason.known,
            "WeatherSymbol" to WeatherSymbol.known,
            "WeatherVerdict" to WeatherVerdict.known,
        )
}
