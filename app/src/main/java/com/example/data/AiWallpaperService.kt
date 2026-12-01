package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private const val TAG = "AiWallpaperService"

class AiWallpaperService(
    @Suppress("unused")
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    private val promptEnhancerModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash"
        )
    }

    private val promptEnhancerBackupModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite"
        )
    }

    private fun buildImageModel(modelName: String, aspectRatioLabel: String, includeImageConfig: Boolean) =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                if (includeImageConfig) {
                    imageConfig = ImageConfig.builder()
                        .setAspectRatio(mapAspectRatio(aspectRatioLabel))
                        .setImageSize(ImageSize.SIZE_1K)
                        .build()
                }
            }
        )

    private fun mapAspectRatio(label: String): AspectRatio = when (label) {
        "9:16" -> AspectRatio.PORTRAIT_9x16
        "3:4" -> AspectRatio.PORTRAIT_3x4
        "16:9" -> AspectRatio.LANDSCAPE_16x9
        else -> AspectRatio.SQUARE_1x1
    }

    suspend fun generateWallpaper(
        prompt: String,
        aspectRatio: String,
        engine: AiGenerationEngine
    ): Result<Bitmap> {
        val fullPrompt = "Create a crisp, high-contrast mobile wallpaper artwork with no text, watermarks, or borders: $prompt"
        return try {
            val bitmap = withTimeout(60_000L) {
                val configuredModel = buildImageModel(
                    modelName = engine.modelName,
                    aspectRatioLabel = aspectRatio,
                    includeImageConfig = true
                )
                val primaryResponse = try {
                    configuredModel.generateContent(fullPrompt)
                } catch (e: CancellationException) {
                    throw e
                } catch (configError: Exception) {
                    Log.w(TAG, "ImageConfig attempt failed for ${engine.modelName} (${configError.message}); retrying baseline config.")
                    val baselineModel = buildImageModel(
                        modelName = engine.modelName,
                        aspectRatioLabel = aspectRatio,
                        includeImageConfig = false
                    )
                    baselineModel.generateContent(fullPrompt)
                }
                primaryResponse.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
            }
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("${engine.label} did not return an image. Try refining your prompt."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini image generation timed out", e)
            Result.failure(IllegalStateException("Generation timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI image generation failed (${engine.modelName})", e)
            Result.failure(e)
        }
    }

    suspend fun enhancePrompt(rawIdea: String): Result<String> {
        val instruction = """
            Expand this short wallpaper idea into a vivid, rich 1-2 sentence visual prompt optimized for AI wallpaper generation.
            Specify lighting, atmosphere, color palette, surface texture, and clean mobile framing. Do not include resolution buzzwords like 8k or text/watermarks.
            Return only the improved prompt text with no quotes or preamble.
            Idea: $rawIdea
        """.trimIndent()
        return try {
            val text = withTimeout(35_000L) {
                promptEnhancerModel.generateContent(instruction).text?.trim()
            }
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                val fallbackText = withTimeout(25_000L) {
                    promptEnhancerBackupModel.generateContent(instruction).text?.trim()
                }
                if (!fallbackText.isNullOrBlank()) {
                    Result.success(fallbackText)
                } else {
                    Result.failure(IllegalStateException("Prompt enhancer returned an empty response."))
                }
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Prompt enhancement timed out", e)
            Result.failure(IllegalStateException("Prompt enhancement timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Prompt enhancement failed", e)
            Result.failure(e)
        }
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
