package org.centrexcursionistalcoi.app.integration

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.centrexcursionistalcoi.app.ResourcesUtils

private fun MockRequestHandleScope.json(body: String): HttpResponseData =
    respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))

/** A FEMECV that accepts any login, and has [current] licenses and no past ones. */
fun femecvApi(
    current: String = ResourcesUtils.bytesFromResource("/femecv/licenses.json").decodeToString(),
    onLogin: (HttpRequestData) -> Unit = {},
) = MockEngine { request ->
    when (request.url.encodedPath) {
        "/api.php/api/v1.0/login/federat/usuari" -> {
            onLogin(request)
            json("""{"access_token":"token"}""")
        }
        "/api.php/api/v1.0/llicencies/meu" -> json(current)
        // How there being none is answered
        else -> respond("", HttpStatusCode.NotFound)
    }
}
