package com.farid.simvoicecall

import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * বিদ্যমান সার্ভারের (ai-order-calling-agent) অর্ডার API-র ক্লায়েন্ট।
 * সার্ভারে কোনো পরিবর্তন নয়: শুধু GET /api/orders?status=... আর
 * ম্যানুয়াল POST /api/orders/{id}/confirm (অটো-কনফার্ম কখনো নয়)।
 * এই ফাইলটাই সার্ভার-চুক্তির একমাত্র জায়গা।
 */
object ServerClient {
    const val DEFAULT_BASE = "https://ai-order-calling-agent.onrender.com"

    class HttpError(val code: Int, msg: String) : Exception(msg)

    /** API key শুধু নিজের সার্ভার host-এই যাবে, অন্য URL-এ কখনো নয়। */
    fun validateBase(base: String): String? {
        val url = try { URL(base.trim()) } catch (e: Exception) {
            return "সার্ভার URL ঠিক নেই"
        }
        if (url.protocol != "https") return "সার্ভার URL https হতে হবে"
        if (url.host != "ai-order-calling-agent.onrender.com") {
            return "API key শুধু ai-order-calling-agent.onrender.com-এ পাঠানো যাবে"
        }
        return null
    }

    private fun request(base: String, path: String, method: String, apiKey: String,
                        body: String?): String {
        validateBase(base)?.let { throw HttpError(0, it) }
        val url = URL(base.trimEnd('/') + path)
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 30_000   // Render free ঘুম থেকে উঠতে সময় লাগে
            conn.readTimeout = 60_000
            conn.setRequestProperty("x-api-key", apiKey)
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpError(code, "HTTP $code: ${text.take(200)}")
            return text
        } finally {
            conn.disconnect()
        }
    }

    /** status = pending / no_response */
    fun fetchOrders(base: String, apiKey: String, status: String): List<ServerOrder> {
        val q = URLEncoder.encode(status, "UTF-8")
        return OrdersParser.parse(request(base, "/api/orders?status=$q", "GET", apiKey, null))
    }

    /** শুধু ব্যবহারকারী নিজে বাটনে চাপ দিলে। */
    fun confirmOrder(base: String, apiKey: String, orderId: String) {
        val id = URLEncoder.encode(orderId, "UTF-8")
        request(base, "/api/orders/$id/confirm", "POST", apiKey, "{}")
    }
}
