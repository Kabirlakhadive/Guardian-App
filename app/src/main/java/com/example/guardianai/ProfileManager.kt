package com.example.guardianai

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class UserProfile(
    val name: String = "",
    val licenseNumber: String = "",
    val dob: String = "",
    val bloodGroup: String = "",
    val issueDate: String = "",
    val validity: String = "",
    val address: String = "",
    val organDonor: String = "",
    val contacts: List<EmergencyContact> = emptyList()
)

class ProfileManager(context: Context) {
    private val prefs = context.getSharedPreferences("guardian_profile", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun saveProfile(profile: UserProfile) {
        prefs.edit().apply {
            putString("name", profile.name)
            putString("licenseNumber", profile.licenseNumber)
            putString("dob", profile.dob)
            putString("bloodGroup", profile.bloodGroup)
            putString("issueDate", profile.issueDate)
            putString("validity", profile.validity)
            putString("address", profile.address)
            putString("organDonor", profile.organDonor)
            putString("contacts", gson.toJson(profile.contacts))
            putBoolean("is_registered", true)
            apply()
        }
    }

    fun getProfile(): UserProfile {
        val contactsJson = prefs.getString("contacts", null)
        val type = object : TypeToken<List<EmergencyContact>>() {}.type
        val contacts: List<EmergencyContact> = if (contactsJson != null) {
            gson.fromJson(contactsJson, type)
        } else {
            emptyList()
        }

        return UserProfile(
            name = prefs.getString("name", "") ?: "",
            licenseNumber = prefs.getString("licenseNumber", "") ?: "",
            dob = prefs.getString("dob", "") ?: "",
            bloodGroup = prefs.getString("bloodGroup", "") ?: "",
            issueDate = prefs.getString("issueDate", "") ?: "",
            validity = prefs.getString("validity", "") ?: "",
            address = prefs.getString("address", "") ?: "",
            organDonor = prefs.getString("organDonor", "") ?: "",
            contacts = contacts
        )
    }

    fun isRegistered(): Boolean {
        return prefs.getBoolean("is_registered", false)
    }

    fun clearProfile() {
        prefs.edit().clear().apply()
    }
}
