package com.kos.zss.stats

import android.app.Application
import cn.jpush.android.api.JPushInterface
import com.kos.zss.stats.store.CurrentUser
import com.kos.zss.stats.store.LocalProfileStore
import com.kos.zss.stats.store.Settings
import com.kos.zss.stats.store.TokenStore

class ZSSApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        TokenStore.init(this)
        LocalProfileStore.init(this)
        if (TokenStore.isLoggedIn()) {
            CurrentUser.fromToken(TokenStore.load())
            LocalProfileStore.bind(CurrentUser.uid)
        }
        // 极光推送初始化。AppKey 是占位符时 SDK 仅打日志，不影响其它功能。
        try {
            JPushInterface.setDebugMode(false)
            JPushInterface.init(this)
            PushReceiver.reportIfPossible(this)
        } catch (e: Throwable) {
            android.util.Log.w("ZSSApp", "JPush init skipped: ${e.message}")
        }
    }
}
