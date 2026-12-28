package com.learn2win.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class App : Application() {
    val storage by lazy { Storage(this) }
}

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels { AppViewModel.Factory((application as App).storage) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Learn2WinTheme { AppScreen(model) } }
    }

    override fun onResume() {
        super.onResume()
        model.refresh() // Revisions may have come due while the app was in the background.
    }
}
