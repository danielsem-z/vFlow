package com.chaomixian.vflow.core.workflow.module.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.module.CustomEditorViewHolder
import com.chaomixian.vflow.core.module.ModuleUIProvider
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider

class LocationRangeCheckModuleUIProvider : ModuleUIProvider {

    private class EditorViewHolder(view: View) : CustomEditorViewHolder(view) {
        val latitudeInput: EditText = view.findViewById(R.id.input_latitude)
        val longitudeInput: EditText = view.findViewById(R.id.input_longitude)
        val radiusSlider: Slider = view.findViewById(R.id.slider_radius)
        val radiusText: TextView = view.findViewById(R.id.text_radius)
        val locationNameInput: EditText = view.findViewById(R.id.input_location_name)
        val getCurrentLocationButton: Button = view.findViewById(R.id.button_get_current_location)
    }

    override fun getHandledInputIds(): Set<String> {
        return setOf("latitude", "longitude", "radius", "location_name")
    }

    override fun createPreview(
        context: Context,
        parent: ViewGroup,
        step: ActionStep,
        allSteps: List<ActionStep>,
        onStartActivityForResult: ((Intent, (Int, Intent?) -> Unit) -> Unit)?
    ): View? = null

    override fun createEditor(
        context: Context,
        parent: ViewGroup,
        currentParameters: Map<String, Any?>,
        onParametersChanged: () -> Unit,
        onMagicVariableRequested: ((String) -> Unit)?,
        allSteps: List<ActionStep>?,
        onStartActivityForResult: ((Intent, (Int, Intent?) -> Unit) -> Unit)?
    ): CustomEditorViewHolder {
        val view = LayoutInflater.from(context).inflate(R.layout.partial_location_range_check_editor, parent, false)
        val holder = EditorViewHolder(view)

        val latitude = (currentParameters["latitude"] as? Number)?.toDouble() ?: 39.9042
        val longitude = (currentParameters["longitude"] as? Number)?.toDouble() ?: 116.4074
        val radius = (currentParameters["radius"] as? Number)?.toDouble() ?: 500.0
        val locationName = currentParameters["location_name"] as? String ?: ""

        holder.latitudeInput.setText(latitude.toString())
        holder.longitudeInput.setText(longitude.toString())
        holder.radiusSlider.value = radius.toFloat()
        holder.radiusText.text = "${radius.toInt()} meters"
        holder.locationNameInput.setText(locationName)

        holder.radiusSlider.addOnChangeListener { _, value, _ ->
            holder.radiusText.text = "${value.toInt()} meters"
            onParametersChanged()
        }
        holder.latitudeInput.setOnTextChangedListener(onParametersChanged)
        holder.longitudeInput.setOnTextChangedListener(onParametersChanged)
        holder.locationNameInput.setOnTextChangedListener(onParametersChanged)

        holder.getCurrentLocationButton.setOnClickListener {
            showLocationOptionsDialog(context, holder, onParametersChanged)
        }

        return holder
    }

    override fun readFromEditor(holder: CustomEditorViewHolder): Map<String, Any?> {
        val editorHolder = holder as EditorViewHolder
        return mapOf(
            "latitude" to (editorHolder.latitudeInput.text.toString().toDoubleOrNull() ?: 39.9042),
            "longitude" to (editorHolder.longitudeInput.text.toString().toDoubleOrNull() ?: 116.4074),
            "radius" to editorHolder.radiusSlider.value.toDouble(),
            "location_name" to editorHolder.locationNameInput.text.toString()
        )
    }

    private fun showLocationOptionsDialog(
        context: Context,
        holder: EditorViewHolder,
        onParametersChanged: () -> Unit
    ) {
        val options = mutableListOf("Use current location")
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val hasGps = locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)
        if (hasGps) {
            options.add("Use precise GPS location")
        }

        MaterialAlertDialogBuilder(context)
            .setTitle("Get location")
            .setItems(options.toTypedArray()) { _, which ->
                when (which) {
                    0 -> getCurrentLocation(context, holder, false, onParametersChanged)
                    1 -> getCurrentLocation(context, holder, true, onParametersChanged)
                }
            }
            .show()
    }

    private fun getCurrentLocation(
        context: Context,
        holder: EditorViewHolder,
        useGps: Boolean,
        onParametersChanged: () -> Unit
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            MaterialAlertDialogBuilder(context)
                .setTitle("Location permission needed")
                .setMessage("Grant the location permission first, then try again.")
                .setPositiveButton("Confirm", null)
                .show()
            return
        }

        try {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val provider = if (useGps && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                LocationManager.GPS_PROVIDER
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                LocationManager.NETWORK_PROVIDER
            } else {
                MaterialAlertDialogBuilder(context)
                    .setTitle("Could not get location")
                    .setMessage("Make sure location is on (GPS or network)")
                    .setPositiveButton("Confirm", null)
                    .show()
                return
            }

            val location = locationManager.getLastKnownLocation(provider)
            if (location != null) {
                holder.latitudeInput.setText(String.format("%.6f", location.latitude))
                holder.longitudeInput.setText(String.format("%.6f", location.longitude))
                onParametersChanged()

                MaterialAlertDialogBuilder(context)
                    .setTitle("Location obtained")
                    .setMessage(
                        "Current location:\nLatitude: ${String.format("%.6f", location.latitude)}\nLongitude: ${String.format("%.6f", location.longitude)}"
                    )
                    .setPositiveButton("Confirm", null)
                    .show()
            } else {
                MaterialAlertDialogBuilder(context)
                    .setTitle("Could not get location")
                    .setMessage("Try again later, or make sure location is on")
                    .setPositiveButton("Confirm", null)
                    .show()
            }
        } catch (_: SecurityException) {
            MaterialAlertDialogBuilder(context)
                .setTitle("Permission error")
                .setMessage("Missing location permission")
                .setPositiveButton("Confirm", null)
                .show()
        } catch (e: Exception) {
            MaterialAlertDialogBuilder(context)
                .setTitle("Error")
                .setMessage("Failed to get location: ${e.message}")
                .setPositiveButton("Confirm", null)
                .show()
        }
    }
}

private fun EditText.setOnTextChangedListener(callback: () -> Unit) {
    addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            callback()
        }
        override fun afterTextChanged(s: android.text.Editable?) = Unit
    })
}
