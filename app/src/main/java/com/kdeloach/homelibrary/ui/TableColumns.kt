package com.kdeloach.homelibrary.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The columns each table shows, kept in settings as "table:column" entries
 * (`MetadataSettings.tableColumns`); a bare "table:" marks a table the user has set,
 * so unticking everything sticks. Provided once in `MainActivity.App`.
 */
class TableColumns(val stored: Set<String>, val onChange: (Set<String>) -> Unit) {
    fun <T> shown(table: String, options: List<T>, defaults: List<T>, key: (T) -> String): List<T> =
        if ("$table:" !in stored) {
            defaults
        } else {
            options.filter { "$table:${key(it)}" in stored }
        }

    fun <T> set(table: String, picked: List<T>, key: (T) -> String) {
        onChange(stored.filterNot { it.startsWith("$table:") }.toSet() + "$table:" + picked.map { "$table:${key(it)}" })
    }
}

val LocalTableColumns = compositionLocalOf { TableColumns(emptySet()) {} }

/** An item table, deciding which columns it offers and starts with. */
enum class ItemTable(val key: String, val options: List<SortKey>, val defaults: List<SortKey>) {
    Library("library", listOf(SortKey.Year, SortKey.Added, SortKey.Binned), listOf(SortKey.Year, SortKey.Added)),
    Tag("tag", listOf(SortKey.Year, SortKey.Added, SortKey.Tagged, SortKey.Binned), listOf(SortKey.Year, SortKey.Tagged)),
    Bin("bin", listOf(SortKey.Year, SortKey.Added, SortKey.Binned), listOf(SortKey.Year, SortKey.Binned)),
    Unbinned("unbinned", listOf(SortKey.Year, SortKey.Added), listOf(SortKey.Year, SortKey.Added)),
}

val SortKey.columnLabel: String
    get() = when (this) {
        SortKey.Title -> "Title"
        SortKey.Year -> "Year"
        SortKey.Added -> "Scanned"
        SortKey.Tagged -> "Tagged"
        SortKey.Binned -> "Binned"
    }

val SortKey.columnWidth: Dp get() = if (this == SortKey.Year) 56.dp else 72.dp

/** The columns [table] shows, from settings. */
@Composable
fun itemColumns(table: ItemTable): List<SortKey> =
    LocalTableColumns.current.shown(table.key, table.options, table.defaults) { it.name }

/** The columns button for an item table. */
@Composable
fun ItemColumnsButton(table: ItemTable) {
    val columns = LocalTableColumns.current
    ColumnsButton(table.options, itemColumns(table), { it.columnLabel }) { picked ->
        columns.set(table.key, picked) { it.name }
    }
}

/** A button opening a menu with a checkbox per column; [onChange] gets the ticked ones in [options]' order. */
@Composable
fun <T> ColumnsButton(options: List<T>, shown: List<T>, label: (T) -> String, onChange: (List<T>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.ViewColumn, contentDescription = "Columns") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in options) {
                val ticked = option in shown
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    leadingIcon = { Checkbox(checked = ticked, onCheckedChange = null) },
                    onClick = { onChange(options.filter { if (it == option) !ticked else it in shown }) },
                )
            }
        }
    }
}
