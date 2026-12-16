package com.heksas.skonis.cloud

import android.util.Patterns
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.*
import com.heksas.skonis.BistroTopBar
import com.heksas.skonis.BistroPanel
import com.heksas.skonis.AccountLanguageSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.heksas.skonis.BistroButton
import com.heksas.skonis.BistroOutlinedButton
import com.heksas.skonis.BistroTextButton
import com.heksas.skonis.R

@Composable
internal fun CloudDiaryScreen(model: CloudDiaryViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var register by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable(state.email) { mutableStateOf(state.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var confirmImport by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.accountId) {
        if (state.accountId != null) register = false
    }

    BackHandler(onBack = onBack)
    Scaffold(modifier = Modifier.imePadding(), topBar = {
        BistroTopBar(title = { Text(stringResource(R.string.account_title)) },
            navigationIcon = { BistroTextButton(onClick = onBack) { Text(stringResource(R.string.back)) } })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BistroPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_person), null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    state.email?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    Text(stringResource(if (state.cloudMode) R.string.account_cloud_mode else R.string.account_offline_mode),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (state.accountId != null) {
                BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { model.setMode(!state.cloudMode) }, enabled = !state.busy) {
                    Text(stringResource(if (state.cloudMode) R.string.account_use_offline else R.string.account_use_cloud))
                }
                if (state.cloudMode && state.configured) {
                    BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = model::syncNow, enabled = !state.syncing && !state.busy) {
                        Text(stringResource(if (state.syncing) R.string.account_syncing else R.string.account_sync))
                    }
                }
                if (state.cloudMode && state.canImport) {
                    BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { confirmImport = true }, enabled = !state.busy) {
                        Text(stringResource(R.string.account_import))
                    }
                }
            }

            if (!state.cloudMode) Text(stringResource(R.string.explore_offline_account_hint), style = MaterialTheme.typography.bodySmall)
            if (!state.configured) Text(stringResource(R.string.account_unconfigured))
            if (state.configured && (state.accountId == null || state.needsSignIn)) {
                val isRegistration = register && state.accountId == null
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), enabled = !state.busy && state.accountId == null,
                    label = { Text(stringResource(R.string.account_email)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                PasswordField(password, { password = it }, R.string.account_password, !state.busy)
                if (isRegistration) PasswordField(confirmation, { confirmation = it }, R.string.account_repeat_password, !state.busy)
                BistroOutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    model.authenticate(email, password, isRegistration)
                    password = ""
                    confirmation = ""
                }, enabled = !state.busy && Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() &&
                    if (isRegistration) password.length >= 8 && password == confirmation else password.isNotEmpty()) {
                    Text(stringResource(if (isRegistration) R.string.account_register else R.string.account_sign_in))
                }
                if (state.accountId == null) {
                    BistroTextButton(modifier = Modifier.fillMaxWidth(), onClick = { register = !register; password = ""; confirmation = "" }, enabled = !state.busy) {
                        Text(stringResource(if (isRegistration) R.string.account_have_account else R.string.account_register))
                    }
                }
            }

            val status = when (state.status) {
                AccountStatus.IDLE -> null
                AccountStatus.CONFIRM_EMAIL -> R.string.account_confirm_email
                AccountStatus.AUTH_FAILED -> R.string.account_auth_failed
                AccountStatus.SYNC_FAILED -> R.string.account_sync_failed
                AccountStatus.SIGN_IN_AGAIN -> R.string.account_sign_in_again
                AccountStatus.SYNCED -> R.string.account_synced
                AccountStatus.PHOTOS_PENDING -> R.string.account_photos_pending
                AccountStatus.RATE_LIMITED -> R.string.api_rate_limited
            }
            status?.let {
                BistroPanel(Modifier.fillMaxWidth()) {
                    Text(stringResource(it), Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            HorizontalDivider()
            Text(stringResource(R.string.core_language_title), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
            BistroPanel(Modifier.fillMaxWidth()) { AccountLanguageSettings() }
            if (state.accountId != null) BistroButton(onClick = model::signOut, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.cloud_sign_out))
            }
        }
    }

    if (confirmImport && state.canImport) {
        AlertDialog(onDismissRequest = { confirmImport = false },
            title = { Text(stringResource(R.string.account_import)) },
            text = { Text(stringResource(R.string.account_import_explanation)) },
            confirmButton = {
                BistroTextButton(onClick = { confirmImport = false; model.importOffline() }) {
                    Text(stringResource(R.string.account_import_action))
                }
            },
            dismissButton = {
                BistroTextButton(onClick = { confirmImport = false }) { Text(stringResource(R.string.account_cancel)) }
            })
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: Int, enabled: Boolean) {
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), enabled = enabled,
        label = { Text(stringResource(label)) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}
