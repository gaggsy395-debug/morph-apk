package com.example.playback.visualizer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioSpectrumFrame(
    val waveform: List<Float> = List(24) { 0f },
    val bands: List<Float> = List(16) { 0f },
    val rms: Float = 0f,
    val isActive: Boolean = false
)

object AudioSpectrumBus {
    private val _frames = MutableStateFlow(AudioSpectrumFrame())
    val frames: StateFlow<AudioSpectrumFrame> = _frames.asStateFlow()

    fun publish(frame: AudioSpectrumFrame) {
        _frames.value = frame
    }

    fun clear() {
        _frames.value = AudioSpectrumFrame()
    }
}
