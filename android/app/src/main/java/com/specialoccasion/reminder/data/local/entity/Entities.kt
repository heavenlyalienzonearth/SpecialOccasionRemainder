package com.specialoccasion.reminder.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val email: String
)

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey val id: Int,
    val userId: Int,
    val title: String,
    val description: String,
    val eventDate: String,
    val category: String,
    val photoBase64: String? = null
)
