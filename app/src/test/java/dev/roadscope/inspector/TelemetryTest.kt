package dev.roadscope.inspector

import dev.roadscope.inspector.data.COORDINATE_DECIMALS
import dev.roadscope.inspector.data.CSV_HEADER
import dev.roadscope.inspector.data.Reading
import dev.roadscope.inspector.data.RecordingClock
import dev.roadscope.inspector.data.TelemetryEvent
import dev.roadscope.inspector.data.accuracyLabel
import dev.roadscope.inspector.data.csvRow
import dev.roadscope.inspector.data.eventJson
import dev.roadscope.inspector.data.investigatedItems
import dev.roadscope.inspector.data.isLive
import dev.roadscope.inspector.data.phoneReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TelemetryTest {
    private fun gps(key: String, value: Double, decimals: Int = 2) =
        phoneReading(key, key, "Location", value, "°", 1_000, null, "Phone GPS", decimals)

    @Test fun coordinatesKeepEnoughPrecision() {
        val latitude = gps("location_latitude", 52.5200081, COORDINATE_DECIMALS)
        assertEquals("52.520008", latitude.value)
        assertEquals(52.5200081, latitude.numericValue!!, 0.0)
    }

    @Test fun valuesUseADotInEveryLocale() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("9.81", phoneReading("accel_z", "Z", "Motion", 9.81f, "m/s²", 0, 3).value)
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun oldReadingsAreNotLive() {
        val reading = gps("location_speed", 13.9)
        assertTrue(reading.isLive(nowMs = 10_999))
        assertFalse(reading.isLive(nowMs = 11_000))
    }

    @Test fun jsonNamesThePhoneAsTheSource() {
        assertEquals(
            """{"timestamp":1000,"source":"Phone GPS","channel":null,"message_type":"ANDROID_LOCATION_FIX","field":"location_speed",""" +
                """"label":"location_speed","value":"13.90","value_number":13.9,"unit":"°","category":"Location","raw_payload_hex":null}""",
            eventJson(gps("location_speed", 13.9)),
        )
        assertTrue(eventJson(phoneReading("gyro_x", "X", "Motion", 1f, "rad/s", 0, 3)).contains("\"message_type\":\"ANDROID_SENSOR_EVENT\""))
    }

    @Test fun jsonStaysValidForOddValues() {
        val nan = eventJson(phoneReading("ambient_light", "Light", "Environment", Float.NaN, "lux", 0, 0))
        assertFalse(nan.contains("value_number"))
        val quoted = eventJson(Reading("k", "a \"b\"\\\n", "c", "v", null, "", "s", 0))
        assertTrue(quoted.contains("\"label\":\"a \\\"b\\\"\\\\\\u000a\""))
    }

    @Test fun csvRowMatchesHeaderAndEscapesQuotes() {
        val row = csvRow(TelemetryEvent(1, "s", "accel_x", "Acceleration X", "Motion", "1.00", 1.0, "m/s²", "Phone sensors", 5, 3f, "{\"a\":1}"))
        assertEquals("\"5\",\"Phone sensors\",\"Motion\",\"accel_x\",\"1.00\",\"m/s²\",\"3.0\",\"{\"\"a\"\":1}\"", row)
        assertEquals(CSV_HEADER.split(',').size, row.split("\",\"").size)
    }

    @Test fun recordingClockSkipsTimeInTheBackground() {
        val clock = RecordingClock()
        clock.start(1_000)
        assertEquals(4_000, clock.elapsedMs(5_000))
        clock.pause(5_000)
        assertEquals(4_000, clock.elapsedMs(60_000))
        clock.resume(60_000)
        assertEquals(6_000, clock.elapsedMs(62_000))
        clock.reset()
        assertEquals(0, clock.elapsedMs(99_000))
    }

    @Test fun accuracyCodesReadAsWords() {
        assertEquals("High", accuracyLabel(3f))
        assertEquals("Unreliable", accuracyLabel(0f))
        assertEquals("Not provided", accuracyLabel(null))
    }

    /** The matrix must never start out claiming that vehicle data is live. */
    @Test fun vehicleItemsAreNeverPresentedAsAvailable() {
        val vehicle = investigatedItems.filter { it.category in setOf("Vehicle", "Vehicle systems", "EV", "Android Auto") }
        assertTrue(vehicle.isNotEmpty())
        assertTrue(vehicle.all { it.status in setOf("Requires advanced access", "Unsupported", "Unknown") })
    }
}
