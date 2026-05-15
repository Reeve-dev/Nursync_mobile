package com.example.nursync

import android.content.Context
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.Volley

//LOGIN CONNECTION UTILITY

class RequestQueueSingleton private constructor(context: Context) {
    companion object {
        @Volatile private var INSTANCE: RequestQueueSingleton? = null
        fun getInstance(context: Context) =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: RequestQueueSingleton(context.applicationContext).also { INSTANCE = it }
            }
    }
    val requestQueue: RequestQueue by lazy { Volley.newRequestQueue(context) }
    fun <T> addToRequestQueue(req: Request<T>) = requestQueue.add(req)
}
