package com.specialoccasion.reminder.ui.locations

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.specialoccasion.reminder.data.local.entity.LocationEntity
import com.specialoccasion.reminder.databinding.ActivityLocationsBinding
import com.specialoccasion.reminder.databinding.DialogLocationDetailsBinding
import com.specialoccasion.reminder.location.LocationTrackingService
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@AndroidEntryPoint
class LocationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLocationsBinding
    private val viewModel: LocationsViewModel by viewModels()
    private val adapter = LocationGridAdapter { location ->
        showLocationDetailsPopup(location)
    }
    private val selectedCal = Calendar.getInstance()

    private val requestLocationPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted && viewModel.isTrackingEnabled()) {
                LocationTrackingService.start(this)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLocationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnRefreshLocations.setOnClickListener {
            ensureLocationPermissionAndStart()
            updateSelectedDate()
        }

        binding.rvLocations.layoutManager = GridLayoutManager(this, 2)
        binding.rvLocations.adapter = adapter

        setupControls()
        observeViewModel()
        ensureLocationPermissionAndStart()
        updateSelectedDate()
    }

    private fun ensureLocationPermissionAndStart() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (hasFine || hasCoarse) {
            if (viewModel.isTrackingEnabled()) {
                LocationTrackingService.start(this)
            }
        } else {
            requestLocationPermissions.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun setupControls() {
        binding.btnPickDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    selectedCal.set(year, month, dayOfMonth)
                    updateSelectedDate()
                },
                selectedCal.get(Calendar.YEAR),
                selectedCal.get(Calendar.MONTH),
                selectedCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        updateIntervalLabel()
        binding.btnChangeInterval.setOnClickListener {
            val options = arrayOf("1 minute", "2 minutes (Default)", "5 minutes", "10 minutes", "15 minutes")
            val values = intArrayOf(1, 2, 5, 10, 15)
            AlertDialog.Builder(this)
                .setTitle("Location Tracking Interval")
                .setItems(options) { _, which ->
                    viewModel.setTrackingIntervalMinutes(values[which])
                    updateIntervalLabel()
                    if (viewModel.isTrackingEnabled()) {
                        LocationTrackingService.start(this)
                    }
                }
                .show()
        }

        binding.switchTracking.isChecked = viewModel.isTrackingEnabled()
        binding.switchTracking.setOnCheckedChangeListener { _, isChecked ->
            viewModel.setTrackingEnabled(isChecked)
            if (isChecked) {
                LocationTrackingService.start(this)
            } else {
                LocationTrackingService.stop(this)
            }
        }
    }

    private fun updateIntervalLabel() {
        val mins = viewModel.getTrackingIntervalMinutes()
        binding.tvTrackingInterval.text = "Tracking every $mins min when moving"
    }

    private fun updateSelectedDate() {
        val apiDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val displayDateFormat = SimpleDateFormat("EEE, MMM dd, yyyy", Locale.getDefault())
        binding.tvSelectedDate.text = displayDateFormat.format(selectedCal.time)
        viewModel.setDate(apiDateFormat.format(selectedCal.time))
    }

    private fun observeViewModel() {
        viewModel.locations.observe(this) { list ->
            adapter.submitList(list)
            val empty = list.isEmpty()
            binding.tvEmptyLocations.visibility = if (empty) View.VISIBLE else View.GONE
            binding.rvLocations.visibility = if (empty) View.GONE else View.VISIBLE
        }

        viewModel.isLoading.observe(this) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        }

        viewModel.errorMessage.observe(this) { msg ->
            if (!msg.isNullOrBlank()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                viewModel.clearError()
            }
        }
    }

    private fun showLocationDetailsPopup(location: LocationEntity) {
        val popupBinding = DialogLocationDetailsBinding.inflate(layoutInflater)
        popupBinding.tvPopupPlaceName.text = location.placeName
        popupBinding.tvPopupDateTime.text = "Visited: ${formatDisplayDateTime(location.recordedAt)}"
        popupBinding.tvPopupCoordinates.text =
            "Coordinates: ${location.coordinates}\nLatitude: ${location.latitude}\nLongitude: ${location.longitude}"

        val dialog = AlertDialog.Builder(this)
            .setView(popupBinding.root)
            .setCancelable(true)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        popupBinding.btnCloseLocationPopup.setOnClickListener {
            dialog.dismiss()
        }

        popupBinding.btnOpenInMaps.setOnClickListener {
            val label = Uri.encode(location.placeName)
            val geoUri = Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}($label)")
            val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
            if (mapIntent.resolveActivity(packageManager) != null) {
                startActivity(mapIntent)
            } else {
                val webUri = Uri.parse("https://maps.google.com/?q=${location.latitude},${location.longitude}")
                startActivity(Intent(Intent.ACTION_VIEW, webUri))
            }
        }

        dialog.show()
    }

    private fun formatDisplayDateTime(isoDateTime: String): String {
        val cleaned = isoDateTime.substringBefore(".").substringBefore("Z")
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        val formatter = SimpleDateFormat("EEE, MMM dd, yyyy • HH:mm a", Locale.getDefault())
        return runCatching {
            parser.parse(cleaned)?.let { formatter.format(it) }
        }.getOrNull() ?: isoDateTime
    }
}
