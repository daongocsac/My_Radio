package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.RadioHomeScreen
import com.example.ui.RadioViewModel
import com.example.ui.theme.SongDaiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SongDaiTheme {
                val radioViewModel: RadioViewModel = viewModel()
                RadioHomeScreen(viewModel = radioViewModel)
            }
        }
    }
}
