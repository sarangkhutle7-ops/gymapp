package com.gymapp.core.network

import android.content.Context
import androidx.room.Room
import com.gymapp.BuildConfig
import com.gymapp.core.database.GymAppDatabase
import com.gymapp.core.database.PlanningCacheDao
import com.gymapp.core.database.ProfileCacheDao
import com.gymapp.core.database.WorkoutDraftDao
import com.gymapp.core.datastore.AppPreferencesStorage
import com.gymapp.core.datastore.SecureTokenStorage
import com.gymapp.data.remote.GymApiService
import com.gymapp.data.remote.dto.RefreshRequestDto
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Provider
import javax.inject.Singleton

class DebugBaseUrlInterceptor(
    private val appPrefs: AppPreferencesStorage,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (!BuildConfig.DEBUG) return chain.proceed(original)
        val overrideUrl = runBlocking { appPrefs.debugServerUrlFlow.first() }.toHttpUrlOrNull()
            ?: return chain.proceed(original)
        val rebuilt = original.url.newBuilder()
            .scheme(overrideUrl.scheme)
            .host(overrideUrl.host)
            .port(overrideUrl.port)
            .build()
        return chain.proceed(original.newBuilder().url(rebuilt).build())
    }
}

class AuthInterceptor(
    private val tokenStorage: SecureTokenStorage,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath
        if (path.endsWith("/auth/login") || path.endsWith("/auth/register") || path.endsWith("/auth/refresh")) {
            return chain.proceed(original)
        }
        val access = runBlocking { tokenStorage.getTokens()?.accessToken }
        val request = if (!access.isNullOrBlank()) {
            original.newBuilder()
                .header("Authorization", "Bearer $access")
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}

class TokenRefreshAuthenticator(
    private val tokenStorage: SecureTokenStorage,
    private val refreshApiProvider: Provider<GymApiService>,
) : Authenticator {
    private val refreshMutex = Mutex()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/refresh") || path.endsWith("/auth/login") || path.endsWith("/auth/register")) {
            return null
        }
        if (responseCount(response) >= 2) return null

        val newAccessToken = runBlocking {
            refreshMutex.withLock {
                val currentTokens = tokenStorage.getTokens() ?: return@withLock null
                val requestToken = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
                if (requestToken != null && requestToken != currentTokens.accessToken) {
                    return@withLock currentTokens.accessToken
                }

                val refreshResp = try {
                    refreshApiProvider.get().refresh(RefreshRequestDto(currentTokens.refreshToken))
                } catch (_: Exception) {
                    null
                }
                if (refreshResp != null) {
                    if (refreshResp.isSuccessful) {
                        val body = refreshResp.body()
                        if (body != null) {
                            tokenStorage.saveTokens(body.accessToken, body.refreshToken)
                            return@withLock body.accessToken
                        }
                    } else if (refreshResp.code() == 401 || refreshResp.code() == 403) {
                        // Only revoke local session when the server explicitly rejects the refresh token
                        tokenStorage.clearTokens()
                    }
                    // On 5xx/rate-limit, keep tokens so session survives transient cloud hiccups
                    null
                } else {
                    // Offline or timeout during refresh: preserve encrypted tokens for when connectivity returns
                    null
                }
            }
        } ?: return null

        return response.request.newBuilder()
            .header("Authorization", "Bearer $newAccessToken")
            .build()
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    @Named("refreshClient")
    fun provideRefreshOkHttpClient(appPrefs: AppPreferencesStorage): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(DebugBaseUrlInterceptor(appPrefs))
        .build()

    @Provides
    @Singleton
    @Named("refreshApi")
    fun provideRefreshApi(
        @Named("refreshClient") client: OkHttpClient,
        json: Json,
    ): GymApiService {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GymApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        tokenStorage: SecureTokenStorage,
        appPrefs: AppPreferencesStorage,
        @Named("refreshApi") refreshApiProvider: Provider<GymApiService>,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(DebugBaseUrlInterceptor(appPrefs))
            .addInterceptor(AuthInterceptor(tokenStorage))
            .authenticator(TokenRefreshAuthenticator(tokenStorage, refreshApiProvider))

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
            )
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideGymApiService(client: OkHttpClient, json: Json): GymApiService {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GymApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideRoomDatabase(@ApplicationContext context: Context): GymAppDatabase {
        return Room.databaseBuilder(context, GymAppDatabase::class.java, "apexmuscle.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideProfileCacheDao(db: GymAppDatabase): ProfileCacheDao = db.profileCacheDao()

    @Provides
    fun providePlanningCacheDao(db: GymAppDatabase): PlanningCacheDao = db.planningCacheDao()

    @Provides
    fun provideWorkoutDraftDao(db: GymAppDatabase): WorkoutDraftDao = db.workoutDraftDao()
}
