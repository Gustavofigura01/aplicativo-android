package com.gustavofigura.colorvision.spectral

import android.content.Context
import android.graphics.Color
import com.gustavofigura.colorvision.model.ColorResult
import com.gustavofigura.colorvision.model.ProcessedSpectralData
import com.gustavofigura.colorvision.model.SpectralData
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Responsável pela análise e classificação de cores
 * Suporta dois métodos:
 * 1. Análise por regiões espectrais (atual)
 * 2. TensorFlow Lite (futuro)
 */
class ColorAnalyzer(private val context: Context) {

    private var tfliteInterpreter: Any? = null
    private var useMLModel = false

    /**
     * Modo de análise
     */
    enum class AnalysisMode {
        SPECTRAL_REGIONS,  // Divisão em 3 regiões (atual)
        TENSORFLOW_LITE    // Modelo treinado
    }

    private var currentMode = AnalysisMode.SPECTRAL_REGIONS

    /**
     * Carrega modelo TensorFlow Lite
     */
    fun loadTFLiteModel(modelPath: String): Boolean {
        return try {
            val modelFile = context.assets.openFd(modelPath)
            val inputStream = FileInputStream(modelFile.fileDescriptor)
            val fileChannel = inputStream.channel
            val startOffset = modelFile.startOffset
            val declaredLength = modelFile.declaredLength
            val modelBuffer: MappedByteBuffer = fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)

            // Usar reflexão para carregar TensorFlow Lite dinamicamente
            val interpreterClass = Class.forName("org.tensorflow.lite.Interpreter")
            val constructor = interpreterClass.getConstructor(ByteBuffer::class.java)
            tfliteInterpreter = constructor.newInstance(modelBuffer)

            useMLModel = true
            currentMode = AnalysisMode.TENSORFLOW_LITE

            true
        } catch (e: ClassNotFoundException) {
            // TensorFlow Lite não está disponível
            e.printStackTrace()
            false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Analisa espectro e retorna cor detectada
     */
    fun analyze(
        spectralData: SpectralData,
        processedData: ProcessedSpectralData
    ): ColorResult {
        return when (currentMode) {
            AnalysisMode.SPECTRAL_REGIONS -> analyzeBySpectralRegions(spectralData, processedData)
            AnalysisMode.TENSORFLOW_LITE -> analyzeWithTFLite(spectralData, processedData)
        }
    }

    /**
     * Análise por divisão em regiões espectrais (método atual)
     */
    private fun analyzeBySpectralRegions(
        spectralData: SpectralData,
        processedData: ProcessedSpectralData
    ): ColorResult {
        val rawValues = spectralData.rawValues

        // Dividir espectro em 3 regiões: Azul, Verde, Vermelho
        val blueRegion = rawValues.sliceArray(0..500).average()
        val greenRegion = rawValues.sliceArray(501..1000).average()
        val redRegion = rawValues.sliceArray(1001..1545).average()

        // Determinar cor dominante
        val (colorName, colorInt, confidence) = when {
            redRegion > greenRegion && redRegion > blueRegion ->
                Triple("Vermelho", Color.RED, calculateConfidence(redRegion, greenRegion, blueRegion))

            greenRegion > redRegion && greenRegion > blueRegion ->
                Triple("Verde", Color.GREEN, calculateConfidence(greenRegion, redRegion, blueRegion))

            blueRegion > redRegion && blueRegion > greenRegion ->
                Triple("Azul", Color.BLUE, calculateConfidence(blueRegion, redRegion, greenRegion))

            redRegion > blueRegion && greenRegion > blueRegion ->
                Triple("Amarelo", Color.YELLOW, calculateConfidence((redRegion + greenRegion) / 2, blueRegion, 0.0))

            redRegion > greenRegion && blueRegion > greenRegion ->
                Triple("Magenta", Color.MAGENTA, calculateConfidence((redRegion + blueRegion) / 2, greenRegion, 0.0))

            greenRegion > redRegion && blueRegion > redRegion ->
                Triple("Ciano", Color.CYAN, calculateConfidence((greenRegion + blueRegion) / 2, redRegion, 0.0))

            else ->
                Triple("Indefinida", Color.GRAY, 0.5f)
        }

        return ColorResult(
            colorName = colorName,
            colorHex = String.format("#%06X", 0xFFFFFF and colorInt),
            colorInt = colorInt,
            confidence = confidence,
            spectralData = spectralData
        )
    }

    /**
     * Análise com TensorFlow Lite (para futuro)
     */
    private fun analyzeWithTFLite(
        spectralData: SpectralData,
        processedData: ProcessedSpectralData
    ): ColorResult {
        if (tfliteInterpreter == null) {
            // Fallback para método tradicional se modelo não estiver carregado
            return analyzeBySpectralRegions(spectralData, processedData)
        }

        try {
            // Preparar input para o modelo
            val inputBuffer = prepareInputForModel(processedData.normalizedValues)

            // Output do modelo (assumindo classificação de cores)
            // Ajuste conforme a saída do seu modelo
            val outputBuffer = ByteBuffer.allocateDirect(4 * 10) // 10 classes possíveis
            outputBuffer.order(ByteOrder.nativeOrder())

            // Executar inferência usando reflexão
            val runMethod = tfliteInterpreter!!.javaClass.getMethod("run", Any::class.java, Any::class.java)
            runMethod.invoke(tfliteInterpreter, inputBuffer, outputBuffer)

            // Processar output
            outputBuffer.rewind()
            val probabilities = FloatArray(10)
            for (i in probabilities.indices) {
                probabilities[i] = outputBuffer.float
            }

            // Encontrar classe com maior probabilidade
            val maxIndex = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0
            val confidence = probabilities[maxIndex]

            // Mapear índice para cor (ajuste conforme seu modelo)
            val (colorName, colorInt) = mapIndexToColor(maxIndex)

            return ColorResult(
                colorName = colorName,
                colorHex = String.format("#%06X", 0xFFFFFF and colorInt),
                colorInt = colorInt,
                confidence = confidence,
                spectralData = spectralData
            )

        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback para método tradicional em caso de erro
            return analyzeBySpectralRegions(spectralData, processedData)
        }
    }

    /**
     * Prepara dados normalizados para input do modelo TFLite
     */
    private fun prepareInputForModel(normalizedValues: FloatArray): ByteBuffer {
        val inputBuffer = ByteBuffer.allocateDirect(4 * normalizedValues.size) // 4 bytes por float
        inputBuffer.order(ByteOrder.nativeOrder())

        for (value in normalizedValues) {
            inputBuffer.putFloat(value)
        }

        return inputBuffer
    }

    /**
     * Mapeia índice de classificação para cor
     * Ajuste conforme as classes do seu modelo
     */
    private fun mapIndexToColor(index: Int): Pair<String, Int> {
        return when (index) {
            0 -> "Vermelho" to Color.RED
            1 -> "Verde" to Color.GREEN
            2 -> "Azul" to Color.BLUE
            3 -> "Amarelo" to Color.YELLOW
            4 -> "Magenta" to Color.MAGENTA
            5 -> "Ciano" to Color.CYAN
            6 -> "Branco" to Color.WHITE
            7 -> "Preto" to Color.BLACK
            8 -> "Laranja" to parseColor("#FF8800")
            9 -> "Roxo" to parseColor("#8800FF")
            else -> "Indefinida" to Color.GRAY
        }
    }

    /**
     * Calcula confiança da detecção
     */
    private fun calculateConfidence(dominant: Double, secondary: Double, tertiary: Double): Float {
        val total = dominant + secondary + tertiary
        if (total == 0.0) return 0.5f

        val dominantRatio = (dominant / total).toFloat()

        // Confiança baseada em quão dominante é a cor principal
        return when {
            dominantRatio > 0.6f -> 0.9f
            dominantRatio > 0.5f -> 0.8f
            dominantRatio > 0.4f -> 0.7f
            dominantRatio > 0.35f -> 0.6f
            else -> 0.5f
        }
    }

    /**
     * Parse de cor hexadecimal
     */
    private fun parseColor(hex: String): Int {
        return Color.parseColor(hex)
    }

    /**
     * Alterna modo de análise
     */
    fun setAnalysisMode(mode: AnalysisMode) {
        if (mode == AnalysisMode.TENSORFLOW_LITE && tfliteInterpreter == null) {
            throw IllegalStateException("Modelo TensorFlow Lite não carregado")
        }
        currentMode = mode
    }

    /**
     * Retorna modo atual
     */
    fun getCurrentMode(): AnalysisMode = currentMode

    /**
     * Verifica se modelo TFLite está carregado
     */
    fun isModelLoaded(): Boolean = tfliteInterpreter != null

    /**
     * Libera recursos
     */
    fun release() {
        try {
            tfliteInterpreter?.let {
                val closeMethod = it.javaClass.getMethod("close")
                closeMethod.invoke(it)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        tfliteInterpreter = null
    }
}
