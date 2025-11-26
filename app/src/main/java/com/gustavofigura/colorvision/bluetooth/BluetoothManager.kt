package com.gustavofigura.colorvision.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Gerencia todas as operações de Bluetooth: permissões, conexão e comunicação
 */
class BluetoothManager(private val context: Context) {

    private val bluetoothAdapter: BluetoothAdapter by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        manager.adapter
    }

    private var bluetoothSocket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null

    private val _state = MutableStateFlow<BluetoothState>(BluetoothState.Disconnected)
    val state: StateFlow<BluetoothState> = _state.asStateFlow()

    private var isReading = false
    private val dataBuffer = mutableListOf<Byte>()
    private val EXPECTED_DATA_SIZE = 1546 * 2 // 1546 valores de 16-bit = 3092 bytes

    companion object {
        private const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
        private const val HC06_NAME = "HC-06"
        private const val HC05_NAME = "HC-05"
    }

    /**
     * Verifica se todas as permissões necessárias estão concedidas
     */
    fun checkPermissions(): List<String> {
        val requiredPermissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            requiredPermissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            requiredPermissions.add(Manifest.permission.BLUETOOTH_SCAN)
        } else {
            requiredPermissions.add(Manifest.permission.BLUETOOTH)
            requiredPermissions.add(Manifest.permission.BLUETOOTH_ADMIN)
            requiredPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        return requiredPermissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Verifica se o Bluetooth está ativado
     */
    fun isBluetoothEnabled(): Boolean {
        return try {
            bluetoothAdapter.isEnabled
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Busca dispositivo HC-06/HC-05 nos dispositivos pareados
     */
    fun findHC06Device(): BluetoothResult {
        if (!hasBluetoothPermission()) {
            return BluetoothResult.Failure("Permissão BLUETOOTH_CONNECT necessária")
        }

        val pairedDevices = try {
            bluetoothAdapter.bondedDevices
        } catch (e: SecurityException) {
            return BluetoothResult.Failure("Erro de permissão: ${e.message}")
        }

        val hc06Device = pairedDevices.firstOrNull { device ->
            try {
                val name = device.name
                name?.contains(HC06_NAME, ignoreCase = true) == true ||
                name?.contains(HC05_NAME, ignoreCase = true) == true
            } catch (e: SecurityException) {
                false
            }
        }

        return if (hc06Device != null) {
            BluetoothResult.Success("Dispositivo encontrado: ${hc06Device.name}")
        } else {
            BluetoothResult.Failure("HC-06/HC-05 não encontrado nos dispositivos pareados")
        }
    }

    /**
     * Conecta ao dispositivo HC-06/HC-05
     */
    suspend fun connect(onDataReceived: (ByteArray) -> Unit): BluetoothResult {
        if (!hasBluetoothPermission()) {
            return BluetoothResult.Failure("Permissão BLUETOOTH_CONNECT necessária")
        }

        _state.value = BluetoothState.Connecting

        try {
            // Encontrar dispositivo
            val pairedDevices = bluetoothAdapter.bondedDevices
            val hc06Device = pairedDevices.firstOrNull { device ->
                val name = device.name
                name?.contains(HC06_NAME, ignoreCase = true) == true ||
                name?.contains(HC05_NAME, ignoreCase = true) == true
            }

            if (hc06Device == null) {
                _state.value = BluetoothState.Error("Dispositivo não encontrado")
                return BluetoothResult.Failure("HC-06/HC-05 não encontrado")
            }

            // Criar e conectar socket
            val uuid = UUID.fromString(SPP_UUID)
            bluetoothSocket = hc06Device.createRfcommSocketToServiceRecord(uuid)
            bluetoothSocket?.connect()

            // Obter streams
            inputStream = bluetoothSocket?.inputStream
            outputStream = bluetoothSocket?.outputStream

            _state.value = BluetoothState.Connected(hc06Device)

            // Iniciar leitura de dados
            startReadingData(onDataReceived)

            return BluetoothResult.Success("Conectado a ${hc06Device.name}")

        } catch (e: IOException) {
            _state.value = BluetoothState.Error("Erro de conexão: ${e.message}")
            closeSocket()
            return BluetoothResult.Failure("Erro ao conectar: ${e.message}")
        } catch (e: SecurityException) {
            _state.value = BluetoothState.Error("Erro de permissão")
            closeSocket()
            return BluetoothResult.Failure("Erro de permissão: ${e.message}")
        }
    }

    /**
     * Inicia leitura contínua de dados
     */
    private fun startReadingData(onDataReceived: (ByteArray) -> Unit) {
        isReading = true
        dataBuffer.clear()

        Thread {
            val buffer = ByteArray(1024)

            try {
                while (isReading && inputStream != null) {
                    val bytesRead = inputStream!!.read(buffer)
                    if (bytesRead > 0) {
                        // Adicionar ao buffer
                        for (i in 0 until bytesRead) {
                            dataBuffer.add(buffer[i])
                        }

                        // Atualizar estado
                        _state.value = BluetoothState.ReceivingData(
                            dataBuffer.size,
                            EXPECTED_DATA_SIZE
                        )

                        // Verificar se temos dados completos
                        if (dataBuffer.size >= EXPECTED_DATA_SIZE) {
                            val completeData = dataBuffer.take(EXPECTED_DATA_SIZE).toByteArray()
                            dataBuffer.clear()
                            onDataReceived(completeData)

                            // Voltar ao estado conectado
                            val currentState = _state.value
                            if (currentState is BluetoothState.Connected) {
                                // Manter estado conectado
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                if (isReading) {
                    _state.value = BluetoothState.Error("Conexão perdida")
                    disconnect()
                }
            }
        }.start()
    }

    /**
     * Envia comando para o STM32
     */
    fun sendCommand(command: Char): BluetoothResult {
        if (!hasBluetoothPermission()) {
            return BluetoothResult.Failure("Permissão necessária")
        }

        return try {
            outputStream?.write(command.code)
            outputStream?.flush()
            BluetoothResult.Success("Comando enviado")
        } catch (e: IOException) {
            BluetoothResult.Failure("Erro ao enviar comando: ${e.message}")
        }
    }

    /**
     * Desconecta do dispositivo
     */
    fun disconnect() {
        isReading = false
        dataBuffer.clear()
        closeSocket()
        _state.value = BluetoothState.Disconnected
    }

    /**
     * Fecha o socket Bluetooth
     */
    private fun closeSocket() {
        try {
            inputStream?.close()
            outputStream?.close()
            bluetoothSocket?.close()
        } catch (e: IOException) {
            // Ignorar erros de fechamento
        } finally {
            inputStream = null
            outputStream = null
            bluetoothSocket = null
        }
    }

    /**
     * Verifica se tem permissão Bluetooth
     */
    private fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Libera recursos
     */
    fun release() {
        disconnect()
    }
}
