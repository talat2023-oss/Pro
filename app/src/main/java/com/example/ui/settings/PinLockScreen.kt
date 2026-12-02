package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.security.BiometricAuthManager
import com.example.ui.theme.GreenEmerald
import com.example.ui.theme.LocalThemeHeroGradient
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.RedCrimson
import kotlinx.coroutines.delay

@Composable
fun PinLockScreen(
    correctPin: String,
    isBiometricEnabled: Boolean,
    lockoutUntilMs: Long = 0L,
    onLockoutUntilChanged: (Long) -> Unit = {},
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val heroGradient = LocalThemeHeroGradient.current
    var enteredPin by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var remainingSeconds by remember(lockoutUntilMs) {
        mutableLongStateOf(((lockoutUntilMs - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L)
    }

    LaunchedEffect(lockoutUntilMs) {
        while (lockoutUntilMs > System.currentTimeMillis()) {
            remainingSeconds = ((lockoutUntilMs - System.currentTimeMillis()) + 999L) / 1000L
            delay(500L)
        }
        remainingSeconds = 0L
    }

    val isLockedOut = remainingSeconds > 0L

    fun triggerBiometric() {
        try {
            val activity = context as? FragmentActivity ?: return
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
            if (BiometricAuthManager.isBiometricAvailable(context)) {
                BiometricAuthManager.promptBiometric(
                    activity = activity,
                    onSuccess = {
                        failedAttempts = 0
                        onLockoutUntilChanged(0L)
                        onUnlocked()
                    },
                    onError = { err -> errorMessage = err }
                )
            }
        } catch (_: Throwable) {
        }
    }

    LaunchedEffect(Unit) {
        if (isBiometricEnabled) {
            delay(250)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                triggerBiometric()
            }
        }
    }

    fun onKeyPressed(digit: String) {
        if (isLockedOut) return
        if (enteredPin.length < 4) {
            val newPin = enteredPin + digit
            enteredPin = newPin
            errorMessage = null

            if (newPin.length == 4) {
                if (newPin == correctPin) {
                    failedAttempts = 0
                    onLockoutUntilChanged(0L)
                    onUnlocked()
                } else {
                    failedAttempts += 1
                    enteredPin = ""
                    if (failedAttempts >= 5) {
                        val until = System.currentTimeMillis() + 30_000L
                        onLockoutUntilChanged(until)
                        failedAttempts = 0
                        errorMessage = "تم تجاوز المحاولات الخاطئة — انتظر 30 ثانية أو استخدم البصمة"
                    } else {
                        val left = 5 - failedAttempts
                        errorMessage = "رمز PIN غير صحيح (متبقي $left محاولات)"
                    }
                }
            }
        }
    }

    fun onDeletePressed() {
        if (isLockedOut) return
        if (enteredPin.isNotEmpty()) {
            enteredPin = enteredPin.dropLast(1)
            errorMessage = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(heroGradient))
            .systemBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Top Lock Header
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(if (isBiometricEnabled) GreenEmerald.copy(alpha = 0.2f) else PurpleAccent.copy(alpha = 0.2f))
                    .border(
                        1.5.dp,
                        if (isBiometricEnabled) GreenEmerald.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.25f),
                        CircleShape
                    )
                    .clickable {
                        if (isBiometricEnabled) triggerBiometric()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isBiometricEnabled) Icons.Default.Fingerprint else Icons.Default.Lock,
                    contentDescription = "تسجيل الدخول بالبصمة",
                    tint = if (isBiometricEnabled) GreenEmerald else Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Attendance Pro",
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (isBiometricEnabled) "سجّل الدخول ببصمة الإصبع أو أدخل رمز PIN" else "أدخل رمز PIN لتسجيل الدخول",
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.85f)
            )

            if (isBiometricEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "اضغط على أيقونة البصمة للمسح مجدداً",
                    fontSize = 11.sp,
                    color = GreenEmerald
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // PIN Dots Indicator (4 dots)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (i in 0 until 4) {
                    val isFilled = i < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (isFilled) GreenEmerald else Color.White.copy(alpha = 0.22f))
                            .border(1.5.dp, if (isFilled) GreenEmerald else Color.White.copy(alpha = 0.7f), CircleShape)
                    )
                }
            }

            if (isLockedOut) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "محظور مؤقتاً للأمان: متبقي $remainingSeconds ثانية",
                    color = RedCrimson,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            } else if (errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = errorMessage!!,
                    color = RedCrimson,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Numeric Keypad
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val keyRows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )

            keyRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(0.85f),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { digit ->
                        KeypadButton(text = digit, onClick = { onKeyPressed(digit) })
                    }
                }
            }

            // Bottom row: Biometric / 0 / Backspace
            Row(
                modifier = Modifier.fillMaxWidth(0.85f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isBiometricEnabled) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { triggerBiometric() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = "بصمة الإصبع",
                            tint = GreenEmerald,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(68.dp))
                }

                KeypadButton(text = "0", onClick = { onKeyPressed("0") })

                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable { onDeletePressed() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "حذف",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun KeypadButton(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
            .clickable(onClick = onClick)
            .testTag("keypad_$text"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
