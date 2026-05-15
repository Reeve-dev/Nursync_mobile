package com.example.nursync

import android.content.Context
import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import org.json.JSONObject

class AuthedJsonObjectRequest(
    private val appContext: Context,
    method: Int,
    url: String,
    body: JSONObject?,
    ok: (JSONObject) -> Unit,
    err: (com.android.volley.VolleyError) -> Unit
) : JsonObjectRequest(method, url, body, ok, err) {

    override fun getHeaders(): MutableMap<String, String> = Auth.headers(appContext)

    override fun parseNetworkResponse(response: NetworkResponse):
            com.android.volley.Response<JSONObject> {
        response.headers?.get("Set-Cookie")?.let { Auth.saveCookie(appContext, it) }
        return super.parseNetworkResponse(response)
    }
}
