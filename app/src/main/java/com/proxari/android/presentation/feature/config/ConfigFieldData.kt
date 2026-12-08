package com.proxari.android.presentation.feature.config

import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import com.proxari.android.domain.model.AppConfig

/**
 * Discriminated model for one row in the [ConfigScreen] generated form.
 */
sealed class ConfigItem {
	/**
	 * Non-interactive section title.
	 *
	 * @property title Visible heading text.
	 * @property isFirst When true, omits extra top padding above the first section.
	 */
	data class Header(val title: String, val isFirst: Boolean = false) : ConfigItem()

	/**
	 * Bound text field with help metadata and commit lambda.
	 *
	 * @property help Dialog content when the user taps the info affordance.
	 * @property value Current string shown in the field.
	 * @property keyboardType IME class for numeric vs text entry.
	 * @property singleLine Passed through to [OutlinedTextField].
	 * @property minLines Minimum height for multi-line inputs (PEM key).
	 * @property onValueChange Invoked with raw text; caller maps into [AppConfig.copy].
	 */
	data class Field(
		val help: FieldHelp,
		val value: String,
		val keyboardType: KeyboardType = KeyboardType.Text,
		val singleLine: Boolean = true,
		val minLines: Int = 1,
		val onValueChange: (String) -> Unit,
	) : ConfigItem()
}