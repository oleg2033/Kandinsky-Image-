package ru.kandinsky.generator.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

@Entity(tableName = "generations")
data class GenerationEntity(
    @PrimaryKey val id: String,          // task_id
    val mode: String,                    // simple | advanced | edit | upscale
    val prompt: String?,
    val resolution: String?,
    val beautificator: String?,
    val censor: Boolean?,
    val upscale: Int?,
    val creativity: Int?,
    val status: String,                  // new | processing | done | fail
    val reason: String?,
    val localImagePaths: String,         // JSON-массив путей
    val createdAt: Long,
    val completedAt: Long?
)

/** Разбор JSON-массива путей из GenerationEntity.localImagePaths. */
fun GenerationEntity.imagePathList(gson: Gson = Gson()): List<String> {
    if (localImagePaths.isBlank()) return emptyList()
    return runCatching {
        val type = object : TypeToken<List<String>>() {}.type
        gson.fromJson<List<String>>(localImagePaths, type) ?: emptyList()
    }.getOrDefault(emptyList())
}
