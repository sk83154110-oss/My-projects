package com.accessible.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

// ============================================================================
// Settings Screen (Announcements, Sounds, Chess engine, Updates)
// ============================================================================

@Composable
internal fun SettingsScreen(
    selectedLanguage: AppLanguage = AppLanguage.ENGLISH_US,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    defaultEngine: EngineChoice = EngineChoice.CLASSIC,
    separateEnginesEnabled: Boolean = false,
    whiteEngineChoice: EngineChoice = EngineChoice.CLASSIC,
    blackEngineChoice: EngineChoice = EngineChoice.CLASSIC,
    voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.HINDI,
    isCheckingForUpdates: Boolean = false,
    focusAnnouncementSettings: Boolean = false,
    onAnnouncementFocusHandled: () -> Unit = {},
    onOpenAnnouncementSettings: () -> Unit = {},
    onOpenSoundSettings: () -> Unit,
    onOpenTtsAndLanguageSettings: () -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    onOpenVoiceInputSettings: () -> Unit = {},
    playerName: String = "",
    onResetPlayerName: () -> Unit = {},
    ratingRowLabel: String = "Unrated, 0 of 5 games played",
    onResetPlayerRating: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val announcementButtonFocus = remember { FocusRequester() }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(focusAnnouncementSettings, windowInfo.isWindowFocused) {
        if (!focusAnnouncementSettings) return@LaunchedEffect
        if (!windowInfo.isWindowFocused) return@LaunchedEffect
        delay(120L)
        try {
            announcementButtonFocus.requestFocus()
        } catch (_: Throwable) {
        } finally {
            onAnnouncementFocusHandled()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = bottomBar
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Settings",
                    backTag = "settings_back_button",
                    onBack = onBack
                )

                // Announcements section opening the dedicated Announcement settings page
                Text(
                    text = "Announcements",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onOpenAnnouncementSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .focusRequester(announcementButtonFocus)
                        .focusable()
                        .testTag("settings_announcement_settings")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Announcement settings",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Sounds section opening the dedicated Sound settings page
                Text(
                    text = "Sounds",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onOpenSoundSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("settings_sound_settings")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Sound settings",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // TTS and language section opening the dedicated TTS and language settings page
                Text(
                    text = "TTS and language",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onOpenTtsAndLanguageSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("settings_tts_language_settings")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "TTS and language settings",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = selectedLanguage.displayLabel,
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Chess engine section opening the dedicated engine selector screen
                Text(
                    text = "Chess engine",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onOpenEngineSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("settings_engine_settings")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartToy,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Chess engine settings",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val engineSubtitle = if (separateEnginesEnabled) {
                                "White: ${whiteEngineChoice.displayName}, Black: ${blackEngineChoice.displayName}"
                            } else {
                                defaultEngine.displayName
                            }
                            Text(
                                text = engineSubtitle,
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Voice input section opening the dedicated Voice input settings page
                Text(
                    text = "Voice input",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onOpenVoiceInputSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("settings_voice_input_settings")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentGold,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voice input settings",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = voiceInputLanguage.displayLabel,
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Profile section for resetting the saved player name
                Text(
                    text = "Profile",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onResetPlayerName,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentDanger),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("settings_reset_name")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentDanger,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reset name",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = playerName.ifBlank { "No name saved" },
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Button(
                    onClick = onResetPlayerRating,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.Surface,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("settings_reset_rating")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reset rating",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = ratingRowLabel,
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // On-demand app update check
                Text(
                    text = "Updates",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Button(
                    onClick = onCheckForUpdates,
                    enabled = !isCheckingForUpdates,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.SurfaceElevated,
                        contentColor = HighContrastPalette.TextPrimary,
                        disabledContainerColor = HighContrastPalette.Surface,
                        disabledContentColor = HighContrastPalette.TextSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .testTag("settings_check_updates")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = HighContrastPalette.AccentCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isCheckingForUpdates) "Checking for updates" else "Check for updates",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

// ============================================================================
// Dedicated TTS and Language Settings Screen
// (Language, TTS Engine, Voice, Speech Rate, Play Sample)
// ============================================================================

@Composable
internal fun TtsAndLanguageSettingsScreen(
    selectedLanguage: AppLanguage,
    selectedEnginePackage: String?,
    availableEngines: List<TtsEngineOption>,
    selectedVoiceName: String?,
    availableVoices: List<TtsVoiceOption>,
    speechRate: Float = SpeechRateConfig.DEFAULT_RATE,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectEngine: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSpeechRateChange: (Float) -> Unit = {},
    onPlaySample: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val languageEngines = remember(availableEngines, selectedLanguage) {
        ChessAudioController.filterEnginesForLanguage(availableEngines, selectedLanguage)
    }

    val selectedEngineLabel = languageEngines
        .firstOrNull { it.packageName == selectedEnginePackage }
        ?.label
        ?: languageEngines.firstOrNull()?.label
        ?: "System default"

    val languageVoices = remember(availableVoices, selectedLanguage) {
        ChessAudioController.filterVoicesForLanguage(availableVoices, selectedLanguage)
    }

    val selectedVoiceLabel = languageVoices
        .firstOrNull { it.name == selectedVoiceName }
        ?.label
        ?: languageVoices.firstOrNull()?.label
        ?: "System default"

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "TTS and language settings",
                    backTag = "tts_language_settings_back",
                    onBack = onBack
                )

                // 1. Language dropdown
                AccessibleDropdownSection(
                    headingText = "Select your language",
                    currentValue = selectedLanguage.displayLabel,
                    dropdownTag = "settings_language_dropdown",
                    items = AppLanguage.entries.map { lang ->
                        DropdownOption(
                            id = lang.code,
                            label = lang.displayLabel,
                            isSelected = lang == selectedLanguage,
                            tag = "settings_lang_${lang.code}"
                        )
                    },
                    onItemSelected = { id ->
                        onSelectLanguage(AppLanguage.fromCode(id))
                    }
                )

                // 2. TTS engine dropdown
                AccessibleDropdownSection(
                    headingText = "Select TTS engine",
                    currentValue = selectedEngineLabel,
                    dropdownTag = "settings_engine_dropdown",
                    items = languageEngines.map { engine ->
                        DropdownOption(
                            id = engine.packageName,
                            label = engine.label,
                            isSelected = engine.packageName == selectedEnginePackage,
                            tag = "settings_engine_${engine.packageName}"
                        )
                    },
                    emptyPlaceholder = "System default",
                    onItemSelected = onSelectEngine
                )

                // 3. Voice dropdown
                AccessibleDropdownSection(
                    headingText = "Voice",
                    currentValue = selectedVoiceLabel,
                    dropdownTag = "settings_voice_dropdown",
                    items = languageVoices.map { voice ->
                        DropdownOption(
                            id = voice.name,
                            label = voice.label,
                            isSelected = voice.name == selectedVoiceName,
                            tag = "settings_voice_${voice.name}"
                        )
                    },
                    emptyPlaceholder = "System default",
                    onItemSelected = onSelectVoice
                )

                // 4. Speech rate slider directly after Voice and directly before Play sample
                val normalizedRate = SpeechRateConfig.normalize(speechRate)
                val speechRateStateDesc = SpeechRateConfig.formatStateDescription(normalizedRate)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = HighContrastPalette.SurfaceElevated,
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clearAndSetSemantics {},
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Speech rate",
                                color = HighContrastPalette.AccentGold,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = speechRateStateDesc,
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = normalizedRate,
                            onValueChange = { raw ->
                                val snapped = SpeechRateConfig.normalize(raw)
                                if (snapped != normalizedRate) {
                                    onSpeechRateChange(snapped)
                                }
                            },
                            valueRange = SpeechRateConfig.MIN_RATE..SpeechRateConfig.MAX_RATE,
                            steps = SpeechRateConfig.SLIDER_STEPS,
                            colors = SliderDefaults.colors(
                                thumbColor = HighContrastPalette.AccentGold,
                                activeTrackColor = HighContrastPalette.AccentGold,
                                inactiveTrackColor = HighContrastPalette.Surface,
                                activeTickColor = HighContrastPalette.Background,
                                inactiveTickColor = HighContrastPalette.TextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_speech_rate_slider")
                                .semantics {
                                    contentDescription = "Speech rate"
                                    stateDescription = speechRateStateDesc
                                }
                        )
                    }
                }

                // 5. Play sample button
                Button(
                    onClick = onPlaySample,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .testTag("settings_play_sample")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Play sample",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

// ============================================================================
// Dedicated Announcement Settings Screen
// (Move/Detail/Turn/Voice/Learn Announcement Switches)
// ============================================================================

@Composable
internal fun AnnouncementSettingsScreen(
    moveExplanationEnabled: Boolean = true,
    moveAndExplanationEnabled: Boolean = true,
    turnAnnouncementEnabled: Boolean = true,
    listeningAnnouncementEnabled: Boolean = true,
    recognisedMoveAnnouncementEnabled: Boolean = true,
    questionAnnouncementEnabled: Boolean = true,
    optionsAnnouncementEnabled: Boolean = true,
    onToggleMoveExplanation: (Boolean) -> Unit = {},
    onToggleMoveAndExplanation: (Boolean) -> Unit = {},
    onToggleTurnAnnouncement: (Boolean) -> Unit = {},
    onToggleListeningAnnouncement: (Boolean) -> Unit = {},
    onToggleRecognisedMoveAnnouncement: (Boolean) -> Unit = {},
    onToggleQuestionAnnouncement: (Boolean) -> Unit = {},
    onToggleOptionsAnnouncement: (Boolean) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Announcement settings",
                    backTag = "announcement_settings_back",
                    onBack = onBack
                )

                // 1. Move explanation switch
                SettingsToggleSwitchRow(
                    label = "Move explanation",
                    checked = moveExplanationEnabled,
                    tag = "settings_move_explanation_switch",
                    onCheckedChange = onToggleMoveExplanation
                )

                // 2 & 3. Detail announcement and Turn announcement switches (when Move explanation is ON)
                if (moveExplanationEnabled) {
                    SettingsToggleSwitchRow(
                        label = "Detail announcement",
                        checked = moveAndExplanationEnabled,
                        tag = "settings_move_and_explanation_switch",
                        onCheckedChange = onToggleMoveAndExplanation
                    )
                    SettingsToggleSwitchRow(
                        label = "Turn announcement",
                        checked = turnAnnouncementEnabled,
                        tag = "settings_turn_announcement_switch",
                        onCheckedChange = onToggleTurnAnnouncement
                    )
                }

                // 4 & 5. Voice announcement switches (always visible even when Move explanation is OFF)
                SettingsToggleSwitchRow(
                    label = "Listening announcement",
                    checked = listeningAnnouncementEnabled,
                    tag = "settings_listening_announcement_switch",
                    onCheckedChange = onToggleListeningAnnouncement
                )
                SettingsToggleSwitchRow(
                    label = "Recognised move announcement",
                    checked = recognisedMoveAnnouncementEnabled,
                    tag = "settings_recognised_move_announcement_switch",
                    onCheckedChange = onToggleRecognisedMoveAnnouncement
                )
                SettingsToggleSwitchRow(
                    label = "Question announcement",
                    checked = questionAnnouncementEnabled,
                    tag = "settings_question_announcement_switch",
                    onCheckedChange = onToggleQuestionAnnouncement
                )
                SettingsToggleSwitchRow(
                    label = "Options announcement",
                    checked = optionsAnnouncementEnabled,
                    tag = "settings_options_announcement_switch",
                    onCheckedChange = onToggleOptionsAnnouncement
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleSwitchRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.SurfaceElevated,
        border = BorderStroke(
            width = 2.dp,
            color = if (checked) HighContrastPalette.AccentGold else HighContrastPalette.Border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag(tag)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = HighContrastPalette.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            // Semantics handled by parent toggleable Row so TalkBack announces once.
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = HighContrastPalette.Background,
                    checkedTrackColor = HighContrastPalette.AccentGold,
                    uncheckedThumbColor = HighContrastPalette.TextPrimary,
                    uncheckedTrackColor = HighContrastPalette.Surface,
                    uncheckedBorderColor = HighContrastPalette.Border
                ),
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

// ============================================================================
// Dedicated Sound Settings Screen (Background Music + All 12 Game Sound Events)
// ============================================================================

@Composable
internal fun SoundSettingsScreen(
    soundChoices: Map<SoundEvent, SoundChoice?>,
    soundEnabled: Map<SoundEvent, Boolean> = SoundEvent.entries.associateWith { true },
    customSounds: Map<SoundEvent, List<CustomSoundEntry>>,
    onOpenBackgroundMusicSettings: () -> Unit,
    onOpenSoundPicker: (SoundEvent) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Sound settings",
                    backTag = "sound_settings_back",
                    onBack = onBack
                )

                Button(
                    onClick = onOpenBackgroundMusicSettings,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.SurfaceElevated,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("sound_settings_background_music")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = HighContrastPalette.AccentCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Background music settings",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = HighContrastPalette.TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (event in SoundEvent.entries) {
                        val isEnabled = soundEnabled[event] != false
                        val choice = soundChoices[event]
                        val currentLabel = when {
                            !isEnabled -> "Off"
                            choice == null -> "None"
                            else -> soundChoiceDisplayLabel(
                                choice = choice,
                                customSounds = customSounds[event].orEmpty()
                            )
                        }
                        SoundEventRowButton(
                            eventLabel = event.label,
                            currentSoundLabel = currentLabel,
                            tag = "settings_sound_${event.key}",
                            onClick = { onOpenSoundPicker(event) }
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// Background Music Settings Screen
// (On/Off toggle, TalkBack Volume Slider 1..10, Play/Pause, Track List, Choose from file, Save)
// ============================================================================

@Composable
internal fun BackgroundMusicSettingsScreen(
    draftEnabled: Boolean,
    draftVolume: Int,
    draftDuckingEnabled: Boolean = true,
    draftSelectedTrackId: String?,
    tracks: List<CustomSoundEntry>,
    onToggleEnabled: (Boolean) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleDuckingEnabled: (Boolean) -> Unit = {},
    onSelectTrack: (String) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onChooseFromFile: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var removeRevealedId by remember(tracks, draftEnabled) { mutableStateOf<String?>(null) }
    val disabledTextColor = Color(0xFF7B879D)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Background music settings",
                    backTag = "bg_music_back",
                    onBack = onBack
                )

                // 1. On / Off toggle
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = HighContrastPalette.SurfaceElevated,
                    border = BorderStroke(
                        width = 2.dp,
                        color = if (draftEnabled) HighContrastPalette.AccentGold else HighContrastPalette.Border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("bg_music_toggle")
                        .toggleable(
                            value = draftEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleEnabled
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Background music",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = draftEnabled,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = HighContrastPalette.Background,
                                checkedTrackColor = HighContrastPalette.AccentGold,
                                uncheckedThumbColor = HighContrastPalette.TextPrimary,
                                uncheckedTrackColor = HighContrastPalette.Surface,
                                uncheckedBorderColor = HighContrastPalette.Border
                            ),
                            modifier = Modifier.clearAndSetSemantics {}
                        )
                    }
                }

                if (draftEnabled) {
                    // 2. Volume slider 1 to 10 (TalkBack 1-finger swipe up/down increments/decrements by 1 step,
                    // double-tap-and-hold drag also works, announces "Volume X of 10").
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HighContrastPalette.SurfaceElevated,
                        border = BorderStroke(2.dp, HighContrastPalette.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Volume $draftVolume of 10",
                                color = HighContrastPalette.AccentGold,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                            Slider(
                                value = draftVolume.toFloat(),
                                onValueChange = { raw ->
                                    val step = raw.roundToInt().coerceIn(
                                        BackgroundMusicPlayer.MIN_VOLUME,
                                        BackgroundMusicPlayer.MAX_VOLUME
                                    )
                                    if (step != draftVolume) {
                                        onVolumeChange(step)
                                    }
                                },
                                valueRange = BackgroundMusicPlayer.MIN_VOLUME.toFloat()..BackgroundMusicPlayer.MAX_VOLUME.toFloat(),
                                steps = 8,
                                colors = SliderDefaults.colors(
                                    thumbColor = HighContrastPalette.AccentGold,
                                    activeTrackColor = HighContrastPalette.AccentGold,
                                    inactiveTrackColor = HighContrastPalette.Surface,
                                    activeTickColor = HighContrastPalette.Background,
                                    inactiveTickColor = HighContrastPalette.TextSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("bg_music_volume_slider")
                                    .semantics {
                                        contentDescription = "Background music volume"
                                        stateDescription = "Volume $draftVolume of 10"
                                    }
                            )
                        }
                    }

                    // 3. Audio ducking on/off toggle (app-only; defaults to ON)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HighContrastPalette.SurfaceElevated,
                        border = BorderStroke(
                            width = 2.dp,
                            color = if (draftDuckingEnabled) HighContrastPalette.AccentGold else HighContrastPalette.Border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("audio_ducking_toggle")
                            .toggleable(
                                value = draftDuckingEnabled,
                                role = Role.Switch,
                                onValueChange = onToggleDuckingEnabled
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Audio ducking",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = draftDuckingEnabled,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = HighContrastPalette.Background,
                                    checkedTrackColor = HighContrastPalette.AccentGold,
                                    uncheckedThumbColor = HighContrastPalette.TextPrimary,
                                    uncheckedTrackColor = HighContrastPalette.Surface,
                                    uncheckedBorderColor = HighContrastPalette.Border
                                ),
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    }
                }

                // 4. User's track list
                Text(
                    text = "Tracks",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                if (tracks.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HighContrastPalette.Surface,
                        border = BorderStroke(1.dp, HighContrastPalette.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No tracks added yet. Tap Choose from file to add background music.",
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tracks.forEachIndexed { idx, entry ->
                            val isSelected = draftEnabled && draftSelectedTrackId == entry.id
                            val isRemoveShown = draftEnabled && removeRevealedId == entry.id

                            BackgroundMusicTrackItem(
                                trackIndex = idx + 1,
                                fileName = entry.displayName,
                                isSelected = isSelected,
                                enabled = draftEnabled,
                                showRemoveButton = isRemoveShown,
                                onSelect = {
                                    removeRevealedId = null
                                    onSelectTrack(entry.id)
                                },
                                onLongClick = {
                                    removeRevealedId = if (isRemoveShown) null else entry.id
                                },
                                onRemove = {
                                    removeRevealedId = null
                                    onRemoveTrack(entry.id)
                                }
                            )
                        }
                    }
                }

                // 5. Choose from file button (non-clickable item with no click action when toggle is off)
                if (draftEnabled) {
                    Button(
                        onClick = {
                            removeRevealedId = null
                            onChooseFromFile()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.SurfaceElevated,
                            contentColor = HighContrastPalette.TextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("bg_music_choose_from_file")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = HighContrastPalette.AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Choose from file",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HighContrastPalette.Surface,
                        border = BorderStroke(2.dp, HighContrastPalette.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("bg_music_choose_from_file")
                            .semantics(mergeDescendants = true) {
                                disabled()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = disabledTextColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Choose from file",
                                color = disabledTextColor,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BackgroundMusicTrackItem(
    trackIndex: Int,
    fileName: String,
    isSelected: Boolean,
    enabled: Boolean,
    showRemoveButton: Boolean,
    onSelect: () -> Unit,
    onLongClick: () -> Unit,
    onRemove: () -> Unit
) {
    val disabledTextColor = Color(0xFF7B879D)
    val borderColor = if (enabled && isSelected) HighContrastPalette.AccentGold else HighContrastPalette.Border
    val containerColor = if (enabled && isSelected) HighContrastPalette.SurfaceElevated else HighContrastPalette.Surface
    val labelColor = when {
        !enabled -> disabledTextColor
        isSelected -> HighContrastPalette.AccentGold
        else -> HighContrastPalette.TextPrimary
    }
    val iconTint = when {
        !enabled -> disabledTextColor
        isSelected -> HighContrastPalette.AccentGold
        else -> HighContrastPalette.TextSecondary
    }
    val rowText = if (enabled && isSelected) "$fileName, selected" else fileName

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(if (enabled && isSelected) 3.dp else 2.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(14.dp))
                .testTag("bg_music_track_$trackIndex")
                .then(
                    if (enabled) {
                        Modifier.combinedClickable(
                            role = Role.RadioButton,
                            onClick = onSelect,
                            onLongClick = onLongClick,
                            onLongClickLabel = "Show remove button"
                        )
                    } else {
                        Modifier.semantics(mergeDescendants = true) {
                            disabled()
                            role = Role.RadioButton
                        }
                    }
                )
                .semantics {
                    selected = enabled && isSelected
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (enabled && isSelected) {
                        Icons.Rounded.RadioButtonChecked
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = rowText,
                    color = labelColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (enabled && showRemoveButton) {
            Button(
                onClick = onRemove,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HighContrastPalette.AccentDanger,
                    contentColor = HighContrastPalette.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("bg_music_remove_$trackIndex")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Remove",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

internal data class DropdownOption(
    val id: String,
    val label: String,
    val isSelected: Boolean,
    val tag: String,
    val summary: String? = null
)

@Composable
internal fun AccessibleDropdownSection(
    headingText: String,
    currentValue: String,
    dropdownTag: String,
    items: List<DropdownOption>,
    onItemSelected: (String) -> Unit,
    emptyPlaceholder: String = "System default",
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    if (!enabled && expanded) {
        expanded = false
    }
    val disabledTextColor = Color(0xFF7B879D)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = headingText,
            color = if (enabled) HighContrastPalette.AccentGold else disabledTextColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { if (enabled) expanded = true },
                enabled = enabled,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, if (enabled) HighContrastPalette.AccentCyan else HighContrastPalette.Border),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HighContrastPalette.SurfaceElevated,
                    contentColor = HighContrastPalette.TextPrimary,
                    disabledContainerColor = HighContrastPalette.Surface,
                    disabledContentColor = disabledTextColor
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .testTag(dropdownTag)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = currentValue,
                        color = if (enabled) HighContrastPalette.TextPrimary else disabledTextColor,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = if (enabled) HighContrastPalette.AccentCyan else disabledTextColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(HighContrastPalette.Surface)
                    .widthIn(min = 240.dp, max = 420.dp)
                    .heightIn(max = 360.dp)
            ) {
                if (items.isEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = emptyPlaceholder,
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        onClick = { expanded = false }
                    )
                } else {
                    for (item in items) {
                        DropdownMenuItem(
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag(item.tag)
                                .semantics { selected = item.isSelected },
                            text = {
                                if (!item.summary.isNullOrBlank()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = item.label,
                                            color = if (item.isSelected) {
                                                HighContrastPalette.AccentGold
                                            } else {
                                                HighContrastPalette.TextPrimary
                                            },
                                            fontSize = 16.sp,
                                            fontWeight = if (item.isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                        )
                                        Text(
                                            text = item.summary,
                                            color = HighContrastPalette.TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                } else {
                                    Text(
                                        text = item.label,
                                        color = if (item.isSelected) {
                                            HighContrastPalette.AccentGold
                                        } else {
                                            HighContrastPalette.TextPrimary
                                        },
                                        fontSize = 16.sp,
                                        fontWeight = if (item.isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    )
                                }
                            },
                            trailingIcon = if (item.isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = HighContrastPalette.AccentGold,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                expanded = false
                                onItemSelected(item.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundEventRowButton(
    eventLabel: String,
    currentSoundLabel: String,
    tag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, HighContrastPalette.Border),
        colors = ButtonDefaults.buttonColors(
            containerColor = HighContrastPalette.Surface,
            contentColor = HighContrastPalette.TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = HighContrastPalette.AccentGold,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = eventLabel,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = currentSoundLabel,
                    color = HighContrastPalette.TextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = HighContrastPalette.TextSecondary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// ============================================================================
// Per-Event Sound Picker Screen
// (Built-in Sound 1..5 -> Permanent Custom Sound 6+ -> Choose from files -> Save)
// Each row has a checkbox-style selector (does not play) + separate Play/Pause preview button.
// ============================================================================

@Composable
internal fun SoundPickerScreen(
    event: SoundEvent,
    isEventEnabled: Boolean = true,
    selectedChoice: SoundChoice?,
    customSounds: List<CustomSoundEntry>,
    onToggleEnabled: (Boolean) -> Unit = {},
    onSelectBuiltIn: (Int) -> Unit,
    onSelectCustomSound: (CustomSoundEntry) -> Unit,
    onRemoveCustomSound: (String) -> Unit,
    onChooseFromFiles: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    // Tracks which custom sound (if any) currently has its long-press Remove button revealed.
    var removeRevealedId by remember(event, customSounds, isEventEnabled) { mutableStateOf<String?>(null) }
    val disabledTextColor = Color(0xFF7B879D)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScreenBackHeader(
                    title = event.label,
                    backTag = "sound_picker_back",
                    onBack = onBack
                )

                // Independent On/Off switch for this game sound (always usable).
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = HighContrastPalette.SurfaceElevated,
                    border = BorderStroke(
                        width = 2.dp,
                        color = if (isEventEnabled) HighContrastPalette.AccentGold else HighContrastPalette.Border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("sound_event_enabled_switch")
                        .toggleable(
                            value = isEventEnabled,
                            role = Role.Switch,
                            onValueChange = { enabled ->
                                removeRevealedId = null
                                onToggleEnabled(enabled)
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = event.label,
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        // Semantics handled by parent toggleable Row so TalkBack announces once.
                        Switch(
                            checked = isEventEnabled,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = HighContrastPalette.Background,
                                checkedTrackColor = HighContrastPalette.AccentGold,
                                uncheckedThumbColor = HighContrastPalette.TextPrimary,
                                uncheckedTrackColor = HighContrastPalette.Surface,
                                uncheckedBorderColor = HighContrastPalette.Border
                            ),
                            modifier = Modifier.clearAndSetSemantics {}
                        )
                    }
                }

                // Built-in sounds (Sound 1 .. Sound 5): single-choice rows, tap selects, plays, and saves.
                for (index in 0 until SoundChoice.BUILT_IN_COUNT) {
                    val isSelected = isEventEnabled &&
                        selectedChoice is SoundChoice.BuiltIn &&
                        selectedChoice.index == index
                    BuiltInSoundOptionRow(
                        soundNumber = index + 1,
                        isSelected = isSelected,
                        enabled = isEventEnabled,
                        onSelect = {
                            removeRevealedId = null
                            onSelectBuiltIn(index)
                        }
                    )
                }

                // Custom sounds added via Choose from your files join the same list as rows showing only their name.
                customSounds.forEachIndexed { idx, entry ->
                    val number = SoundChoice.BUILT_IN_COUNT + idx + 1
                    val isSelected = isEventEnabled &&
                        selectedChoice is SoundChoice.CustomFile &&
                        (selectedChoice.id == entry.id || selectedChoice.uri == entry.uri)
                    val isRemoveShown = isEventEnabled && removeRevealedId == entry.id

                    CustomSoundOptionItem(
                        soundNumber = number,
                        fileName = entry.displayName,
                        isSelected = isSelected,
                        showRemoveButton = isRemoveShown,
                        enabled = isEventEnabled,
                        onSelect = {
                            removeRevealedId = null
                            onSelectCustomSound(entry)
                        },
                        onLongClick = {
                            removeRevealedId = if (isRemoveShown) null else entry.id
                        },
                        onRemove = {
                            removeRevealedId = null
                            onRemoveCustomSound(entry.id)
                        }
                    )
                }

                // Choose from your files (non-clickable item with no click action when toggle is off).
                if (isEventEnabled) {
                    Button(
                        onClick = {
                            removeRevealedId = null
                            onChooseFromFiles()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.SurfaceElevated,
                            contentColor = HighContrastPalette.TextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("sound_choose_from_files")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = HighContrastPalette.AccentCyan,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Choose from your files",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HighContrastPalette.Surface,
                        border = BorderStroke(2.dp, HighContrastPalette.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("sound_choose_from_files")
                            .semantics(mergeDescendants = true) {
                                disabled()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = disabledTextColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Choose from your files",
                                color = disabledTextColor,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuiltInSoundOptionRow(
    soundNumber: Int,
    isSelected: Boolean,
    enabled: Boolean = true,
    onSelect: () -> Unit
) {
    val disabledTextColor = Color(0xFF7B879D)
    val borderColor = if (enabled && isSelected) HighContrastPalette.AccentGold else HighContrastPalette.Border
    val containerColor = if (enabled && isSelected) HighContrastPalette.SurfaceElevated else HighContrastPalette.Surface
    val labelColor = when {
        !enabled -> disabledTextColor
        isSelected -> HighContrastPalette.AccentGold
        else -> HighContrastPalette.TextPrimary
    }
    val iconTint = when {
        !enabled -> disabledTextColor
        isSelected -> HighContrastPalette.AccentGold
        else -> HighContrastPalette.TextSecondary
    }
    val rowText = if (enabled && isSelected) "Sound $soundNumber, selected" else "Sound $soundNumber"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (enabled && isSelected) 3.dp else 2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag("sound_option_$soundNumber")
            .then(
                if (enabled) {
                    Modifier.clickable(role = Role.RadioButton, onClick = onSelect)
                } else {
                    Modifier.semantics(mergeDescendants = true) {
                        disabled()
                        role = Role.RadioButton
                    }
                }
            )
            .semantics {
                selected = enabled && isSelected
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (enabled && isSelected) {
                    Icons.Rounded.RadioButtonChecked
                } else {
                    Icons.Rounded.RadioButtonUnchecked
                },
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = rowText,
                color = labelColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomSoundOptionItem(
    soundNumber: Int,
    fileName: String,
    isSelected: Boolean,
    showRemoveButton: Boolean,
    enabled: Boolean = true,
    onSelect: () -> Unit,
    onLongClick: () -> Unit,
    onRemove: () -> Unit
) {
    val disabledTextColor = Color(0xFF7B879D)
    val borderColor = if (enabled && isSelected) HighContrastPalette.AccentGold else HighContrastPalette.Border
    val containerColor = if (enabled && isSelected) HighContrastPalette.SurfaceElevated else HighContrastPalette.Surface
    val labelColor = when {
        !enabled -> disabledTextColor
        isSelected -> HighContrastPalette.AccentGold
        else -> HighContrastPalette.TextPrimary
    }
    val iconTint = when {
        !enabled -> disabledTextColor
        isSelected -> HighContrastPalette.AccentGold
        else -> HighContrastPalette.TextSecondary
    }
    val rowText = if (enabled && isSelected) "$fileName, selected" else fileName

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(if (enabled && isSelected) 3.dp else 2.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(14.dp))
                .testTag("sound_option_$soundNumber")
                .then(
                    if (enabled) {
                        Modifier.combinedClickable(
                            role = Role.RadioButton,
                            onClick = onSelect,
                            onLongClick = onLongClick,
                            onLongClickLabel = "Show remove button"
                        )
                    } else {
                        Modifier.semantics(mergeDescendants = true) {
                            disabled()
                            role = Role.RadioButton
                        }
                    }
                )
                .semantics {
                    selected = enabled && isSelected
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (enabled && isSelected) {
                        Icons.Rounded.RadioButtonChecked
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = rowText,
                    color = labelColor,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (enabled && showRemoveButton) {
            Button(
                onClick = onRemove,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HighContrastPalette.AccentDanger,
                    contentColor = HighContrastPalette.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("sound_remove_$soundNumber")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Remove",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

// ============================================================================
// Chess Engine Settings Screen (Mode Dropdown + Single/Dual Engine Pickers)
// ============================================================================

@Composable
internal fun EngineSettingsScreen(
    selectedEngine: EngineChoice,
    separateEnginesEnabled: Boolean,
    selectedWhiteEngine: EngineChoice,
    selectedBlackEngine: EngineChoice,
    whiteStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
    blackStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
    whiteMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
    blackMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
    whiteLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    blackLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    leelaActiveNetworkId: String = LeelaNetwork.DEFAULT.id,
    downloadedLeelaNetworks: Set<LeelaNetwork> = emptySet(),
    leelaNetworkInstalled: Boolean = false,
    leelaDownload: LeelaDownloadState? = null,
    downloadedMaiaModels: Set<MaiaModel> = emptySet(),
    maiaActiveModelId: String = "",
    maiaDownload: MaiaDownloadState? = null,
    language: AppLanguage = AppLanguage.ENGLISH_US,
    onSelectEngine: (EngineChoice) -> Unit,
    onToggleSeparateEngines: (Boolean) -> Unit,
    onSelectWhiteEngine: (EngineChoice) -> Unit,
    onSelectBlackEngine: (EngineChoice) -> Unit,
    onWhiteStockfishRatingChange: (Int) -> Unit = {},
    onBlackStockfishRatingChange: (Int) -> Unit = {},
    onWhiteMaiaRatingChange: (Int) -> Unit = {},
    onBlackMaiaRatingChange: (Int) -> Unit = {},
    onWhiteLeelaLevelChange: (Int) -> Unit = {},
    onBlackLeelaLevelChange: (Int) -> Unit = {},
    onDownloadLeelaNetwork: () -> Unit = {},
    onCancelLeelaDownload: () -> Unit = {},
    onOpenLeelaNetwork: () -> Unit = {},
    onOpenMaiaModel: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Chess engine",
                    backTag = "engine_settings_back",
                    onBack = onBack
                )

                AccessibleDropdownSection(
                    headingText = "Select default engine",
                    currentValue = if (separateEnginesEnabled) "Dual engine" else "Single engine",
                    dropdownTag = "engine_mode_dropdown",
                    items = listOf(
                        DropdownOption(
                            id = "dual",
                            label = "Dual engine",
                            isSelected = separateEnginesEnabled,
                            tag = "engine_mode_dual"
                        ),
                        DropdownOption(
                            id = "single",
                            label = "Single engine",
                            isSelected = !separateEnginesEnabled,
                            tag = "engine_mode_single"
                        )
                    ),
                    onItemSelected = { id ->
                        onToggleSeparateEngines(id == "dual")
                    }
                )

                if (!separateEnginesEnabled) {
                    AccessibleDropdownSection(
                        headingText = "Select your engine",
                        currentValue = ChessStrings.engineName(selectedEngine, language),
                        dropdownTag = "engine_default_dropdown",
                        items = ChessEngines.all.map { engine ->
                            DropdownOption(
                                id = engine.choice.id,
                                label = ChessStrings.engineName(engine.choice, language),
                                isSelected = engine.choice == selectedEngine,
                                tag = "engine_default_${engine.choice.id}",
                                summary = ChessStrings.engineSummary(engine.choice, language)
                            )
                        },
                        onItemSelected = { id ->
                            onSelectEngine(EngineChoice.fromId(id))
                        }
                    )

                    Text(
                        text = ChessStrings.engineSummary(selectedEngine, language),
                        color = HighContrastPalette.TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .testTag("engine_single_description")
                            .semantics { heading() }
                    )

                    if (selectedEngine == EngineChoice.STOCKFISH) {
                        Text(
                            text = ChessStrings.STOCKFISH_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_stockfish_licence")
                        )

                        StockfishRatingSliderCard(
                            label = "White Stockfish rating",
                            rating = whiteStockfishRating,
                            sliderTag = "engine_white_rating_slider",
                            onRatingChange = onWhiteStockfishRatingChange
                        )

                        StockfishRatingSliderCard(
                            label = "Black Stockfish rating",
                            rating = blackStockfishRating,
                            sliderTag = "engine_black_rating_slider",
                            onRatingChange = onBlackStockfishRatingChange
                        )
                    } else if (selectedEngine == EngineChoice.MAIA) {
                        Text(
                            text = ChessStrings.MAIA_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_maia_licence")
                        )

                        MaiaRatingSliderCard(
                            label = "White Maia rating",
                            rating = whiteMaiaRating,
                            sliderTag = "engine_white_maia_rating_slider",
                            onRatingChange = onWhiteMaiaRatingChange
                        )

                        MaiaRatingSliderCard(
                            label = "Black Maia rating",
                            rating = blackMaiaRating,
                            sliderTag = "engine_black_maia_rating_slider",
                            onRatingChange = onBlackMaiaRatingChange
                        )
                    } else if (selectedEngine == EngineChoice.LEELA) {
                        Text(
                            text = ChessStrings.LEELA_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_leela_licence")
                        )

                        LeelaLevelSliderCard(
                            label = ChessStrings.leelaLevelHeading("white", language),
                            level = whiteLeelaLevel,
                            language = language,
                            sliderTag = "engine_white_leela_level_slider",
                            onLevelChange = onWhiteLeelaLevelChange
                        )

                        LeelaLevelSliderCard(
                            label = ChessStrings.leelaLevelHeading("black", language),
                            level = blackLeelaLevel,
                            language = language,
                            sliderTag = "engine_black_leela_level_slider",
                            onLevelChange = onBlackLeelaLevelChange
                        )
                    }
                } else {
                    AccessibleDropdownSection(
                        headingText = "White engine",
                        currentValue = ChessStrings.engineName(selectedWhiteEngine, language),
                        dropdownTag = "engine_white_dropdown",
                        items = ChessEngines.all.map { engine ->
                            DropdownOption(
                                id = engine.choice.id,
                                label = ChessStrings.engineName(engine.choice, language),
                                isSelected = engine.choice == selectedWhiteEngine,
                                tag = "engine_white_${engine.choice.id}",
                                summary = ChessStrings.engineSummary(engine.choice, language)
                            )
                        },
                        onItemSelected = { id ->
                            onSelectWhiteEngine(EngineChoice.fromId(id))
                        }
                    )

                    if (selectedWhiteEngine == EngineChoice.STOCKFISH) {
                        StockfishRatingSliderCard(
                            label = "White Stockfish rating",
                            rating = whiteStockfishRating,
                            sliderTag = "engine_white_rating_slider",
                            onRatingChange = onWhiteStockfishRatingChange
                        )
                    } else if (selectedWhiteEngine == EngineChoice.MAIA) {
                        MaiaRatingSliderCard(
                            label = "White Maia rating",
                            rating = whiteMaiaRating,
                            sliderTag = "engine_white_maia_rating_slider",
                            onRatingChange = onWhiteMaiaRatingChange
                        )
                    } else if (selectedWhiteEngine == EngineChoice.LEELA) {
                        LeelaLevelSliderCard(
                            label = ChessStrings.leelaLevelHeading("white", language),
                            level = whiteLeelaLevel,
                            language = language,
                            sliderTag = "engine_white_leela_level_slider",
                            onLevelChange = onWhiteLeelaLevelChange
                        )
                    }

                    Text(
                        text = ChessStrings.engineSummary(selectedWhiteEngine, language),
                        color = HighContrastPalette.TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .testTag("engine_white_description")
                            .semantics { heading() }
                    )

                    if (selectedWhiteEngine == EngineChoice.STOCKFISH) {
                        Text(
                            text = ChessStrings.STOCKFISH_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_white_stockfish_licence")
                        )
                    } else if (selectedWhiteEngine == EngineChoice.MAIA) {
                        Text(
                            text = ChessStrings.MAIA_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_white_maia_licence")
                        )
                    } else if (selectedWhiteEngine == EngineChoice.LEELA) {
                        Text(
                            text = ChessStrings.LEELA_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_white_leela_licence")
                        )
                    }

                    AccessibleDropdownSection(
                        headingText = "Black engine",
                        currentValue = ChessStrings.engineName(selectedBlackEngine, language),
                        dropdownTag = "engine_black_dropdown",
                        items = ChessEngines.all.map { engine ->
                            DropdownOption(
                                id = engine.choice.id,
                                label = ChessStrings.engineName(engine.choice, language),
                                isSelected = engine.choice == selectedBlackEngine,
                                tag = "engine_black_${engine.choice.id}",
                                summary = ChessStrings.engineSummary(engine.choice, language)
                            )
                        },
                        onItemSelected = { id ->
                            onSelectBlackEngine(EngineChoice.fromId(id))
                        }
                    )

                    if (selectedBlackEngine == EngineChoice.STOCKFISH) {
                        StockfishRatingSliderCard(
                            label = "Black Stockfish rating",
                            rating = blackStockfishRating,
                            sliderTag = "engine_black_rating_slider",
                            onRatingChange = onBlackStockfishRatingChange
                        )
                    } else if (selectedBlackEngine == EngineChoice.MAIA) {
                        MaiaRatingSliderCard(
                            label = "Black Maia rating",
                            rating = blackMaiaRating,
                            sliderTag = "engine_black_maia_rating_slider",
                            onRatingChange = onBlackMaiaRatingChange
                        )
                    } else if (selectedBlackEngine == EngineChoice.LEELA) {
                        LeelaLevelSliderCard(
                            label = ChessStrings.leelaLevelHeading("black", language),
                            level = blackLeelaLevel,
                            language = language,
                            sliderTag = "engine_black_leela_level_slider",
                            onLevelChange = onBlackLeelaLevelChange
                        )
                    }

                    Text(
                        text = ChessStrings.engineSummary(selectedBlackEngine, language),
                        color = HighContrastPalette.TextSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .testTag("engine_black_description")
                            .semantics { heading() }
                    )

                    if (selectedBlackEngine == EngineChoice.STOCKFISH) {
                        Text(
                            text = ChessStrings.STOCKFISH_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_black_stockfish_licence")
                        )
                    } else if (selectedBlackEngine == EngineChoice.MAIA) {
                        Text(
                            text = ChessStrings.MAIA_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_black_maia_licence")
                        )
                    } else if (selectedBlackEngine == EngineChoice.LEELA) {
                        Text(
                            text = ChessStrings.LEELA_LICENCE_LINE,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("engine_black_leela_licence")
                        )
                    }
                }

                val showLeelaStatus = if (separateEnginesEnabled) {
                    selectedWhiteEngine == EngineChoice.LEELA || selectedBlackEngine == EngineChoice.LEELA
                } else {
                    selectedEngine == EngineChoice.LEELA
                }
                if (showLeelaStatus) {
                    val activeLeelaNetwork = LeelaNetwork.fromId(leelaActiveNetworkId)
                    val leelaRowText = when {
                        leelaDownload != null -> {
                            val pct = (leelaDownload.progress * 100f).roundToInt().coerceIn(0, 100)
                            "Leela network, downloading ${leelaDownload.network.label}, $pct%"
                        }
                        activeLeelaNetwork in downloadedLeelaNetworks || leelaNetworkInstalled ->
                            "Leela network, ${activeLeelaNetwork.label}, installed"
                        else -> "Leela network, ${activeLeelaNetwork.label}, not downloaded"
                    }
                    Button(
                        onClick = onOpenLeelaNetwork,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.Border),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.Surface,
                            contentColor = HighContrastPalette.TextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 62.dp)
                            .testTag("engine_leela_network_row")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = leelaRowText,
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = HighContrastPalette.TextSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    LeelaNetworkStatusCard(
                        installed = leelaNetworkInstalled,
                        download = leelaDownload,
                        language = language,
                        onDownload = onDownloadLeelaNetwork,
                        onCancel = onCancelLeelaDownload,
                        testTagPrefix = "engine_leela"
                    )
                }

                val showMaiaModelRow = if (separateEnginesEnabled) {
                    selectedWhiteEngine == EngineChoice.MAIA || selectedBlackEngine == EngineChoice.MAIA
                } else {
                    selectedEngine == EngineChoice.MAIA
                }
                if (showMaiaModelRow) {
                    val activeMaiaModel = MaiaModel.fromId(maiaActiveModelId)?.takeIf { it in downloadedMaiaModels }
                    val maiaRowText = when {
                        maiaDownload != null -> {
                            val pct = (maiaDownload.progress * 100f).roundToInt().coerceIn(0, 100)
                            "Maia model, downloading ${maiaDownload.model.label}, $pct percent"
                        }
                        downloadedMaiaModels.isEmpty() -> "Maia model, no model downloaded"
                        activeMaiaModel != null -> "Maia model, ${activeMaiaModel.label} in use"
                        else -> "Maia model, no model in use"
                    }
                    Button(
                        onClick = onOpenMaiaModel,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.Border),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.Surface,
                            contentColor = HighContrastPalette.TextPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 62.dp)
                            .testTag("engine_maia_model_row")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = maiaRowText,
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = HighContrastPalette.TextSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// Maia Model Management Screen
// ============================================================================

@Composable
internal fun MaiaModelScreen(
    downloadedModels: Set<MaiaModel>,
    activeModelId: String,
    download: MaiaDownloadState?,
    onUseModel: (MaiaModel) -> Unit,
    onDeleteModel: (MaiaModel) -> Unit,
    onDownloadModel: (MaiaModel) -> Unit,
    onCancelDownload: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var actionTargetModel by remember { mutableStateOf<MaiaModel?>(null) }

    val activeModel = MaiaModel.fromId(activeModelId)?.takeIf { it in downloadedModels }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ScreenBackHeader(
                    title = "Maia model",
                    backTag = "maia_model_back",
                    onBack = onBack
                )

                for (model in MaiaModel.entries) {
                    val isDownloaded = model in downloadedModels
                    val isInUse = isDownloaded && model == activeModel
                    val tagSuffix = model.label.lowercase(Locale.ROOT)
                    if (isDownloaded) {
                        val rowText = buildString {
                            append(model.rowLine)
                            append(", downloaded")
                            if (isInUse) append(", in use")
                        }
                        Button(
                            onClick = { actionTargetModel = model },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = 2.dp,
                                color = if (isInUse) HighContrastPalette.AccentGold else HighContrastPalette.Border
                            ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HighContrastPalette.SurfaceElevated,
                                contentColor = HighContrastPalette.TextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .testTag("maia_downloaded_$tagSuffix")
                        ) {
                            Text(
                                text = rowText,
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = HighContrastPalette.Surface,
                            border = BorderStroke(2.dp, HighContrastPalette.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("maia_available_$tagSuffix")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "${model.rowLine}, available to download",
                                    color = HighContrastPalette.TextSecondary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { onDownloadModel(model) },
                                    enabled = download == null,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HighContrastPalette.AccentGold,
                                        contentColor = HighContrastPalette.Background,
                                        disabledContainerColor = HighContrastPalette.SurfaceElevated,
                                        disabledContentColor = Color(0xFF7B879D)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("maia_download_$tagSuffix")
                                        .semantics {
                                            contentDescription = "Download, ${model.megabytes} MB"
                                        }
                                ) {
                                    Text(
                                        text = "Download",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.clearAndSetSemantics {}
                                    )
                                }
                            }
                        }

                        if (download?.model == model) {
                            val percent = (download.progress * 100f).roundToInt().coerceIn(0, 100)
                            val progressText = "Downloading ${download.model.label}, $percent percent"
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = HighContrastPalette.SurfaceElevated,
                                border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("maia_download_progress")
                                    .semantics(mergeDescendants = true) {
                                        stateDescription = progressText
                                    }
                            ) {
                                Text(
                                    text = progressText,
                                    color = HighContrastPalette.AccentGold,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }

                            OutlinedButton(
                                onClick = onCancelDownload,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .testTag("maia_cancel_download")
                            ) {
                                Text(
                                    text = "Cancel download",
                                    color = HighContrastPalette.TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val targetModel = actionTargetModel
    if (targetModel != null) {
        Dialog(
            onDismissRequest = { actionTargetModel = null },
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = HighContrastPalette.Surface,
                border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("maia_model_actions_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = targetModel.rowLine,
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("maia_model_actions_title")
                            .semantics { heading() }
                    )

                    Button(
                        onClick = {
                            actionTargetModel = null
                            onUseModel(targetModel)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.AccentGold,
                            contentColor = HighContrastPalette.Background
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("maia_use_model")
                    ) {
                        Text(
                            text = "Use this model",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            actionTargetModel = null
                            onDeleteModel(targetModel)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentDanger),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("maia_delete_model")
                    ) {
                        Text(
                            text = "Delete model",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    OutlinedButton(
                        onClick = { actionTargetModel = null },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("maia_cancel_model_actions")
                    ) {
                        Text(
                            text = "Cancel",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// Voice Input Settings Screen (Voice Language Dropdown + Offline Pack Download)
// ============================================================================

@Composable
internal fun VoiceInputSettingsScreen(
    selectedLanguage: VoiceInputLanguage,
    downloadedPacks: Set<VoiceInputLanguage>,
    downloadingPack: VoiceInputLanguage?,
    downloadProgress: Float,
    onSelectLanguage: (VoiceInputLanguage) -> Unit,
    onDownloadPack: (VoiceInputLanguage) -> Unit,
    onDeletePack: (VoiceInputLanguage) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showDeleteDialog by remember { mutableStateOf(false) }

    val isDownloaded = selectedLanguage in downloadedPacks
    val isDownloadingThis = downloadingPack == selectedLanguage
    val isAnyDownloading = downloadingPack != null
    val progressPercent = (downloadProgress * 100f).roundToInt().coerceIn(0, 100)
    val packStatusLabel = when {
        isDownloaded -> "${selectedLanguage.displayLabel} model downloaded"
        isDownloadingThis -> "Downloading, $progressPercent percent"
        else -> "Download, ${selectedLanguage.downloadSizeLabel}"
    }
    val packButtonEnabled = if (isDownloaded) true else !isAnyDownloading

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Voice input settings",
                    backTag = "voice_input_settings_back",
                    onBack = onBack
                )

                AccessibleDropdownSection(
                    headingText = "Voice input language",
                    currentValue = selectedLanguage.displayLabel,
                    dropdownTag = "voice_input_language_dropdown",
                    items = VoiceInputLanguage.entries.map { lang ->
                        DropdownOption(
                            id = lang.code,
                            label = lang.displayLabel,
                            isSelected = lang == selectedLanguage,
                            tag = "voice_input_lang_${lang.code}"
                        )
                    },
                    onItemSelected = { id ->
                        onSelectLanguage(VoiceInputLanguage.fromCode(id))
                    }
                )

                Button(
                    onClick = {
                        if (isDownloaded) {
                            showDeleteDialog = true
                        } else {
                            onDownloadPack(selectedLanguage)
                        }
                    },
                    enabled = packButtonEnabled,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 2.dp,
                        color = if (packButtonEnabled) HighContrastPalette.AccentCyan else HighContrastPalette.Border
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.SurfaceElevated,
                        contentColor = HighContrastPalette.TextPrimary,
                        disabledContainerColor = HighContrastPalette.Surface,
                        disabledContentColor = Color(0xFF7B879D)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("voice_input_pack_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (packButtonEnabled) HighContrastPalette.AccentCyan else HighContrastPalette.AccentGold,
                            modifier = Modifier.size(22.dp)
                        )
                        if (isDownloaded) {
                            Text(
                                text = "${selectedLanguage.displayLabel} voice pack downloaded",
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${selectedLanguage.displayLabel} voice pack",
                                    color = HighContrastPalette.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = packStatusLabel,
                                    color = HighContrastPalette.TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        Dialog(
            onDismissRequest = { showDeleteDialog = false },
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = HighContrastPalette.Surface,
                border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_pack_delete_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = ChessStrings.voiceModelDeleteTitle(),
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .testTag("voice_pack_delete_prompt")
                            .semantics { heading() }
                    )

                    Text(
                        text = ChessStrings.voiceModelDeleteMessage(selectedLanguage),
                        color = HighContrastPalette.TextSecondary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showDeleteDialog = false },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("voice_pack_delete_cancel")
                        ) {
                            Text(
                                text = ChessStrings.voiceModelDeleteCancel(),
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = {
                                showDeleteDialog = false
                                onDeletePack(selectedLanguage)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HighContrastPalette.AccentGold,
                                contentColor = HighContrastPalette.Background
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("voice_pack_delete_confirm")
                        ) {
                            Text(
                                text = ChessStrings.voiceModelDeleteConfirm(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StockfishRatingSliderCard(
    label: String,
    rating: Int,
    sliderTag: String,
    onRatingChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = StockfishRatings.normalize(rating)
    val currentIndex = StockfishRatings.indexFor(normalized)
    val ratingText = normalized.toString()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.SurfaceElevated,
        border = BorderStroke(2.dp, HighContrastPalette.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = ratingText,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = currentIndex.toFloat(),
                onValueChange = { raw ->
                    val idx = raw.roundToInt().coerceIn(0, StockfishRatings.MAX_INDEX)
                    val nextRating = StockfishRatings.ratingForIndex(idx)
                    if (nextRating != normalized) {
                        onRatingChange(nextRating)
                    }
                },
                valueRange = 0f..StockfishRatings.MAX_INDEX.toFloat(),
                steps = StockfishRatings.SLIDER_STEPS,
                colors = SliderDefaults.colors(
                    thumbColor = HighContrastPalette.AccentGold,
                    activeTrackColor = HighContrastPalette.AccentGold,
                    inactiveTrackColor = HighContrastPalette.Surface,
                    activeTickColor = HighContrastPalette.Background,
                    inactiveTickColor = HighContrastPalette.TextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(sliderTag)
                    .semantics {
                        contentDescription = label
                        stateDescription = ratingText
                    }
            )
        }
    }
}

@Composable
internal fun MaiaRatingSliderCard(
    label: String,
    rating: Int,
    sliderTag: String,
    onRatingChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = MaiaRatings.normalize(rating)
    val currentIndex = MaiaRatings.indexFor(normalized)
    val ratingText = normalized.toString()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.SurfaceElevated,
        border = BorderStroke(2.dp, HighContrastPalette.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = ratingText,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = currentIndex.toFloat(),
                onValueChange = { raw ->
                    val idx = raw.roundToInt().coerceIn(0, MaiaRatings.MAX_INDEX)
                    val nextRating = MaiaRatings.ratingForIndex(idx)
                    if (nextRating != normalized) {
                        onRatingChange(nextRating)
                    }
                },
                valueRange = 0f..MaiaRatings.MAX_INDEX.toFloat(),
                steps = MaiaRatings.SLIDER_STEPS,
                colors = SliderDefaults.colors(
                    thumbColor = HighContrastPalette.AccentGold,
                    activeTrackColor = HighContrastPalette.AccentGold,
                    inactiveTrackColor = HighContrastPalette.Surface,
                    activeTickColor = HighContrastPalette.Background,
                    inactiveTickColor = HighContrastPalette.TextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(sliderTag)
                    .semantics {
                        contentDescription = label
                        stateDescription = ratingText
                    }
            )
        }
    }
}

@Composable
internal fun LeelaLevelSliderCard(
    label: String,
    level: Int,
    language: AppLanguage,
    sliderTag: String,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = LeelaStrength.normalize(level)
    val valueText = ChessStrings.leelaLevelValueText(normalized, language)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.SurfaceElevated,
        border = BorderStroke(2.dp, HighContrastPalette.Border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = valueText,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = normalized.toFloat(),
                onValueChange = { raw ->
                    val nextLevel = LeelaStrength.normalize(raw.roundToInt())
                    if (nextLevel != normalized) {
                        onLevelChange(nextLevel)
                    }
                },
                valueRange = LeelaStrength.MIN_LEVEL.toFloat()..LeelaStrength.MAX_LEVEL.toFloat(),
                steps = LeelaStrength.SLIDER_STEPS,
                colors = SliderDefaults.colors(
                    thumbColor = HighContrastPalette.AccentGold,
                    activeTrackColor = HighContrastPalette.AccentGold,
                    inactiveTrackColor = HighContrastPalette.Surface,
                    activeTickColor = HighContrastPalette.Background,
                    inactiveTickColor = HighContrastPalette.TextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(sliderTag)
                    .semantics {
                        contentDescription = label
                        stateDescription = valueText
                    }
            )
        }
    }
}

@Composable
internal fun LeelaNetworkStatusCard(
    installed: Boolean,
    download: LeelaDownloadState?,
    language: AppLanguage,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val statusText = ChessStrings.leelaNetworkStatusLabel(
        installed = installed,
        downloadProgress = download?.progress,
        lang = language,
        networkLabel = download?.network?.label
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(
            2.dp,
            if (download != null) HighContrastPalette.AccentGold else HighContrastPalette.Border
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_network_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = statusText,
                color = HighContrastPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("${testTagPrefix}_network_status")
            )
            if (download != null) {
                LinearProgressIndicator(
                    progress = { download.progress.coerceIn(0f, 1f) },
                    color = HighContrastPalette.AccentGold,
                    trackColor = HighContrastPalette.SurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .testTag("${testTagPrefix}_network_progress")
                )
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_network_cancel")
                ) {
                    Text(
                        text = ChessStrings.leelaCancelLabel(language),
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (!installed) {
                Button(
                    onClick = onDownload,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_network_download")
                ) {
                    Text(
                        text = ChessStrings.leelaDownloadRetryLabel(language),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

// ============================================================================
// Leela Network Selection Screen (Single-choice, smallest to largest)
// ============================================================================

@Composable
internal fun LeelaNetworkScreen(
    downloadedNetworks: Set<LeelaNetwork>,
    activeNetworkId: String,
    download: LeelaDownloadState?,
    language: AppLanguage = AppLanguage.ENGLISH_US,
    onSelectNetwork: (LeelaNetwork) -> Unit,
    onDownloadNetwork: (LeelaNetwork) -> Unit = onSelectNetwork,
    onDeleteNetwork: (LeelaNetwork) -> Unit = {},
    onCancelDownload: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val activeNetwork = LeelaNetwork.fromId(activeNetworkId)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScreenBackHeader(
                    title = "Leela networks",
                    backTag = "leela_network_back",
                    onBack = onBack
                )

                Text(
                    text = ChessStrings.LEELA_NETWORK_WARNING_HEADING,
                    color = HighContrastPalette.AccentGold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 22.sp,
                    modifier = Modifier
                        .testTag("leela_network_warning_heading")
                        .semantics { heading() }
                )

                for (network in LeelaNetwork.entries) {
                    val isInstalled = network in downloadedNetworks
                    val isDownloading = download?.network == network
                    val isSelected = network == activeNetwork && isInstalled
                    val rowEnabled = download == null
                    val pct = if (isDownloading) {
                        (download.progress * 100f).roundToInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    val rowText = when {
                        isDownloading -> "Leela Chess ${network.label}, downloading $pct%"
                        isInstalled -> "Leela Chess ${network.label}, downloaded"
                        else -> "Leela Chess ${network.label}, available to download"
                    }

                    // Keep the radio row and its Download/Delete button as direct siblings so
                    // one TalkBack right-swipe moves straight from the row to its action button.
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) HighContrastPalette.SurfaceElevated else HighContrastPalette.Surface,
                            border = BorderStroke(
                                width = 2.dp,
                                color = when {
                                    isSelected || isDownloading -> HighContrastPalette.AccentGold
                                    else -> HighContrastPalette.Border
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("leela_network_${network.id}")
                                .selectable(
                                    selected = isSelected,
                                    enabled = rowEnabled,
                                    role = Role.RadioButton,
                                    onClick = { onSelectNetwork(network) }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) {
                                        Icons.Rounded.RadioButtonChecked
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) HighContrastPalette.AccentGold else HighContrastPalette.TextSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = rowText,
                                    color = if (isSelected || isDownloading) {
                                        HighContrastPalette.TextPrimary
                                    } else {
                                        HighContrastPalette.TextSecondary
                                    },
                                    fontSize = 16.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (isDownloading) {
                            LinearProgressIndicator(
                                progress = { download.progress.coerceIn(0f, 1f) },
                                color = HighContrastPalette.AccentGold,
                                trackColor = HighContrastPalette.SurfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .testTag("leela_network_progress_${network.id}")
                            )
                            OutlinedButton(
                                onClick = onCancelDownload,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(2.dp, HighContrastPalette.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("leela_network_cancel")
                            ) {
                                Text(
                                    text = ChessStrings.leelaCancelLabel(language),
                                    color = HighContrastPalette.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (isInstalled) {
                            OutlinedButton(
                                onClick = { onDeleteNetwork(network) },
                                enabled = download == null,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(2.dp, HighContrastPalette.AccentDanger),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("leela_network_delete_${network.id}")
                            ) {
                                Text(
                                    text = "Delete model",
                                    color = HighContrastPalette.AccentDanger,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Button(
                                onClick = { onDownloadNetwork(network) },
                                enabled = download == null,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HighContrastPalette.AccentGold,
                                    contentColor = HighContrastPalette.Background
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("leela_network_download_${network.id}")
                            ) {
                                Text(
                                    text = "Download model",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// Computer vs Computer Demo Setup Screen (Level 1..10 + Ending Demos)
// ============================================================================

@Composable
internal fun DemoSetupScreen(
    selectedSide: PieceColor,
    whiteEngine: EngineChoice,
    blackEngine: EngineChoice,
    whiteLevel: Int,
    blackLevel: Int,
    whiteStockfishRating: Int,
    blackStockfishRating: Int,
    whiteMaiaRating: Int,
    blackMaiaRating: Int,
    whiteLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    blackLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    leelaNetworkInstalled: Boolean = false,
    leelaDownload: LeelaDownloadState? = null,
    selectedLanguage: AppLanguage = AppLanguage.ENGLISH_US,
    onSelectSide: (PieceColor) -> Unit,
    onSelectWhiteEngine: (EngineChoice) -> Unit = {},
    onSelectBlackEngine: (EngineChoice) -> Unit = {},
    onSelectWhiteLevel: (Int) -> Unit,
    onSelectBlackLevel: (Int) -> Unit,
    onWhiteStockfishRatingChange: (Int) -> Unit,
    onBlackStockfishRatingChange: (Int) -> Unit,
    onWhiteMaiaRatingChange: (Int) -> Unit,
    onBlackMaiaRatingChange: (Int) -> Unit,
    onWhiteLeelaLevelChange: (Int) -> Unit = {},
    onBlackLeelaLevelChange: (Int) -> Unit = {},
    onDownloadLeelaNetwork: () -> Unit = {},
    onCancelLeelaDownload: () -> Unit = {},
    onStartDemo: () -> Unit,
    onStartPatternDemo: (DemoPattern) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    // Computer vs Computer setup screen always stays in English regardless of announcement language.
    val uiLanguage = AppLanguage.ENGLISH_US

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ScreenBackHeader(
                    title = "Computer vs Computer",
                    backTag = "demo_setup_back",
                    onBack = onBack
                )

                Text(
                    text = "Choose your side",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SelectableOptionButton(
                        label = "White",
                        isSelected = selectedSide == PieceColor.WHITE,
                        tag = "demo_side_white",
                        onClick = { onSelectSide(PieceColor.WHITE) },
                        modifier = Modifier.weight(1f)
                    )
                    SelectableOptionButton(
                        label = "Black",
                        isSelected = selectedSide == PieceColor.BLACK,
                        tag = "demo_side_black",
                        onClick = { onSelectSide(PieceColor.BLACK) },
                        modifier = Modifier.weight(1f)
                    )
                }

                AccessibleDropdownSection(
                    headingText = ChessStrings.whiteEngineHeading(uiLanguage),
                    currentValue = ChessStrings.engineName(whiteEngine, uiLanguage),
                    dropdownTag = "demo_white_engine_dropdown",
                    items = ChessEngines.all.map { engine ->
                        DropdownOption(
                            id = engine.choice.id,
                            label = ChessStrings.engineName(engine.choice, uiLanguage),
                            isSelected = engine.choice == whiteEngine,
                            tag = "demo_white_engine_${engine.choice.id}",
                            summary = ChessStrings.engineSummary(engine.choice, uiLanguage)
                        )
                    },
                    onItemSelected = { id ->
                        onSelectWhiteEngine(EngineChoice.fromId(id))
                    }
                )

                when (whiteEngine) {
                    EngineChoice.STOCKFISH -> StockfishRatingSliderCard(
                        label = "White Stockfish rating",
                        rating = whiteStockfishRating,
                        sliderTag = "demo_white_stockfish_rating_slider",
                        onRatingChange = onWhiteStockfishRatingChange
                    )
                    EngineChoice.MAIA -> MaiaRatingSliderCard(
                        label = "White Maia rating",
                        rating = whiteMaiaRating,
                        sliderTag = "demo_white_maia_rating_slider",
                        onRatingChange = onWhiteMaiaRatingChange
                    )
                    EngineChoice.LEELA -> LeelaLevelSliderCard(
                        label = ChessStrings.leelaLevelHeading("white", uiLanguage),
                        level = whiteLeelaLevel,
                        language = uiLanguage,
                        sliderTag = "demo_white_leela_level_slider",
                        onLevelChange = onWhiteLeelaLevelChange
                    )
                    else -> AccessibleDropdownSection(
                        headingText = "White level (1 to 10)",
                        currentValue = "Level $whiteLevel",
                        dropdownTag = "demo_white_level_dropdown",
                        items = (1..10).map { level ->
                            DropdownOption(
                                id = level.toString(),
                                label = "Level $level",
                                isSelected = level == whiteLevel,
                                tag = "demo_white_level_$level"
                            )
                        },
                        onItemSelected = { id ->
                            id.toIntOrNull()?.let(onSelectWhiteLevel)
                        }
                    )
                }

                AccessibleDropdownSection(
                    headingText = ChessStrings.blackEngineHeading(uiLanguage),
                    currentValue = ChessStrings.engineName(blackEngine, uiLanguage),
                    dropdownTag = "demo_black_engine_dropdown",
                    items = ChessEngines.all.map { engine ->
                        DropdownOption(
                            id = engine.choice.id,
                            label = ChessStrings.engineName(engine.choice, uiLanguage),
                            isSelected = engine.choice == blackEngine,
                            tag = "demo_black_engine_${engine.choice.id}",
                            summary = ChessStrings.engineSummary(engine.choice, uiLanguage)
                        )
                    },
                    onItemSelected = { id ->
                        onSelectBlackEngine(EngineChoice.fromId(id))
                    }
                )

                when (blackEngine) {
                    EngineChoice.STOCKFISH -> StockfishRatingSliderCard(
                        label = "Black Stockfish rating",
                        rating = blackStockfishRating,
                        sliderTag = "demo_black_stockfish_rating_slider",
                        onRatingChange = onBlackStockfishRatingChange
                    )
                    EngineChoice.MAIA -> MaiaRatingSliderCard(
                        label = "Black Maia rating",
                        rating = blackMaiaRating,
                        sliderTag = "demo_black_maia_rating_slider",
                        onRatingChange = onBlackMaiaRatingChange
                    )
                    EngineChoice.LEELA -> LeelaLevelSliderCard(
                        label = ChessStrings.leelaLevelHeading("black", uiLanguage),
                        level = blackLeelaLevel,
                        language = uiLanguage,
                        sliderTag = "demo_black_leela_level_slider",
                        onLevelChange = onBlackLeelaLevelChange
                    )
                    else -> AccessibleDropdownSection(
                        headingText = "Black level (1 to 10)",
                        currentValue = "Level $blackLevel",
                        dropdownTag = "demo_black_level_dropdown",
                        items = (1..10).map { level ->
                            DropdownOption(
                                id = level.toString(),
                                label = "Level $level",
                                isSelected = level == blackLevel,
                                tag = "demo_black_level_$level"
                            )
                        },
                        onItemSelected = { id ->
                            id.toIntOrNull()?.let(onSelectBlackLevel)
                        }
                    )
                }

                if (whiteEngine == EngineChoice.LEELA || blackEngine == EngineChoice.LEELA) {
                    LeelaNetworkStatusCard(
                        installed = leelaNetworkInstalled,
                        download = leelaDownload,
                        language = uiLanguage,
                        onDownload = onDownloadLeelaNetwork,
                        onCancel = onCancelLeelaDownload,
                        testTagPrefix = "demo_leela"
                    )
                }

                Button(
                    onClick = onStartDemo,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("demo_start_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Start game",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Rule and ending demos",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (pattern in DemoPattern.entries) {
                        Button(
                            onClick = { onStartPatternDemo(pattern) },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HighContrastPalette.SurfaceElevated,
                                contentColor = HighContrastPalette.TextPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .testTag("demo_pattern_${pattern.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = HighContrastPalette.AccentCyan,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = pattern.buttonLabel,
                                    color = HighContrastPalette.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScreenBackHeader(
    title: String,
    backTag: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onBack,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(2.dp, HighContrastPalette.Border),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            modifier = Modifier
                .heightIn(min = 52.dp)
                .testTag(backTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = HighContrastPalette.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Back",
                color = HighContrastPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = title,
            color = HighContrastPalette.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
    }
}
