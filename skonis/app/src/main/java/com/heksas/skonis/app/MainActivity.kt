package com.heksas.skonis

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.heksas.skonis.ui.theme.SkonisTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // AppCompat needs a compatible XML host theme. Compose keeps its own SkonisTheme.
        setTheme(R.style.SkonisLocaleHostTheme)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SkonisTheme { SkonisApp() } }
    }
}
