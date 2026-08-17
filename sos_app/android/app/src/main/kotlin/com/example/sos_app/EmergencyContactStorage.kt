package com.example.sos_app

import android.content.Context
import android.util.Log
import org.json.JSONArray

data class EmergencyContact(
    val name: String,
    val phone: String
)

class EmergencyContactStorage(
    private val context: Context
) {

    companion object {

        private const val TAG =
            "EmergencyContactStorage"

        private const val PREFS_NAME =
            "FlutterSharedPreferences"

        private const val CONTACTS_KEY =
            "flutter.emergency_contacts_json"
    }

    fun getContacts(): List<EmergencyContact> {

        val contacts =
            mutableListOf<EmergencyContact>()

        try {

            val prefs =
                context.getSharedPreferences(
                    PREFS_NAME,
                    Context.MODE_PRIVATE
                )

            val json =
                prefs.getString(
                    CONTACTS_KEY,
                    null
                )

            if (json.isNullOrEmpty()) {

                Log.e(
                    TAG,
                    "No emergency contacts JSON found"
                )

                return contacts
            }

            Log.d(
                TAG,
                "Emergency contacts JSON found"
            )

            val jsonArray =
                JSONArray(json)

            for (i in 0 until jsonArray.length()) {

                val contact =
                    jsonArray.getJSONObject(i)

                val name =
                    contact.optString(
                        "name",
                        ""
                    )

                val phone =
                    contact.optString(
                        "phone",
                        ""
                    )

                if (phone.isNotEmpty()) {

                    contacts.add(
                        EmergencyContact(
                            name = name,
                            phone = phone
                        )
                    )
                }
            }

            Log.d(
                TAG,
                "Emergency contacts loaded: ${contacts.size}"
            )

        } catch (e: Exception) {

            Log.e(
                TAG,
                "Failed to read emergency contacts",
                e
            )
        }

        return contacts
    }
}