package com.gpsswitch.locationchanger.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinatesTest {
    @Test fun emptyBoxesShowNoError() {
        assertEquals(CoordinateInput.Empty, parseCoordinates("", " "))
    }

    @Test fun madinahIsValid() {
        assertEquals(CoordinateInput.Valid(Coordinates(24.4672, 39.6111)), parseCoordinates("24.4672", "39.6111"))
    }

    @Test fun arabicDigitsAndCommaAreAccepted() {
        assertEquals(CoordinateInput.Valid(Coordinates(24.5, 39.25)), parseCoordinates("٢٤٫٥", "39,25"))
    }

    @Test fun outOfRangeIsRejected() {
        val result = parseCoordinates("91", "-181")
        assertTrue(result is CoordinateInput.Invalid)
        result as CoordinateInput.Invalid
        assertTrue(result.latitudeWrong && result.longitudeWrong)
    }

    @Test fun textIsRejected() {
        assertEquals(CoordinateInput.Invalid(latitudeWrong = true, longitudeWrong = false), parseCoordinates("abc", "10"))
    }
}
