package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kos.zss.stats.api.GameApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(onBack: () -> Unit, onRegistered: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var password2 by remember { mutableStateOf("") }
    var remain by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(remain) { while (remain > 0) { delay(1000); remain-- } }

    fun sendCode() {
        if (remain > 0 || sending || email.isBlank()) return
        sending = true; message = ""
        scope.launch {
            try {
                val wait = GameApi.registerSendCode(email.trim())
                remain = wait
                message = "验证码已发送，请查收邮箱（${wait} 秒内不要重复发送）"
                success = true
            } catch (e: Exception) { message = e.message ?: "发送失败"; success = false }
            sending = false
        }
    }
    fun submit() {
        message = ""
        when {
            listOf(name, email, code, password, password2).any { it.isBlank() } -> { message = "请填完整游戏账号、邮箱、验证码和两次密码"; success = false; return }
            !name.matches(Regex("[A-Za-z0-9_]{4,16}")) -> { message = "游戏账号需 4-16 位字母、数字或下划线"; success = false; return }
            !code.matches(Regex("\\d{6}")) -> { message = "验证码为 6 位数字"; success = false; return }
            password != password2 -> { message = "两次输入的密码不一致"; success = false; return }
            password.length !in 6..20 -> { message = "密码长度需为 6-20 位"; success = false; return }
        }
        submitting = true
        scope.launch {
            try {
                val n = GameApi.register(name.trim(), email.trim(), code.trim(), password)
                message = "注册成功，账号：$n，请返回登录"
                success = true
                AppBus.registeredName = n
                AppBus.prefillAccount = n
                delay(900)
                onRegistered(n)
                onBack()
            } catch (e: Exception) { message = e.message ?: "注册失败"; success = false }
            submitting = false
        }
    }

    Scaffold(topBar = { IosTopBar("注册", onBack = onBack) }) { pad ->
        Column(Modifier.fillMaxSize().background(if (isDark()) IOS.BgDark else IOS.Bg).padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(16.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    SfIcon(SfIcons.Email, null, tint = Z.Blue, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp)); Text("QQ 邮箱注册", fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(8.dp))
                Text("一个 QQ 邮箱最多注册 2 个账号；注册成功后用游戏账号密码在游戏内登录。邀请码不用在注册时填写 —— 登录后到「邀请好友」页绑定邀请人即可。",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 20.sp)
            }
            OutlinedTextField(name, { name = it }, label = { Text("游戏账号（4-16 位字母或数字）") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            OutlinedTextField(email, { email = it }, label = { Text("QQ 邮箱，例如 12345678@qq.com") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedTextField(code, { code = it }, label = { Text("6 位邮箱验证码") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp))
                Spacer(Modifier.width(8.dp))
                Button(onClick = { sendCode() }, enabled = remain == 0 && !sending && email.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Z.Blue), shape = RoundedCornerShape(8.dp)) {
                    Text(if (sending) "发送中…" else if (remain > 0) "重新发送($remain)" else "发送验证码", fontSize = 12.sp)
                }
            }
            OutlinedTextField(password, { password = it }, label = { Text("设置登录密码（6-20 位）") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            OutlinedTextField(password2, { password2 = it }, label = { Text("确认密码") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
            Button(onClick = { submit() }, enabled = !submitting, modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Z.Blue), shape = RoundedCornerShape(10.dp)) {
                if (submitting) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp)) else Text("注册", fontSize = 15.sp)
            }
            if (message.isNotBlank()) Text(message, fontSize = 13.sp, color = if (success) Z.Green else Z.Red)
            Spacer(Modifier.height(20.dp))
        }
    }
}
