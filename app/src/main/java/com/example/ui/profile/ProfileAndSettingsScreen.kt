package com.example.ui.profile

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ads.SupportAdState
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.WeekStartDay
import com.example.notifications.FocusNotificationHelper
import com.example.ui.components.FocusCard
import com.example.ui.components.TagPill
import com.example.ui.theme.FocusBlue
import com.example.ui.theme.FocusCoral
import com.example.ui.theme.FocusCoralContainerDark
import com.example.ui.theme.FocusCoralSoft
import com.example.ui.theme.FocusMint
import com.example.ui.theme.FocusMintContainerDark
import com.example.ui.theme.FocusMintDark
import com.example.ui.theme.FocusMintSoft
import com.example.ui.theme.FocusPurple
import com.example.ui.theme.FocusPurpleDark
import com.example.ui.theme.FocusPurpleSoft
import java.time.ZoneId

@Composable
fun ProfileAndSettingsScreen(
    profile: UserProfile?,
    supportAdState: SupportAdState = SupportAdState.Idle,
    onPrepareSupportAd: () -> Unit = {},
    onWatchSupportAd: (Activity?) -> Unit = {},
    onDismissSupportAdFeedback: () -> Unit = {},
    onUpdatePreferences: (Map<String, Any?>, String) -> Unit,
    onExportDataJson: () -> String,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showEditNameDialog by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(FocusNotificationHelper.hasNotificationPermission(context)) }
    var localPreviewPhotoUri by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onPrepareSupportAd()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { notifGranted = it }
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                localPreviewPhotoUri = uri.toString()
            }
        }
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_lazy_column"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Profile & Settings", style = MaterialTheme.typography.headlineLarge)
        }

        // User Card
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(FocusPurpleSoft)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val photo = localPreviewPhotoUri ?: profile?.photoUrl
                        if (!photo.isNullOrBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = (profile?.displayName?.firstOrNull() ?: 'F').uppercase(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = FocusPurple
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(FocusPurple),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Change photo", tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile?.displayName ?: "FocusFlow User", style = MaterialTheme.typography.titleLarge)
                        val email = profile?.email
                        if (!email.isNullOrBlank()) {
                            Text(email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val tagline = profile?.tagline
                        if (!tagline.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(tagline, style = MaterialTheme.typography.bodySmall, color = FocusPurple)
                        }
                    }

                    IconButton(onClick = { showEditNameDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                    }
                }
            }
        }

        // Theme Preferences
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    val currentTheme = profile?.safeThemeMode() ?: ThemeMode.SYSTEM
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = currentTheme == mode,
                                onClick = {
                                    onUpdatePreferences(mapOf("themeMode" to mode.name), "Theme set to ${mode.label}")
                                },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }
        }

        // Notification Preferences
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notifications", style = MaterialTheme.typography.titleMedium)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                        OutlinedButton(
                            onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Grant System Notification Permission")
                        }
                    }
                    PreferenceSwitchRow(
                        label = "All notifications",
                        checked = profile?.notificationsEnabled ?: true,
                        onCheckedChange = {
                            onUpdatePreferences(mapOf("notificationsEnabled" to it), "Notification settings updated")
                        }
                    )
                    PreferenceSwitchRow(
                        label = "Task deadline reminders",
                        checked = profile?.taskRemindersEnabled ?: true,
                        onCheckedChange = {
                            onUpdatePreferences(mapOf("taskRemindersEnabled" to it), "Task reminders updated")
                        }
                    )
                    PreferenceSwitchRow(
                        label = "Planner event alerts",
                        checked = profile?.eventRemindersEnabled ?: true,
                        onCheckedChange = {
                            onUpdatePreferences(mapOf("eventRemindersEnabled" to it), "Event reminders updated")
                        }
                    )
                    PreferenceSwitchRow(
                        label = "Habit & Goal reminders",
                        checked = profile?.habitRemindersEnabled ?: true,
                        onCheckedChange = {
                            onUpdatePreferences(
                                mapOf("habitRemindersEnabled" to it, "goalRemindersEnabled" to it),
                                "Habit & Goal reminders updated"
                            )
                        }
                    )
                }
            }
        }

        // Planner & Focus Timer Settings
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Planner & Timer Defaults", style = MaterialTheme.typography.titleMedium)

                    Text("Week Starts On", style = MaterialTheme.typography.labelLarge)
                    val weekStart = profile?.safeWeekStartDay() ?: WeekStartDay.MONDAY
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeekStartDay.entries.forEach { d ->
                            FilterChip(
                                selected = weekStart == d,
                                onClick = {
                                    onUpdatePreferences(mapOf("weekStartDay" to d.name), "Week starts on ${d.label}")
                                },
                                label = { Text(d.label) }
                            )
                        }
                    }

                    Text("Time Zone", style = MaterialTheme.typography.labelLarge)
                    val currentTz = profile?.timeZoneId ?: ZoneId.systemDefault().id
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(
                                ZoneId.systemDefault().id,
                                "UTC",
                                "America/New_York",
                                "America/Los_Angeles",
                                "Europe/London",
                                "Asia/Tokyo"
                            ).distinct()
                        ) { tz ->
                            FilterChip(
                                selected = currentTz == tz,
                                onClick = {
                                    onUpdatePreferences(mapOf("timeZoneId" to tz), "Time zone set to $tz")
                                },
                                label = { Text(tz) }
                            )
                        }
                    }

                    Text("Default Focus Duration", style = MaterialTheme.typography.labelLarge)
                    val focusMins = profile?.focusMinutes ?: 25
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(15, 20, 25, 30, 45, 60)) { mins ->
                            FilterChip(
                                selected = focusMins == mins,
                                onClick = {
                                    onUpdatePreferences(mapOf("focusMinutes" to mins), "Focus timer set to ${mins}m")
                                },
                                label = { Text("${mins}m") }
                            )
                        }
                    }
                }
            }
        }

        // Optional Support FocusFlow Section (Rewarded Video Only)
        item {
            SupportFocusFlowCard(
                supportAdState = supportAdState,
                onWatchAdClick = { onWatchSupportAd(context.findActivity()) },
                onDismissFeedback = onDismissSupportAdFeedback
            )
        }

        // Data Export & Account
        item {
            FocusCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Data & Account", style = MaterialTheme.typography.titleMedium)

                    OutlinedButton(
                        onClick = {
                            val json = onExportDataJson()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "FocusFlow Export")
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export FocusFlow Data"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("export_data_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export Workspace Data (JSON)")
                    }

                    TagPill("Authenticated via Google Account • Password managed by Google")

                    Button(
                        onClick = onSignOut,
                        colors = ButtonDefaults.buttonColors(containerColor = FocusCoral, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showEditNameDialog) {
        var nameInput by remember { mutableStateOf(profile?.displayName ?: "") }
        var taglineInput by remember { mutableStateOf(profile?.tagline ?: "") }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = taglineInput,
                        onValueChange = { taglineInput = it },
                        label = { Text("Focus Motto") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.trim().isNotEmpty()) {
                            onUpdatePreferences(
                                mapOf("displayName" to nameInput.trim(), "tagline" to taglineInput.trim()),
                                "Profile updated"
                            )
                            showEditNameDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SupportFocusFlowCard(
    supportAdState: SupportAdState,
    onWatchAdClick: () -> Unit,
    onDismissFeedback: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val isBusy = supportAdState is SupportAdState.Loading || supportAdState is SupportAdState.Showing

    FocusCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("support_focusflow_card"),
        borderColor = FocusPurple.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(FocusCoral, FocusPurple)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.support_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Optional community support",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = stringResource(R.string.support_friendly_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                shadowElevation = if (isBusy) 0.dp else 4.dp,
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .alpha(if (isBusy) 0.8f else 1f)
                    .clickable(enabled = !isBusy, onClick = onWatchAdClick)
                    .testTag("watch_support_ad_button")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(FocusPurpleDark, FocusPurple, FocusBlue)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        when (supportAdState) {
                            SupportAdState.Loading -> {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.support_loading_ad),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                            SupportAdState.Showing -> {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.support_showing_ad),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.support_watch_ad_button),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = supportAdState is SupportAdState.Completed ||
                    supportAdState is SupportAdState.Cancelled ||
                    supportAdState is SupportAdState.Failed,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                when (supportAdState) {
                    SupportAdState.Completed -> {
                        SupportStatusBanner(
                            containerColor = if (isDark) FocusMintContainerDark else FocusMintSoft,
                            contentColor = if (isDark) FocusMint else FocusMintDark,
                            icon = Icons.Rounded.CheckCircle,
                            message = stringResource(R.string.support_ad_success),
                            testTag = "support_ad_success_banner",
                            onDismiss = onDismissFeedback
                        )
                    }
                    SupportAdState.Cancelled -> {
                        SupportStatusBanner(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            icon = Icons.Rounded.Info,
                            message = stringResource(R.string.support_ad_cancelled),
                            testTag = "support_ad_cancelled_banner",
                            onDismiss = onDismissFeedback
                        )
                    }
                    is SupportAdState.Failed -> {
                        SupportStatusBanner(
                            containerColor = if (isDark) FocusCoralContainerDark else FocusCoralSoft,
                            contentColor = if (isDark) FocusCoralSoft else Color(0xFF991B1B),
                            icon = Icons.Rounded.Info,
                            message = supportAdState.message,
                            testTag = "support_ad_failed_banner",
                            onDismiss = onDismissFeedback
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun SupportStatusBanner(
    containerColor: Color,
    contentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    testTag: String,
    onDismiss: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss message",
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
