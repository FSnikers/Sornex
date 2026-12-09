package dev.phoneagent.net

import dev.phoneagent.BuildConfig
import okhttp3.OkHttpClient
import java.io.IOException

/** Keep provider and MCP requests on TLS in the Google Play release, including redirects. */
internal fun OkHttpClient.Builder.enforceHttpsForPlay(): OkHttpClient.Builder = apply {
    if (!BuildConfig.DEBUG) {
        addNetworkInterceptor { chain ->
            if (!chain.request().url.isHttps) {
                throw IOException("This build requires HTTPS for AI and MCP connections.")
            }
            chain.proceed(chain.request())
        }
    }
}
