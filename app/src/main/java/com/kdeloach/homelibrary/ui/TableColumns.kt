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

    fun <T> set(table: String, picked: List<T>, key: (T) -> String) = onChange(withColumns(stored, table, picked, key))

    private fun <T> withColumns(base: Set<String>, table: String, picked: List<T>, key: (T) -> String): Set<String> =
        base.filterNot { it.startsWith("$table:") }.toSet() + "$table:" + picked.map { "$table:${key(it)}" }

    private fun <T> withSort(base: Set<String>, table: String, option: T, ascending: Boolean, key: (T) -> String): Set<String> =
        base.filterNot { it.startsWith("$table@") }.toSet() + "$table@${key(option)}:${if (ascending) "asc" else "desc"}"

    /** [table]'s saved sort ("table@Key:asc" or ":desc"), else [default] and [defaultAscending]. */
    fun <T> sort(table: String, options: List<T>, default: T, defaultAscending: Boolean, key: (T) -> String): Pair<T, Boolean> {
        val saved = stored.firstOrNull { it.startsWith("$table@") }?.removePrefix("$table@") ?: return default to defaultAscending
        val option = options.firstOrNull { key(it) == saved.substringBefore(':') } ?: return default to defaultAscending
        return option to (saved.substringAfter(':') == "asc")
    }

    fun <T> setSort(table: String, option: T, ascending: Boolean, key: (T) -> String) =
        onChange(withSort(stored, table, option, ascending, key))

    /**
     * Tapping a heading (or a sort menu entry): sorts by [option], or flips the order if it's
     * already the sort. A new sort starts A→Z for [aToZ] options, otherwise newest (highest) first.
     */
    fun <T> sortBy(table: String, current: Pair<T, Boolean>, option: T, aToZ: Boolean, key: (T) -> String) =
        setSort(table, option, if (option == current.first) !current.second else aToZ, key)

    /**
     * [sortBy], and if [option] is one of the table's [columns] but hidden (sorting from the shelf
     * view's menu), ticks it too, so the list view shows what it's sorted by. One settings change.
     */
    fun <T> sortByShowing(
        table: String,
        current: Pair<T, Boolean>,
        option: T,
        aToZ: Boolean,
        columns: List<T>,
        shown: List<T>,
        key: (T) -> String,
    ) {
        val sorted = withSort(stored, table, option, if (option == current.first) !current.second else aToZ, key)
        val needsColumn = option in columns && option !in shown
        onChange(if (needsColumn) withColumns(sorted, table, columns.filter { it in shown || it == option }, key) else sorted)
    }
}

/** An item list's sort, kept in settings per table so it's the same next time. */
class ItemSort(val key: SortKey, val ascending: Boolean, val options: List<SortKey>, val sortBy: (SortKey) -> Unit)

@Composable
fun itemSort(table: ItemTable, default: SortKey): ItemSort {
    val columns = LocalTableColumns.current
    val options = listOf(SortKey.Title) + table.options
    val current = columns.sort(table.key, options, default, false) { it.name }
    val shown = itemColumns(table)
    return ItemSort(current.first, current.second, options) { option ->
        columns.sortByShowing(table.key, current, option, option == SortKey.Title, table.options, shown) { it.name }
    }
}

/** The shelf view's sort button: a menu of what the table's headings sort by; the current one shows its direction. */
@Composable
fun SortButton(sort: ItemSort) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(AppIcons.Sort, contentDescription = "Sort") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (option in sort.options) {
                DropdownMenuItem(
                    text = { Text(option.columnLabel) },
                    leadingIcon = {
                        if (option == sort.key) {
                            Icon(if (sort.ascending) AppIcons.ArrowUpward else AppIcons.ArrowDownward, contentDescription = null)
                        }
                    },
                    onClick = {
                        sort.sortBy(option)
                        open = false
                    },
                )
            }
        }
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
