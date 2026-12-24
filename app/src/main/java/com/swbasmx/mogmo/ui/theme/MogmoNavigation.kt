package com.swbasmx.mogmo.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import com.swbasmx.mogmo.R

@Composable
fun MogmoNavigation(selected: Int, onSelect: (Int) -> Unit) {
    val destinations = listOf(
        Triple(R.id.nav_home, R.drawable.ic_home, R.string.nav_home),
        Triple(R.id.nav_movements, R.drawable.ic_list, R.string.movements),
        Triple(R.id.nav_settings, R.drawable.ic_settings, R.string.nav_settings)
    )
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            destinations.forEach { (id, icon, title) ->
                NavigationBarItem(
                    selected = selected == id,
                    onClick = { onSelect(id) },
                    icon = { Icon(painterResource(icon), contentDescription = null) },
                    label = { Text(stringResource(title)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}
