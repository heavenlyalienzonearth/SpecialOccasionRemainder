package com.specialoccasion.reminder.ui.locations

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import com.specialoccasion.reminder.data.local.entity.LocationEntity
import com.specialoccasion.reminder.data.repository.OccasionRepository
import com.specialoccasion.reminder.data.repository.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LocationsViewModel @Inject constructor(
    private val repository: OccasionRepository
) : ViewModel() {

    private val _selectedDate = MutableLiveData<String>()
    val selectedDate: LiveData<String> = _selectedDate

    val locations: LiveData<List<LocationEntity>> = _selectedDate.switchMap { date ->
        repository.observeLocationsForDate(date).asLiveData()
    }

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    fun setDate(date: String) {
        _selectedDate.value = date
        refreshLocations(date)
    }

    fun refreshLocations(date: String) {
        _isLoading.value = true
        viewModelScope.launch {
            val result = repository.refreshLocationsForDate(date)
            _isLoading.value = false
            if (result is Resource.Error) {
                _errorMessage.value = result.message
            }
        }
    }

    fun getTrackingIntervalMinutes(): Int = repository.getTrackingIntervalMinutes()

    fun setTrackingIntervalMinutes(minutes: Int) = repository.setTrackingIntervalMinutes(minutes)

    fun isTrackingEnabled(): Boolean = repository.isTrackingEnabled()

    fun setTrackingEnabled(enabled: Boolean) = repository.setTrackingEnabled(enabled)

    fun clearError() {
        _errorMessage.value = null
    }
}
