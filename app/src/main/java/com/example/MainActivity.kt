package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.ui.screens.VaultHomeScreen
import com.example.ui.theme.StaffVaultTheme
import com.example.ui.viewmodel.VaultViewModel

class MainActivity : ComponentActivity() {
    private val vaultViewModel: VaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StaffVaultTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    VaultHomeScreen(viewModel = vaultViewModel)
                }
            }
        }
    }
}
