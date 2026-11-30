package com.buc.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.buc.app.ui.navigation.BucApp
import com.buc.app.ui.theme.BucTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as BucApplication).container
        setContent {
            BucTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    BucApp(container)
                }
            }
        }
    }
}
