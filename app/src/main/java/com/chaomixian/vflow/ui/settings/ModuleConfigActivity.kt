// 文件: main/java/com/chaomixian/vflow/ui/settings/ModuleConfigActivity.kt
// 描述: 模块配置 Activity，用于配置各个模块的设置参数

package com.chaomixian.vflow.ui.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.content.edit
import com.chaomixian.vflow.R
import com.chaomixian.vflow.services.ScreenOperationPointerOverlay
import com.chaomixian.vflow.ui.common.BaseActivity
import com.chaomixian.vflow.ui.common.VFlowTheme

class ModuleConfigActivity : BaseActivity() {

    companion object {
        const val EXTRA_INITIAL_SECTION = "initial_section"
        const val SECTION_BACKTAP = "backtap"
        const val SECTION_APP_START = "app_start"
        const val SECTION_SCREEN_OPERATION = "screen_operation"
        const val PREFS_NAME = "module_config_prefs"
        const val KEY_BACKTAP_SENSITIVITY = "backtap_sensitivity"
        const val KEY_APP_START_CLOSE_CHECK_DELAY = "app_start_close_check_delay"
        const val KEY_APP_START_VERIFICATION_DELAY = "app_start_verification_delay"
        const val KEY_APP_START_MIN_CHECK_INTERVAL = "app_start_min_check_interval"
        const val KEY_NETWORK_PROXY = "network_proxy"
        const val KEY_SCREEN_OPERATION_POINTER_ENABLED = "screen_operation_pointer_enabled"
        const val KEY_SCREEN_OPERATION_POINTER_STYLE = "screen_operation_pointer_style"

        const val MIN_SENSITIVITY_VALUE = 0.0f
        const val MAX_SENSITIVITY_VALUE = 0.75f
        const val DEFAULT_APP_START_CLOSE_CHECK_DELAY = 800L
        const val MIN_APP_START_CLOSE_CHECK_DELAY = 200L
        const val MAX_APP_START_CLOSE_CHECK_DELAY = 2000L
        const val APP_START_CLOSE_CHECK_DELAY_STEP = 100L
        const val DEFAULT_APP_START_VERIFICATION_DELAY = 200L
        const val MIN_APP_START_VERIFICATION_DELAY = 50L
        const val MAX_APP_START_VERIFICATION_DELAY = 1000L
        const val APP_START_VERIFICATION_DELAY_STEP = 50L
        const val DEFAULT_APP_START_MIN_CHECK_INTERVAL = 100L
        const val MIN_APP_START_MIN_CHECK_INTERVAL = 0L
        const val MAX_APP_START_MIN_CHECK_INTERVAL = 500L
        const val APP_START_MIN_CHECK_INTERVAL_STEP = 10L

        fun getSensitivityDisplayValue(value: Float): String {
            return when {
                value <= 0.01f -> "Highly sensitive"
                value <= 0.02f -> "Very sensitive"
                value <= 0.03f -> "Sensitive"
                value <= 0.04f -> "Normal"
                value <= 0.05f -> "Slower"
                value <= 0.1f -> "Slow"
                value <= 0.25f -> "Harder"
                value <= 0.4f -> "Very hard"
                value <= 0.53f -> "Extremely difficult"
                else -> "Extremely hard"
            }
        }

        fun readAppStartCloseCheckDelay(prefs: android.content.SharedPreferences): Long {
            return prefs.getLong(KEY_APP_START_CLOSE_CHECK_DELAY, DEFAULT_APP_START_CLOSE_CHECK_DELAY)
                .coerceIn(MIN_APP_START_CLOSE_CHECK_DELAY, MAX_APP_START_CLOSE_CHECK_DELAY)
        }

        fun readAppStartVerificationDelay(prefs: android.content.SharedPreferences): Long {
            return prefs.getLong(KEY_APP_START_VERIFICATION_DELAY, DEFAULT_APP_START_VERIFICATION_DELAY)
                .coerceIn(MIN_APP_START_VERIFICATION_DELAY, MAX_APP_START_VERIFICATION_DELAY)
        }

        fun readAppStartMinCheckInterval(prefs: android.content.SharedPreferences): Long {
            return prefs.getLong(KEY_APP_START_MIN_CHECK_INTERVAL, DEFAULT_APP_START_MIN_CHECK_INTERVAL)
                .coerceIn(MIN_APP_START_MIN_CHECK_INTERVAL, MAX_APP_START_MIN_CHECK_INTERVAL)
        }

        fun readScreenOperationPointerStyle(prefs: android.content.SharedPreferences): String {
            val style = prefs.getString(KEY_SCREEN_OPERATION_POINTER_STYLE, null)
            return style?.takeIf { it in ScreenOperationPointerOverlay.styleOptions }
                ?: ScreenOperationPointerOverlay.DEFAULT_STYLE
        }

        fun createIntent(context: Context, initialSection: String? = null): Intent {
            return Intent(context, ModuleConfigActivity::class.java).apply {
                initialSection?.let { putExtra(EXTRA_INITIAL_SECTION, it) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            VFlowTheme {
                ModuleConfigScreen(
                    initialSection = intent?.getStringExtra(EXTRA_INITIAL_SECTION),
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ModuleConfigScreen(initialSection: String? = null, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences(ModuleConfigActivity.PREFS_NAME, Context.MODE_PRIVATE)
    val appPrefs = context.getSharedPreferences("vFlowPrefs", Context.MODE_PRIVATE)
    val scrollState = rememberScrollState()

    var sensitivityValue by remember {
        mutableFloatStateOf(
            prefs.getFloat(ModuleConfigActivity.KEY_BACKTAP_SENSITIVITY, 0.05f)
                .coerceIn(
                    ModuleConfigActivity.MIN_SENSITIVITY_VALUE,
                    ModuleConfigActivity.MAX_SENSITIVITY_VALUE
                )
        )
    }
    var appStartCloseCheckDelay by remember {
        mutableFloatStateOf(ModuleConfigActivity.readAppStartCloseCheckDelay(prefs).toFloat())
    }
    var appStartVerificationDelay by remember {
        mutableFloatStateOf(ModuleConfigActivity.readAppStartVerificationDelay(prefs).toFloat())
    }
    var appStartMinCheckInterval by remember {
        mutableFloatStateOf(ModuleConfigActivity.readAppStartMinCheckInterval(prefs).toFloat())
    }
    var networkProxy by remember {
        mutableStateOf(
            prefs.getString(ModuleConfigActivity.KEY_NETWORK_PROXY, "").orEmpty()
        )
    }
    var screenOperationPointerEnabled by remember {
        mutableStateOf(
            prefs.getBoolean(ModuleConfigActivity.KEY_SCREEN_OPERATION_POINTER_ENABLED, false)
        )
    }
    var screenOperationPointerStyle by remember {
        mutableStateOf(ModuleConfigActivity.readScreenOperationPointerStyle(prefs))
    }
    val sliderPosition = ((sensitivityValue - ModuleConfigActivity.MIN_SENSITIVITY_VALUE) /
            (ModuleConfigActivity.MAX_SENSITIVITY_VALUE - ModuleConfigActivity.MIN_SENSITIVITY_VALUE) * 10)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.module_config_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
        ) {
            val renderBacktapSection: @Composable () -> Unit = {
                ModuleConfigSection(title = stringResource(R.string.module_config_section_backtap)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.module_config_backtap_sensitivity),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = ModuleConfigActivity.getSensitivityDisplayValue(sensitivityValue) +
                                    String.format(" (%.2f)", sensitivityValue),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Slider(
                            value = sliderPosition,
                            onValueChange = { newPosition ->
                                sensitivityValue = ModuleConfigActivity.MIN_SENSITIVITY_VALUE +
                                        (newPosition / 10f) *
                                        (ModuleConfigActivity.MAX_SENSITIVITY_VALUE - ModuleConfigActivity.MIN_SENSITIVITY_VALUE)
                            },
                            onValueChangeFinished = {
                                prefs.edit {
                                    putFloat(ModuleConfigActivity.KEY_BACKTAP_SENSITIVITY, sensitivityValue)
                                }
                            },
                            valueRange = 0f..10f,
                            steps = 9,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sensitive",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Hard to trigger",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val renderAppStartSection: @Composable () -> Unit = {
                ModuleConfigSection(title = stringResource(R.string.module_config_section_app_start)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        val isDefault =
                            appStartCloseCheckDelay.toLong() == ModuleConfigActivity.DEFAULT_APP_START_CLOSE_CHECK_DELAY &&
                                    appStartVerificationDelay.toLong() == ModuleConfigActivity.DEFAULT_APP_START_VERIFICATION_DELAY &&
                                    appStartMinCheckInterval.toLong() == ModuleConfigActivity.DEFAULT_APP_START_MIN_CHECK_INTERVAL

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.module_config_app_start_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    appStartCloseCheckDelay = ModuleConfigActivity.DEFAULT_APP_START_CLOSE_CHECK_DELAY.toFloat()
                                    appStartVerificationDelay = ModuleConfigActivity.DEFAULT_APP_START_VERIFICATION_DELAY.toFloat()
                                    appStartMinCheckInterval = ModuleConfigActivity.DEFAULT_APP_START_MIN_CHECK_INTERVAL.toFloat()
                                    prefs.edit {
                                        putLong(
                                            ModuleConfigActivity.KEY_APP_START_CLOSE_CHECK_DELAY,
                                            ModuleConfigActivity.DEFAULT_APP_START_CLOSE_CHECK_DELAY
                                        )
                                        putLong(
                                            ModuleConfigActivity.KEY_APP_START_VERIFICATION_DELAY,
                                            ModuleConfigActivity.DEFAULT_APP_START_VERIFICATION_DELAY
                                        )
                                        putLong(
                                            ModuleConfigActivity.KEY_APP_START_MIN_CHECK_INTERVAL,
                                            ModuleConfigActivity.DEFAULT_APP_START_MIN_CHECK_INTERVAL
                                        )
                                    }
                                },
                                enabled = !isDefault
                            ) {
                                Text(stringResource(R.string.module_config_reset_defaults))
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.module_config_app_start_close_check_delay),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.module_config_app_start_millis_value,
                                appStartCloseCheckDelay.toInt()
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = appStartCloseCheckDelay,
                            onValueChange = { value ->
                                appStartCloseCheckDelay = value
                                    .toLong()
                                    .coerceIn(
                                        ModuleConfigActivity.MIN_APP_START_CLOSE_CHECK_DELAY,
                                        ModuleConfigActivity.MAX_APP_START_CLOSE_CHECK_DELAY
                                    )
                                    .toFloat()
                            },
                            onValueChangeFinished = {
                                prefs.edit {
                                    putLong(
                                        ModuleConfigActivity.KEY_APP_START_CLOSE_CHECK_DELAY,
                                        appStartCloseCheckDelay.toLong()
                                    )
                                }
                            },
                            valueRange = ModuleConfigActivity.MIN_APP_START_CLOSE_CHECK_DELAY.toFloat()..
                                    ModuleConfigActivity.MAX_APP_START_CLOSE_CHECK_DELAY.toFloat(),
                            steps = (
                                (ModuleConfigActivity.MAX_APP_START_CLOSE_CHECK_DELAY -
                                        ModuleConfigActivity.MIN_APP_START_CLOSE_CHECK_DELAY) /
                                        ModuleConfigActivity.APP_START_CLOSE_CHECK_DELAY_STEP
                                ).toInt() - 1,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.module_config_app_start_verification_delay),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.module_config_app_start_millis_value,
                                appStartVerificationDelay.toInt()
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = appStartVerificationDelay,
                            onValueChange = { value ->
                                appStartVerificationDelay = value
                                    .toLong()
                                    .coerceIn(
                                        ModuleConfigActivity.MIN_APP_START_VERIFICATION_DELAY,
                                        ModuleConfigActivity.MAX_APP_START_VERIFICATION_DELAY
                                    )
                                    .toFloat()
                            },
                            onValueChangeFinished = {
                                prefs.edit {
                                    putLong(
                                        ModuleConfigActivity.KEY_APP_START_VERIFICATION_DELAY,
                                        appStartVerificationDelay.toLong()
                                    )
                                }
                            },
                            valueRange = ModuleConfigActivity.MIN_APP_START_VERIFICATION_DELAY.toFloat()..
                                    ModuleConfigActivity.MAX_APP_START_VERIFICATION_DELAY.toFloat(),
                            steps = (
                                (ModuleConfigActivity.MAX_APP_START_VERIFICATION_DELAY -
                                        ModuleConfigActivity.MIN_APP_START_VERIFICATION_DELAY) /
                                        ModuleConfigActivity.APP_START_VERIFICATION_DELAY_STEP
                                ).toInt() - 1,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.module_config_app_start_min_check_interval),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.module_config_app_start_millis_value,
                                appStartMinCheckInterval.toInt()
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = appStartMinCheckInterval,
                            onValueChange = { value ->
                                appStartMinCheckInterval = value
                                    .toLong()
                                    .coerceIn(
                                        ModuleConfigActivity.MIN_APP_START_MIN_CHECK_INTERVAL,
                                        ModuleConfigActivity.MAX_APP_START_MIN_CHECK_INTERVAL
                                    )
                                    .toFloat()
                            },
                            onValueChangeFinished = {
                                prefs.edit {
                                    putLong(
                                        ModuleConfigActivity.KEY_APP_START_MIN_CHECK_INTERVAL,
                                        appStartMinCheckInterval.toLong()
                                    )
                                }
                            },
                            valueRange = ModuleConfigActivity.MIN_APP_START_MIN_CHECK_INTERVAL.toFloat()..
                                    ModuleConfigActivity.MAX_APP_START_MIN_CHECK_INTERVAL.toFloat(),
                            steps = (
                                (ModuleConfigActivity.MAX_APP_START_MIN_CHECK_INTERVAL -
                                        ModuleConfigActivity.MIN_APP_START_MIN_CHECK_INTERVAL) /
                                        ModuleConfigActivity.APP_START_MIN_CHECK_INTERVAL_STEP
                                ).toInt() - 1,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            val renderScreenOperationSection: @Composable () -> Unit = {
                ModuleConfigSection(title = stringResource(R.string.module_config_section_screen_operation)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.module_config_screen_operation_pointer_enabled),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.module_config_screen_operation_pointer_enabled_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = screenOperationPointerEnabled,
                                onCheckedChange = { enabled ->
                                    screenOperationPointerEnabled = enabled
                                    prefs.edit {
                                        putBoolean(
                                            ModuleConfigActivity.KEY_SCREEN_OPERATION_POINTER_ENABLED,
                                            enabled
                                        )
                                    }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Text(
                            text = stringResource(R.string.module_config_screen_operation_pointer_style),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScreenOperationPointerPreview(
                                style = screenOperationPointerStyle,
                                enabled = screenOperationPointerEnabled
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = screenOperationPointerStyleLabel(screenOperationPointerStyle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (screenOperationPointerEnabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.module_config_screen_operation_pointer_preview_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val styleItems = listOf(
                                ScreenOperationPointerOverlay.STYLE_STANDARD to stringResource(R.string.module_config_screen_operation_pointer_style_standard_short),
                                ScreenOperationPointerOverlay.STYLE_STANDARD_WHITE to stringResource(R.string.module_config_screen_operation_pointer_style_standard_white_short),
                                ScreenOperationPointerOverlay.STYLE_GENSHIN to stringResource(R.string.module_config_screen_operation_pointer_style_genshin_short),
                                ScreenOperationPointerOverlay.STYLE_NAHIDA to stringResource(R.string.module_config_screen_operation_pointer_style_nahida_short),
                                ScreenOperationPointerOverlay.STYLE_FURINA to stringResource(R.string.module_config_screen_operation_pointer_style_furina_short),
                                ScreenOperationPointerOverlay.STYLE_BTR_AHOGE to stringResource(R.string.module_config_screen_operation_pointer_style_btr_ahoge_short),
                                ScreenOperationPointerOverlay.STYLE_SILENT_WITCH to stringResource(R.string.module_config_screen_operation_pointer_style_silent_witch_short),
                            )
                            styleItems.forEach { (style, label) ->
                                ScreenOperationPointerStyleChip(
                                    style = style,
                                    label = label,
                                    selected = screenOperationPointerStyle == style,
                                    enabled = screenOperationPointerEnabled,
                                    onSelected = {
                                        screenOperationPointerStyle = style
                                        prefs.edit {
                                            putString(
                                                ModuleConfigActivity.KEY_SCREEN_OPERATION_POINTER_STYLE,
                                                screenOperationPointerStyle
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.module_config_screen_operation_pointer_credit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            renderBacktapSection()
            renderAppStartSection()
            renderScreenOperationSection()

            val renderNetworkSection: @Composable () -> Unit = {
                ModuleConfigSection(title = stringResource(R.string.module_config_section_network)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.module_config_network_proxy),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = networkProxy,
                            onValueChange = {
                                networkProxy = it
                                prefs.edit {
                                    putString(ModuleConfigActivity.KEY_NETWORK_PROXY, it.trim())
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.module_config_network_proxy)) },
                            placeholder = { Text(stringResource(R.string.module_config_network_proxy_hint)) },
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.module_config_network_proxy_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            renderNetworkSection()
        }
    }

    LaunchedEffect(initialSection, scrollState.maxValue) {
        if (scrollState.maxValue > 0) {
            when (initialSection) {
                ModuleConfigActivity.SECTION_APP_START -> scrollState.animateScrollTo(scrollState.maxValue / 4)
                ModuleConfigActivity.SECTION_SCREEN_OPERATION -> scrollState.animateScrollTo((scrollState.maxValue * 3) / 4)
            }
        }
    }
}

@Composable
fun ModuleConfigSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(8.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun ScreenOperationPointerPreview(
    style: String,
    enabled: Boolean
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(8.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.18f else 0.08f))
        )
        Image(
            painter = painterResource(screenOperationPointerStyleRes(style)),
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    translationX = 5.dp.toPx()
                    translationY = 3.dp.toPx()
                },
            alpha = if (enabled) 1f else 0.38f
        )
    }
}

@Composable
private fun ScreenOperationPointerStyleChip(
    style: String,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onSelected: () -> Unit
) {
    val shape = RoundedCornerShape(8.dp)
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    Row(
        modifier = Modifier
            .width(92.dp)
            .clip(shape)
            .background(containerColor.copy(alpha = if (enabled) 1f else 0.45f))
            .border(1.dp, borderColor.copy(alpha = if (enabled) 1f else 0.38f), shape)
            .clickable(enabled = enabled, onClick = onSelected)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .semantics { role = Role.RadioButton },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(screenOperationPointerStyleRes(style)),
            contentDescription = null,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    translationX = 2.dp.toPx()
                    translationY = 1.dp.toPx()
                },
            alpha = if (enabled) 1f else 0.38f
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
    }
}

private fun screenOperationPointerStyleRes(style: String): Int {
    return when (style) {
        ScreenOperationPointerOverlay.STYLE_STANDARD_WHITE -> R.drawable.stmc_cursor_standard_white
        ScreenOperationPointerOverlay.STYLE_GENSHIN -> R.drawable.stmc_cursor_genshin
        ScreenOperationPointerOverlay.STYLE_NAHIDA -> R.drawable.stmc_cursor_nahida
        ScreenOperationPointerOverlay.STYLE_FURINA -> R.drawable.stmc_cursor_furina
        ScreenOperationPointerOverlay.STYLE_BTR_AHOGE -> R.drawable.stmc_cursor_btr_ahoge
        ScreenOperationPointerOverlay.STYLE_SILENT_WITCH -> R.drawable.stmc_cursor_silent_witch
        else -> R.drawable.stmc_cursor_standard
    }
}

private fun screenOperationPointerStyleLabel(style: String): String {
    return when (style) {
        ScreenOperationPointerOverlay.STYLE_STANDARD_WHITE -> "Sam Toki Standard White"
        ScreenOperationPointerOverlay.STYLE_GENSHIN -> "Sam Toki Genshin"
        ScreenOperationPointerOverlay.STYLE_NAHIDA -> "Sam Toki Nahida"
        ScreenOperationPointerOverlay.STYLE_FURINA -> "Sam Toki Furina"
        ScreenOperationPointerOverlay.STYLE_BTR_AHOGE -> "Sam Toki BTR Ahoge"
        ScreenOperationPointerOverlay.STYLE_SILENT_WITCH -> "Sam Toki Silent Witch"
        else -> "Sam Toki Standard"
    }
}

