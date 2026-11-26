package com.specialoccasion.reminder.data.repository

import com.specialoccasion.reminder.data.local.AppDao
import com.specialoccasion.reminder.data.local.SessionManager
import com.specialoccasion.reminder.data.local.entity.EventEntity
import com.specialoccasion.reminder.data.local.entity.UserEntity
import com.specialoccasion.reminder.data.remote.ApiService
import com.specialoccasion.reminder.data.remote.dto.EventCreateRequest
import com.specialoccasion.reminder.data.remote.dto.ForgotPasswordRequest
import com.specialoccasion.reminder.data.remote.dto.LoginRequest
import com.specialoccasion.reminder.data.remote.dto.RegisterRequest
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton

sealed class Resource<out T> {
    data class Success<T>(val data: T) : Resource<T>()
    data class Error(val message: String) : Resource<Nothing>()
}

@Singleton
class OccasionRepository @Inject constructor(
    private val apiService: ApiService,
    private val appDao: AppDao,
    private val sessionManager: SessionManager
) {
    fun observeCachedEvents(): Flow<List<EventEntity>> {
        return appDao.observeAllEvents()
    }

    fun isLoggedIn(): Boolean = sessionManager.isLoggedIn()

    fun getUserName(): String = sessionManager.getUserName()

    suspend fun register(name: String, email: String, password: String): Resource<Unit> {
        return try {
            val response = apiService.register(RegisterRequest(name, email, password))
            if (response.isSuccessful) {
                Resource.Success(Unit)
            } else {
                Resource.Error(parseError(response))
            }
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Network error during registration")
        }
    }

    suspend fun login(email: String, password: String): Resource<Unit> {
        return try {
            val response = apiService.login(LoginRequest(email, password))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                sessionManager.saveSession(
                    token = body.accessToken,
                    userId = body.user.id,
                    userName = body.user.name,
                    userEmail = body.user.email
                )
                appDao.upsertUser(
                    UserEntity(
                        id = body.user.id,
                        name = body.user.name,
                        email = body.user.email
                    )
                )
                Resource.Success(Unit)
            } else {
                Resource.Error(parseError(response))
            }
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Network error during login")
        }
    }

    suspend fun forgotPassword(email: String): Resource<String> {
        return try {
            val response = apiService.forgotPassword(ForgotPasswordRequest(email))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Resource.Success(body.message)
            } else {
                Resource.Error(parseError(response))
            }
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Network error during password recovery")
        }
    }

    suspend fun refreshEvents(): Resource<Unit> {
        return try {
            val response = apiService.getEvents()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                appDao.clearAllEvents()
                appDao.insertEvents(
                    body.map {
                        EventEntity(
                            id = it.id,
                            userId = it.userId,
                            title = it.title,
                            description = it.description ?: "",
                            eventDate = it.eventDate,
                            category = it.category,
                            photoBase64 = it.photoBase64
                        )
                    }
                )
                Resource.Success(Unit)
            } else {
                Resource.Error(parseError(response))
            }
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Failed to load events")
        }
    }

    suspend fun createEvent(
        title: String,
        description: String,
        eventDate: String,
        category: String,
        photoBase64: String?
    ): Resource<Unit> {
        return try {
            val response = apiService.createEvent(
                EventCreateRequest(
                    title = title,
                    description = description,
                    eventDate = eventDate,
                    category = category,
                    photoBase64 = photoBase64
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                appDao.insertEvent(
                    EventEntity(
                        id = body.id,
                        userId = body.userId,
                        title = body.title,
                        description = body.description ?: "",
                        eventDate = body.eventDate,
                        category = body.category,
                        photoBase64 = body.photoBase64
                    )
                )
                Resource.Success(Unit)
            } else {
                Resource.Error(parseError(response))
            }
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Failed to save event")
        }
    }

    suspend fun updateEvent(
        eventId: Int,
        title: String,
        description: String,
        eventDate: String,
        category: String,
        photoBase64: String?
    ): Resource<Unit> {
        return try {
            val response = apiService.updateEvent(
                eventId,
                EventCreateRequest(
                    title = title,
                    description = description,
                    eventDate = eventDate,
                    category = category,
                    photoBase64 = photoBase64
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                appDao.insertEvent(
                    EventEntity(
                        id = body.id,
                        userId = body.userId,
                        title = body.title,
                        description = body.description ?: "",
                        eventDate = body.eventDate,
                        category = body.category,
                        photoBase64 = body.photoBase64
                    )
                )
                Resource.Success(Unit)
            } else {
                Resource.Error(parseError(response))
            }
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Failed to update event")
        }
    }

    fun hideEvent(eventId: Int) {
        sessionManager.hideEvent(eventId)
    }

    fun getHiddenEventIds(): Set<Int> = sessionManager.getHiddenEventIds()

    suspend fun logout() {
        appDao.clearAllEvents()
        appDao.clearUsers()
        sessionManager.clearSession()
    }

    private fun <T> parseError(response: Response<T>): String {
        return try {
            val raw = response.errorBody()?.string()
            if (!raw.isNullOrBlank()) {
                JSONObject(raw).optString("detail", "Request failed (${response.code()})")
            } else {
                "Request failed (${response.code()})"
            }
        } catch (_: Exception) {
            "Request failed (${response.code()})"
        }
    }
}
