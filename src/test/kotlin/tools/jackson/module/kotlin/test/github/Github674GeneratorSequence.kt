package tools.jackson.module.kotlin.test.github

import tools.jackson.databind.ObjectMapper
import tools.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.Test
import kotlin.test.assertEquals

// Adjacent case of https://github.com/FasterXML/jackson-module-kotlin/issues/674
// (see also PR #1297, which fixed it for `kotlin.jvm.internal.ArrayIterator`).
// `generateSequence(...).iterator()` returns a `GeneratorSequence$iterator$1`, which exposes
// public `getNextItem`/`getNextState` accessors, so bean-based lookup takes precedence over
// databind's add-on `Iterator` lookup and the iterator is serialized
// as `{"nextItem":null,"nextState":-2}` instead of an array of the remaining elements.
// A finite generator sequence is used: once serialized as an array, an infinite one would never terminate.
class Github674GeneratorSequence {
    private val mapper: ObjectMapper = jacksonObjectMapper()

    @Test
    fun generatorSequenceIteratorIsSerializedAsArray() {
        assertEquals("[1,2,3]", mapper.writeValueAsString(generateSequence(1) { if (it < 3) it + 1 else null }.iterator()))
    }
}
