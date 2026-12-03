package com.specialoccasion.reminder.ui.locations

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.specialoccasion.reminder.data.local.entity.LocationEntity
import com.specialoccasion.reminder.databinding.ItemLocationBinding
import java.text.SimpleDateFormat
import java.util.Locale

class LocationGridAdapter(
    private val onItemClick: (LocationEntity) -> Unit
) : ListAdapter<LocationEntity, LocationGridAdapter.LocationViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LocationViewHolder {
        val binding = ItemLocationBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return LocationViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(holder: LocationViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class LocationViewHolder(
        private val binding: ItemLocationBinding,
        private val onItemClick: (LocationEntity) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: LocationEntity) {
            binding.tvPlaceName.text = item.placeName
            binding.tvVisitedTime.text = formatTime(item.recordedAt)
            binding.tvCoordinates.text = item.coordinates
            binding.root.setOnClickListener { onItemClick(item) }
        }

        private fun formatTime(isoDateTime: String): String {
            val cleaned = isoDateTime.substringBefore(".").substringBefore("Z")
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
            val formatter = SimpleDateFormat("HH:mm a", Locale.getDefault())
            return runCatching {
                parser.parse(cleaned)?.let { formatter.format(it) }
            }.getOrNull() ?: isoDateTime
        }
    }

    private companion object DiffCallback : DiffUtil.ItemCallback<LocationEntity>() {
        override fun areItemsTheSame(oldItem: LocationEntity, newItem: LocationEntity): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: LocationEntity, newItem: LocationEntity): Boolean =
            oldItem == newItem
    }
}
