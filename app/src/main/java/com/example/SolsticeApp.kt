package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.diagnostics.AppErrorReporter
import com.example.diagnostics.DiagnosticSeverity
import com.example.render.gltf.ProceduralPbrTextures

/**
 * Application entry point installing crash diagnostics, Safe Mode recovery state,
 * and memory-pressure cache trimming so low-RAM emulators and devices stay responsive.
 */
class SolsticeApp : Application() {
  override fun onCreate() {
    super.onCreate()
    AppErrorReporter.init(this)
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
      ProceduralPbrTextures.clearCache()
      AppErrorReporter.record(
        severity = DiagnosticSeverity.WARNING,
        tag = "Memory",
        message = "Trimmed procedural texture cache (level=$level)",
      )
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    ProceduralPbrTextures.clearCache()
    AppErrorReporter.record(
      severity = DiagnosticSeverity.WARNING,
      tag = "Memory",
      message = "Low memory callback — cleared texture cache",
    )
  }
}
