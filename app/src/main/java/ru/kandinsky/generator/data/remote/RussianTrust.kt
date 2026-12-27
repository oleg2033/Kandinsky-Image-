package ru.kandinsky.generator.data.remote

import android.content.Context
import okhttp3.OkHttpClient
import ru.kandinsky.generator.R
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Доверие к сертификатам Минцифры РФ (Russian Trusted Root CA и Sub CA).
 *
 * Серверы api.giga.chat и ngw.devices.sberbank.ru подписаны ими, а в системном
 * хранилище Android этих корней нет. Поэтому оба сертификата вшиты в приложение
 * (res/raw) и добавляются к системным корням. Так же сделано в приложении vLife.
 */
object RussianTrust {

    @Volatile
    private var cached: X509TrustManager? = null

    fun trustManager(context: Context): X509TrustManager =
        cached ?: synchronized(this) {
            cached ?: build(context.applicationContext).also { cached = it }
        }

    /** Подключает доверие к сертификатам Минцифры к клиенту OkHttp. */
    fun apply(builder: OkHttpClient.Builder, context: Context): OkHttpClient.Builder {
        val trustManager = trustManager(context)
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf<TrustManager>(trustManager), null)
        return builder.sslSocketFactory(sslContext.socketFactory, trustManager)
    }

    private fun build(context: Context): X509TrustManager {
        val delegates = ArrayList<X509TrustManager>()

        // Обычные системные корни.
        val systemFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        systemFactory.init(null as KeyStore?)
        delegates += systemFactory.trustManagers.filterIsInstance<X509TrustManager>()

        // Корневой и выпускающий сертификаты Минцифры из ресурсов приложения.
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        val certificateFactory = CertificateFactory.getInstance("X.509")
        listOf(
            R.raw.russian_trusted_root_ca,
            R.raw.russian_trusted_sub_ca
        ).forEachIndexed { index, resId ->
            context.resources.openRawResource(resId).use { input ->
                val certificate = certificateFactory.generateCertificate(input)
                keyStore.setCertificateEntry("russian_trusted_ca_$index", certificate)
            }
        }
        val russianFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        russianFactory.init(keyStore)
        delegates += russianFactory.trustManagers.filterIsInstance<X509TrustManager>()

        return CompositeTrustManager(delegates)
    }

    private class CompositeTrustManager(
        private val delegates: List<X509TrustManager>
    ) : X509TrustManager {

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            checkChain(chain, authType, client = true)
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            checkChain(chain, authType, client = false)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> =
            delegates.flatMap { it.acceptedIssuers.toList() }.toTypedArray()

        private fun checkChain(chain: Array<out X509Certificate>?, authType: String?, client: Boolean) {
            var lastError: CertificateException? = null
            delegates.forEach { delegate ->
                try {
                    if (client) {
                        delegate.checkClientTrusted(chain, authType)
                    } else {
                        delegate.checkServerTrusted(chain, authType)
                    }
                    return
                } catch (e: CertificateException) {
                    lastError = e
                }
            }
            throw lastError ?: CertificateException("Нет доверенного сертификата")
        }
    }
}
