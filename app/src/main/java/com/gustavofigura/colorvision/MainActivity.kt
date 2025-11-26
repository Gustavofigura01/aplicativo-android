package com.gustavofigura.colorvision

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.*
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.gustavofigura.colorvision.bluetooth.BluetoothState
import com.gustavofigura.colorvision.viewmodel.MainViewModel
import kotlinx.coroutines.launch

/**
 * Activity principal - agora focada apenas na UI
 * Toda lógica de negócio está no MainViewModel
 */
class MainActivity : AppCompatActivity() {

    // ViewModel
    private val viewModel: MainViewModel by viewModels()

    // Views
    private lateinit var btnConnect: Button
    private lateinit var btnDisconnect: Button
    private lateinit var tvColorData: TextView
    private lateinit var colorPreview: View

    private val REQUEST_PERMISSIONS = 1
    private val REQUEST_ENABLE_BT = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Configurar status bar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.statusBarColor = Color.parseColor("#1C1C1E")
        }

        initializeViews()
        observeViewModel()
        verificarPermissoes()
        configurarBatteryOptimization()
    }

    /**
     * Inicializa views
     */
    private fun initializeViews() {
        btnConnect = findViewById(R.id.btnConnect)
        btnDisconnect = findViewById(R.id.btnBluetoothSettings)
        tvColorData = findViewById(R.id.tvColorData)
        colorPreview = findViewById(R.id.colorPreview)

        btnDisconnect.text = "Desconectar"

        // Botão conectar
        btnConnect.setOnClickListener {
            conectar()
        }

        // Botão desconectar
        btnDisconnect.setOnClickListener {
            desconectar()
        }

        // Long press para solicitar dados manualmente
        btnConnect.setOnLongClickListener {
            viewModel.requestData()
            true
        }
    }

    /**
     * Observa mudanças no ViewModel
     */
    private fun observeViewModel() {
        // Estado do Bluetooth
        lifecycleScope.launch {
            viewModel.bluetoothState.collect { state ->
                updateBluetoothUI(state)
            }
        }

        // Status de processamento
        lifecycleScope.launch {
            viewModel.processingStatus.collect { status ->
                tvColorData.text = status
            }
        }

        // Resultado de cor
        lifecycleScope.launch {
            viewModel.colorResult.collect { result ->
                result?.let { showColorResult(it) }
            }
        }

        // Mensagens de erro
        lifecycleScope.launch {
            viewModel.errorMessage.collect { error ->
                error?.let {
                    Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                    viewModel.clearError()
                }
            }
        }
    }

    /**
     * Atualiza UI baseado no estado Bluetooth
     */
    private fun updateBluetoothUI(state: BluetoothState) {
        when (state) {
            is BluetoothState.Disconnected -> {
                btnConnect.text = "Conectar"
                btnConnect.isEnabled = true
                btnDisconnect.isEnabled = false
                hideColorPreview()
            }
            is BluetoothState.Connecting -> {
                btnConnect.text = "Conectando..."
                btnConnect.isEnabled = false
                btnDisconnect.isEnabled = false
            }
            is BluetoothState.Connected -> {
                btnConnect.text = "Conectado"
                btnConnect.isEnabled = false
                btnDisconnect.isEnabled = true
                Toast.makeText(this, "Conectado", Toast.LENGTH_SHORT).show()
            }
            is BluetoothState.Error -> {
                btnConnect.text = "Conectar"
                btnConnect.isEnabled = true
                btnDisconnect.isEnabled = false
            }
            is BluetoothState.ReceivingData -> {
                // Status já é atualizado via processingStatus
            }
        }
    }

    /**
     * Exibe resultado de cor
     */
    private fun showColorResult(result: com.gustavofigura.colorvision.model.ColorResult) {
        // Atualizar preview de cor
        colorPreview.setBackgroundColor(result.colorInt)
        colorPreview.visibility = View.VISIBLE
        colorPreview.animate().alpha(1f).setDuration(500).start()

        // Mostrar informação
        val confidence = (result.confidence * 100).toInt()
        Toast.makeText(
            this,
            "Cor: ${result.colorName} (${confidence}% confiança)",
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * Esconde preview de cor
     */
    private fun hideColorPreview() {
        colorPreview.animate().alpha(0f).setDuration(300).withEndAction {
            colorPreview.visibility = View.INVISIBLE
        }.start()
    }

    /**
     * Conecta ao dispositivo
     */
    private fun conectar() {
        // Verificar permissões primeiro
        val missingPermissions = viewModel.checkPermissions()
        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                missingPermissions.toTypedArray(),
                REQUEST_PERMISSIONS
            )
            return
        }

        // Verificar Bluetooth ativado (com permissão garantida)
        if (!viewModel.isBluetoothEnabled()) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.BLUETOOTH_CONNECT
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                        startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
                    } else {
                        Toast.makeText(
                            this,
                            "Permissão Bluetooth necessária",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                    startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
                }
            } catch (e: SecurityException) {
                Toast.makeText(
                    this,
                    "Erro de permissão Bluetooth",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        // Conectar
        viewModel.connect()
    }

    /**
     * Desconecta do dispositivo
     */
    private fun desconectar() {
        viewModel.disconnect()
        Toast.makeText(this, "Desconectado", Toast.LENGTH_SHORT).show()
    }

    /**
     * Verifica permissões necessárias
     */
    private fun verificarPermissoes() {
        val missingPermissions = viewModel.checkPermissions()
        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                missingPermissions.toTypedArray(),
                REQUEST_PERMISSIONS
            )
        }
    }

    /**
     * Configura otimização de bateria
     */
    private fun configurarBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val packageName = packageName
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    startActivity(intent)
                } catch (e: Exception) {
                    // Ignorar se não for possível abrir configurações
                }
            }
        }
    }

    /**
     * Resultado de solicitação de permissões
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_PERMISSIONS) {
            val allGranted = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (!allGranted) {
                Toast.makeText(
                    this,
                    "Permissões necessárias não concedidas",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /**
     * Resultado de outras activities
     */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                conectar()
            } else {
                Toast.makeText(this, "Bluetooth precisa estar ativado", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
