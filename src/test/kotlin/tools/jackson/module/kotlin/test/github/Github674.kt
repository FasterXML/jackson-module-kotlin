package tools.jackson.module.kotlin.test.github

import com.fasterxml.jackson.annotation.JsonAutoDetect
import com.fasterxml.jackson.annotation.PropertyAccessor
import org.junit.jupiter.api.Assumptions.assumeTrue
import tools.jackson.databind.JavaType
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.jsonFormatVisitors.JsonArrayFormatVisitor
import tools.jackson.databind.jsonFormatVisitors.JsonFormatVisitorWrapper
import tools.jackson.module.kotlin.jacksonMapperBuilder
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.io.File
import java.lang.reflect.Modifier
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Iterators of kotlin-stdlib that expose public getters (e.g. the one of `Array.iterator()`)
// were serialized as beans (`{"array":["foo"]}`) instead of arrays.
class Github674 {
    data class GetterHolder(val value: Iterator<String>)
    class FieldHolder(@JvmField val value: Iterator<String>)

    open class Base(val name: String)
    class Sub(name: String, val extra: String) : Base(name)
    data class BaseHolder(val value: Iterator<Base>)

    class UserDefinedIterator(val source: List<String>) : Iterator<String> by source.iterator()

    @JsonAutoDetect(getterVisibility = JsonAutoDetect.Visibility.PUBLIC_ONLY)
    abstract class AutoDetectMixIn

    private val mapper: ObjectMapper = jacksonObjectMapper()

    @Test
    fun arrayIteratorIsSerializedAsArray() {
        val result = mapper.writeValueAsString(arrayOf("foo").iterator())

        assertEquals("""["foo"]""", result)
    }

    @Test
    fun sequenceOfIsSerializedAsArray() {
        val result = mapper.writeValueAsString(sequenceOf("foo"))

        assertEquals("""["foo"]""", result)
    }

    @Test
    fun listIteratorIsSerializedAsArray() {
        val result = mapper.writeValueAsString(listOf("foo").iterator())

        assertEquals("""["foo"]""", result)
    }

    @Test
    fun arrayIteratorOfGetterIsSerializedAsArray() {
        val holder = GetterHolder(arrayOf("foo").iterator())

        val result = mapper.writeValueAsString(holder)

        assertEquals("""{"value":["foo"]}""", result)
    }

    @Test
    fun arrayIteratorOfFieldIsSerializedAsArray() {
        val holder = FieldHolder(arrayOf("foo").iterator())

        val result = mapper.writeValueAsString(holder)

        assertEquals("""{"value":["foo"]}""", result)
    }

    @Test
    fun arrayIteratorInListIsSerializedAsArray() {
        val list = listOf(arrayOf("foo").iterator())

        val result = mapper.writeValueAsString(list)

        assertEquals("""[["foo"]]""", result)
    }

    @Test
    fun arrayIteratorInMapIsSerializedAsArray() {
        val map = mapOf("key" to arrayOf("foo").iterator())

        val result = mapper.writeValueAsString(map)

        assertEquals("""{"key":["foo"]}""", result)
    }

    // Elements are serialized by their runtime type, as with an Iterator of java.util
    @Test
    fun elementsAreSerializedByRuntimeType() {
        val arrayIterator = arrayOf<Base>(Sub("foo", "bar")).iterator()
        val listIterator = listOf<Base>(Sub("foo", "bar")).iterator()

        val arrayResult = mapper.writeValueAsString(BaseHolder(arrayIterator))
        val listResult = mapper.writeValueAsString(BaseHolder(listIterator))

        assertEquals("""{"value":[{"name":"foo","extra":"bar"}]}""", arrayResult)
        assertEquals(listResult, arrayResult)
    }

    @Test
    fun progressionIteratorIsSerializedAsArray() {
        val result = mapper.writeValueAsString((1..3).iterator())

        assertEquals("[1,2,3]", result)
    }

    @Test
    fun transformingSequenceIteratorIsSerializedAsArray() {
        val iterator = sequenceOf(1, 2).map { it + 1 }.iterator()

        val result = mapper.writeValueAsString(iterator)

        assertEquals("[2,3]", result)
    }

    @Test
    fun generatorSequenceIteratorIsSerializedAsArray() {
        val iterator = generateSequence(1) { if (it < 2) it + 1 else null }.iterator()

        val result = mapper.writeValueAsString(iterator)

        assertEquals("[1,2]", result)
    }

    @Test
    fun sequenceBuilderIteratorIsSerializedAsArray() {
        val result = mapper.writeValueAsString(iterator { yield(1) })

        assertEquals("[1]", result)
    }

    // As with JDK classes, mapper-wide visibility settings do not turn them into beans
    @Test
    fun mapperWideVisibilityIsNotApplied() {
        val mapper = jacksonMapperBuilder()
            .changeDefaultVisibility {
                it.withVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY)
            }
            .build()

        val arrayResult = mapper.writeValueAsString(arrayOf("foo").iterator())
        val listResult = mapper.writeValueAsString(listOf("foo").iterator())

        assertEquals("""["foo"]""", arrayResult)
        assertEquals(listResult, arrayResult)
    }

    // Only the Iterators of kotlin-stdlib are affected
    @Test
    fun userDefinedIteratorIsStillSerializedAsBean() {
        val result = mapper.writeValueAsString(UserDefinedIterator(listOf("foo")))

        assertEquals("""{"source":["foo"]}""", result)
    }

    @Test
    fun explicitAutoDetectIsRespected() {
        val arrayIteratorClass = arrayOf("foo").iterator().javaClass
        // The getter is an implementation detail of kotlin-stdlib,
        // so there is nothing to check once it is gone
        assumeTrue(arrayIteratorClass.methods.any { it.name == "getArray" })
        val mapper = jacksonMapperBuilder()
            .addMixIn(arrayIteratorClass, AutoDetectMixIn::class.java)
            .build()

        val result = mapper.writeValueAsString(arrayOf("foo").iterator())

        assertEquals("""{"array":["foo"]}""", result)
    }

    // The Iterators of kotlin-stdlib are not listed by name,
    // so make sure for the Kotlin version in use that none of them is left to be handled as a bean.
    @Test
    fun allIteratorsOfStdlibAreHandledAsArrays() {
        val stdlib = Unit::class.java.protectionDomain.codeSource?.location
            ?.let { runCatching { File(it.toURI()) }.getOrNull() }
            ?.takeIf { it.isFile }
        assumeTrue(stdlib != null, "kotlin-stdlib is not loaded from a jar")
        val iterators = ZipFile(stdlib!!).use { zip ->
            zip.entries().asSequence()
                .map { it.name }
                .filter { it.endsWith(".class") && !it.startsWith("META-INF/") }
                .map { it.removeSuffix(".class").replace('/', '.') }
                .mapNotNull { loadWithoutInitialization(it) }
                .filter { it.isConcreteIterator() }
                .toList()
        }
        // To make sure that the classes are actually found
        assertTrue(arrayOf("foo").iterator().javaClass in iterators)

        val notHandledAsArrays = iterators.filterNot { it.isHandledAsArray() }.map { it.name }

        assertEquals(emptyList(), notHandledAsArrays)
    }

    // What cannot be loaded as a class (e.g. module-info) is skipped
    private fun loadWithoutInitialization(name: String): Class<*>? =
        runCatching { Class.forName(name, false, javaClass.classLoader) }.getOrNull()

    private fun Class<*>.isConcreteIterator(): Boolean =
        Iterator::class.java.isAssignableFrom(this) && !Modifier.isAbstract(modifiers)

    private fun Class<*>.isHandledAsArray(): Boolean {
        var result = false
        val visitor = object : JsonFormatVisitorWrapper.Base() {
            override fun expectArrayFormat(type: JavaType?): JsonArrayFormatVisitor? {
                result = true
                return null
            }
        }
        mapper.acceptJsonFormatVisitor(this, visitor)

        return result
    }
}
