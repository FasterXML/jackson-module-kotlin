package tools.jackson.module.kotlin.test.github

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.Test
import kotlin.test.assertEquals

// https://github.com/FasterXML/jackson-module-kotlin/issues/674
// `kotlin.jvm.internal.ArrayIterator` (returned by `Array.iterator()` and, transitively,
// by `sequenceOf`) was serialized as a bean (`{"array":["foo"]}`) instead of an array.
class Github674 {
    private val mapper: ObjectMapper = jacksonObjectMapper()

    @Test
    fun arrayIteratorIsSerializedAsArray() {
        assertEquals("""["foo"]""", mapper.writeValueAsString(arrayOf("foo").iterator()))
    }

    @Test
    fun sequenceOfIsSerializedAsArray() {
        assertEquals("""["foo"]""", mapper.writeValueAsString(sequenceOf("foo")))
    }

    @Test
    fun listIteratorIsSerializedAsArray() {
        assertEquals("""["foo"]""", mapper.writeValueAsString(listOf("foo").iterator()))
    }
}
