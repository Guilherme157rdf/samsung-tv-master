package com.guilherme.samsungtvmaster

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.guilherme.samsungtvmaster.discovery.LocalNetworkInfo
import com.guilherme.samsungtvmaster.ui.AppRoot
import com.guilherme.samsungtvmaster.ui.theme.TvMasterTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val localNetworkPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestLocalNetworkPermissions()
        setContent {
            TvMasterTheme {
                AppRoot()
            }
        }
    }

    private fun requestLocalNetworkPermissions() {
        val missing = LocalNetworkInfo.missingRuntimePermissions(this)
        if (missing.isNotEmpty()) {
            localNetworkPermissionsLauncher.launch(missing.toTypedArray())
        }
    }
}
