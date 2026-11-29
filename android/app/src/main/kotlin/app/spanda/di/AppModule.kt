package app.spanda.di

import android.content.Context
import androidx.room.Room
import app.spanda.core.nlu.RuleEngine
import app.spanda.core.tools.ToolRegistry
import app.spanda.data.SpandaDao
import app.spanda.data.SpandaDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Lives as long as the process. Runs on the main thread. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): SpandaDatabase =
        Room.databaseBuilder(context, SpandaDatabase::class.java, "spanda.db").build()

    @Provides
    fun dao(database: SpandaDatabase): SpandaDao = database.dao()

    @Provides @Singleton
    fun toolRegistry(@ApplicationContext context: Context): ToolRegistry =
        ToolRegistry.fromJson(context.assets.open("tools.json").bufferedReader().use { it.readText() })

    @Provides @Singleton
    fun ruleEngine(@ApplicationContext context: Context): RuleEngine = RuleEngine.fromJson(
        listOf("en", "hi", "ne").map { language ->
            context.assets.open("nlu/$language.json").bufferedReader().use { it.readText() }
        },
    )

    @Provides @Singleton
    fun httpClient(): OkHttpClient = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
}
