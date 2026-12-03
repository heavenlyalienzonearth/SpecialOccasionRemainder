package com.specialoccasion.reminder.data.remote

import com.specialoccasion.reminder.data.remote.dto.EventCreateRequest
import com.specialoccasion.reminder.data.remote.dto.EventDto
import com.specialoccasion.reminder.data.remote.dto.ForgotPasswordRequest
import com.specialoccasion.reminder.data.remote.dto.ForgotPasswordResponse
import com.specialoccasion.reminder.data.remote.dto.LocationCreateRequest
import com.specialoccasion.reminder.data.remote.dto.LocationCreateResponse
import com.specialoccasion.reminder.data.remote.dto.LocationDto
import com.specialoccasion.reminder.data.remote.dto.LoginRequest
import com.specialoccasion.reminder.data.remote.dto.RegisterRequest
import com.specialoccasion.reminder.data.remote.dto.TokenResponse
import com.specialoccasion.reminder.data.remote.dto.UserDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {
    @POST("register")
    suspend fun register(@Body request: RegisterRequest): Response<UserDto>

    @POST("login")
    suspend fun login(@Body request: LoginRequest): Response<TokenResponse>

    @POST("forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<ForgotPasswordResponse>

    @POST("events")
    suspend fun createEvent(@Body request: EventCreateRequest): Response<EventDto>

    @GET("events")
    suspend fun getEvents(): Response<List<EventDto>>

    @PUT("events/{event_id}")
    suspend fun updateEvent(
        @Path("event_id") eventId: Int,
        @Body request: EventCreateRequest
    ): Response<EventDto>

    @POST("locations")
    suspend fun recordLocation(@Body request: LocationCreateRequest): Response<LocationCreateResponse>

    @GET("locations")
    suspend fun getLocations(@Query("date") date: String? = null): Response<List<LocationDto>>
}
