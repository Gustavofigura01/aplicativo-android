# ColorVision - Arquitetura

## Visão Geral

O app foi refatorado para uma arquitetura modular e escalável, seguindo princípios de Clean Architecture e MVVM.

## Estrutura de Pacotes

```
com.gustavofigura.colorvision/
├── bluetooth/                    # Camada de Bluetooth
│   ├── BluetoothManager.kt      # Gerencia conexão e comunicação
│   └── BluetoothState.kt        # Estados da conexão
│
├── spectral/                     # Camada de Processamento Espectral
│   ├── SpectralPreProcessor.kt  # Pré-processamento dos dados
│   └── ColorAnalyzer.kt         # Análise e classificação de cores
│
├── model/                        # Modelos de dados
│   └── SpectralData.kt          # Dados espectrais e resultados
│
├── viewmodel/                    # Camada de apresentação
│   └── MainViewModel.kt         # ViewModel principal
│
├── MainActivity.kt               # UI (apenas views)
└── SplashActivity.kt            # Tela de splash
```

## Componentes Principais

### 1. BluetoothManager
**Responsabilidade**: Gerenciar toda comunicação Bluetooth

- Verificação de permissões
- Conexão/desconexão com HC-06/HC-05
- Recepção de dados via SPP
- Envio de comandos ao STM32
- Gerenciamento de estados

**Uso**:
```kotlin
val bluetoothManager = BluetoothManager(context)

// Verificar permissões
val missingPermissions = bluetoothManager.checkPermissions()

// Conectar
bluetoothManager.connect { rawData ->
    // Processar dados recebidos
}

// Observar estado
bluetoothManager.state.collect { state ->
    when (state) {
        is BluetoothState.Connected -> // ...
        is BluetoothState.Error -> // ...
    }
}
```

### 2. SpectralPreProcessor
**Responsabilidade**: Pré-processar dados espectrais brutos

- Parse de dados MSB-LSB do STM32
- Normalização (0-1 ou Z-Score)
- Cálculo de estatísticas
- Detecção de picos
- Suavização e remoção de baseline

**Uso**:
```kotlin
val preProcessor = SpectralPreProcessor()

// Parse de dados brutos
val spectralData = preProcessor.parseRawData(rawBytes)

// Pré-processar
val processedData = preProcessor.preProcess(spectralData)

// Acessar dados normalizados
val normalized = processedData.normalizedValues
val peaks = processedData.peakIndices
val stats = processedData.statistics
```

### 3. ColorAnalyzer
**Responsabilidade**: Analisar espectro e classificar cores

**Modos de Análise**:
1. **SPECTRAL_REGIONS**: Divisão em 3 regiões (atual)
2. **TENSORFLOW_LITE**: Modelo ML treinado (futuro)

**Uso**:
```kotlin
val analyzer = ColorAnalyzer(context)

// Modo atual (regiões espectrais)
val result = analyzer.analyze(spectralData, processedData)

// Carregar modelo TensorFlow Lite
analyzer.loadTFLiteModel("color_model.tflite")

// Mudar para modo ML
analyzer.setAnalysisMode(ColorAnalyzer.AnalysisMode.TENSORFLOW_LITE)
```

### 4. MainViewModel
**Responsabilidade**: Orquestrar lógica e gerenciar estados

- Integra BluetoothManager, SpectralPreProcessor e ColorAnalyzer
- Expõe estados via StateFlow
- Gerencia ciclo de vida dos componentes

**Estados Observáveis**:
- `bluetoothState`: Estado da conexão Bluetooth
- `colorResult`: Resultado da análise de cor
- `processingStatus`: Status do processamento
- `errorMessage`: Mensagens de erro

**Uso**:
```kotlin
class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // ...
        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            viewModel.colorResult.collect { result ->
                result?.let { updateUI(it) }
            }
        }
    }
}
```

## Fluxo de Dados

```
STM32 (via Bluetooth)
    ↓
BluetoothManager (recebe 3092 bytes)
    ↓
MainViewModel (coordena)
    ↓
SpectralPreProcessor (parse + pré-processamento)
    ↓
ColorAnalyzer (análise)
    ↓
ColorResult
    ↓
MainActivity (atualiza UI)
```

## Integração TensorFlow Lite

### Preparação

1. **Treinar modelo** com dados espectrais rotulados
2. **Converter para TFLite**:
   ```python
   import tensorflow as tf

   converter = tf.lite.TFLiteConverter.from_keras_model(model)
   tflite_model = converter.convert()

   with open('color_model.tflite', 'wb') as f:
       f.write(tflite_model)
   ```

3. **Adicionar ao projeto**:
   - Criar pasta `app/src/main/assets/`
   - Copiar `color_model.tflite` para esta pasta

### Uso no App

```kotlin
// No MainViewModel ou Activity
viewModel.loadTFLiteModel("color_model.tflite")

// Verificar se carregou
if (viewModel.isModelLoaded()) {
    viewModel.setAnalysisMode(ColorAnalyzer.AnalysisMode.TENSORFLOW_LITE)
}
```

### Formato de Entrada do Modelo

O ColorAnalyzer prepara automaticamente os dados:
- **Input**: FloatArray normalizado (1546 valores, 0.0-1.0)
- **Output**: FloatArray de probabilidades (N classes)

### Customizar Classes

Edite `ColorAnalyzer.mapIndexToColor()`:
```kotlin
private fun mapIndexToColor(index: Int): Pair<String, Int> {
    return when (index) {
        0 -> "MinhaCorPersonalizada" to Color.parseColor("#ABCDEF")
        // ...
    }
}
```

## Benefícios da Nova Arquitetura

### ✅ Separação de Responsabilidades
- Cada classe tem uma única responsabilidade
- Fácil manutenção e teste

### ✅ Escalabilidade
- Adicionar novos métodos de análise sem afetar código existente
- Trocar implementações facilmente

### ✅ Testabilidade
- Componentes independentes podem ser testados isoladamente
- ViewModel facilita testes de lógica de negócio

### ✅ Reatividade
- StateFlow para atualizações reativas de UI
- Menos bugs relacionados a estado

### ✅ Preparado para ML
- Infraestrutura pronta para TensorFlow Lite
- Fácil alternar entre métodos de análise

## Próximos Passos

1. **Coletar dados para treinamento**
   - Capturar espectros de cores conhecidas
   - Criar dataset rotulado

2. **Treinar modelo**
   - Rede neural para classificação de cores
   - Validação cruzada

3. **Integrar modelo**
   - Carregar `.tflite` no app
   - Testar performance

4. **Melhorias adicionais**
   - Histórico de medições (Room Database)
   - Gráfico do espectro (MPAndroidChart)
   - Exportação de dados (CSV/JSON)
   - Calibração do sensor

## Comparação: Antes vs Depois

### Antes
- 595 linhas em MainActivity
- Lógica misturada com UI
- Difícil de testar
- Estados com flags booleanas

### Depois
- 282 linhas em MainActivity (apenas UI)
- Lógica separada em camadas
- Componentes testáveis
- Estados com sealed classes
- Preparado para ML
