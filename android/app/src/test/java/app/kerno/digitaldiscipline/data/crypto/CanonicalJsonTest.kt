package app.kerno.digitaldiscipline.data.crypto

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Expected strings were produced by Python's
 * json.dumps(value, sort_keys=True, separators=(",", ":")), which is what the
 * Django server signs and verifies against.
 */
class CanonicalJsonTest {

    @Test
    fun sortsObjectKeysAtEveryLevelAndKeepsArrayOrder() {
        val value = mapOf(
            "b" to 1,
            "a" to mapOf("z" to listOf(3, mapOf("y" to null, "x" to true)), "m" to "plain"),
            "c" to 1.5
        )
        assertEquals(
            """{"a":{"m":"plain","z":[3,{"x":true,"y":null}]},"b":1,"c":1.5}""",
            CanonicalJson.encode(value)
        )
    }

    @Test
    fun escapesNonAsciiAsSurrogatePairsLikePython() {
        val value = mapOf("m" to "é😀عربي")
        assertEquals(
            "{\"m\":\"\\u00e9\\ud83d\\ude00\\u0639\\u0631\\u0628\\u064a\"}",
            CanonicalJson.encode(value)
        )
    }

    @Test
    fun hasNoWhitespaceBetweenTokens() {
        assertEquals("""{"k":[1,2]}""", CanonicalJson.encode(mapOf("k" to listOf(1, 2))))
    }
}
