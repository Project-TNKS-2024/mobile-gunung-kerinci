
package com.dicoding.gunungkerinci.network

import com.dicoding.gunungkerinci.model.WeatherResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

interface WeatherApiService {

    @GET("v1/forecast")
    suspend fun getWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String,
        @Query("hourly") hourly: String,
        @Query("daily") daily: String,
        @Query("timezone") timezone: String = "Asia/Jakarta",
        @Query("forecast_days") forecastDays: Int = 7
    ): Response<WeatherResponse>
}
