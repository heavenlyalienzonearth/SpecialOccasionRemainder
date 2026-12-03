package com.specialoccasion.reminder.ui.locations

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.specialoccasion.reminder.databinding.ActivityLocationsBinding
import com.specialoccasion.reminder.location.LocationTrackingService
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@AndroidEntryPoint
class LocationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLocationsBinding
    private val viewModel: LocationsViewModel by viewModels()
    private val adapter = LocationGridAdapter()
    private val selectedCal = Calendar.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLocationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }

        binding.rvLocations.layoutManager = GridLayoutManager(this, 2)
        binding.rvLocations.adapter = adapter

        setupControls()
        observeViewModel()
        updateSelectedDate()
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
}
