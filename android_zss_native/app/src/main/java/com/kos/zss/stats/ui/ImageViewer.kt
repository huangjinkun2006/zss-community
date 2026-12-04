package com.kos.zss.stats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage

/**
 * 全屏图片预览：黑色背景 + 图片 Fit 自适应铺满。
 * - 未放大(scale<=1)：左右滑动切图（阈值 60f），单击关闭，双击放大到 2.5 倍。
 * - 放大后(scale>1)：拖动平移，单击不关闭，双击还原并归零，双指捏合缩放。
 * 切图时缩放/位移复位。
 */
@Composable
fun ImageViewer(models: List<String>, initial: Int = 0, onDismiss: () -> Unit) {
    var current by remember { mutableIntStateOf(initial) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dragX by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF000000))
                // tap 检测放在前面：优先拿到未被消费的 down/up，保证单击/双击不被缩放手势吞掉
                .pointerInput(Unit) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    detectTapGestures(
                        onPress = { dragX = 0f }, // 每个新手势开始（按下）重置切图累计位移
                        onDoubleTap = { pos ->
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val target = 2.5f
                                val applied = target / scale
                                // 以双击点为锚点放大，保持该点位置不变
                                offset = pos - center - (pos - center - offset) * applied
                                scale = target
                            }
                            dragX = 0f
                        },
                        onTap = { if (scale <= 1f) onDismiss() }
                    )
                }
                // 捏合缩放 + 单指平移；未放大时单指横向滑动用于切图
                .pointerInput(Unit) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, _ ->
                        if (zoom != 1f) {
                            val next = (scale * zoom).coerceIn(1f, 5f)
                            val applied = next / scale
                            // 以捏合中心为锚点缩放，避免手指下的图像点漂移
                            offset = centroid - center - (centroid - center - offset) * applied
                            scale = next
                            if (scale == 1f) offset = Offset.Zero
                            dragX = 0f
                        }
                        if (scale <= 1f) {
                            // 未放大：横向累计位移切图（沿用原 60f 阈值）
                            dragX += pan.x
                            if (dragX > 60f && current > 0) {
                                current--; scale = 1f; offset = Offset.Zero; dragX = 0f
                            } else if (dragX < -60f && current < models.lastIndex) {
                                current++; scale = 1f; offset = Offset.Zero; dragX = 0f
                            }
                        } else {
                            // 放大后：单指拖动平移
                            offset += pan
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = models[current],
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                contentScale = ContentScale.Fit
            )
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${current + 1}/${models.size}", color = Color.White, fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .background(Color.Black.copy(0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
                }
            }
        }
    }
}
