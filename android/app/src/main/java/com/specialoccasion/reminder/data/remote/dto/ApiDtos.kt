package com.specialoccasion.reminder.data.remote.dto

import com.google.gson.annotations.SerializedName

data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class ForgotPasswordRequest(
    val email: String
)

data class ForgotPasswordResponse(
    val message: String
)

data class UserDto(
    val id: Int,
    val name: String,
    val email: String,
    @SerializedName("created_at") val createdAt: String
)

data class TokenResponse(
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("token_type") val tokenType: String,
    val user: UserDto
)

data class EventCreateRequest(
    val title: String,
    val description: String,
    @SerializedName("event_date") val eventDate: String,
    val category: String,
    @SerializedName("photo_base64") val photoBase64: String? = null
)

data class EventDto(
    val id: Int,
    @SerializedName("user_id") val userId: Int,
    val title: String,
    val description: String?,
    @SerializedName("event_date") val eventDate: String,
    val category: String,
    @SerializedName("photo_base64") val photoBase64: String? = null,
    @SerializedName("created_at") val createdAt: String
)

data class LocationCreateRequest(
    val latitude: Double,
    val longitude: Double,
    @SerializedName("place_name") val placeName: String,
    @SerializedName("recorded_at") val recordedAt: String? = null
)

data class LocationDto(
    val id: Int,
    @SerializedName("user_id") val userId: Int,
    val latitude: Double,
    val longitude: Double,
    val coordinates: String,
    @SerializedName("place_name") val placeName: String,
    @SerializedName("recorded_at") val recordedAt: String,
    @SerializedName("recorded_date") val recordedDate: String
)

data class LocationCreateResponse(
    val inserted: Boolean,
    val detail: String,
    val location: LocationDto
)
