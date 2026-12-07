package com.bixbyruru

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.bixbyruru.ui.BixbyRuRuTheme
import com.bixbyruru.ui.MainScreen
import com.bixbyruru.ui.MainViewModel
import com.bixbyruru.voice.SystemSpeechEngine

class MainActivity : ComponentActivity() {

    private lateinit var engine: SystemSpeechEngine
    private lateinit var viewModel: MainViewModel

    /** Compose-observable permission state; triggers recomposition on change. */
    private var permissionGranted by mutableStateOf(false)

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            permissionGranted = granted
            // Notify the ViewModel so a pending "start listening" can proceed.
            viewModel.onPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        engine = SystemSpeechEngine(applicationContext)
        viewModel = MainViewModel(applicationContext, engine)
        permissionGranted = isPermissionGranted()

        setContent {
            BixbyRuRuTheme {
                MainScreen(
                    viewModel = viewModel,
                    permissionGranted = permissionGranted,
                    onRequestPermission = {
                        if (!isPermissionGranted()) {
                            requestPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                )
            }
        }
    }

    private fun isPermissionGranted(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        // Always release the recognizer — never leak the speech service binding.
        engine.destroy()
        super.onDestroy()
    }
}
