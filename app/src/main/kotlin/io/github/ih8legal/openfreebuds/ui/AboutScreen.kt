package io.github.ih8legal.openfreebuds.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.ih8legal.openfreebuds.BuildConfig
import io.github.ih8legal.openfreebuds.R

private const val UPSTREAM_URL = "https://github.com/melianmiko/OpenFreebuds"
private const val SOURCE_URL = "https://github.com/ih8legal/OpenFreebudsAndroid"
private const val PRIVACY_URL = "$SOURCE_URL/blob/main/PRIVACY.md"

@Composable
fun AboutScreen(snackbar: SnackbarHostState, onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    ScreenScaffold(stringResource(R.string.title_about), onBack, snackbar) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(96.dp))
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.about_summary), style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            SectionCard(stringResource(R.string.about_credits)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.about_credit_upstream), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.about_credit_first), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.about_device_support), style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { uri.openUri(UPSTREAM_URL) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.about_open_upstream))
                }
            }
        }
        // Google Play wants the privacy policy inside the app as well as in the store listing.
        item {
            SectionCard(stringResource(R.string.about_privacy)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.about_privacy_text), style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { uri.openUri(PRIVACY_URL) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.about_open_privacy))
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.about_license)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.about_license_text), style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = { uri.openUri(SOURCE_URL) }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.about_open_source))
                }
            }
        }
    }
}
