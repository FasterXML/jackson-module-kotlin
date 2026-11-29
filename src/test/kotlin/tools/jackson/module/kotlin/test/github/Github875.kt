package tools.jackson.module.kotlin.test.github

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tools.jackson.databind.DeserializationContext
import tools.jackson.databind.deser.DeserializationProblemHandler
import tools.jackson.module.kotlin.KotlinInvalidNullException
import tools.jackson.module.kotlin.jsonMapper
import tools.jackson.module.kotlin.kotlinModule
import tools.jackson.module.kotlin.readValue
import kotlin.test.assertEquals

private data class Dto(val foo: String)

// Recovers an illegal `null` for a creator parameter by providing the whole instance.
private class DtoNullRecoveryHandler : DeserializationProblemHandler() {
    override fun handleInstantiationProblem(
        ctxt: DeserializationContext,
        instClass: Class<*>,
        argument: Any?,
        t: Throwable
    ): Any = if (instClass == Dto::class.java && argument == null) {
        Dto("recovered")
    } else {
        NOT_HANDLED
    }
}

// A handler that recovers nothing; all methods keep the `NOT_HANDLED` default.
private class NoRecoveryHandler : DeserializationProblemHandler()

// A handler that wrongly answers with `null` instead of an instance.
private class NullReturningHandler : DeserializationProblemHandler() {
    override fun handleInstantiationProblem(
        ctxt: DeserializationContext,
        instClass: Class<*>,
        argument: Any?,
        t: Throwable
    ): Any? = null
}

class Github875 {
    // https://github.com/FasterXML/jackson-module-kotlin/issues/875
    @Test
    fun missingRequiredParameterIsRecoverableByProblemHandler() {
        val mapper = jsonMapper {
            addModule(kotlinModule())
            addHandler(DtoNullRecoveryHandler())
        }

        assertEquals(Dto("recovered"), mapper.readValue<Dto>("{}"))
    }

    @Test
    fun explicitNullForRequiredParameterIsRecoverableByProblemHandler() {
        val mapper = jsonMapper {
            addModule(kotlinModule())
            addHandler(DtoNullRecoveryHandler())
        }

        assertEquals(Dto("recovered"), mapper.readValue<Dto>("""{"foo":null}"""))
    }

    @Test
    fun unhandledIllegalNullStillThrowsKotlinInvalidNullException() {
        val mapper = jsonMapper {
            addModule(kotlinModule())
            addHandler(NoRecoveryHandler())
        }

        val ex = assertThrows<KotlinInvalidNullException> { mapper.readValue<Dto>("{}") }

        assertEquals("foo", ex.kotlinPropertyName)
        assertEquals(Dto::class, ex.targetType.kotlin)
    }

    @Test
    fun handlerReturningNullLeadsToFreshKotlinInvalidNullException() {
        val mapper = jsonMapper {
            addModule(kotlinModule())
            addHandler(NullReturningHandler())
        }

        val ex = assertThrows<KotlinInvalidNullException> { mapper.readValue<Dto>("{}") }

        assertEquals("foo", ex.kotlinPropertyName)
        assertEquals(Dto::class, ex.targetType.kotlin)
    }
}
