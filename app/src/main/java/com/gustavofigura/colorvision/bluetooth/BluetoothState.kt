package com.gustavofigura.colorvision.bluetooth

import android.bluetooth.BluetoothDevice

/**
 * Estados da conexão Bluetooth
 */
sealed class BluetoothState {
    object Disconnected : BluetoothState()
    object Connecting : BluetoothState()
    data class Connected(val device: BluetoothDevice) : BluetoothState()
    data class Error(val message: String) : BluetoothState()
    data class ReceivingData(val bytesReceived: Int, val totalExpected: Int) : BluetoothState()
}

/**
 * Resultado de operação Bluetooth
 */
sealed class BluetoothResult {
    data class Success(val message: String) : BluetoothResult()
    data class Failure(val error: String) : BluetoothResult()
}
