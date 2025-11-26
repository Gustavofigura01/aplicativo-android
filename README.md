# ColorVision 🎨

Aplicativo Android para detecção e análise de cores usando espectroscopia, com suporte a Machine Learning via TensorFlow Lite.

## 📱 Sobre o Projeto

ColorVision é um aplicativo que se conecta via Bluetooth a um sensor espectral (STM32 + AS7341) para capturar dados do espectro de luz e identificar cores com precisão. O app oferece dois métodos de análise:

1. **Análise por Regiões Espectrais** - Método tradicional baseado em divisão do espectro
2. **TensorFlow Lite** - Classificação via modelo de Machine Learning (em desenvolvimento)

## 🏗️ Arquitetura

O projeto segue arquitetura **MVVM (Model-View-ViewModel)** com separação clara de responsabilidades:

```
app/src/main/java/com/gustavofigura/colorvision/
├── bluetooth/              # Gerenciamento Bluetooth
│   ├── BluetoothManager.kt
│   └── BluetoothState.kt
├── spectral/              # Processamento espectral
│   ├── SpectralPreProcessor.kt
│   └── ColorAnalyzer.kt
├── model/                 # Modelos de dados
│   └── SpectralData.kt
├── viewmodel/            # Lógica de apresentação
│   └── MainViewModel.kt
└── MainActivity.kt       # Interface do usuário
```

Para documentação detalhada da arquitetura, veja [ARCHITECTURE.md](ARCHITECTURE.md).

## ✨ Funcionalidades

- ✅ Conexão Bluetooth com HC-06/HC-05
- ✅ Recepção de dados espectrais (1546 valores de 16-bit)
- ✅ Pré-processamento de dados (normalização, detecção de picos)
- ✅ Análise de cores por regiões espectrais
- ✅ Suporte para TensorFlow Lite
- ✅ Interface intuitiva com preview visual da cor
- ✅ Cálculo de confiança da detecção

## 🔧 Tecnologias

- **Linguagem**: Kotlin
- **UI**: Views XML + Material Design
- **Arquitetura**: MVVM
- **Reatividade**: Kotlin Coroutines + StateFlow
- **ML**: TensorFlow Lite
- **Comunicação**: Bluetooth Classic (SPP)
- **Min SDK**: 29 (Android 10)
- **Target SDK**: 35

## 📦 Dependências Principais

```gradle
// ViewModel e Lifecycle
androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0
androidx.lifecycle:lifecycle-runtime-ktx:2.7.0

// Coroutines
org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3

// TensorFlow Lite
org.tensorflow:tensorflow-lite:2.14.0
org.tensorflow:tensorflow-lite-support:0.4.4
```

## 🚀 Como Usar

### Pré-requisitos

1. **Hardware necessário**:
   - Módulo Bluetooth HC-06 ou HC-05
   - Microcontrolador STM32 com sensor espectral AS7341
   - Smartphone Android com Bluetooth

2. **Permissões**:
   - Bluetooth (BLUETOOTH_CONNECT, BLUETOOTH_SCAN para Android 12+)
   - Localização (ACCESS_FINE_LOCATION para Android 10-11)

### Executando o App

1. Clone o repositório
2. Abra no Android Studio
3. Compile e execute
4. Pareie o dispositivo HC-06 nas configurações Bluetooth do Android
5. Abra o app e clique em "Conectar"
6. Pressione longo no botão "Conectar" para solicitar dados manualmente

## 🤖 Integração TensorFlow Lite

### Passo a Passo

1. **Treine seu modelo** com dados espectrais rotulados
2. **Converta para TensorFlow Lite**:
   ```python
   import tensorflow as tf

   converter = tf.lite.TFLiteConverter.from_keras_model(model)
   tflite_model = converter.convert()

   with open('color_model.tflite', 'wb') as f:
       f.write(tflite_model)
   ```

3. **Adicione ao projeto**:
   - Crie pasta: `app/src/main/assets/`
   - Copie `color_model.tflite` para esta pasta

4. **Use no app**:
   ```kotlin
   viewModel.loadTFLiteModel("color_model.tflite")
   viewModel.setAnalysisMode(ColorAnalyzer.AnalysisMode.TENSORFLOW_LITE)
   ```

## 📊 Dados Técnicos

### Formato de Comunicação

- **Protocolo**: Serial Port Profile (SPP) via Bluetooth
- **Tamanho de dados**: 3092 bytes (1546 valores × 2 bytes)
- **Formato**: MSB-LSB (Big Endian)
- **Comando**: Caractere 'b' para solicitar dados

### Processamento Espectral

```kotlin
// 1. Parse de bytes brutos
val spectralData = preProcessor.parseRawData(rawBytes)

// 2. Pré-processamento
val processedData = preProcessor.preProcess(spectralData)
// - Normalização (0-1)
// - Detecção de picos
// - Cálculo de estatísticas

// 3. Análise
val colorResult = analyzer.analyze(spectralData, processedData)
```

## 📈 Melhorias Recentes

**Commit**: `26c8c36` - Refatoração completa da arquitetura

- ✅ MainActivity reduzida de 595 para 281 linhas (-53%)
- ✅ Separação em 9 componentes modulares
- ✅ Estados reativos com StateFlow
- ✅ Suporte completo a TensorFlow Lite
- ✅ Documentação completa

Veja o [RELATORIO_REFATORACAO.md](RELATORIO_REFATORACAO.md) para detalhes.

## 🗺️ Roadmap

### ✅ Concluído
- [x] Arquitetura MVVM
- [x] Comunicação Bluetooth
- [x] Pré-processamento espectral
- [x] Análise por regiões
- [x] Infraestrutura TensorFlow Lite

### 🚧 Em Desenvolvimento
- [ ] Modelo ML treinado
- [ ] Testes unitários
- [ ] Testes de integração

### 📋 Planejado
- [ ] Histórico de medições (Room Database)
- [ ] Gráfico do espectro (MPAndroidChart)
- [ ] Exportação de dados (CSV/JSON)
- [ ] Sistema de calibração
- [ ] Modo offline

## 📄 Licença

Este projeto é desenvolvido para fins educacionais e de pesquisa.

## 👥 Autores

- **Desenvolvedor**: Gustavo Figura
- **Refatoração**: Claude AI (Anthropic)

## 📞 Contato

Para dúvidas ou sugestões, abra uma issue no GitHub.

---

**Branch Atual**: `claude/analyze-me-011CUPDSViXwidUQ9fE6tuKt`

Desenvolvido com ❤️ usando Android + Kotlin + TensorFlow Lite
