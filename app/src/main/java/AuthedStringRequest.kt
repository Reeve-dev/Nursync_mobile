package com.example.nursync

import android.content.Context
import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.toolbox.StringRequest

class AuthedStringRequest(
    private val appContext: Context,
    method: Int,
    url: String,
    private val formParams: MutableMap<String, String>,
    ok: (String) -> Unit,
    err: (com.android.volley.VolleyError) -> Unit
) : StringRequest(method, url, ok, err) {

    override fun getHeaders(): MutableMap<String, String> {
        val h = Auth.headers(appContext)
        h["Accept"] = "application/json"
        // Caller may override content-type if needed; form default is fine
        return h
    }

    override fun getParams(): MutableMap<String, String> = formParams

    override fun parseNetworkResponse(response: NetworkResponse):
            com.android.volley.Response<String> {
        response.headers?.get("Set-Cookie")?.let { Auth.saveCookie(appContext, it) }
        return super.parseNetworkResponse(response)
    }
}
