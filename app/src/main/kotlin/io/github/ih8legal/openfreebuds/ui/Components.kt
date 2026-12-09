package io.github.ih8legal.openfreebuds.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.ih8legal.openfreebuds.data.HeaderStyle
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.ih8legal.openfreebuds.R

/** App header behaviour for every screen; provided by [App] from the preferences. */
val LocalHeaderStyle = staticCompositionLocalOf { HeaderStyle.FIXED }

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
    }
}

/**
 * Header plus scrolling list shared by every screen. The header never collapses or resizes while scrolling:
 * it is either a fixed bar, a large static bar, or plain text that scrolls away with the content.
 * Passing [onRefresh] enables pull to refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)?,
    snackbar: SnackbarHostState,
    actions: @Composable () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val style = LocalHeaderStyle.current
    val barColors =
        TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.background,
        )
    val navigation: @Composable () -> Unit = { if (onBack != null) BackButton(onBack) }
    Scaffold(
        topBar = {
            when (style) {
                HeaderStyle.FIXED ->
                    TopAppBar(
                        title = { Text(title) },
                        navigationIcon = navigation,
                        actions = { actions() },
                        colors = barColors,
                    )
                HeaderStyle.LARGE_STATIC ->
                    LargeTopAppBar(
                        title = { Text(title) },
                        navigationIcon = navigation,
                        actions = { actions() },
                        colors = barColors,
                        scrollBehavior = null,
                    )
                HeaderStyle.SCROLLING -> Unit
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list: @Composable (Modifier) -> Unit = { modifier ->
            LazyColumn(
                modifier = modifier,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (style == HeaderStyle.SCROLLING) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            navigation()
                            Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                            actions()
                        }
                    }
                }
                content()
            }
        }
        val boxModifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())
        if (onRefresh != null) {
            var pulled by remember { mutableStateOf(false) }
            LaunchedEffect(pulled) {
                if (pulled) {
                    delay(1200)
                    pulled = false
                }
            }
            PullToRefreshBox(
                isRefreshing = pulled,
                onRefresh = {
                    pulled = true
                    onRefresh()
                },
                modifier = boxModifier,
            ) { list(Modifier.fillMaxSize()) }
        } else {
            Box(boxModifier) { list(Modifier.fillMaxSize()) }
        }
    }
}

@Composable
fun SectionCard(title: String? = null, headerActions: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                    headerActions?.invoke()
                }
            }
            content()
        }
    }
}

private val transparentItem
    @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** Greys a block out while it can not be used (disconnected, or not supported by the earbuds). */
fun Modifier.dimmed(enabled: Boolean): Modifier = if (enabled) this else this.alpha(0.38f)

@Composable
fun SettingRow(
    title: String,
    summary: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    // Keep last: callers pass the click handler as a trailing lambda.
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = trailing,
        colors = transparentItem,
        modifier =
            Modifier
                .dimmed(enabled)
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier),
    )
}

@Composable
fun SwitchRow(title: String, summary: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = summary?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        colors = transparentItem,
        modifier = Modifier.dimmed(enabled).clickable(enabled = enabled) { onChange(!checked) },
    )
}

/** Read-only field that opens a dropdown menu of [options] (value to label); [selected] is the current value. */
@Composable
fun <T> DropdownField(
    label: String,
    summary: String? = null,
    valueLabel: String,
    options: List<Pair<T, String>>,
    selected: T?,
    enabled: Boolean = true,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Box {
            OutlinedTextField(
                value = valueLabel,
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                singleLine = true,
                label = { Text(label) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )
            // The text field swallows touches; this overlay opens the menu instead.
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(enabled = enabled, role = Role.DropdownList) { expanded = true },
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for ((value, text) in options) {
                    DropdownMenuItem(
                        text = { Text(text) },
                        leadingIcon =
                            if (value == selected) {
                                { Icon(Icons.Default.Check, contentDescription = null) }
                            } else {
                                null
                            },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
        if (summary != null) {
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

/** Radio-button list in a dialog. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                for ((value, label) in options) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = value == selected, role = Role.RadioButton) {
                                onSelect(value)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Text(label, modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
