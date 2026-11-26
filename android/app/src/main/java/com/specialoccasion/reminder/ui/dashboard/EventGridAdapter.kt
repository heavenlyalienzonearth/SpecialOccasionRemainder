package com.specialoccasion.reminder.ui.dashboard

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.specialoccasion.reminder.data.local.entity.EventEntity
import com.specialoccasion.reminder.databinding.ItemEventBinding

class EventGridAdapter(
    private val onItemClick: (EventEntity) -> Unit,
    private val onHideClick: (EventEntity) -> Unit,
    private val onWishCardClick: (EventEntity) -> Unit
) : ListAdapter<EventEntity, EventGridAdapter.EventViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EventViewHolder {
        val binding = ItemEventBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return EventViewHolder(binding, onItemClick, onHideClick, onWishCardClick)
    }

    override fun onBindViewHolder(holder: EventViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class EventViewHolder(
        private val binding: ItemEventBinding,
        private val onItemClick: (EventEntity) -> Unit,
        private val onHideClick: (EventEntity) -> Unit,
        private val onWishCardClick: (EventEntity) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: EventEntity) {
            binding.tvCategory.text = item.category
            binding.tvTitle.text = item.title
            binding.tvDate.text = item.eventDate
            binding.tvDescription.text = item.description.ifBlank { "No message" }

            binding.root.setOnClickListener { onItemClick(item) }
            binding.btnHideEvent.setOnClickListener { onHideClick(item) }
            binding.btnDownloadWish.setOnClickListener { onWishCardClick(item) }
        }
    }

    private companion object DiffCallback : DiffUtil.ItemCallback<EventEntity>() {
        override fun areItemsTheSame(oldItem: EventEntity, newItem: EventEntity): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: EventEntity, newItem: EventEntity): Boolean =
            oldItem == newItem
    }
}
