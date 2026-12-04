package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.EqraliApplication
import com.example.R
import com.example.data.local.ReaderSettings
import com.example.data.model.ReaderSurfaceTheme
import com.example.data.model.SupportedReadingLanguages
import kotlinx.coroutines.launch

@Composable
fun LanguagesVoiceScreen(
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = (context.applicationContext as EqraliApplication).container
    val preferences = container.preferences
    val ttsManager = container.ttsManager

    val settings by preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = ReaderSettings())
    val ttsState by ttsManager.state.collectAsStateWithLifecycle()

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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ضبط الصوت وسرعة القراءة", style = MaterialTheme.typography.titleMedium)
                            }
                            IconButton(
                                onClick = {
                                    ttsManager.refreshAvailableLanguages()
                                    onShowSnackbar("تم تحديث قائمة اللغات المتوفرة على الجهاز")
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث اللغات")
                            }
                        }

                        Text(
                            text = String.format("${stringResource(R.string.speech_rate_label)}: %.2fx", settings.speechRate),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = settings.speechRate,
                            onValueChange = { rate ->
                                scope.launch {
                                    preferences.setSpeechRate(rate)
                                    ttsManager.updateRateAndPitch(rate, settings.speechPitch)
                                }
                            },
                            valueRange = 0.5f..2.0f,
                            modifier = Modifier.testTag("settings_speech_rate_slider")
                        )

                        Text(
                            text = String.format("${stringResource(R.string.speech_pitch_label)}: %.2f", settings.speechPitch),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = settings.speechPitch,
                            onValueChange = { pitch ->
                                scope.launch {
                                    preferences.setSpeechPitch(pitch)
                                    ttsManager.updateRateAndPitch(settings.speechRate, pitch)
                                }
                            },
                            valueRange = 0.7f..1.4f,
                            modifier = Modifier.testTag("settings_speech_pitch_slider")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.auto_detect_language),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "يكتشف العربية واللغات الأخرى تلقائياً عند التبديل",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoDetectLanguage,
                                onCheckedChange = { enabled ->
                                    scope.launch { preferences.setAutoDetectLanguage(enabled) }
                                }
                            )
                        }

                        Text("مظهر صفحة القراءة الافتراضي", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderSurfaceTheme.entries.forEach { theme ->
                                FilterChip(
                                    selected = settings.surfaceTheme == theme,
                                    onClick = { scope.launch { preferences.setSurfaceTheme(theme) } },
                                    label = { Text(theme.displayNameAr) }
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                                }.onFailure {
                                    onShowSnackbar("افتح إعدادات الهاتف > إمكانية الوصول > تحويل النص إلى كلام")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_system_tts_settings")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.open_tts_settings))
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.reading_language_label),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(SupportedReadingLanguages.ALL, key = { it.code }) { lang ->
                val isSelected = settings.defaultLanguageCode == lang.code
                val isAvailable = lang.code == "auto" || ttsState.availableLanguageCodes.contains(lang.code)

                Surface(
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch {
                                preferences.setDefaultLanguage(lang.code)
                                ttsManager.updateLanguage(lang.code)
                            }
                        }
                        .testTag("default_lang_${lang.code}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lang.arabicName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${lang.nativeName} • ${
                                    if (lang.code == "auto") "تحديد تلقائي للغة"
                                    else if (isAvailable) "جاهز على الجهاز"
                                    else "غير محمّل في محرك TTS"
                                }",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (lang.code != "auto") {
                            IconButton(
                                onClick = {
                                    ttsManager.readWholeScreenText(
                                        chunks = listOf(sampleGreetingForLanguage(lang.code)),
                                        title = "اختبار ${lang.arabicName}",
                                        languageCode = lang.code,
                                        rate = settings.speechRate,
                                        pitch = settings.speechPitch
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("test_voice_${lang.code}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VolumeUp,
                                    contentDescription = "اختبار الصوت",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(76.dp)) }
        }
    }
}

private fun sampleGreetingForLanguage(code: String): String {
    return when (code) {
        "ar" -> "مرحباً بك في تطبيق اقرألي لقراءة الكتب والعرائض بصوت واضح."
        "en" -> "Welcome to Eqrali. Your books and documents are ready to listen."
        "fr" -> "Bienvenue sur Eqrali. Vos livres et documents sont prêts à être lus."
        "es" -> "Bienvenido a Eqrali. Tus libros y documentos están listos para escuchar."
        "de" -> "Willkommen bei Eqrali. Ihre Bücher und Dokumente sind bereit zum Vorlesen."
        "tr" -> "Eqrali uygulamasına hoş geldiniz. Kitaplarınız ve belgeleriniz dinlemeye hazır."
        "it" -> "Benvenuto in Eqrali. I tuoi libri e documenti sono pronti per l'ascolto."
        "ru" -> "Добро пожаловать в приложение Eqrali. Ваши книги готовы к чтению вслух."
        "ur" -> "اقرألی میں خوش آمدید۔ آپ کی کتابیں اور دستاویزات سننے کے لیے تیار ہیں۔"
        else -> "Welcome to Eqrali."
    }
}
