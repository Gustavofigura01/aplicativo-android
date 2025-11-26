package com.gustavofigura.colorvision.model

/**
 * Representa os dados espectrais capturados do sensor
 */
data class SpectralData(
    val rawValues: IntArray,
    val timestamp: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as SpectralData

        if (!rawValues.contentEquals(other.rawValues)) return false
        if (timestamp != other.timestamp) return false

        return true
    }

    override fun hashCode(): Int {
        var result = rawValues.contentHashCode()
        result = 31 * result + timestamp.hashCode()
        return result
    }
}

/**
 * Dados espectrais pré-processados
 */
data class ProcessedSpectralData(
    val normalizedValues: FloatArray,
    val peakIndices: List<Int>,
    val statistics: SpectralStatistics
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ProcessedSpectralData

        if (!normalizedValues.contentEquals(other.normalizedValues)) return false
        if (peakIndices != other.peakIndices) return false
        if (statistics != other.statistics) return false

        return true
    }

    override fun hashCode(): Int {
        var result = normalizedValues.contentHashCode()
        result = 31 * result + peakIndices.hashCode()
        result = 31 * result + statistics.hashCode()
        return result
    }
}

/**
 * Estatísticas do espectro
 */
data class SpectralStatistics(
    val min: Int,
    val max: Int,
    val mean: Double,
    val stdDev: Double
)

/**
 * Resultado da análise de cor
 */
data class ColorResult(
    val colorName: String,
    val colorHex: String,
    val colorInt: Int,
    val confidence: Float,
    val spectralData: SpectralData
)
