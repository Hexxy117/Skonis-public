package com.heksas.skonis

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat

/** Every profile icon opens the same account and language settings page. */
@Composable
fun ProfileLanguageAction(onOpenCloudDiary: (() -> Unit)? = LocalOpenAccount.current) {
    IconButton(onClick = { onOpenCloudDiary?.invoke() }, enabled = onOpenCloudDiary != null) {
        Icon(painterResource(R.drawable.ic_person), stringResource(R.string.account_title))
    }
}

@Composable
fun AccountLanguageSettings() {
    val currentTag = AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty()
    val options = listOf("" to stringResource(R.string.core_language_device), "en" to "English", "lt" to "Lietuvi\u0173")
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        options.forEach { (tag, label) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .selectable(selected = currentTag == tag, role = Role.RadioButton,
                    onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) })
                .padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = currentTag == tag, onClick = null)
                Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
