package com.gustavofigura.colorvision.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gustavofigura.colorvision.bluetooth.BluetoothManager
import com.gustavofigura.colorvision.bluetooth.BluetoothResult
import com.gustavofigura.colorvision.bluetooth.BluetoothState
import com.gustavofigura.colorvision.model.ColorResult
import com.gustavofigura.colorvision.spectral.ColorAnalyzer
import com.gustavofigura.colorvision.spectral.SpectralPreProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel principal que orquestra toda a lógica do app
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    // Componentes
    private val bluetoothManager = BluetoothManager(application)
    private val spectralPreProcessor = SpectralPreProcessor()
    private val colorAnalyzer = ColorAnalyzer(application)

    // Estados observáveis
    private val _bluetoothState = MutableStateFlow<BluetoothState>(BluetoothState.Disconnected)
    val bluetoothState: StateFlow<BluetoothState> = _bluetoothState.asStateFlow()

    private val _colorResult = MutableStateFlow<ColorResult?>(null)
    val colorResult: StateFlow<ColorResult?> = _colorResult.asStateFlow()

    private val _processingStatus = MutableStateFlow<String>("Aguardando conexão...")
    val processingStatus: StateFlow<String> = _processingStatus.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        // Observar mudanças no estado do Bluetooth
        viewModelScope.launch {
            bluetoothManager.state.collect { state ->
                _bluetoothState.value = state
                updateProcessingStatus(state)
            }
        }
    }

    /**
     * Verifica permissões necessárias
     */
    fun checkPermissions(): List<String> {
        return bluetoothManager.checkPermissions()
    }

    /**
     * Verifica se Bluetooth está ativado
     */
    fun isBluetoothEnabled(): Boolean {
        return bluetoothManager.isBluetoothEnabled()
    }

    /**
     * Busca dispositivo HC-06
     */
    fun findDevice(): BluetoothResult {
        return bluetoothManager.findHC06Device()
    }

    /**
     * Conecta ao dispositivo Bluetooth
     */
    fun connect() {
        viewModelScope.launch {
            _processingStatus.value = "Conectando..."
            _errorMessage.value = null

            val result = bluetoothManager.connect { rawData ->
                processReceivedData(rawData)
            }

            when (result) {
                is BluetoothResult.Success -> {
                    _processingStatus.value = "Conectado - Aguardando dados..."
                }
                is BluetoothResult.Failure -> {
                    _errorMessage.value = result.error
                    _processingStatus.value = "Erro na conexão"
                }
            }
        }
    }

    /**
     * Desconecta do dispositivo
     */
    fun disconnect() {
        bluetoothManager.disconnect()
        _colorResult.value = null
        _processingStatus.value = "Desconectado"
        _errorMessage.value = null
    }

    /**
     * Envia comando para solicitar dados do STM32
     */
    fun requestData() {
        viewModelScope.launch {
            val result = bluetoothManager.sendCommand('b')
            when (result) {
                is BluetoothResult.Success -> {
                    _processingStatus.value = "Comando enviado - Aguardando resposta..."
                }
                is BluetoothResult.Failure -> {
                    _errorMessage.value = result.error
                }
            }
        }
    }

    /**
     * Processa dados recebidos do Bluetooth
     */
    private fun processReceivedData(rawData: ByteArray) {
        viewModelScope.launch {
            try {
                _processingStatus.value = "Processando dados..."

                // 1. Parse dos dados brutos
                val spectralData = spectralPreProcessor.parseRawData(rawData)
                if (spectralData == null) {
                    _errorMessage.value = "Erro ao processar dados recebidos"
                    _processingStatus.value = "Erro no processamento"
                    return@launch
                }

                // 2. Pré-processamento
                val processedData = spectralPreProcessor.preProcess(spectralData)

                _processingStatus.value = "Analisando cor..."

                // 3. Análise de cor
                val result = colorAnalyzer.analyze(spectralData, processedData)

                // 4. Atualizar resultado
                _colorResult.value = result
                _processingStatus.value = "Cor detectada: ${result.colorName}"

            } catch (e: Exception) {
                _errorMessage.value = "Erro no processamento: ${e.message}"
                _processingStatus.value = "Erro no processamento"
            }
        }
    }

    /**
     * Atualiza status de processamento baseado no estado Bluetooth
     */
    private fun updateProcessingStatus(state: BluetoothState) {
        when (state) {
            is BluetoothState.Disconnected -> {
                _processingStatus.value = "Desconectado"
            }
            is BluetoothState.Connecting -> {
                _processingStatus.value = "Conectando..."
            }
            is BluetoothState.Connected -> {
                _processingStatus.value = "Conectado - Aguardando dados..."
            }
            is BluetoothState.Error -> {
                _processingStatus.value = "Erro: ${state.message}"
                _errorMessage.value = state.message
            }
            is BluetoothState.ReceivingData -> {
                val progress = (state.bytesReceived * 100) / state.totalExpected
                _processingStatus.value = "Recebendo dados... $progress%"
            }
        }
    }

    /**
     * Carrega modelo TensorFlow Lite
     */
    fun loadTFLiteModel(modelPath: String): Boolean {
        return try {
            val success = colorAnalyzer.loadTFLiteModel(modelPath)
            if (success) {
                _processingStatus.value = "Modelo ML carregado com sucesso"
            } else {
                _errorMessage.value = "Erro ao carregar modelo ML"
            }
            success
        } catch (e: Exception) {
            _errorMessage.value = "Erro ao carregar modelo: ${e.message}"
            false
        }
    }

    /**
     * Alterna modo de análise
     */
    fun setAnalysisMode(mode: ColorAnalyzer.AnalysisMode) {
        try {
            colorAnalyzer.setAnalysisMode(mode)
            val modeName = when (mode) {
                ColorAnalyzer.AnalysisMode.SPECTRAL_REGIONS -> "Regiões Espectrais"
                ColorAnalyzer.AnalysisMode.TENSORFLOW_LITE -> "TensorFlow Lite"
            }
            _processingStatus.value = "Modo: $modeName"
        } catch (e: Exception) {
            _errorMessage.value = e.message
        }
    }

    /**
     * Retorna modo atual de análise
     */
    fun getCurrentAnalysisMode(): ColorAnalyzer.AnalysisMode {
        return colorAnalyzer.getCurrentMode()
    }

    /**
     * Verifica se modelo ML está carregado
     */
    fun isModelLoaded(): Boolean {
        return colorAnalyzer.isModelLoaded()
    }

    /**
     * Limpa mensagem de erro
     */
    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Limpa resultado de cor
     */
    fun clearColorResult() {
        _colorResult.value = null
    }

    /**
     * Libera recursos ao destruir ViewModel
     */
    override fun onCleared() {
        super.onCleared()
        bluetoothManager.release()
        colorAnalyzer.release()
    }
}
