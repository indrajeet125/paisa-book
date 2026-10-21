package com.example.expensetracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.toMutableStateList

// Editable lists and maps that survive rotation, window resizing and process recreation
// (plain `remember` loses them, which wiped half-filled forms on rotation).

@Composable
fun rememberSaveableStringList(initial: () -> List<String>): SnapshotStateList<String> =
    rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        initial().toMutableStateList()
    }

@Composable
fun rememberSaveableStringMap(initial: () -> Map<String, String>): SnapshotStateMap<String, String> =
    rememberSaveable(
        saver = listSaver<SnapshotStateMap<String, String>, String>(
            save = { map -> map.flatMap { listOf(it.key, it.value) } },
            restore = { flat -> mutableStateMapOf<String, String>().apply { flat.chunked(2).forEach { put(it[0], it[1]) } } },
        )
    ) {
        mutableStateMapOf<String, String>().apply { putAll(initial()) }
    }

/** Saves a list of rows by flattening each row into a fixed number of strings. */
@Composable
fun <T : Any> rememberSaveableRowList(
    fieldsPerRow: Int,
    toFields: (T) -> List<String>,
    fromFields: (List<String>) -> T,
    initial: () -> List<T>,
): SnapshotStateList<T> =
    rememberSaveable(
        saver = listSaver<SnapshotStateList<T>, String>(
            save = { rows -> rows.flatMap { row -> toFields(row).also { check(it.size == fieldsPerRow) } } },
            restore = { flat -> flat.chunked(fieldsPerRow).map(fromFields).toMutableStateList() },
        )
    ) {
        initial().toMutableStateList()
    }
