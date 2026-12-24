package com.costafotiadis.deckard.net

import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * The 401s, and Google's 400, are what they really answer to a made-up key. The rest is put together from their
 * documentation, since an account cannot be emptied for a test.
 */
class ServiceFailureTest {

    @Test
    fun `a key that is refused, by either`() {
        assertEquals(ServiceFailure.KeyRefused, claude(401, type = "authentication_error", message = "invalid x-api-key"))
        assertEquals(ServiceFailure.KeyRefused, pangram(401, """"Invalid API key""""))
    }

    @Test
    fun `an empty account, by either`() {
        assertEquals(ServiceFailure.OutOfCredit, claude(402, type = "billing_error", message = "Payment is due."))
        assertEquals(ServiceFailure.OutOfCredit, pangram(402, """"Insufficient credits""""))
    }

    @Test
    fun `passes on what the provider says when the status does not settle it`() {
        val words = "Your credit balance is too low to access the Anthropic API."
        assertEquals(ServiceFailure.TurnedDown(words), claude(400, type = "invalid_request_error", message = words))
        assertEquals(ServiceFailure.TurnedDown("Not yours"), claude(403, type = "permission_error", message = " Not yours\n"))
        assertEquals(ServiceFailure.TurnedDown("Model not enabled"), pangram(403, """"Model not enabled""""))
    }

    @Test
    fun `makes do without words, or with ones that are not for reading`() {
        assertEquals(ServiceFailure.TurnedDown(null), pangram(422, """[{"loc":["body","text"],"msg":"too long"}]"""))
        assertEquals(ServiceFailure.TurnedDown(null), pangram(400, "null"))
        assertEquals(ServiceFailure.TurnedDown(null), failure(400, ""))
        assertEquals(ServiceFailure.TurnedDown(null), failure(400, "<html>Bad request</html>"))
        assertEquals(ServiceFailure.TurnedDown(null), failure(400, """["no"]"""))
        assertEquals(ServiceFailure.TurnedDown(null), failure(400, """{"error":"no"}"""))
    }

    @Test
    fun `cuts a long story short`() {
        val words = (claude(400, type = "invalid_request_error", message = "word ".repeat(200)) as ServiceFailure.TurnedDown).words!!

        assertEquals(220, words.length)
        assertEquals("word…", words.takeLast(5))
    }

    @Test
    fun `a model that is gone is not a check that is gone`() {
        assertEquals(ServiceFailure.NoModel, claude(404, type = "not_found_error", message = "model: claude-haiku-5-5"))
        assertEquals(ServiceFailure.NoModel, NoModelException("pangram-4").toServiceFailure())
        assertEquals(ServiceFailure.TurnedDown("Task not found"), pangram(404, """"Task not found""""))
    }

    @Test
    fun `too many requests pass, and a spending cap does not`() {
        assertEquals(ServiceFailure.NoAnswer, claude(429, type = "rate_limit_error", message = "Slow down"))
        assertEquals(ServiceFailure.NoAnswer, pangram(429, """"Rate limit exceeded""""))

        listOf("enforced_spend_limit_reached", "contract_spend_limit_reached").forEach { code ->
            val capped = failure(
                429,
                """{"type":"error","error":{"type":"rate_limit_error","message":"Limit reached.","details":{"error_code":"$code"}}}""",
            )
            assertEquals(ServiceFailure.TurnedDown("Limit reached."), capped)
        }
    }

    @Test
    fun `knows what the others say as well`() {
        assertEquals(
            ServiceFailure.TurnedDown("Please pass a valid API key"),
            failure(400, """[{"error":{"code":400,"message":"Please pass a valid API key","status":"INVALID_ARGUMENT"}}]"""),
        )
        assertEquals(
            ServiceFailure.OutOfCredit,
            failure(429, """{"error":{"message":"No credit","type":"insufficient_quota","param":null,"code":"credit_balance_exhausted"}}"""),
        )
        assertEquals(
            ServiceFailure.NoModel,
            failure(404, """{"error":{"message":"No such model","type":"invalid_request_error","param":null,"code":"model_not_found"}}"""),
        )
        assertEquals(ServiceFailure.KeyRefused, failure(401, """{"error":{"message":"Missing Authentication header","code":401}}"""))
    }

    @Test
    fun `everything that is about the moment is no answer`() {
        listOf(408, 500, 503, 529).forEach { assertEquals(ServiceFailure.NoAnswer, pangram(it, """"Try later"""")) }
        assertEquals(ServiceFailure.NoAnswer, IOException("offline").toServiceFailure())
        assertEquals(ServiceFailure.NoAnswer, SerializationException("not JSON").toServiceFailure())
    }

    @Test
    fun `no key is no key`() {
        assertEquals(ServiceFailure.NoKey, NoApiKeyException().toServiceFailure())
    }

    @Test
    fun `can be asked twice about the same failure`() {
        val refusal = HttpException(Response.error<Unit>(400, """{"detail":"No"}""".toResponseBody()))

        assertEquals(ServiceFailure.TurnedDown("No"), refusal.toServiceFailure())
        assertEquals(ServiceFailure.TurnedDown("No"), refusal.toServiceFailure())
    }

    private fun claude(status: Int, type: String, message: String) = failure(
        status,
        """{"type":"error","error":{"type":"$type","message":"${message.replace("\n", "\\n")}"},"request_id":"req_1"}""",
    )

    private fun pangram(status: Int, detail: String) = failure(status, """{"detail":$detail}""")

    private fun failure(status: Int, body: String): ServiceFailure =
        HttpException(Response.error<Unit>(status, body.toResponseBody())).toServiceFailure()
}
