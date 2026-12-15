package com.zenvyra.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zenvyra.app.data.model.ProfileFilter
import com.zenvyra.app.data.model.ProxyProfile
import com.zenvyra.app.util.Countries
import java.util.Locale

private fun countryLabel(code: String): String =
    if (code == ProfileFilter.UNKNOWN_COUNTRY) "Unknown" else "${Countries.flag(code)} ${Countries.displayName(code)}"

private fun countrySortName(code: String): String =
    if (code == ProfileFilter.UNKNOWN_COUNTRY) "Unknown"
    else Countries.displayName(code)

/** Country + protocol pickers; the choice is a filter, not just an ordering. */
@Composable
fun FilterBar(
    profiles: List<ProxyProfile>,
    country: String,
    protocol: String,
    onCountry: (String) -> Unit,
    onProtocol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Alphabetical by country name only — never pin the selected or connected country.
    val countries = remember(profiles) {
        profiles.groupingBy { Countries.codeFor(it) ?: ProfileFilter.UNKNOWN_COUNTRY }
            .eachCount()
            .entries
            .sortedWith(
                compareBy(
                    { it.key == ProfileFilter.UNKNOWN_COUNTRY },
                    { countrySortName(it.key).lowercase(Locale.ROOT) }
                )
            )
    }
    val protocols = remember(profiles) {
        profiles.groupingBy { it.protocol }.eachCount().entries.sortedBy { it.key.displayName }
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterPill(
            label = if (country.isEmpty()) "All countries" else countryLabel(country),
            active = country.isNotEmpty(),
            modifier = Modifier.weight(1f)
        ) { close ->
            DropdownMenuItem(
                text = { Text("All countries (${profiles.size})") },
                onClick = { onCountry(""); close() }
            )
            countries.forEach { (code, count) ->
                DropdownMenuItem(
                    text = { Text("${countryLabel(code)} ($count)") },
                    onClick = { onCountry(code); close() }
                )
            }
        }
        FilterPill(
            label = if (protocol.isEmpty()) "All protocols" else protocolName(protocol),
            active = protocol.isNotEmpty(),
            modifier = Modifier.weight(1f)
        ) { close ->
            DropdownMenuItem(
                text = { Text("All protocols (${profiles.size})") },
                onClick = { onProtocol(""); close() }
            )
            protocols.forEach { (p, count) ->
                DropdownMenuItem(
                    text = { Text("${p.displayName} ($count)") },
                    onClick = { onProtocol(p.name); close() }
                )
            }
        }
    }
}

/** Compact country selector: a short trigger, a separate dice action, and a tiled chooser. */
@Composable
fun CountryPicker(
    profiles: List<ProxyProfile>,
    country: String,
    randomMode: Boolean = country.isBlank(),
    onCountry: (String) -> Unit,
    /** When false, Random is disabled (e.g. a switch is already in progress). */
    randomEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val countries = remember(profiles) {
        profiles.groupingBy { Countries.codeFor(it) ?: ProfileFilter.UNKNOWN_COUNTRY }
            .eachCount()
            .entries
            .sortedWith(compareBy({ it.key == ProfileFilter.UNKNOWN_COUNTRY }, { countrySortName(it.key).lowercase(Locale.ROOT) }))
    }
    var open by remember { mutableStateOf(false) }
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
            modifier = Modifier.weight(1f)
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🌍", style = MaterialTheme.typography.titleLarge)
                androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    Text("COUNTRY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (randomMode && country.isNotBlank()) "Random · ${countryLabel(country)}"
                        else if (randomMode) "Choose a country"
                        else countryLabel(country),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choose country")
            }
        }
        Surface(
            onClick = { if (randomEnabled) onCountry("") },
            enabled = randomEnabled,
            shape = RoundedCornerShape(16.dp),
            color = if (!randomEnabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                else if (randomMode) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (!randomEnabled) MaterialTheme.colorScheme.onSurfaceVariant
                else if (randomMode) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.widthIn(min = 92.dp)
        ) {
            Column(
                Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("Random", style = MaterialTheme.typography.labelLarge)
                Text("Country", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Choose server country") },
            text = {
                if (countries.isEmpty()) {
                    Text("No country data yet. Import servers first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(6),
                        modifier = Modifier.heightIn(max = 430.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(countries, key = { it.key }) { (code, count) ->
                            val selected = !randomMode && country == code
                            val shortName = if (code == ProfileFilter.UNKNOWN_COUNTRY) "??" else code.uppercase()
                            Surface(
                                onClick = { onCountry(code); open = false },
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
                                contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(horizontal = 2.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(Countries.flag(code), style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        shortName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                                    )
                                    Text("$count", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
        )
    }
}

private fun protocolName(name: String): String =
    com.zenvyra.app.data.model.ProxyProtocol.values().firstOrNull { it.name == name }?.displayName ?: name

@Composable
private fun FilterPill(
    label: String,
    active: Boolean,
    modifier: Modifier,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(50),
            color = if (active) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items(this, { open = false })
        }
    }
}
