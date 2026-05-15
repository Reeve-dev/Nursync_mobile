// app/src/main/java/com/example/nursync/MyApp.kt
package com.example.nursync

import android.app.Application
import android.content.pm.ApplicationInfo
import com.facebook.react.ReactApplication
import com.facebook.react.ReactNativeHost
import com.facebook.react.ReactPackage
import com.facebook.react.shell.MainReactPackage

class MyApp : Application(), ReactApplication {

    override val reactNativeHost: ReactNativeHost by lazy {
        object : ReactNativeHost(this) {

            // Use Android's debuggable flag to enable RN dev support
            override fun getUseDeveloperSupport(): Boolean =
                (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

            override fun getPackages(): List<ReactPackage> = listOf(
                MainReactPackage()
            )

            // Metro entry (when you run: react-native start --projectRoot ./mobile-rn)
            override fun getJSMainModuleName(): String = "index"
        }
    }
}
