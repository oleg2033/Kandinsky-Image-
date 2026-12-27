package ru.kandinsky.generator

import android.app.Application
import androidx.room.Room
import com.google.gson.GsonBuilder
import ru.kandinsky.generator.data.local.AppDatabase
import ru.kandinsky.generator.data.prefs.TokenStore
import ru.kandinsky.generator.data.remote.ApiClient
import ru.kandinsky.generator.data.remote.GigaChatTokenProvider
import ru.kandinsky.generator.data.repository.GenerationRepository

class KandinskyApp : Application() {

    lateinit var tokenStore: TokenStore
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var repository: GenerationRepository
        private set

    override fun onCreate() {
        super.onCreate()
        tokenStore = TokenStore(this)
        database = Room.databaseBuilder(this, AppDatabase::class.java, "kandinsky.db").build()
        val api = ApiClient.create(this) { tokenStore.token.value }
        val gigaChatApi = ApiClient.createGigaChat(this)
        val gigaChatTokens = GigaChatTokenProvider(this) { tokenStore.token.value }
        repository = GenerationRepository(
            context = this,
            api = api,
            gigaChatApi = gigaChatApi,
            gigaChatTokens = gigaChatTokens,
            dao = database.generationDao(),
            gson = GsonBuilder().create()
        )
    }
}
