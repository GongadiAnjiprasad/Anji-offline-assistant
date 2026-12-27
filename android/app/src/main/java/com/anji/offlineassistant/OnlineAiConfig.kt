package com.anji.offlineassistant

import java.net.URI

/** Non-secret settings for the optional OpenAI-compatible online reply provider. */
internal data class OnlineAiConfig(val endpoint: String, val model: String) {
    companion object {
        const val DEFAULT_ENDPOINT = "https://openrouter.ai/api/v1"
        // This is a configuration candidate, not a claim about current provider
        // capacity. The UI and documentation require checking the live quota.
        const val DEFAULT_MODEL = "openrouter/free"

        fun validate(endpointRaw: String, modelRaw: String): OnlineAiConfig {
            require(modelRaw.none { it.code < 32 || it.code in 127..159 }) {
                "Model name cannot contain control characters."
            }
            val endpoint = normalizeEndpoint(endpointRaw)
            val model = modelRaw.trim()
            require(model.length in 1..200) { "Model name must contain between 1 and 200 characters." }
            require(!model.any { it.isWhitespace() }) { "Model name cannot contain whitespace." }

            // The zero-cost OpenRouter route must never silently select a paid
            // model. Custom HTTPS providers are explicit user configuration and
            // their own pricing terms apply; they are not part of a free claim.
            val endpointHost = URI(endpoint).host?.trimEnd('.')
            val isOpenRouter = endpointHost?.equals("openrouter.ai", ignoreCase = true) == true ||
                endpointHost?.endsWith(".openrouter.ai", ignoreCase = true) == true
            if (isOpenRouter) {
                require(model == DEFAULT_MODEL || model.endsWith(":free", ignoreCase = true)) {
                    "For an OpenRouter zero-cost configuration, use a model ending in :free (or the configured default candidate)."
                }
            }
            return OnlineAiConfig(endpoint, model)
        }

        fun normalizeEndpoint(raw: String): String {
            require(raw.none { it.code < 32 || it.code in 127..159 }) {
                "Endpoint cannot contain control characters."
            }
            val value = raw.trim()
            require(value.length in 1..500) { "Endpoint must contain between 1 and 500 characters." }
            val uri = URI(value)
            require(uri.scheme?.equals("https", ignoreCase = true) == true) { "Online AI endpoint must use HTTPS." }
            require(!uri.host.isNullOrBlank()) { "Online AI endpoint must include a valid host." }
            require(uri.userInfo == null) { "Endpoint cannot contain embedded credentials." }
            require(uri.query == null && uri.fragment == null) { "Endpoint cannot contain a query or fragment." }

            var normalized = value.trimEnd('/')
            if (normalized.endsWith("/chat/completions", ignoreCase = true)) {
                normalized = normalized.substring(0, normalized.length - "/chat/completions".length)
            }
            return normalized.trimEnd('/')
        }
    }
}
