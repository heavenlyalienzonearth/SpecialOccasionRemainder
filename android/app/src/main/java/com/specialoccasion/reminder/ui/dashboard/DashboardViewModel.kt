package com.specialoccasion.reminder.ui.dashboard

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.specialoccasion.reminder.data.local.entity.EventEntity
import com.specialoccasion.reminder.data.repository.OccasionRepository
import com.specialoccasion.reminder.data.repository.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: OccasionRepository
) : ViewModel() {

    val events: LiveData<List<EventEntity>> = repository.observeCachedEvents().asLiveData()

    private val _hiddenEventIds = MutableLiveData<Set<Int>>(repository.getHiddenEventIds())
    val hiddenEventIds: LiveData<Set<Int>> = _hiddenEventIds

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _statusMessage = MutableLiveData<String?>()
    val statusMessage: LiveData<String?> = _statusMessage

    fun getUserName(): String = repository.getUserName()

    fun refreshEvents() {
        _isLoading.value = true
        viewModelScope.launch {
            val result = repository.refreshEvents()
            _isLoading.value = false
            if (result is Resource.Error) {
                _statusMessage.value = result.message
            }
        }
    }

    fun saveEvent(
        title: String,
        description: String,
        eventDate: String,
        category: String,
        photoBase64: String?
    ) {
        if (title.isBlank()) {
            _statusMessage.value = "Please enter an occasion title."
            return
        }
        _isLoading.value = true
        viewModelScope.launch {
            when (
                val result = repository.createEvent(
                    title.trim(),
                    description.trim(),
                    eventDate,
                    category,
                    photoBase64
                )
            ) {
                is Resource.Success -> _statusMessage.value = "Occasion saved!"
                is Resource.Error -> _statusMessage.value = result.message
            }
            _isLoading.value = false
        }
    }

    fun updateEvent(
        eventId: Int,
        title: String,
        description: String,
        eventDate: String,
        category: String,
        photoBase64: String?
    ) {
        if (title.isBlank()) {
            _statusMessage.value = "Please enter an occasion title."
            return
        }
        _isLoading.value = true
        viewModelScope.launch {
            when (
                val result = repository.updateEvent(
                    eventId,
                    title.trim(),
                    description.trim(),
                    eventDate,
                    category,
                    photoBase64
                )
            ) {
                is Resource.Success -> _statusMessage.value = "Occasion updated!"
                is Resource.Error -> _statusMessage.value = result.message
            }
            _isLoading.value = false
        }
    }

    fun hideEvent(eventId: Int) {
        repository.hideEvent(eventId)
        _hiddenEventIds.value = repository.getHiddenEventIds()
        _statusMessage.value = "Occasion hidden from view."
    }

    fun logout(onComplete: () -> Unit) {
        viewModelScope.launch {
            repository.logout()
            onComplete()
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
