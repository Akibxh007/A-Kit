package com.example.feature.deskclock.widgets

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ThemePreferencesRepository
import com.example.ui.theme.AKitTheme
import com.example.ui.theme.MonoLabelStyle

/**
 * Lightweight floating translucent Quick-Edit dialog Activity launched directly over the Home Screen
 * when the user taps the personal greeting line (`Hello, ...`) or the `text` toolbar button on a
 * `TransparentTypoClockWidget`.
 *
 * Registered with `excludeFromRecents="true"`, `taskAffinity=""`, and `noHistory="true"` so it never
 * opens or pulls up the main A-Kit app.
 */
class WidgetTextEditActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val initialAppPrefs = runCatching {
            ThemePreferencesRepository(applicationContext).readCachedInitialPreferences()
        }.getOrDefault(com.example.data.AppPreferences())

        val initialConfig = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            TransparentTypoWidgetPrefs.readWidgetConfig(applicationContext, appWidgetId)
        } else {
            TransparentTypoWidgetPrefs.readDefaultConfig(applicationContext)
        }

        setContent {
            AKitTheme(
                themeMode = initialAppPrefs.themeMode,
                dynamicColor = initialAppPrefs.dynamicColor,
                uiStyle = initialAppPrefs.uiStyle,
                appFontFamily = initialAppPrefs.appFontFamily,
                accentSwatch = initialAppPrefs.accentSwatch,
            ) {
                WidgetTextEditDialogContent(
                    initialPrefix = initialConfig.prefixMode,
                    initialText = initialConfig.customText,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onCancel = { finish() },
                    onSave = { selectedPrefix, enteredText ->
                        val cleanText = enteredText.trim().take(TransparentTypoWidgetPrefs.MAX_CUSTOM_TEXT_LENGTH)
                        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                            val current = TransparentTypoWidgetPrefs.readWidgetConfig(applicationContext, appWidgetId)
                            TransparentTypoWidgetPrefs.writeWidgetConfig(
                                applicationContext,
                                appWidgetId,
                                current.copy(
                                    prefixMode = selectedPrefix,
                                    customText = cleanText,
                                ),
                            )
                            TransparentTypoClockWidgetProvider.refreshSingle(applicationContext, appWidgetId)
                        } else {
                            val currentDefault = TransparentTypoWidgetPrefs.readDefaultConfig(applicationContext)
                            TransparentTypoWidgetPrefs.writeDefaultConfig(
                                applicationContext,
                                currentDefault.copy(
                                    prefixMode = selectedPrefix,
                                    customText = cleanText,
                                ),
                            )
                            TransparentTypoClockWidgetProvider.refreshAll(applicationContext)
                        }
                        finish()
                    },
                )
            }
        }
    }
}

@Composable
private fun WidgetTextEditDialogContent(
    initialPrefix: TypoGreetingPrefix,
    initialText: String,
    accentColor: Color,
    onCancel: () -> Unit,
    onSave: (TypoGreetingPrefix, String) -> Unit,
) {
    var selectedPrefix by remember { mutableStateOf(initialPrefix) }
    var textValue by remember { mutableStateOf(initialText) }
    val previewLine = TransparentTypoWidgetPrefs.formatPersonalGreeting(selectedPrefix, textValue)

    val cardBg = Color(0xF5141820)
    val cardBorder = Color(0x33FFFFFF)
    val primaryText = Color(0xFFF4F7FA)
    val secondaryText = Color(0xFF9AA6B8)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCancel,
            )
            .imePadding()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardBg,
            border = BorderStroke(1.dp, cardBorder),
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .testTag("widget_text_edit_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.16f),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Widget Personal Text",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = primaryText,
                        )
                        Text(
                            text = "Updates this widget instantly on your Home Screen",
                            fontSize = 12.sp,
                            color = secondaryText,
                        )
                    }
                }

                // Prefix selector chips ("Hello,", "Hey,", "None")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "PREFIX",
                        style = MonoLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                        color = accentColor,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TypoGreetingPrefix.entries.forEach { prefix ->
                            val isSelected = selectedPrefix == prefix
                            Surface(
                                onClick = { selectedPrefix = prefix },
                                shape = CircleShape,
                                color = if (isSelected) accentColor.copy(alpha = 0.22f) else Color(0xFF1B212C),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) accentColor else Color(0x22FFFFFF),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("widget_prefix_${prefix.key}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                    }
                                    Text(
                                        text = prefix.chipLabel,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) accentColor else primaryText,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Name or motto input field
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it.take(TransparentTypoWidgetPrefs.MAX_CUSTOM_TEXT_LENGTH) },
                    label = { Text("Enter your name or motto", color = secondaryText) },
                    placeholder = { Text("Akib Jabed", color = secondaryText.copy(alpha = 0.65f)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onSave(selectedPrefix, textValue) },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = primaryText,
                        unfocusedTextColor = primaryText,
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = Color(0x30FFFFFF),
                        focusedContainerColor = Color(0xFF1A202B),
                        unfocusedContainerColor = Color(0xFF1A202B),
                        cursorColor = accentColor,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("widget_custom_text_input"),
                )

                // Live Preview Box
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1A202B),
                    border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "LIVE PREVIEW",
                            style = MonoLabelStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = secondaryText,
                        )
                        Text(
                            text = previewLine,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("widget_text_live_preview"),
                        )
                    }
                }

                // Cancel / Save Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color(0x38FFFFFF)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("widget_text_cancel_btn"),
                    ) {
                        Text("Cancel", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onSave(selectedPrefix, textValue) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color(0xFF070C10),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("widget_text_save_btn"),
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
