package dev.snnsphere.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import dev.snnsphere.domain.SimulationController
import dev.snnsphere.feature.entity.EntityRoute
import dev.snnsphere.ui.theme.SphereTheme

class MainActivity : ComponentActivity() {
    private val controllerState = androidx.compose.runtime.mutableStateOf<SimulationController?>(null)
    private var bound = false
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            controllerState.value = (binder as? NeuralSimulationService.LocalBinder)?.controller
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            controllerState.value = null
        }
        override fun onBindingDied(name: ComponentName?) {
            controllerState.value = null
            bound = false
        }
        override fun onNullBinding(name: ComponentName?) {
            controllerState.value = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // The foreground service owns the neural session, not the Activity lifecycle.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        ContextCompat.startForegroundService(this, Intent(this, NeuralSimulationService::class.java))
        setContent {
            SphereTheme {
                val controller = controllerState.value
                if (controller != null) {
                    EntityRoute(controller = controller)
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF55B8FF))
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        bound = bindService(
            Intent(this, NeuralSimulationService::class.java),
            connection,
            Context.BIND_AUTO_CREATE,
        )
    }

    override fun onStop() {
        if (bound) {
            unbindService(connection)
            bound = false
        }
        controllerState.value = null
        super.onStop()
    }
}
