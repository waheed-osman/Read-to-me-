package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.EqraliApplication
import com.example.R
import com.example.data.model.SupportedReadingLanguages
import com.example.service.FloatingOverlayService
import com.example.service.ScreenReaderAccessibilityService
import com.example.ui.components.LanguageSelectionSheet
import com.example.ui.theme.GoldAccent
import kotlinx.coroutines.launch

@Composable
fun FloatingReaderScreen(
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val container = (context.applicationContext as EqraliApplication).container
    val preferences = container.preferences
    val ttsManager = container.ttsManager

    val settings by preferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.local.ReaderSettings()
    )
    val ttsState by ttsManager.state.collectAsStateWithLifecycle()
    val isFloatingRunning by FloatingOverlayService.isRunning.collectAsStateWithLifecycle()
    val isAccessibilityConnected by ScreenReaderAccessibilityService.isConnected.collectAsStateWithLifecycle()

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibilityEnabled by remember {
        mutableStateOf(ScreenReaderAccessibilityService.isAccessibilityEnabledInSettings(context))
    }
    var showFloatingLanguageSheet by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasAccessibilityEnabled = ScreenReaderAccessibilityService.isAccessibilityEnabledInSettings(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val startOverlayService = {
        val intent = Intent(context, FloatingOverlayService::class.java).apply {
            action = FloatingOverlayService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(context, intent)
        } else {
            context.startService(intent)
        }
        scope.launch { preferences.setFloatingEnabled(true) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            startOverlayService()
        } else {
            onShowSnackbar("يرجى السماح بالإشعارات لتشغيل خدمة الزر العائم في الخلفية")
        }
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
        ) {
            item {
                FloatingHeroCard(
                    isFloatingRunning = isFloatingRunning,
                    hasOverlayPermission = hasOverlayPermission,
                    hasAccessibilityEnabled = hasAccessibilityEnabled || isAccessibilityConnected,
                    onToggleFloating = {
                        if (isFloatingRunning) {
                            context.startService(
                                Intent(context, FloatingOverlayService::class.java).apply {
                                    action = FloatingOverlayService.ACTION_STOP
                                }
                            )
                            scope.launch { preferences.setFloatingEnabled(false) }
                        } else {
                            if (!Settings.canDrawOverlays(context)) {
                                onShowSnackbar("يرجى تفعيل إذن الظهور فوق التطبيقات أولاً")
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                startOverlayService()
                            }
                        }
                    }
                )
            }

            item {
                PermissionStepCard(
                    stepTitle = stringResource(R.string.overlay_permission_title),
                    description = stringResource(R.string.overlay_permission_desc),
                    icon = Icons.Rounded.Layers,
                    isGranted = hasOverlayPermission,
                    actionTag = "grant_overlay_permission_button",
                    onActionClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                )
            }

            item {
                PermissionStepCard(
                    stepTitle = stringResource(R.string.accessibility_permission_title),
                    description = stringResource(R.string.accessibility_permission_desc),
                    icon = Icons.Rounded.AccessibilityNew,
                    isGranted = hasAccessibilityEnabled || isAccessibilityConnected,
                    actionTag = "grant_accessibility_permission_button",
                    onActionClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "تخصيص الزر العائم",
                            style = MaterialTheme.typography.titleMedium
                        )

                        val floatingLang = SupportedReadingLanguages.findByCode(settings.floatingLanguageCode)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showFloatingLanguageSheet = true }
                                .testTag("floating_language_selector")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("لغة قراءة الشاشة", style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        text = "${floatingLang.arabicName} (${floatingLang.nativeName})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "تغيير",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        Text(
                            text = "شفافية الزر العائم: ${(settings.floatingBubbleOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = settings.floatingBubbleOpacity,
                            onValueChange = { value ->
                                scope.launch { preferences.setFloatingBubbleOpacity(value) }
                            },
                            valueRange = 0.5f..1.0f
                        )

                        Text(
                            text = String.format("حجم الزر العائم: %.1fx", settings.floatingBubbleScale),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = settings.floatingBubbleScale,
                            onValueChange = { value ->
                                scope.launch { preferences.setFloatingBubbleScale(value) }
                            },
                            valueRange = 0.8f..1.35f
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "اختبار قراءة الشاشة الآن",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "جرّب قراءة محتوى الشاشة الحالية ككل باستخدام خدمة إمكانية الوصول، أو استمع لمعاينة قراءة الشاشة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                val acc = ScreenReaderAccessibilityService.getInstance()
                                if (acc != null) {
                                    val chunks = acc.captureFullScreenText()
                                    if (chunks.isNotEmpty()) {
                                        ttsManager.readWholeScreenText(
                                            chunks = chunks,
                                            title = "قراءة الشاشة الحالية",
                                            languageCode = settings.floatingLanguageCode,
                                            rate = settings.speechRate,
                                            pitch = settings.speechPitch
                                        )
                                    } else {
                                        onShowSnackbar("تعذر استخراج نصوص من الشاشة الحالية")
                                    }
                                } else {
                                    ttsManager.readWholeScreenText(
                                        chunks = listOf(
                                            "مرحباً بك في تطبيق اقرألي. عند تفعيل الزر العائم وخدمة إمكانية الوصول، يمكنك قراءة أي شاشة أو تطبيق آخر بالكامل بلمسة واحدة."
                                        ),
                                        title = "معاينة قراءة الشاشة",
                                        languageCode = settings.floatingLanguageCode,
                                        rate = settings.speechRate,
                                        pitch = settings.speechPitch
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_screen_read_button")
                        ) {
                            Icon(Icons.Rounded.TouchApp, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("اختبار قراءة الشاشة")
                        }

                        if (ttsState.lastCapturedScreenPreview.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "آخر نص تم التقاطه من الشاشة:",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = ttsState.lastCapturedScreenPreview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 6
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(76.dp)) }
        }
    }

    if (showFloatingLanguageSheet) {
        LanguageSelectionSheet(
            selectedCode = settings.floatingLanguageCode,
            availableCodes = ttsState.availableLanguageCodes,
            title = "لغة قراءة الشاشة للزر العائم",
            onSelectLanguage = { code ->
                scope.launch { preferences.setFloatingLanguage(code) }
            },
            onDismiss = { showFloatingLanguageSheet = false }
        )
    }
}

@Composable
private fun FloatingHeroCard(
    isFloatingRunning: Boolean,
    hasOverlayPermission: Boolean,
    hasAccessibilityEnabled: Boolean,
    onToggleFloating: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF0A4239), Color(0xFF0E5A4E), Color(0xFF1A7465))
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (isFloatingRunning) GoldAccent else Color.White.copy(alpha = 0.16f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = if (isFloatingRunning) Color(0xFF18201E) else Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.floating_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.floating_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Button(
                    onClick = onToggleFloating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFloatingRunning) Color(0xFFFFDAD6) else GoldAccent,
                        contentColor = Color(0xFF18201E)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("toggle_floating_bubble_button")
                ) {
                    Icon(
                        imageVector = if (isFloatingRunning) Icons.Rounded.StopCircle else Icons.Rounded.PlayCircle,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isFloatingRunning) {
                            stringResource(R.string.stop_floating_button)
                        } else {
                            stringResource(R.string.start_floating_button)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!hasOverlayPermission || !hasAccessibilityEnabled) {
                    Text(
                        text = "لتعمل القراءة فوق جميع التطبيقات، يرجى تفعيل الخطوتين التاليتين:",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFDDB8)
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    stepTitle: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    actionTag: String,
    onActionClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isGranted) MaterialTheme.colorScheme.primary else GoldAccent
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stepTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (isGranted) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (isGranted) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isGranted) stringResource(R.string.status_enabled) else stringResource(R.string.status_disabled),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = onActionClick,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(actionTag)
            ) {
                Text(if (isGranted) "مراجعة الإعداد" else stringResource(R.string.grant_permission))
            }
        }
    }
}
