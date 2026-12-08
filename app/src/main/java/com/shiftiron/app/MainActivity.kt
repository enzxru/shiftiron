package com.shiftiron.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.shiftiron.app.ui.ShiftIronRoot
import com.shiftiron.app.ui.ShiftIronViewModel
import com.shiftiron.app.ui.theme.ShiftIronTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0E1116")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0E1116")),
        )
        setContent {
            ShiftIronTheme {
                val vm: ShiftIronViewModel = viewModel(
                    factory = ViewModelProvider.AndroidViewModelFactory.getInstance(application),
                )
                ShiftIronRoot(vm)
            }
        }
    }
}
