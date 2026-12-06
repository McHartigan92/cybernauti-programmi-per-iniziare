package com.kimera.craft.core.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaBase64PdfSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRequestDocumentBlock
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Base64

typealias ClaudeRequest = AiRequest
typealias ClaudeException = AiException

object Claude {
    /** Il modello più adatto per lavori su documenti e codice. */
    const val MODEL = "claude-opus-5-5"

    /** Oltre questa dimensione il PDF non viene allegato (limite richiesta: 32 MB, il base64 occupa ~1/3 in più). */
    const val MAX_PDF_BYTES = 22L * 1024 * 1024

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun client(apiKey: String, baseUrl: String? = null): AnthropicClient =
        AnthropicOkHttpClient.builder()
            // le chiavi API vanno nell'intestazione x-api-key (l'SDK altrimenti usa "Authorization: Bearer")
            .putHeader("x-api-key", apiKey)
            .apiKey(apiKey)
            .apply { if (baseUrl != null) baseUrl(baseUrl) }
            .build()

    fun buildParams(req: ClaudeRequest): MessageCreateParams {
        val blocks = buildList {
            req.pdf?.let { bytes ->
                add(
                    BetaContentBlockParam.ofDocument(
                        BetaRequestDocumentBlock.builder()
                            .source(BetaBase64PdfSource.builder().data(Base64.getEncoder().encodeToString(bytes)).build())
                            .apply { req.pdfTitle?.let { title(it) } }
                            .build(),
                    ),
                )
            }
            add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(req.prompt).build()))
        }
        return MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(32000L)
            .system(req.system)
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
            // se il modello rifiuta per un falso allarme di sicurezza, il server riprova con un modello alternativo
            .addBeta("server-side-fallback-2026-07-01")
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
            .addUserMessageOfContentBlockParams(blocks)
            .build()
    }

    /** Verifica la chiave con una chiamata gratuita (informazioni sul modello). Restituisce il nome del modello. */
    suspend fun check(apiKey: String, baseUrl: String? = null): String = withContext(Dispatchers.IO) {
        val client = client(apiKey, baseUrl)
        try {
            client.models().retrieve(MODEL).displayName()
        } catch (e: UnauthorizedException) {
            throw ClaudeException("Chiave API non valida.")
        } catch (e: PermissionDeniedException) {
            throw ClaudeException("La chiave non ha accesso a $MODEL.")
        } catch (e: AnthropicServiceException) {
            throw ClaudeException("Errore del servizio Claude (${e.statusCode()}).")
        } finally {
            client.close()
        }
    }

    /**
     * Invia la richiesta e passa il testo a [onText] man mano che arriva.
     * Restituisce il testo completo.
     */
    suspend fun stream(client: AnthropicClient, req: ClaudeRequest, onText: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            val out = StringBuilder()
            var stop: BetaStopReason? = null
            try {
                client.beta().messages().createStreaming(buildParams(req)).use { response ->
                    val it = response.stream().iterator()
                    while (it.hasNext()) {
                        currentCoroutineContext().ensureActive()
                        val event = it.next()
                        event.contentBlockDelta().flatMap { d -> d.delta().text() }.ifPresent { t ->
                            out.append(t.text())
                            onText(out.toString())
                        }
                        event.messageDelta().flatMap { d -> d.delta().stopReason() }.ifPresent { stop = it }
                    }
                }
            } catch (e: UnauthorizedException) {
                throw ClaudeException("Chiave API non valida. Controllala nelle impostazioni.")
            } catch (e: PermissionDeniedException) {
                throw ClaudeException("La chiave API non ha accesso a questo modello.")
            } catch (e: RateLimitException) {
                throw ClaudeException("Troppe richieste o credito esaurito: riprova tra poco.")
            } catch (e: AnthropicServiceException) {
                throw ClaudeException("Errore del servizio Claude (${e.statusCode()}). Riprova.")
            }
            when (stop) {
                BetaStopReason.REFUSAL -> throw ClaudeException("Claude ha rifiutato questa richiesta.")
                BetaStopReason.MAX_TOKENS -> out.append("\n\n[Risposta interrotta: troppo lunga]")
                else -> Unit
            }
            out.toString()
        }
}
