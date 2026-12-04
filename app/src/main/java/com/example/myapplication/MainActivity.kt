package com.example.myapplication

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.example.myapplication.sync.CommitSyncWorker
import com.example.myapplication.ui.CommitStreakScreen
import com.example.myapplication.ui.CommitStreakViewModel
import com.example.myapplication.ui.theme.MyApplicationTheme
import com.example.myapplication.widget.CommitStreakWidgetReceiver
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: CommitStreakViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CommitSyncWorker.schedule(this)

        setContent {
            MyApplicationTheme {
                val state by viewModel.state.collectAsState()
                val scope = rememberCoroutineScope()
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    CommitStreakScreen(
                        state = state,
                        onRefresh = viewModel::refresh,
                        onAddWidget = {
                            scope.launch {
                                val requested = GlanceAppWidgetManager(this@MainActivity)
                                    .requestPinGlanceAppWidget(CommitStreakWidgetReceiver::class.java)
                                if (!requested) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Long-press your home screen → Widgets → Commit Streak",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize().padding(innerPadding),
                    )
                }
            }
        }
    }
}
