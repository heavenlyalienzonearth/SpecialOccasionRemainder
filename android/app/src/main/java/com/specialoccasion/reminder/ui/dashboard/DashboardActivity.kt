package com.specialoccasion.reminder.ui.dashboard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Base64
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.specialoccasion.reminder.databinding.ActivityDashboardBinding
import com.specialoccasion.reminder.databinding.DialogUpcomingReminderBinding
import com.specialoccasion.reminder.databinding.DialogWishPreviewBinding
import com.specialoccasion.reminder.location.LocationTrackingService
import com.specialoccasion.reminder.notifications.ReminderNotificationHelper
import com.specialoccasion.reminder.notifications.ReminderWorker
import com.specialoccasion.reminder.ui.auth.LoginActivity
import com.specialoccasion.reminder.ui.locations.LocationsActivity
import com.specialoccasion.reminder.utils.WishCardGenerator
import dagger.hilt.android.AndroidEntryPoint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@AndroidEntryPoint
class DashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDashboardBinding
    private val viewModel: DashboardViewModel by viewModels()
    private val adapter = EventGridAdapter(
        onItemClick = { event -> startEditingEvent(event) },
        onHideClick = { event -> viewModel.hideEvent(event.id) },
        onWishCardClick = { event -> showWishCardPreview(event) }
    )
    private var editingEventId: Int? = null
    private var selectedPhotoBase64: String? = null
    private var selectedMonthFilter: Int? = null // null = All, 1 = Next 1 Month, 2 = Next 2 Months
    private var currentKeyword: String = ""
    private var activePopupDialog: AlertDialog? = null

    private val pickPhotoLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                loadOriginalPhotoFromUri(uri)
            }
        }

    private val handler = Handler(Looper.getMainLooper())
    private val reminderCheckRunnable = object : Runnable {
        override fun run() {
            checkAndShowUpcomingReminders()
            val intervalMs = if (TESTING_MODE) TESTING_INTERVAL_MS else PRODUCTION_INTERVAL_MS
            handler.postDelayed(this, intervalMs)
        }
    }

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            requestLocationTrackingIfNeeded()
        }

    private val requestLocationPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                LocationTrackingService.start(this)
            } else {
                Toast.makeText(
                    this,
                    "Location permission is required to track visited places.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val categories = listOf(
        "Birthday",
        "Anniversary",
        "Wedding",
        "Engagement",
        "Graduation",
        "Baby Shower",
        "Housewarming",
        "Retirement",
        "Promotion",
        "Festival",
        "Holiday",
        "Other"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHeader()
        setupForm()
        setupGrid()
        observeViewModel()
        requestNotificationsThenLocation()
        ReminderWorker.scheduleEveryFourHours(this)

        viewModel.refreshEvents()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(reminderCheckRunnable)
        handler.postDelayed(reminderCheckRunnable, if (TESTING_MODE) 2_000L else PRODUCTION_INTERVAL_MS)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(reminderCheckRunnable)
    }

    private fun setupHeader() {
        val now = Date()
        val dayFormat = SimpleDateFormat("EEEE", Locale.getDefault())
        val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        val timeFormat = SimpleDateFormat("HH:mm a", Locale.getDefault())
        val name = viewModel.getUserName()
        binding.tvWelcomeHeader.text = "Welcome, $name!"
        binding.tvDateTimeHeader.text = "${dayFormat.format(now)}, ${dateFormat.format(now)} • ${timeFormat.format(now)}"

        binding.btnLogout.setOnClickListener {
            LocationTrackingService.stop(this)
            viewModel.logout {
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }
        }

        binding.btnLocations.setOnClickListener {
            startActivity(Intent(this, LocationsActivity::class.java))
        }
    }

    private fun setupForm() {
        binding.layoutFormToggle.setOnClickListener {
            val isCurrentlyVisible = binding.cardEventForm.visibility == View.VISIBLE
            setFormExpanded(!isCurrentlyVisible)
        }

        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, categories).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        binding.spinnerCategory.adapter = spinnerAdapter

        binding.btnUploadPhoto.setOnClickListener {
            pickPhotoLauncher.launch("image/*")
        }

        binding.btnRemovePhoto.setOnClickListener {
            clearSelectedPhoto()
        }

        binding.btnSave.setOnClickListener {
            val title = binding.etEventTitle.text?.toString().orEmpty().trim()
            val message = binding.etEventMessage.text?.toString().orEmpty().trim()
            val category = binding.spinnerCategory.selectedItem?.toString() ?: "Birthday"
            val formattedDate = String.format(
                Locale.US,
                "%04d-%02d-%02d",
                binding.datePicker.year,
                binding.datePicker.month + 1,
                binding.datePicker.dayOfMonth
            )

            if (title.isEmpty()) {
                binding.etEventTitle.error = "Title is required"
                return@setOnClickListener
            }

            val currentEditId = editingEventId
            if (currentEditId != null) {
                viewModel.updateEvent(currentEditId, title, message, formattedDate, category, selectedPhotoBase64)
            } else {
                viewModel.saveEvent(title, message, formattedDate, category, selectedPhotoBase64)
            }
            resetForm()
        }

        binding.btnReset.setOnClickListener {
            resetForm()
        }
    }

    private fun setFormExpanded(expanded: Boolean) {
        binding.cardEventForm.visibility = if (expanded) View.VISIBLE else View.GONE
        binding.ivFormToggleIcon.animate()
            .rotation(if (expanded) 180f else 0f)
            .setDuration(200)
            .start()
    }

    private fun startEditingEvent(event: com.specialoccasion.reminder.data.local.entity.EventEntity) {
        editingEventId = event.id
        setFormExpanded(true)
        binding.tvFormTitle.text = "Edit Special Occasion"
        binding.btnSave.text = "Update"
        binding.etEventTitle.setText(event.title)
        binding.etEventMessage.setText(event.description)

        val categoryIndex = categories.indexOfFirst { it.equals(event.category, ignoreCase = true) }
        binding.spinnerCategory.setSelection(if (categoryIndex >= 0) categoryIndex else 0)

        val parts = event.eventDate.split("-")
        if (parts.size == 3) {
            val year = parts[0].toIntOrNull()
            val month = parts[1].toIntOrNull()
            val day = parts[2].toIntOrNull()
            if (year != null && month != null && day != null) {
                binding.datePicker.updateDate(year, month - 1, day)
            }
        }
        setPhotoFromBase64(event.photoBase64)
        binding.appBarLayout.setExpanded(true, true)
    }

    private fun loadOriginalPhotoFromUri(uri: Uri) {
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            Toast.makeText(this, "Could not read selected image.", Toast.LENGTH_SHORT).show()
            return
        }
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        setPhotoFromBase64(base64)
    }

    private fun setPhotoFromBase64(base64: String?) {
        selectedPhotoBase64 = base64
        if (base64.isNullOrBlank()) {
            binding.ivSelectedPhotoPreview.setImageDrawable(null)
            binding.ivSelectedPhotoPreview.visibility = View.GONE
            binding.btnRemovePhoto.visibility = View.GONE
            return
        }
        val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
        val bitmap = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        if (bitmap != null) {
            binding.ivSelectedPhotoPreview.setImageBitmap(bitmap)
            binding.ivSelectedPhotoPreview.visibility = View.VISIBLE
            binding.btnRemovePhoto.visibility = View.VISIBLE
        }
    }

    private fun clearSelectedPhoto() {
        setPhotoFromBase64(null)
    }

    private fun resetForm() {
        editingEventId = null
        clearSelectedPhoto()
        binding.tvFormTitle.text = getString(com.specialoccasion.reminder.R.string.event_form_title)
        binding.btnSave.text = getString(com.specialoccasion.reminder.R.string.save_button)
        binding.etEventTitle.text?.clear()
        binding.etEventMessage.text?.clear()
        binding.spinnerCategory.setSelection(0)
        val today = Calendar.getInstance()
        binding.datePicker.updateDate(
            today.get(Calendar.YEAR),
            today.get(Calendar.MONTH),
            today.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun setupGrid() {
        binding.rvEvents.layoutManager = GridLayoutManager(this, 2)
        binding.rvEvents.adapter = adapter

        binding.etSearchKeyword.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentKeyword = s?.toString().orEmpty().trim()
                submitFilteredEvents()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.chipAll.setOnClickListener {
            selectedMonthFilter = null
            if (!binding.etSearchKeyword.text.isNullOrEmpty()) {
                binding.etSearchKeyword.text?.clear()
            } else {
                submitFilteredEvents()
            }
        }

        binding.chipNext1Month.setOnClickListener {
            selectedMonthFilter = 1
            submitFilteredEvents()
        }

        binding.chipNext2Months.setOnClickListener {
            selectedMonthFilter = 2
            submitFilteredEvents()
        }
    }

    private fun observeViewModel() {
        viewModel.events.observe(this) {
            submitFilteredEvents()
        }
        viewModel.hiddenEventIds.observe(this) {
            submitFilteredEvents()
        }

        viewModel.isLoading.observe(this) { loading ->
            binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        }

        viewModel.statusMessage.observe(this) { msg ->
            if (!msg.isNullOrBlank()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                viewModel.clearStatusMessage()
            }
        }
    }

    private fun requestNotificationsThenLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestLocationTrackingIfNeeded()
        }
    }

    private fun requestLocationTrackingIfNeeded() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (hasFine || hasCoarse) {
            LocationTrackingService.start(this)
        } else {
            requestLocationPermissions.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun submitFilteredEvents() {
        val events = viewModel.events.value.orEmpty()
        val hiddenIds = viewModel.hiddenEventIds.value.orEmpty()
        val query = currentKeyword.lowercase(Locale.getDefault())

        val visibleEvents = events.filter { event ->
            if (event.id in hiddenIds) return@filter false

            val matchesDateRange = when (val months = selectedMonthFilter) {
                null -> true
                else -> ReminderNotificationHelper.isWithinNextMonths(event.eventDate, months)
            }
            if (!matchesDateRange) return@filter false

            if (query.isNotEmpty()) {
                event.title.lowercase(Locale.getDefault()).contains(query) ||
                    event.category.lowercase(Locale.getDefault()).contains(query) ||
                    event.description.lowercase(Locale.getDefault()).contains(query)
            } else {
                true
            }
        }

        adapter.submitList(visibleEvents)
        binding.tvEmptyState.visibility = if (visibleEvents.isEmpty()) View.VISIBLE else View.GONE
        binding.rvEvents.visibility = if (visibleEvents.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun checkAndShowUpcomingReminders() {
        val hiddenIds = viewModel.hiddenEventIds.value.orEmpty()
        val events = viewModel.events.value.orEmpty().filterNot { it.id in hiddenIds }
        val upcoming = ReminderNotificationHelper.filterUpcomingWithinTwoDays(events)
        if (upcoming.isEmpty()) return

        ReminderNotificationHelper.showUpcomingNotification(this, upcoming)
        showInAppReminderPopup(upcoming)
    }

    private fun showInAppReminderPopup(upcoming: List<com.specialoccasion.reminder.data.local.entity.EventEntity>) {
        if (activePopupDialog?.isShowing == true || isFinishing || isDestroyed) return

        val dialogBinding = DialogUpcomingReminderBinding.inflate(layoutInflater)
        dialogBinding.tvPopupDetails.text = upcoming.joinToString("\n\n") {
            "• ${it.title} (${it.category})\n  Date: ${it.eventDate}" +
                if (it.description.isNotBlank()) "\n  ${it.description}" else ""
        }

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .setCancelable(true)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        dialogBinding.btnClosePopup.setOnClickListener {
            dialog.dismiss()
        }

        activePopupDialog = dialog
        dialog.show()
    }

    private fun showWishCardPreview(event: com.specialoccasion.reminder.data.local.entity.EventEntity) {
        val bitmap = WishCardGenerator.generateWishBitmap(event)
        val previewBinding = DialogWishPreviewBinding.inflate(layoutInflater)
        previewBinding.ivWishPreview.setImageBitmap(bitmap)

        val dialog = AlertDialog.Builder(this)
            .setView(previewBinding.root)
            .setCancelable(true)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        var savedUri: android.net.Uri? = null

        previewBinding.btnCloseWishDialog.setOnClickListener {
            dialog.dismiss()
        }

        previewBinding.btnDownloadWishImage.setOnClickListener {
            val uri = savedUri ?: WishCardGenerator.saveBitmapToGallery(this, bitmap, event.title)
            savedUri = uri
            if (uri != null) {
                Toast.makeText(
                    this,
                    "Saved to Pictures/SpecialOccasionWishes!",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(this, "Could not save wish card.", Toast.LENGTH_SHORT).show()
            }
        }

        previewBinding.btnShareWishImage.setOnClickListener {
            val uri = savedUri ?: WishCardGenerator.saveBitmapToGallery(this, bitmap, event.title)
            savedUri = uri
            if (uri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "${event.title} - ${event.category}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, "Share Wish Card"))
            } else {
                Toast.makeText(this, "Could not prepare image for sharing.", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private companion object {
        // Set TESTING_MODE = false before Play Store release to use the 4-hour interval
        const val TESTING_MODE = true
        const val TESTING_INTERVAL_MS = 60_000L // 1 minute for testing
        const val PRODUCTION_INTERVAL_MS = 4 * 60 * 60 * 1000L // 4 hours
    }
}
