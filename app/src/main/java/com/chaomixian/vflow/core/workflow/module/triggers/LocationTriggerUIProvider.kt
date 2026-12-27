// 文件: main/java/com/chaomixian/vflow/core/workflow/module/triggers/LocationTriggerUIProvider.kt
// 描述: 位置触发器 UI 提供者，使用原生位置选择
package com.chaomixian.vflow.core.workflow.module.triggers

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.chaomixian.vflow.R
import com.chaomixian.vflow.core.module.CustomEditorViewHolder
import com.chaomixian.vflow.core.module.ModuleUIProvider
import com.chaomixian.vflow.core.workflow.model.ActionStep
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.slider.Slider
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class LocationTriggerUIProvider : ModuleUIProvider {

    private class EditorViewHolder(view: View) : CustomEditorViewHolder(view) {
        val chipGroup: ChipGroup = view.findViewById(R.id.chip_group_event)
        val chipEnter: Chip = view.findViewById(R.id.chip_enter)
        val chipExit: Chip = view.findViewById(R.id.chip_exit)

        val latitudeInput: EditText = view.findViewById(R.id.input_latitude)
        val longitudeInput: EditText = view.findViewById(R.id.input_longitude)
        val radiusSlider: Slider = view.findViewById(R.id.slider_radius)
        val radiusText: TextView = view.findViewById(R.id.text_radius)
        val locationNameInput: EditText = view.findViewById(R.id.input_location_name)
        val getCurrentLocationButton: Button = view.findViewById(R.id.button_get_current_location)
    }

    override fun getHandledInputIds(): Set<String> {
        return setOf("event", "latitude", "longitude", "radius", "location_name")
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
        val view = LayoutInflater.from(context).inflate(R.layout.partial_location_trigger_editor, parent, false)
        val holder = EditorViewHolder(view)

        // 恢复已有参数
        val event = currentParameters["event"] as? String ?: LocationTriggerModule.EVENT_ENTER
        val latitude = (currentParameters["latitude"] as? Number)?.toDouble() ?: 39.9042
        val longitude = (currentParameters["longitude"] as? Number)?.toDouble() ?: 116.4074
        val radius = (currentParameters["radius"] as? Number)?.toDouble() ?: 500.0
        val locationName = currentParameters["location_name"] as? String ?: ""

        // 设置事件选择
        if (event == LocationTriggerModule.EVENT_ENTER) {
            holder.chipEnter.isChecked = true
        } else {
            holder.chipExit.isChecked = true
        }

        // 设置坐标
        holder.latitudeInput.setText(latitude.toString())
        holder.longitudeInput.setText(longitude.toString())

        // 设置半径
        holder.radiusSlider.value = radius.toFloat()
        holder.radiusText.text = "${radius.toInt()} meters"

        // 设置位置名称
        holder.locationNameInput.setText(locationName)

        // 监听事件变化
        holder.chipGroup.setOnCheckedChangeListener { _, _ ->
            onParametersChanged()
        }

        // 监听半径变化
        holder.radiusSlider.addOnChangeListener { _, value, _ ->
            holder.radiusText.text = "${value.toInt()} meters"
            onParametersChanged()
        }

        // 监听文本输入变化
        holder.latitudeInput.setOnTextChangedListener {
            onParametersChanged()
        }
        holder.longitudeInput.setOnTextChangedListener {
            onParametersChanged()
        }
        holder.locationNameInput.setOnTextChangedListener {
            onParametersChanged()
        }

        // 获取当前位置按钮
        holder.getCurrentLocationButton.setOnClickListener {
            showLocationOptionsDialog(context, holder, onParametersChanged)
        }

        return holder
    }

    override fun readFromEditor(holder: CustomEditorViewHolder): Map<String, Any?> {
        val editorHolder = holder as EditorViewHolder

        val event = if (editorHolder.chipEnter.isChecked) {
            LocationTriggerModule.EVENT_ENTER
        } else {
            LocationTriggerModule.EVENT_EXIT
        }
        val latitude = editorHolder.latitudeInput.text.toString().toDoubleOrNull() ?: 39.9042
        val longitude = editorHolder.longitudeInput.text.toString().toDoubleOrNull() ?: 116.4074
        val radius = editorHolder.radiusSlider.value.toDouble()
        val locationName = editorHolder.locationNameInput.text.toString()

        return mapOf(
            "event" to event,
            "latitude" to latitude,
            "longitude" to longitude,
            "radius" to radius,
            "location_name" to locationName
        )
    }

    private fun showLocationOptionsDialog(context: Context, holder: EditorViewHolder, onParametersChanged: () -> Unit) {
        val options = mutableListOf("Use current location")

        // 检查是否可以使用GPSProvider
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val hasGPS = locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)

        if (hasGPS) {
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

    private fun getCurrentLocation(context: Context, holder: EditorViewHolder, useGPS: Boolean, onParametersChanged: () -> Unit) {
        // 检查权限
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

            // 优先使用 GPS，其次使用网络定位
            val provider = if (useGPS && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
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
                    .setMessage("Current location:\nLatitude: ${String.format("%.6f", location.latitude)}\nLongitude: ${String.format("%.6f", location.longitude)}")
                    .setPositiveButton("Confirm", null)
                    .show()
            } else {
                MaterialAlertDialogBuilder(context)
                    .setTitle("Could not get location")
                    .setMessage("Try again later, or make sure location is on")
                    .setPositiveButton("Confirm", null)
                    .show()
            }
        } catch (e: SecurityException) {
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

// 扩展函数：为 EditText 添加文本变化监听
private fun EditText.setOnTextChangedListener(callback: () -> Unit) {
    addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            callback()
        }
        override fun afterTextChanged(s: android.text.Editable?) {}
    })
}
