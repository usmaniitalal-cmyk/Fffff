package com.example.render

/**
 * Live initialization and asset-streaming status exposed by [FilamentShowroomView] so the UI can
 * paint immediately, show real progress while 3D assets load off the main thread, and present
 * actionable recovery options if the GPU driver or Filament reports an error.
 */
sealed interface RenderStatus {
  data object Initializing : RenderStatus

  data class Loading(
    val phase: String,
    val completed: Int,
    val total: Int,
  ) : RenderStatus {
    val progress: Float
      get() = if (total <= 0) 0f else (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
  }

  data object Ready : RenderStatus

  data class Error(
    val message: String,
    val detail: String? = null,
  ) : RenderStatus
}
