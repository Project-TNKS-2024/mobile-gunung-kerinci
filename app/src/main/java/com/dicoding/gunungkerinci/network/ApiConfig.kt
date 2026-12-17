package com.dicoding.gunungkerinci.network

import android.content.Context
import com.dicoding.gunungkerinci.pref.UserPreference
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiConfig {

    //private const val BASE_URL = "https://eticket-tnks.fst.unja.ac.id/"
    private const val BASE_URL = "http://192.168.212.51:8000/"

    fun getInvoiceUrl(bookingId: String): String {
        return "${BASE_URL}mobile/booking/$bookingId/struk"
    }

    fun getApiService(context: Context): ApiService {
        val logging = HttpLoggingInterceptor()
        logging.level = HttpLoggingInterceptor.Level.BODY
        logging.redactHeader("Authorization")

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

            .addInterceptor { chain ->
                val originalRequest = chain.request()
                val token = UserPreference(context).getToken()

                // Daftar endpoint publik yang tidak membutuhkan Bearer Token
                val publicEndpoints = setOf(
                    "/api/register",
                    "/api/login",
                    "/api/forgot-password",
                    "/api/reset-password",
                    "/api/auth/google/redirect"
                )

                val requestPath = originalRequest.url.encodedPath
                val isPublicEndpoint = requestPath in publicEndpoints

                val request = when {
                    // Endpoint publik tidak perlu membawa token lama
                    isPublicEndpoint -> {
                        originalRequest.newBuilder()
                            .removeHeader("Authorization")
                            .build()
                    }

                    // Endpoint privat menggunakan token jika tersedia
                    !token.isNullOrEmpty() &&
                            originalRequest.header("Authorization") == null -> {
                        originalRequest.newBuilder()
                            .addHeader("Authorization", "Bearer $token")
                            .build()
                    }

                    else -> originalRequest
                }

                chain.proceed(request)
            }

            .addInterceptor(logging)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()

        return retrofit.create(ApiService::class.java)
    }

    fun getImageUrl(src: String): String {
        if (src.startsWith("http://") ||
            src.startsWith("https://")
        ) {
            return src
        }

        return BASE_URL + src.trimStart('/')
    }
}
