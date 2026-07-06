package com.oscura.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oscura.app.R
import com.oscura.app.domain.pii.PiiType
import com.oscura.app.ui.HomeCategoryOrder
import com.oscura.app.ui.HomeConfig
import com.oscura.app.ui.RedactionMode
import com.oscura.app.ui.components.CategoryToggleRow
import com.oscura.app.ui.components.HeroActionCard
import com.oscura.app.ui.components.NoticeBanner
import com.oscura.app.ui.components.NoticeTone
import com.oscura.app.ui.components.PillSelector
import com.oscura.app.ui.components.RedactedText
import com.oscura.app.ui.components.SectionCard
import com.oscura.app.ui.descriptionRes
import com.oscura.app.ui.icon
import com.oscura.app.ui.labelRes
import com.oscura.app.ui.theme.Dimens
import com.oscura.app.ui.theme.OscuraMotion
import com.oscura.app.ui.tint

/**
 * The control centre. Actions come first — protecting a document is the job — with
 * the protection profile and the always-redact terms right below.
 */
@Composable
fun HomeScreen(
    config: HomeConfig,
    onModeChange: (RedactionMode) -> Unit,
    onToggleType: (PiiType) -> Unit,
    onSetAll: (Boolean) -> Unit,
    onAddTerm: (String) -> Unit,
    onRemoveTerm: (String) -> Unit,
    onPickDocument: () -> Unit,
    onScanDocument: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // One shared transition state staggers the whole page in on first composition.
    val entrance = remember { MutableTransitionState(false).apply { targetState = true } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.screenPadding),
    ) {
        Spacer(Modifier.height(Dimens.spaceLg))
        Header()

        Spacer(Modifier.height(Dimens.spaceXl))
        AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(0)) {
            HeroActionCard(
                icon = Icons.Rounded.Description,
                title = stringResource(R.string.home_pick_document),
                subtitle = stringResource(R.string.home_pick_document_sub),
                onClick = onPickDocument,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
                enabled = config.hasSelection,
            )
        }
        Spacer(Modifier.height(Dimens.spaceMd))
        AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(1)) {
            HeroActionCard(
                icon = Icons.Rounded.DocumentScanner,
                title = stringResource(R.string.home_scan_title),
                subtitle = stringResource(R.string.home_scan_sub),
                onClick = onScanDocument,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        AnimatedVisibility(visible = !config.hasSelection) {
            NoticeBanner(
                icon = Icons.Rounded.WarningAmber,
                text = stringResource(R.string.home_empty_selection),
                tone = NoticeTone.Warning,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spaceMd),
            )
        }

        Spacer(Modifier.height(Dimens.spaceXl))
        AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(2)) {
            ProtectionCard(config = config, onModeChange = onModeChange, onToggleType = onToggleType, onSetAll = onSetAll)
        }

        Spacer(Modifier.height(Dimens.spaceMd))
        AnimatedVisibility(visibleState = entrance, enter = OscuraMotion.enter(3)) {
            CustomTermsCard(terms = config.customTerms, onAddTerm = onAddTerm, onRemoveTerm = onRemoveTerm)
        }

        Spacer(Modifier.height(Dimens.spaceXl))
        PrivacyFooter()
        Spacer(Modifier.height(Dimens.spaceXxl))
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.weight(1f),
        )
        OfflineBadge()
    }
    Spacer(Modifier.height(Dimens.spaceXs))
    RedactedText(
        text = stringResource(R.string.app_tagline),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun OfflineBadge() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.spaceMd, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(stringResource(R.string.home_offline_badge), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ProtectionCard(
    config: HomeConfig,
    onModeChange: (RedactionMode) -> Unit,
    onToggleType: (PiiType) -> Unit,
    onSetAll: (Boolean) -> Unit,
) {
    val allSelected = config.activeTypes.size == PiiType.selectable.size
    SectionCard(
        title = stringResource(R.string.home_protection_title),
        subtitle = stringResource(
            if (config.mode == RedactionMode.ONE_CLICK) R.string.home_oneclick_caption
            else R.string.home_custom_caption,
        ),
        trailing = {
            TextButton(onClick = { onSetAll(!allSelected) }) {
                Text(stringResource(if (allSelected) R.string.action_none else R.string.action_all))
            }
        },
    ) {
        Spacer(Modifier.height(Dimens.spaceMd))
        PillSelector(
            options = listOf(stringResource(R.string.mode_one_click), stringResource(R.string.mode_custom)),
            selectedIndex = config.mode.ordinal,
            onSelect = { onModeChange(RedactionMode.entries[it]) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Dimens.spaceSm))
        HomeCategoryOrder.forEach { type ->
            CategoryToggleRow(
                icon = type.icon,
                tint = type.tint,
                label = stringResource(type.labelRes),
                description = stringResource(type.descriptionRes),
                checked = type in config.activeTypes,
                onCheckedChange = { onToggleType(type) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomTermsCard(
    terms: List<String>,
    onAddTerm: (String) -> Unit,
    onRemoveTerm: (String) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val submit = {
        if (draft.isNotBlank()) {
            onAddTerm(draft)
            draft = ""
        }
    }

    SectionCard(
        title = stringResource(R.string.home_terms_title),
        subtitle = stringResource(R.string.home_terms_caption),
    ) {
        if (terms.isNotEmpty()) {
            Spacer(Modifier.height(Dimens.spaceMd))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm)) {
                terms.forEach { term ->
                    InputChip(
                        selected = false,
                        onClick = { onRemoveTerm(term) },
                        label = { Text(term) },
                        trailingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.home_terms_remove_cd, term),
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(Dimens.spaceMd))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text(stringResource(R.string.home_terms_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Dimens.spaceSm))
            FilledIconButton(onClick = submit, enabled = draft.isNotBlank()) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.home_terms_add_cd))
            }
        }
    }
}

@Composable
private fun PrivacyFooter() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceSm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(14.dp),
        )
        Text(
            stringResource(R.string.home_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
        )
    }
}
