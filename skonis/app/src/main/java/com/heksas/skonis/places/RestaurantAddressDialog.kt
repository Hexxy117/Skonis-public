package com.heksas.skonis

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun RestaurantAddressDialog(restaurant: RestaurantUi, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var address by rememberSaveable(restaurant.id) { mutableStateOf(restaurant.address) }
    var submitted by rememberSaveable(restaurant.id) { mutableStateOf(false) }
    LaunchedEffect(restaurant.address) {
        if (submitted && restaurant.address == address.trim()) onDismiss()
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.address_edit)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(restaurant.name)
            Text(stringResource(R.string.address_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(address, { address = it }, label = { Text(stringResource(R.string.map_address_label)) },
                minLines = 2, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { BistroTextButton(onClick = {
            if (address.trim() == restaurant.address) onDismiss()
            else { submitted = true; onSave(restaurant.id, address.trim()) }
        }) { Text(stringResource(R.string.address_save)) } },
        dismissButton = { BistroTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
