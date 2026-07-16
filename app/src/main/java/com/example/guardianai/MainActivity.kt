package com.example.guardianai

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.guardianai.ui.theme.GuardianAITheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        showOverLockscreen()
        requestPermissions()
        startGuardianService()

        enableEdgeToEdge()
        setContent {
            val isSirenActive by GuardianService.isSirenActive.collectAsState()
            val sensitivity by GuardianService.sensitivity.collectAsState()
            val context = LocalContext.current

            GuardianAITheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    GuardianContent(
                        isBeeping = isSirenActive,
                        sensitivity = sensitivity,
                        onSensitivityChange = { newVal ->
                            GuardianService.updateSensitivity(newVal)
                            val prefs = context.getSharedPreferences("guardian_prefs", Context.MODE_PRIVATE)
                            prefs.edit().putFloat("sensitivity", newVal).apply()
                        },
                        onStop = { GuardianService.stopSiren() },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    private fun showOverLockscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun startGuardianService() {
        val intent = Intent(this, GuardianService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        
        val toRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (toRequest.isNotEmpty()) {
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}.launch(toRequest.toTypedArray())
        }
    }
}

@Composable
fun GuardianContent(
    isBeeping: Boolean,
    sensitivity: Float,
    onSensitivityChange: (Float) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "SirenFlash")
    val backgroundColor by infiniteTransition.animateColor(
        initialValue = Color.Red,
        targetValue = Color.White,
        animationSpec = infiniteRepeatable(
            animation = tween(200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "FlashAnimation"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isBeeping) backgroundColor else Color.Transparent)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isBeeping) "🚨 EMERGENCY DETECTED!" else "🛡️ Guardian Protected",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Text(
            text = if (isBeeping) "High impact or sudden stop detected!" else "Monitoring for accidents & sudden jerks...",
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 32.dp)
        )

        if (isBeeping) {
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                Text("STOP SIREN", color = Color.White, fontWeight = FontWeight.Bold)
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Sensitivity (Threshold: ${"%.1f".format(sensitivity)}G)",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            sensitivity < 1.5f -> "Very Sensitive (Light shaking)"
                            sensitivity < 2.5f -> "Normal (Sudden stops)"
                            else -> "Low Sensitivity (Heavy impact)"
                        },
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                    Slider(
                        value = sensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 1.0f..5.0f,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun GuardianPreview() {
    GuardianAITheme {
        GuardianContent(
            isBeeping = true,
            sensitivity = 2.5f,
            onSensitivityChange = {},
            onStop = {}
        )
    }
}