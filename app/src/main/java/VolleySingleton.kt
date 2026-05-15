package com.example.nursync.drugs

import android.content.Context
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.Volley

class VolleySingleton private constructor(ctx: Context) {
    private val appCtx = ctx.applicationContext
    val requestQueue: RequestQueue by lazy { Volley.newRequestQueue(appCtx) }
    fun <T> addToRequestQueue(req: Request<T>) = requestQueue.add(req)

    companion object {
        @Volatile private var INSTANCE: VolleySingleton? = null
        fun getInstance(ctx: Context): VolleySingleton =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: VolleySingleton(ctx).also { INSTANCE = it }
            }
    }
}
