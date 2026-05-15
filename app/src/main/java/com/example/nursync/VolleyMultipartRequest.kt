// VolleyMultipart.kt
package com.example.nursync.net

import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.Response
import com.android.volley.toolbox.HttpHeaderParser
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.*

class VolleyMultipartRequest(
    method: Int,
    url: String,
    private val headers: MutableMap<String, String> = mutableMapOf(),
    private val params: MutableMap<String, String> = mutableMapOf(),
    private val fileParts: MutableMap<String, ByteArray> = mutableMapOf(), // name -> bytes
    private val mimeTypes: MutableMap<String, String> = mutableMapOf(),     // name -> mime
    private val listener: Response.Listener<JSONObject>,
    errorListener: Response.ErrorListener
) : Request<JSONObject>(method, url, errorListener) {

    private val boundary: String = "----Nursync${UUID.randomUUID()}"

    override fun getHeaders(): MutableMap<String, String> = headers

    override fun getBodyContentType(): String =
        "multipart/form-data; boundary=$boundary"

    override fun getBody(): ByteArray {
        val bos = ByteArrayOutputStream()
        fun write(s: String) = bos.write(s.toByteArray())

        // text parts
        for ((name, value) in params) {
            write("--$boundary\r\n")
            write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
            write("$value\r\n")
        }
        // file parts
        for ((name, bytes) in fileParts) {
            val mime = mimeTypes[name] ?: "application/octet-stream"
            val filename = "${name}_${System.currentTimeMillis()}"
            write("--$boundary\r\n")
            write("Content-Disposition: form-data; name=\"$name\"; filename=\"$filename\"\r\n")
            write("Content-Type: $mime\r\n\r\n")
            bos.write(bytes)
            write("\r\n")
        }
        write("--$boundary--\r\n")
        return bos.toByteArray()
    }

    override fun parseNetworkResponse(response: NetworkResponse): Response<JSONObject> {
        val data = String(response.data, Charsets.UTF_8)
        return try {
            Response.success(JSONObject(data), HttpHeaderParser.parseCacheHeaders(response))
        } catch (_: Exception) {
            Response.success(JSONObject().put("raw", data), HttpHeaderParser.parseCacheHeaders(response))
        }
    }

    override fun deliverResponse(response: JSONObject) = listener.onResponse(response)
}
