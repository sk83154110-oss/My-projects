package com.accessible.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================
// Settings Screen (Language, TTS Engine, Voice, Play Sample, Sounds)
// ============================================================================

@Composable
internal fun SettingsScreen(
    selectedLanguage: AppLanguage,
    selectedEnginePackage: String?,
    availableEngines: List<TtsEngineOption>,
    selectedVoiceName: String?,
    availableVoices: List<TtsVoiceOption>,
    soundChoices: Map<SoundEvent, SoundChoice>,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectEngine: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onPlaySample: () -> Unit,
    onOpenSoundPicker: (SoundEvent) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val selectedEngineLabel = availableEngines
        .firstOrNull { it.packageName == selectedEnginePackage }
        ?.label
        ?: availableEngines.firstOrNull()?.label
        ?: "System default"

    val selectedVoiceLabel = availableVoices
        .firstOrNull { it.name == selectedVoiceName }
        ?.label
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
                    title = "Settings",
                    backTag = "settings_back_button",
                    onBack = onBack
                )

                // a. Language dropdown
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

                // b. TTS engine dropdown (auto-updated when engines are installed/removed)
                AccessibleDropdownSection(
                    headingText = "Select TTS engine",
                    currentValue = selectedEngineLabel,
                    dropdownTag = "settings_engine_dropdown",
                    items = availableEngines.map { engine ->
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

                // c. Voice dropdown (auto-updated for the selected TTS engine)
                AccessibleDropdownSection(
                    headingText = "Voice",
                    currentValue = selectedVoiceLabel,
                    dropdownTag = "settings_voice_dropdown",
                    items = availableVoices.map { voice ->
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

                // d. Play sample button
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

                Spacer(modifier = Modifier.height(6.dp))

                // Sounds section with per-event sound pickers
                Text(
                    text = "Sounds",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (event in SoundEvent.entries) {
                        val choice = soundChoices[event] ?: SoundChoice.DEFAULT
                        val currentLabel = when (choice) {
                            is SoundChoice.BuiltIn -> choice.displayLabel
                            is SoundChoice.CustomFile -> choice.displayLabel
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

private data class DropdownOption(
    val id: String,
    val label: String,
    val isSelected: Boolean,
    val tag: String
)

@Composable
private fun AccessibleDropdownSection(
    headingText: String,
    currentValue: String,
    dropdownTag: String,
    items: List<DropdownOption>,
    onItemSelected: (String) -> Unit,
    emptyPlaceholder: String = "System default"
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = headingText,
            color = HighContrastPalette.AccentGold,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { expanded = true },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HighContrastPalette.SurfaceElevated,
                    contentColor = HighContrastPalette.TextPrimary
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
                        color = HighContrastPalette.TextPrimary,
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
                        tint = HighContrastPalette.AccentCyan,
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
// (Built-in Sound 1..5 -> Choose from your files -> Play example -> Save)
// ============================================================================

@Composable
internal fun SoundPickerScreen(
    event: SoundEvent,
    selectedChoice: SoundChoice,
    permissionMessage: String?,
    onSelectBuiltIn: (Int) -> Unit,
    onChooseFromFiles: () -> Unit,
    onPlayExample: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val customChoice = selectedChoice as? SoundChoice.CustomFile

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

                // a. Built-in sound choices (Sound 1 .. Sound 5), each previews on tap
                for (index in 0 until SoundChoice.BUILT_IN_COUNT) {
                    val isSelected = selectedChoice is SoundChoice.BuiltIn && selectedChoice.index == index
                    SelectableOptionButton(
                        label = "Sound ${index + 1}",
                        isSelected = isSelected,
                        tag = "sound_option_${index + 1}",
                        onClick = { onSelectBuiltIn(index) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // b. Choose from your files (zero-permission system audio picker)
                Button(
                    onClick = onChooseFromFiles,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (customChoice != null) 3.dp else 2.dp,
                        color = if (customChoice != null) HighContrastPalette.AccentGold else HighContrastPalette.AccentCyan
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.SurfaceElevated,
                        contentColor = HighContrastPalette.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("sound_choose_from_files")
                        .semantics { selected = customChoice != null }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = null,
                            tint = if (customChoice != null) HighContrastPalette.AccentGold else HighContrastPalette.AccentCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose from your files",
                                color = if (customChoice != null) HighContrastPalette.AccentGold else HighContrastPalette.TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (customChoice != null) {
                                Text(
                                    text = customChoice.displayLabel,
                                    color = HighContrastPalette.TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (customChoice != null) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = HighContrastPalette.AccentGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                if (!permissionMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HighContrastPalette.Surface,
                        border = BorderStroke(2.dp, HighContrastPalette.AccentDanger),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sound_permission_notice")
                    ) {
                        Text(
                            text = permissionMessage,
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // c. Play example
                OutlinedButton(
                    onClick = onPlayExample,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .testTag("sound_play_example")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = HighContrastPalette.AccentCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Play example",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                // d. Save
                Button(
                    onClick = onSave,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("sound_save")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Save",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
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
    selectedLevel: Int,
    onSelectSide: (PieceColor) -> Unit,
    onSelectLevel: (Int) -> Unit,
    onStartDemo: () -> Unit,
    onStartPatternDemo: (DemoPattern) -> Unit,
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
                    title = "Computer vs computer demo",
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

                Text(
                    text = "Level (1 to 10)",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (rowLevels in listOf(1..5, 6..10)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (level in rowLevels) {
                                val isSelected = selectedLevel == level
                                Button(
                                    onClick = { onSelectLevel(level) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = if (isSelected) 3.dp else 2.dp,
                                        color = if (isSelected) HighContrastPalette.AccentGold else HighContrastPalette.Border
                                    ),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) HighContrastPalette.SurfaceElevated else HighContrastPalette.Surface,
                                        contentColor = if (isSelected) HighContrastPalette.AccentGold else HighContrastPalette.TextPrimary
                                    ),
                                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 4.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .testTag("demo_level_$level")
                                        .semantics { selected = isSelected }
                                ) {
                                    Text(
                                        text = "$level",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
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
                        text = "Start demo",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Ending demos",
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
