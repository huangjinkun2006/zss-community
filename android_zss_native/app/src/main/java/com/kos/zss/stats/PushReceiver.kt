package com.kos.zss.stats

import android.content.Context
import android.util.Log
import cn.jpush.android.service.JPushMessageReceiver
import com.kos.zss.stats.api.SocialApi
import com.kos.zss.stats.store.CurrentUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 极光推送回调：拿到 registrationId 后存本地，已登录则上报服务端（发消息时据此推送）。
 * 通知栏弹出由 SDK 自动完成，这里不干预。
 */
class PushReceiver : JPushMessageReceiver() {
    companion object {
        private const val TAG = "ZSSPush"
        private const val PREF = "zss_push"
        private const val KEY_REGID = "regid"

        fun loadRegId(ctx: Context): String =
            ctx.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_REGID, "") ?: ""

        /** 登录成功后主动重试上报（可能登录前就拿到 regId 了） */
        fun reportIfPossible(ctx: Context) {
            val uid = CurrentUser.uid
            val regId = loadRegId(ctx)
            if (uid.isBlank() || regId.isBlank()) return
            CoroutineScope(Dispatchers.IO).launch {
                try { SocialApi.registerPushToken(uid, regId) } catch (_: Exception) {}
            }
        }
    }

    override fun onRegister(context: Context?, registrationId: String?) {
        super.onRegister(context, registrationId)
        if (registrationId.isNullOrBlank() || context == null) return
        Log.d(TAG, "onRegister regId=$registrationId")
        context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY_REGID, registrationId).apply()
        reportIfPossible(context)
    }
}
