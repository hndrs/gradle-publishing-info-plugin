package io.hndrs.gradle.plugin

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import java.io.File
import java.net.InetSocketAddress
import java.security.KeyStore
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** Trust a temporary loopback certificate only in the test projects that copy the generated Gradle properties. */
internal fun File.metadataServer(): HttpsServer {
    val password = "changeit".toCharArray()
    val keyStore = resolve("server.p12")
    val keytool = File(System.getProperty("java.home"), "bin/keytool")
    val process = ProcessBuilder(
        keytool.absolutePath, "-genkeypair", "-alias", "server", "-keyalg", "RSA",
        "-dname", "CN=localhost", "-ext", "SAN=ip:127.0.0.1", "-validity", "1",
        "-keystore", keyStore.absolutePath, "-storetype", "PKCS12", "-storepass", String(password)
    ).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    check(process.waitFor() == 0) { output }

    val keys = KeyStore.getInstance(keyStore, password)
    val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
    managers.init(keys, password)
    val context = SSLContext.getInstance("TLS").apply { init(managers.keyManagers, null, null) }

    val trustStore = resolve("client.p12")
    KeyStore.getInstance("PKCS12").apply {
        load(null, null)
        setCertificateEntry("server", keys.getCertificate("server"))
        trustStore.outputStream().use { store(it, password) }
    }
    resolve("gradle.properties").appendText(
        "org.gradle.jvmargs=\"-Djavax.net.ssl.trustStore=${trustStore.invariantSeparatorsPath}\" " +
            "-Djavax.net.ssl.trustStorePassword=${String(password)}\n"
    )
    return HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        httpsConfigurator = HttpsConfigurator(context)
        createContext("/metadata") { exchange ->
            val headers = exchange.requestHeaders
            val metadata = when {
                headers.getFirst("Authorization") == "Basic dXNlcjpwYXNz" -> """{"name":"Basic"}"""
                headers.getFirst("Authorization") == "Bearer test-token" -> """{"description":"Bearer"}"""
                headers.getFirst("Private-Token") == "other-token" -> """{"organization":{"name":"Private"}}"""
                else -> null
            }
            val bytes = (metadata ?: "confidential response").toByteArray()
            exchange.sendResponseHeaders(if (metadata == null) 401 else 200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }
}
