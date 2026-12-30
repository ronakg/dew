package com.dew.widgets.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dew.widgets.R
import com.dew.widgets.data.LocationMode
import com.dew.widgets.data.RefreshInterval
import com.dew.widgets.data.TemperatureUnit
import com.dew.widgets.data.WeatherSnapshot
import com.dew.widgets.ui.theme.DewTheme
import com.dew.widgets.util.InstalledWeatherApp
import com.dew.widgets.util.WeatherAppLauncher
import com.dew.widgets.widgets.WidgetTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalCoroutinesApi::class)
private val iconDecodeDispatcher = Dispatchers.IO.limitedParallelism(4)

private enum class PreviewWidgetSize(
    val shortLabel: String,
    val contentDescription: String,
    val maxWidthDp: Int?,
    val heightDp: Int
) {
    COMPACT_3X2("3×2", "3 by 2 narrow 5-day preview", 236, 172),
    STANDARD_4X2("4×2", "4 by 2 standard preview", null, WidgetTokens.PREVIEW_CARD_HEIGHT_DP),
    EXPANDED_4X3("4×3", "4 by 3 top bar and dates preview", null, 268),
    TALL_4X4("4×4", "4 by 4 rain graph preview", null, 350)
}

private enum class M3eCardPosition {
    TOP,
    MIDDLE,
    BOTTOM,
    SINGLE
}

private fun m3eCardShape(position: M3eCardPosition): RoundedCornerShape = when (position) {
    M3eCardPosition.TOP -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
    M3eCardPosition.MIDDLE -> RoundedCornerShape(5.dp)
    M3eCardPosition.BOTTOM -> RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
    M3eCardPosition.SINGLE -> RoundedCornerShape(22.dp)
}

private fun m3eItemPosition(index: Int, count: Int): M3eCardPosition = when {
    count <= 1 -> M3eCardPosition.SINGLE
    index == 0 -> M3eCardPosition.TOP
    index == count - 1 -> M3eCardPosition.BOTTOM
    else -> M3eCardPosition.MIDDLE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(
    viewModel: ConfigViewModel,
    isWidgetConfigureFlow: Boolean,
    onConfigureComplete: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }
    val screenScope = rememberCoroutineScope()
    val iconCache = remember { LruCache<String, ImageBitmap>(48) }

    var coarseRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var showAppPicker by rememberSaveable { mutableStateOf(false) }
    var previewSize by rememberSaveable { mutableStateOf(PreviewWidgetSize.STANDARD_4X2) }

    val coarsePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        coarseRequestedOnce = true
        viewModel.refreshPermissionFlags()
        if (granted && state.config.locationMode == LocationMode.CURRENT_LOCATION) {
            viewModel.setLocationMode(LocationMode.CURRENT_LOCATION)
        }
    }

    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissionFlags()
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissionFlags()
        onPauseOrDispose {}
    }

    LaunchedEffect(viewModel) {
        viewModel.configureCompletedEvent.collect {
            onConfigureComplete()
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val previewSnapshot = remember(state.snapshot) {
        state.snapshot ?: WeatherSnapshot.previewSample()
    }
    val installedApps = state.installedApps
    val automaticTargetLabel = remember(installedApps) {
        installedApps?.let { WeatherAppLauncher.resolveAutomaticTargetLabel(it) }
    }
    val selectedApp = remember(installedApps, state.config.weatherAppPackage) {
        val pkg = state.config.weatherAppPackage ?: return@remember null
        installedApps?.firstOrNull { it.packageName == pkg }
    }

    val coarsePermanentlyDenied = coarseRequestedOnce &&
        !state.hasCoarseLocation &&
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

    val surfaces = DewTheme.surfaces

    Scaffold(
        containerColor = surfaces.page,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = surfaces.page
                ),
                title = {
                    Text(
                        text = if (isWidgetConfigureFlow) "7-Day Forecast" else "Dew Widgets",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 18.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (isWidgetConfigureFlow) {
                        Button(
                            onClick = { viewModel.saveAndSync(isWidgetConfigureFlow = true) },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text("Add", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = { viewModel.saveAndSync(isWidgetConfigureFlow = false) },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Text("Sync", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val previewModifier = if (previewSize.maxWidthDp != null) {
                    Modifier
                        .widthIn(max = previewSize.maxWidthDp!!.dp)
                        .fillMaxWidth()
                } else {
                    Modifier.fillMaxWidth()
                }
                WidgetPreviewCard(
                    snapshot = previewSnapshot,
                    unit = state.config.temperatureUnit,
                    refreshInterval = state.config.refreshInterval,
                    previewHeightDp = previewSize.heightDp,
                    onClick = {
                        val launched = WeatherAppLauncher.launchWeatherApp(
                            context,
                            state.config.weatherAppPackage
                        )
                        if (!launched) {
                            screenScope.launch {
                                snackbarHostState.showSnackbar("No weather app or browser available")
                            }
                        }
                    },
                    onClickLabel = "Test weather app",
                    modifier = previewModifier
                )
                ConnectedPillGroup(
                    options = PreviewWidgetSize.entries,
                    selected = previewSize,
                    label = { it.shortLabel },
                    contentDescription = { it.contentDescription },
                    onSelect = { previewSize = it }
                )
            }

            // Group 1: Forecast (Location, Temperature, Refresh)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsGroupHeader(
                    title = "Forecast",
                    modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
                )

                // Row 1: Location
                val locationSubtitle = when (state.config.locationMode) {
                    LocationMode.CURRENT_LOCATION -> when {
                        !state.hasCoarseLocation -> "Permission needed"
                        else -> state.snapshot?.locationLabel?.let { "Current · $it" } ?: "Current location"
                    }

                    LocationMode.PINNED_CITY -> state.config.pinnedLocation?.shortLabel()?.let {
                        "Pinned · $it"
                    } ?: "Choose a city"
                }

                M3eSettingsCard(position = M3eCardPosition.TOP) {
                    SettingsRowHeader(
                        title = "Location",
                        subtitle = locationSubtitle,
                        leading = {
                            TonalIconBadge(
                                iconRes = if (state.config.locationMode == LocationMode.CURRENT_LOCATION) {
                                    R.drawable.ic_my_location
                                } else {
                                    R.drawable.ic_location_on
                                }
                            )
                        },
                        trailing = {
                            CompactPillToggle(
                                options = listOf("Current", "City"),
                                selectedIndex = if (state.config.locationMode == LocationMode.CURRENT_LOCATION) 0 else 1,
                                onSelect = { idx ->
                                    viewModel.setLocationMode(
                                        if (idx == 0) LocationMode.CURRENT_LOCATION else LocationMode.PINNED_CITY
                                    )
                                }
                            )
                        }
                    )

                    val needsLocationPrompt = state.config.locationMode == LocationMode.CURRENT_LOCATION && (
                        !state.hasCoarseLocation ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !state.hasBackgroundLocation)
                        )
                    AnimatedVisibility(visible = needsLocationPrompt) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                            if (!state.hasCoarseLocation) {
                                Text(
                                    text = "Allow approximate location to follow your current city.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (coarsePermanentlyDenied) {
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.fromParts("package", context.packageName, null)
                                                )
                                            )
                                        } else {
                                            coarsePermissionLauncher.launch(
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        }
                                    }
                                ) {
                                    Text(
                                        if (coarsePermanentlyDenied) "Open app settings"
                                        else "Allow approximate location"
                                    )
                                }
                            } else if (
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                                !state.hasBackgroundLocation
                            ) {
                                Text(
                                    text = "Optional background access keeps location updated when closed.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = {
                                        backgroundPermissionLauncher.launch(
                                            Manifest.permission.ACCESS_BACKGROUND_LOCATION
                                        )
                                    }
                                ) {
                                    Text("Allow background location")
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.config.locationMode == LocationMode.PINNED_CITY) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                            OutlinedTextField(
                                value = state.cityQuery,
                                onValueChange = viewModel::onCityQueryChange,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                placeholder = { Text("Search city") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = surfaces.control,
                                    unfocusedContainerColor = surfaces.control,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_search),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (state.isSearchingCities) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                            )

                            state.citySearchError?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            if (state.cityResults.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    state.cityResults.forEach { result ->
                                        val isCurrentPinned = state.config.pinnedLocation == result
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isCurrentPinned) MaterialTheme.colorScheme.primaryContainer
                                                    else Color.Transparent
                                                )
                                                .clickable { viewModel.selectPinnedCity(result) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = result.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (isCurrentPinned) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                val sub = result.subtitle()
                                                if (sub.isNotBlank()) {
                                                    Text(
                                                        text = sub,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (isCurrentPinned) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                }
                                            }
                                            if (isCurrentPinned) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_check),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Row 2: Temperature unit
                M3eSettingsCard(position = M3eCardPosition.MIDDLE) {
                    SettingsRowHeader(
                        title = "Temperature",
                        subtitle = if (state.config.temperatureUnit == TemperatureUnit.FAHRENHEIT) {
                            "Fahrenheit"
                        } else {
                            "Celsius"
                        },
                        leading = { TonalIconBadge(iconRes = R.drawable.ic_thermostat) },
                        trailing = {
                            CompactPillToggle(
                                options = TemperatureUnit.entries.map { it.symbol },
                                selectedIndex = TemperatureUnit.entries.indexOf(state.config.temperatureUnit),
                                onSelect = { idx ->
                                    viewModel.setTemperatureUnit(TemperatureUnit.entries[idx])
                                }
                            )
                        }
                    )
                }

                // Row 3: Background refresh cadence (M3E connected morphing pill group)
                M3eSettingsCard(position = M3eCardPosition.BOTTOM) {
                    SettingsRowHeader(
                        title = "Refresh",
                        subtitle = "Every ${state.config.refreshInterval.label} in background",
                        leading = { TonalIconBadge(iconRes = R.drawable.ic_refresh) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ConnectedPillGroup(
                        options = RefreshInterval.entries,
                        selected = state.config.refreshInterval,
                        label = { it.shortLabel },
                        contentDescription = { it.label },
                        onSelect = viewModel::setRefreshInterval
                    )
                }
            }

            // Group 2: Tap action (searchable 3P weather app picker)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsGroupHeader(
                    title = "Tap action",
                    modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
                )

                val weatherAppSubtitle = when {
                    state.config.weatherAppPackage == null -> {
                        if (automaticTargetLabel != null) "Automatic · $automaticTargetLabel" else "Automatic"
                    }

                    installedApps == null -> "Loading…"
                    selectedApp != null -> selectedApp.label
                    else -> "App unavailable · uses automatic fallback"
                }

                M3eSettingsCard(
                    position = M3eCardPosition.SINGLE,
                    onClick = {
                        viewModel.refreshInstalledApps()
                        showAppPicker = true
                    }
                ) {
                    SettingsRowHeader(
                        title = "Open weather app",
                        subtitle = weatherAppSubtitle,
                        leading = {
                            if (selectedApp != null) {
                                AppIconBadge(
                                    packageName = selectedApp.packageName,
                                    iconCache = iconCache
                                )
                            } else {
                                TonalIconBadge(iconRes = R.drawable.ic_auto_awesome)
                            }
                        },
                        trailing = {
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAppPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetScope = rememberCoroutineScope()
        val dismissSheet: () -> Unit = {
            sheetScope.launch {
                sheetState.hide()
            }.invokeOnCompletion {
                if (!sheetState.isVisible) {
                    showAppPicker = false
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAppPicker = false },
            sheetState = sheetState,
            containerColor = surfaces.page,
            contentWindowInsets = { WindowInsets(0) }
        ) {
            WeatherAppPickerSheetContent(
                installedApps = installedApps,
                selectedPackage = state.config.weatherAppPackage,
                automaticTargetLabel = automaticTargetLabel,
                iconCache = iconCache,
                onSelectPackage = { pkg ->
                    viewModel.setWeatherAppPackage(pkg)
                    dismissSheet()
                },
                onClose = dismissSheet
            )
        }
    }
}

@Composable
private fun SettingsGroupHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
    )
}

@Composable
private fun SettingsRowHeader(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun M3eSettingsCard(
    position: M3eCardPosition,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = m3eCardShape(position)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = DewTheme.surfaces.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            content = content
        )
    }
}

@Composable
private fun TonalIconBadge(
    @DrawableRes iconRes: Int,
    containerColor: Color = DewTheme.surfaces.control,
    iconTint: Color = MaterialTheme.colorScheme.primary
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun AppIconBadge(
    packageName: String,
    iconCache: LruCache<String, ImageBitmap>
) {
    val appContext = LocalContext.current.applicationContext
    val sizePx = with(LocalDensity.current) { 36.dp.toPx().roundToInt() }
    var bitmap by remember(packageName, sizePx) {
        mutableStateOf(iconCache.get(packageName))
    }

    LaunchedEffect(packageName, sizePx) {
        if (bitmap == null) {
            val loaded = withContext(iconDecodeDispatcher) {
                WeatherAppLauncher.loadAppIconBitmap(appContext, packageName, sizePx)?.asImageBitmap()
            }
            if (loaded != null) {
                iconCache.put(packageName, loaded)
                bitmap = loaded
            }
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
        )
    } else {
        TonalIconBadge(iconRes = R.drawable.ic_auto_awesome)
    }
}

@Composable
private fun CompactPillToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val trackColor = DewTheme.surfaces.control
    Box(contentAlignment = Alignment.Center) {
        // Track stays exactly H + 6dp (3dp symmetric vertical inset) across 0.85x..2.0x fontScale
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = 4.dp)
                .clip(CircleShape)
                .background(trackColor)
        )
        Row(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(index) }
                        )
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 34.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                            )
                            .indication(interactionSource, ripple(color = contentColor))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> ConnectedPillGroup(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    contentDescription: (T) -> String,
    onSelect: (T) -> Unit
) {
    val unselectedColor = DewTheme.surfaces.control
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            val interactionSource = remember { MutableInteractionSource() }
            val startCorner by animateDpAsState(
                targetValue = when {
                    isSelected -> 19.dp
                    index == 0 -> 14.dp
                    else -> 4.dp
                },
                animationSpec = tween(durationMillis = 180),
                label = "pillGroupStartCorner"
            )
            val endCorner by animateDpAsState(
                targetValue = when {
                    isSelected -> 19.dp
                    index == options.lastIndex -> 14.dp
                    else -> 4.dp
                },
                animationSpec = tween(durationMillis = 180),
                label = "pillGroupEndCorner"
            )
            val shape = RoundedCornerShape(
                topStart = startCorner,
                bottomStart = startCorner,
                topEnd = endCorner,
                bottomEnd = endCorner
            )
            val contentColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { this.contentDescription = contentDescription(option) }
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(option) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                        .clip(shape)
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else unselectedColor)
                        .indication(interactionSource, ripple(color = contentColor))
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label(option),
                        maxLines = 1,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherAppPickerSheetContent(
    installedApps: List<InstalledWeatherApp>?,
    selectedPackage: String?,
    automaticTargetLabel: String?,
    iconCache: LruCache<String, ImageBitmap>,
    onSelectPackage: (String?) -> Unit,
    onClose: () -> Unit
) {
    val surfaces = DewTheme.surfaces
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val duplicateLabelSet = remember(installedApps) {
        installedApps?.let { WeatherAppLauncher.duplicateLabels(it) }.orEmpty()
    }
    val trimmedQuery = searchQuery.trim().lowercase(Locale.US)
    val showAutomatic = trimmedQuery.isEmpty() || "automatic".contains(trimmedQuery)
    val (weatherApps, otherApps) = remember(installedApps, trimmedQuery) {
        val all = installedApps.orEmpty()
        val filtered = if (trimmedQuery.isEmpty()) {
            all
        } else {
            all.filter {
                it.label.lowercase(Locale.US).contains(trimmedQuery) ||
                    it.packageName.lowercase(Locale.US).contains(trimmedQuery)
            }
        }
        filtered.partition { it.isWeatherApp }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Open on widget tap",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(onClick = onClose) {
                Text("Done", fontWeight = FontWeight.SemiBold)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            singleLine = true,
            shape = CircleShape,
            placeholder = { Text("Search any installed app") },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = surfaces.card,
                unfocusedContainerColor = surfaces.card,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent
            ),
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    TextButton(onClick = { searchQuery = "" }) {
                        Text("Clear", fontSize = 12.sp)
                    }
                }
            }
        )

        if (installedApps == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .selectableGroup(),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (showAutomatic) {
                    item(key = "__automatic__", contentType = "auto") {
                        PickerAppRow(
                            title = "Automatic",
                            subtitle = automaticTargetLabel?.let { "Uses $it" } ?: "Default weather app or web search",
                            selected = selectedPackage == null,
                            position = M3eCardPosition.SINGLE,
                            leading = {
                                TonalIconBadge(
                                    iconRes = R.drawable.ic_auto_awesome,
                                    containerColor = if (selectedPackage == null) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        surfaces.control
                                    },
                                    iconTint = if (selectedPackage == null) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            },
                            onClick = { onSelectPackage(null) }
                        )
                    }
                }

                appPickerSection(
                    headerKey = "__header_weather__",
                    title = "Weather apps",
                    apps = weatherApps,
                    selectedPackage = selectedPackage,
                    duplicateLabelSet = duplicateLabelSet,
                    iconCache = iconCache,
                    onSelectPackage = onSelectPackage
                )

                appPickerSection(
                    headerKey = "__header_all__",
                    title = "All apps",
                    apps = otherApps,
                    selectedPackage = selectedPackage,
                    duplicateLabelSet = duplicateLabelSet,
                    iconCache = iconCache,
                    onSelectPackage = onSelectPackage
                )

                if (!showAutomatic && weatherApps.isEmpty() && otherApps.isEmpty()) {
                    item(key = "__empty__", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No matching apps",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.appPickerSection(
    headerKey: String,
    title: String,
    apps: List<InstalledWeatherApp>,
    selectedPackage: String?,
    duplicateLabelSet: Set<String>,
    iconCache: LruCache<String, ImageBitmap>,
    onSelectPackage: (String?) -> Unit
) {
    if (apps.isEmpty()) return
    item(key = headerKey, contentType = "header") {
        SettingsGroupHeader(
            title = title,
            modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp)
        )
    }
    itemsIndexed(
        items = apps,
        key = { _, app -> app.packageName },
        contentType = { _, _ -> "app" }
    ) { index, app ->
        PickerAppRow(
            title = app.label,
            subtitle = if (app.label.lowercase(Locale.US) in duplicateLabelSet) {
                app.packageName
            } else {
                null
            },
            selected = selectedPackage == app.packageName,
            position = m3eItemPosition(index, apps.size),
            leading = {
                AppIconBadge(
                    packageName = app.packageName,
                    iconCache = iconCache
                )
            },
            onClick = { onSelectPackage(app.packageName) }
        )
        if (index < apps.lastIndex) {
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun PickerAppRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    position: M3eCardPosition,
    leading: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val shape = m3eCardShape(position)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        DewTheme.surfaces.card
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            ),
        shape = shape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            leading()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
