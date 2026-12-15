package com.antomanc.bit

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.antomanc.bit.data.BlePermissions
import com.antomanc.bit.ui.BitApp
import com.antomanc.bit.vm.BitViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: BitViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        viewModel.onPermissionResult(result.values.all { it })
    }

    private val bluetoothLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> viewModel.onBluetoothEnabledChanged(true)
                BluetoothAdapter.STATE_OFF -> viewModel.onBluetoothEnabledChanged(false)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BitApp(
                vm = viewModel,
                onRequestPermissions = ::requestBlePermissions,
                onEnableBluetooth = ::requestBluetooth,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            bluetoothReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        viewModel.start()
    }

    override fun onStop() {
        super.onStop()
        // Registered in onStart, so this only fails if the platform already tore it down.
        runCatching { unregisterReceiver(bluetoothReceiver) }
            .onFailure { android.util.Log.d("BitScale", "receiver not registered: ${it.message}") }
        viewModel.stop()
    }

    private fun requestBlePermissions() {
        permissionLauncher.launch(BlePermissions.required())
    }

    private fun requestBluetooth() {
        val enable = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        runCatching { bluetoothLauncher.launch(enable) }
            .onFailure {
                runCatching { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    .onFailure { error -> android.util.Log.w("BitScale", "settings unavailable: ${error.message}") }
            }
    }
}
