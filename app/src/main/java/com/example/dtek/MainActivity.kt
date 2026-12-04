package com.example.dtek

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.example.dtek.background.ScheduleNotifications
import com.example.dtek.background.ScheduleRefreshService
import com.example.dtek.data.DtekStorage
import com.example.dtek.ui.DtekApp
import com.example.dtek.ui.theme.DTEKTheme

class MainActivity : ComponentActivity() {
    private val storage by lazy { DtekStorage(applicationContext) }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DTEKTheme {
                DtekApp(storage, ::requestNotifications)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ScheduleNotifications.clear(this)
        ScheduleRefreshService.schedule(this)
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT < 33 || storage.notificationPermissionRequested ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        storage.notificationPermissionRequested = true
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
