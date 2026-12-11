package com.ledgerly.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);enableEdgeToEdge()
        setContent{
            val model:WorkspaceModel=viewModel()
            SideEffect{
                WindowCompat.getInsetsController(window,window.decorView).apply{
                    isAppearanceLightStatusBars=!model.dark
                    isAppearanceLightNavigationBars=!model.dark
                }
            }
            LedgerlyTheme(model.dark){LedgerlyApp(model)}
        }
    }
}
