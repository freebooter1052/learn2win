package com.learn2win.ai

import kotlinx.serialization.json.JsonObject

/** Something the student gave us to learn from. */
sealed interface Material {
    class Pdf(val name: String, val bytes: ByteArray) : Material
    class Image(val name: String, val mediaType: String, val bytes: ByteArray) : Material
    class Text(val text: String) : Material
}

enum class Effort { LOW, MEDIUM, HIGH }

/**
 * The only thing the tutor needs from an AI provider: answer in JSON that fits [schema].
 * Implement this to add another provider. Calls block, so run them off the main thread.
 */
fun interface Model {
    fun ask(system: String, material: List<Material>, prompt: String, schema: JsonObject, effort: Effort): String
}

/** A failure with a message written for the student. */
class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)
