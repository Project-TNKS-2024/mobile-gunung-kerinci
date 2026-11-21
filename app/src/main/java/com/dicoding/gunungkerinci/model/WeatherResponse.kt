package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class WeatherResponse (
    val latitude: Double?,
    val longitude: Double?,
    val elevation: Double?,
    val timezone: String?,

    @SerializedName("current")
    val current: CurrentWeather?,

    @SerializedName("hourly")
    val hourly: HourlyWeather?,

    @SerializedName("daily")
    val daily: DailyWeather?
)

data class CurrentWeather(
    val time: String?,

    @SerializedName("temperature_2m")
    val temperature: Double?,

    @SerializedName("relative_humidity_2m")
    val humidity: Int?,

    @SerializedName("apparent_temperature")
    val apparentTemperature: Double?,

    val precipitation: Double?,

    @SerializedName("weather_code")
    val weatherCode: Int?,

    @SerializedName("wind_speed_10m")
    val windSpeed: Double?
)

data class HourlyWeather(
    val time: List<String>?,

    @SerializedName("temperature_2m")
    val temperature: List<Double>?,

    @SerializedName("precipitation_probability")
    val precipitationProbability: List<Int>?,

    @SerializedName("weather_code")
    val weatherCode: List<Int>?,

    @SerializedName("wind_speed_10m")
    val windSpeed: List<Double>?
)

data class DailyWeather(
    val time: List<String>?,

    @SerializedName("weather_code")
    val weatherCode: List<Int>?,

    @SerializedName("temperature_2m_max")
    val temperatureMax: List<Double>?,

    @SerializedName("temperature_2m_min")
    val temperatureMin: List<Double>?,

    @SerializedName("precipitation_probability_max")
    val precipitationProbabilityMax: List<Int>?,

    @SerializedName("precipitation_sum")
    val precipitationSum: List<Double>?,

    @SerializedName("wind_speed_10m_max")
    val windSpeedMax: List<Double>?
)