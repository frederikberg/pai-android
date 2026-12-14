package com.frederikberg.pai.kit.fixtures

/**
 * The Alarm and Weather apps. A fixture answers the same list however often it is read, so arming
 * or deleting an alarm leaves the list as it was.
 */
object PlacesFixtures {
    const val ALARM_MORNING = "00000000-0000-4000-8000-0000000000f1"

    val routes: Map<String, String> =
        mapOf(
            "GET /api/alarm" to
                """
{
  "alarms": [
    {
      "id": "00000000-0000-4000-8000-0000000000f1",
      "name": "Wake up",
      "fire_at": "2026-12-12T06:30:00+00:00",
      "created_at": "2026-12-11T07:00:00+00:00",
      "source": "web"
    },
    {
      "id": "00000000-0000-4000-8000-0000000000f2",
      "name": "Alarm",
      "fire_at": "2026-12-12T12:00:00+00:00",
      "created_at": "2026-12-11T07:05:00+00:00",
      "source": "ios"
    }
  ],
  "ringing": [],
  "server_time": "2026-12-11T08:00:00+00:00"
}
""",
            "POST /api/alarm" to
                """
{
  "id": "00000000-0000-4000-8000-0000000000f1",
  "name": "Wake up",
  "fire_at": "2026-12-12T06:30:00+00:00",
  "created_at": "2026-12-11T07:00:00+00:00",
  "source": "web"
}
""",
            "POST /api/alarm/dismiss" to "{}",
            "GET /api/location" to
                """
{
  "lat": 50.7,
  "lon": 6.1,
  "place": "Example City",
  "recorded_at": "2026-12-11T07:50:00+00:00",
  "accuracy_m": 1500,
  "source": "web"
}
""",
            "GET /api/weather" to
                """
{
  "location": {
    "lat": 50.7,
    "lon": 6.1,
    "place": "Example City",
    "recorded_at": "2026-12-11T07:50:00+00:00",
    "accuracy_m": 1500,
    "source": "web"
  },
  "computed_at": "2026-12-11T08:00:00+00:00",
  "now": {
    "chance": 10,
    "verdict": "unlikely",
    "raining_now": false,
    "starts_at": null,
    "ends_at": null,
    "nearest_km": 9.0,
    "direction": "W",
    "trend": "approaching",
    "method": "radar",
    "reason": null
  },
  "later": {
    "chance": 70,
    "verdict": "rain",
    "at": "2026-12-11T10:00:00+00:00",
    "method": "radar+forecast",
    "reason": null,
    "hours": [
      {
        "start": "2026-12-11T08:00:00+00:00",
        "chance": 10,
        "precipitation_mm": 0.0,
        "intensity": "none"
      },
      {
        "start": "2026-12-11T09:00:00+00:00",
        "chance": 15,
        "precipitation_mm": 0.0,
        "intensity": "none"
      },
      {
        "start": "2026-12-11T10:00:00+00:00",
        "chance": 30,
        "precipitation_mm": 0.8,
        "intensity": "light"
      },
      {
        "start": "2026-12-11T11:00:00+00:00",
        "chance": 60,
        "precipitation_mm": 1.5,
        "intensity": "moderate"
      },
      {
        "start": "2026-12-11T12:00:00+00:00",
        "chance": 70,
        "precipitation_mm": 1.8,
        "intensity": "moderate"
      },
      {
        "start": "2026-12-11T13:00:00+00:00",
        "chance": 55,
        "precipitation_mm": 1.4,
        "intensity": "moderate"
      },
      {
        "start": "2026-12-11T14:00:00+00:00",
        "chance": 40,
        "precipitation_mm": 1.0,
        "intensity": "light"
      },
      {
        "start": "2026-12-11T15:00:00+00:00",
        "chance": 25,
        "precipitation_mm": 0.6,
        "intensity": "light"
      },
      {
        "start": "2026-12-11T16:00:00+00:00",
        "chance": 15,
        "precipitation_mm": 0.0,
        "intensity": "none"
      },
      {
        "start": "2026-12-11T17:00:00+00:00",
        "chance": 10,
        "precipitation_mm": 0.0,
        "intensity": "none"
      },
      {
        "start": "2026-12-11T18:00:00+00:00",
        "chance": 5,
        "precipitation_mm": 0.0,
        "intensity": "none"
      },
      {
        "start": "2026-12-11T19:00:00+00:00",
        "chance": 5,
        "precipitation_mm": 0.0,
        "intensity": "none"
      }
    ],
    "heaviest_at": "2026-12-11T12:00:00+00:00",
    "total_mm": 4.2
  },
  "radar_picture_at": null,
  "attribution": "Radar: DWD \u00b7 Forecast: Open-Meteo",
  "conditions": {
    "reason": null,
    "symbol": "rain",
    "night": false,
    "temp_now": 11,
    "temp_min": 8,
    "temp_max": 11,
    "hours": [
      {
        "start": "2026-12-11T08:00:00+00:00",
        "temp": 11,
        "symbol": "cloudy",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T09:00:00+00:00",
        "temp": 11,
        "symbol": "cloudy",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T10:00:00+00:00",
        "temp": 10,
        "symbol": "rain",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T11:00:00+00:00",
        "temp": 10,
        "symbol": "rain",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T12:00:00+00:00",
        "temp": 9,
        "symbol": "rain",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T13:00:00+00:00",
        "temp": 9,
        "symbol": "rain",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T14:00:00+00:00",
        "temp": 8,
        "symbol": "cloudy",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T15:00:00+00:00",
        "temp": 8,
        "symbol": "partly",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T16:00:00+00:00",
        "temp": 8,
        "symbol": "partly",
        "night": false,
        "uv": 1.0
      },
      {
        "start": "2026-12-11T17:00:00+00:00",
        "temp": 9,
        "symbol": "partly",
        "night": true,
        "uv": 0.0
      },
      {
        "start": "2026-12-11T18:00:00+00:00",
        "temp": 10,
        "symbol": "clear",
        "night": true,
        "uv": 0.0
      },
      {
        "start": "2026-12-11T19:00:00+00:00",
        "temp": 11,
        "symbol": "clear",
        "night": true,
        "uv": 0.0
      }
    ],
    "uv": {
      "now": 1.0,
      "peak": 1.0,
      "peak_at": "2026-12-11T09:00:00+00:00"
    },
    "days": [
      {
        "date": "2026-12-11",
        "symbol": "rain",
        "temp_max": 11,
        "temp_min": 7,
        "chance": 70
      },
      {
        "date": "2026-12-12",
        "symbol": "cloudy",
        "temp_max": 9,
        "temp_min": 5,
        "chance": 20
      },
      {
        "date": "2026-12-13",
        "symbol": "partly",
        "temp_max": 8,
        "temp_min": 3,
        "chance": 5
      },
      {
        "date": "2026-12-14",
        "symbol": "clear",
        "temp_max": 6,
        "temp_min": 0,
        "chance": 0
      }
    ]
  }
}
""",
            "POST /api/location/points" to
                """{"stored":0,"merged":1,"rejected":0,"history":false,"places_version":null}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "DELETE /api/alarm/{id}" to "{}",
        )
}
