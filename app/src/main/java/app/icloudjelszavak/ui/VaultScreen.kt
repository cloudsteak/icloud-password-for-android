package app.icloudjelszavak.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.icloudjelszavak.R
import app.icloudjelszavak.vault.Credential
import app.icloudjelszavak.vault.CredentialLogic
import app.icloudjelszavak.vault.CredentialSource
import app.icloudjelszavak.vault.DomainMatch

@Composable
fun VaultScreen(
    wide: Boolean,
    credentials: List<Credential>,
    query: String,
    selectedId: String?,
    autofillEnabled: Boolean,
    onQuery: (String) -> Unit,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onEnableAutofill: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val visible = credentials.filter { CredentialLogic.matchesQuery(it, query) }
    val selected = visible.firstOrNull { it.id == selectedId } ?: credentials.firstOrNull { it.id == selectedId }
    if (!wide && selectedId != null && selected != null) {
        CredentialDetail(
            credential = selected,
            onBack = onBack,
            onCopy = onCopy,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(0.38f).fillMaxHeight()) {
                CredentialList(visible, credentials.isEmpty(), query, selected?.id, onQuery, onSelect)
            }
            VerticalDivider()
            Column(Modifier.weight(0.62f).fillMaxHeight().padding(8.dp)) {
                if (!autofillEnabled) {
                    AutofillCard(enabled = false, onEnable = onEnableAutofill, detailed = false)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (selected == null) {
                        EmptyDetail()
                    } else {
                        CredentialDetail(selected, onBack = null, onCopy = onCopy, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            if (!autofillEnabled) {
                AutofillCard(enabled = false, onEnable = onEnableAutofill, detailed = false)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                CredentialList(visible, credentials.isEmpty(), query, null, onQuery, onSelect)
            }
        }
    }
}

@Composable
private fun CredentialList(
    visible: List<Credential>,
    vaultEmpty: Boolean,
    query: String,
    selectedId: String?,
    onQuery: (String) -> Unit,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            singleLine = true,
            label = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        )
        Card(Modifier.padding(horizontal = 16.dp)) {
            Text(
                stringResource(R.string.vault_sync_banner),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        when {
            vaultEmpty -> EmptyVault()
            visible.isEmpty() -> Text(
                stringResource(R.string.search_empty),
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            else -> LazyColumn(Modifier.weight(1f)) {
                items(visible, key = { it.id }) { credential ->
                    ListItem(
                        headlineContent = { Text(credential.title) },
                        supportingContent = {
                            Text(listOfNotNull(credential.username, DomainMatch.host(credential.url)).joinToString(" · "))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(credential.id) },
                        tonalElevation = if (credential.id == selectedId) 2.dp else 0.dp,
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun EmptyVault() {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.empty_body), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun EmptyDetail() {
    BoxMessage(stringResource(R.string.detail_placeholder))
}

@Composable
private fun BoxMessage(text: String) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CredentialDetail(
    credential: Credential,
    onBack: (() -> Unit)?,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var revealed by rememberSaveable(credential.id) { mutableStateOf(false) }
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        }
        Text(credential.title, style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(
                if (credential.source == CredentialSource.ICLOUD) R.string.source_icloud else R.string.source_device,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        DomainMatch.host(credential.url)?.let { host ->
            Text(host, style = MaterialTheme.typography.bodyMedium)
        }
        ValueRow(stringResource(R.string.username), credential.username, monospace = false) {
            onCopy(credential.username)
        }
        ValueRow(
            label = stringResource(R.string.password),
            value = if (revealed) credential.password else stringResource(R.string.password_mask),
            monospace = true,
            reveal = {
                IconButton(onClick = { revealed = !revealed }) {
                    Icon(
                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = stringResource(
                            if (revealed) R.string.hide_password else R.string.show_password,
                        ),
                    )
                }
            },
        ) { onCopy(credential.password) }
        credential.notes?.takeIf { it.isNotBlank() }?.let { notes ->
            Text(notes, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ValueRow(
    label: String,
    value: String,
    monospace: Boolean,
    reveal: @Composable (() -> Unit)? = null,
    onCopy: () -> Unit,
) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
        )
        if (reveal != null) reveal()
        IconButton(onClick = onCopy) {
            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy, label))
        }
    }
}
