package com.gustavofigura.colorvision.spectral

import com.gustavofigura.colorvision.model.ProcessedSpectralData
import com.gustavofigura.colorvision.model.SpectralData
import com.gustavofigura.colorvision.model.SpectralStatistics
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Responsável pelo pré-processamento dos dados espectrais
 * Converte dados brutos em formato adequado para análise
 */
class SpectralPreProcessor {

    companion object {
        private const val EXPECTED_DATA_SIZE = 1546
    }

    /**
     * Converte bytes brutos (MSB-LSB) em array de inteiros
     */
    fun parseRawData(rawBytes: ByteArray): SpectralData? {
        if (rawBytes.size != EXPECTED_DATA_SIZE * 2) {
            return null
        }

        val spectralValues = IntArray(EXPECTED_DATA_SIZE)

        // Processar dados no formato STM32: MSB, LSB para cada valor
        for (i in 0 until EXPECTED_DATA_SIZE) {
            val msb = rawBytes[2 * i].toInt() and 0xFF      // Byte mais significativo
            val lsb = rawBytes[2 * i + 1].toInt() and 0xFF  // Byte menos significativo
            spectralValues[i] = (msb shl 8) or lsb          // Combinar MSB e LSB
        }

        return SpectralData(rawValues = spectralValues)
    }

    /**
     * Pré-processa os dados espectrais para análise
     */
    fun preProcess(spectralData: SpectralData): ProcessedSpectralData {
        val rawValues = spectralData.rawValues

        // Calcular estatísticas
        val statistics = calculateStatistics(rawValues)

        // Normalizar valores (0.0 - 1.0)
        val normalizedValues = normalize(rawValues, statistics)

        // Encontrar picos
        val peakIndices = findPeaks(rawValues, statistics)

        return ProcessedSpectralData(
            normalizedValues = normalizedValues,
            peakIndices = peakIndices,
            statistics = statistics
        )
    }

    /**
     * Calcula estatísticas do espectro
     */
    private fun calculateStatistics(values: IntArray): SpectralStatistics {
        val min = values.minOrNull() ?: 0
        val max = values.maxOrNull() ?: 0
        val mean = values.average()

        // Calcular desvio padrão
        val variance = values.map { (it - mean).pow(2) }.average()
        val stdDev = sqrt(variance)

        return SpectralStatistics(
            min = min,
            max = max,
            mean = mean,
            stdDev = stdDev
        )
    }

    /**
     * Normaliza valores para o range [0.0, 1.0]
     */
    private fun normalize(values: IntArray, stats: SpectralStatistics): FloatArray {
        val range = (stats.max - stats.min).toFloat()
        if (range == 0f) {
            return FloatArray(values.size) { 0.5f }
        }

        return FloatArray(values.size) { i ->
            (values[i] - stats.min) / range
        }
    }

    /**
     * Aplica normalização Z-Score (média 0, desvio padrão 1)
     * Útil para modelos de ML
     */
    fun normalizeZScore(values: IntArray, stats: SpectralStatistics): FloatArray {
        if (stats.stdDev == 0.0) {
            return FloatArray(values.size) { 0f }
        }

        return FloatArray(values.size) { i ->
            ((values[i] - stats.mean) / stats.stdDev).toFloat()
        }
    }

    /**
     * Encontra picos no espectro
     */
    private fun findPeaks(values: IntArray, stats: SpectralStatistics): List<Int> {
        val peaks = mutableListOf<Int>()
        val threshold = stats.mean * 1.5 // Limiar para considerar um pico

        for (i in 1 until values.size - 1) {
            if (values[i] > threshold &&
                values[i] > values[i - 1] &&
                values[i] > values[i + 1]
            ) {
                peaks.add(i)
            }
        }

        return peaks
    }

    /**
     * Aplica suavização (média móvel)
     * Útil para reduzir ruído
     */
    fun applySmoothing(values: IntArray, windowSize: Int = 5): IntArray {
        val smoothed = IntArray(values.size)
        val halfWindow = windowSize / 2

        for (i in values.indices) {
            val start = maxOf(0, i - halfWindow)
            val end = minOf(values.size - 1, i + halfWindow)

            var sum = 0
            var count = 0
            for (j in start..end) {
                sum += values[j]
                count++
            }

            smoothed[i] = sum / count
        }

        return smoothed
    }

    /**
     * Remove baseline (linha de base) do espectro
     * Útil para análise mais precisa
     */
    fun removeBaseline(values: IntArray): IntArray {
        val baseline = values.minOrNull() ?: 0
        return IntArray(values.size) { i ->
            maxOf(0, values[i] - baseline)
        }
    }

    /**
     * Divide o espectro em regiões (bandas espectrais)
     * Útil para análise por faixas de comprimento de onda
     */
    fun divideIntoRegions(values: IntArray, numRegions: Int): List<IntArray> {
        val regionSize = values.size / numRegions
        val regions = mutableListOf<IntArray>()

        for (i in 0 until numRegions) {
            val start = i * regionSize
            val end = if (i == numRegions - 1) values.size else (i + 1) * regionSize
            regions.add(values.sliceArray(start until end))
        }

        return regions
    }

    /**
     * Calcula média de uma região específica
     */
    fun calculateRegionAverage(values: IntArray, startIndex: Int, endIndex: Int): Double {
        if (startIndex < 0 || endIndex > values.size || startIndex >= endIndex) {
            return 0.0
        }
        return values.sliceArray(startIndex until endIndex).average()
    }
}
