package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "splash_alpha"
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.88f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "splash_scale"
    )

    LaunchedEffect(Unit) {
        visible = true
        delay(1200L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CadCanvasDark),
        contentAlignment = Alignment.Center
    ) {
        // Subtle technical drafting grid background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 56f
            var x = 0f
            while (x < size.width) {
                drawLine(CadBorder.copy(alpha = 0.22f), Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(CadBorder.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .alpha(alpha)
                .scale(scale)
                .padding(32.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.dwg_pro_icon),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = "DWG PRO EDITOR",
                style = MaterialTheme.typography.headlineLarge,
                color = CadTextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = CadCyan
            )
            Spacer(Modifier.height(28.dp))
            LinearProgressIndicator(
                color = CadCyan,
                trackColor = CadSurfaceHigh,
                modifier = Modifier
                    .width(160.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "INITIALIZING DXF/DWG ENGINE",
                style = MaterialTheme.typography.labelSmall,
                color = CadTextTertiary
            )
        }
    }
}
