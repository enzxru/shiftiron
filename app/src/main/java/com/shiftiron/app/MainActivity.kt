package com.shiftiron.app

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.health.connect.client.PermissionController
import com.shiftiron.app.data.LogArchive
import com.shiftiron.app.data.Repository
import com.shiftiron.app.data.ShiftIronDatabase
import com.shiftiron.app.ui.ShiftIronRoot
import com.shiftiron.app.ui.ShiftIronViewModel
import com.shiftiron.app.ui.theme.ShiftIronTheme
import com.shiftiron.app.wear.SamsungHealthShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val healthPermission = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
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

    override fun onResume() {
        super.onResume()
        if (LogArchive.shouldAsk(this)) {
            LogArchive.markAsked(this)
            LogArchive.ask(this)
        }
        lifecycleScope.launch(Dispatchers.IO) {
            Repository(applicationContext, ShiftIronDatabase.get(applicationContext)).syncArchive()
            com.shiftiron.app.fuel.ShiftFuelUpdateReceiver.pullLatest(applicationContext)
        }
        if (!SamsungHealthShare.prompted(this)) {
            lifecycleScope.launch {
                val missing = SamsungHealthShare.missing(applicationContext)
                if (missing.isEmpty()) return@launch
                SamsungHealthShare.markPrompted(this@MainActivity)
                healthPermission.launch(missing)
            }
        }
    }
}
