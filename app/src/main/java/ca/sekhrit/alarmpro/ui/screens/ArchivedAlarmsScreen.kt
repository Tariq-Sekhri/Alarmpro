package ca.sekhrit.alarmpro.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.sekhrit.alarmpro.data.Alarm
import ca.sekhrit.alarmpro.data.RepeatType
import ca.sekhrit.alarmpro.ui.components.AutoSizingTopAppBarTitle
import ca.sekhrit.alarmpro.ui.components.IconButton
import ca.sekhrit.alarmpro.ui.components.TextButton
import ca.sekhrit.alarmpro.ui.theme.CardSurface
import ca.sekhrit.alarmpro.ui.theme.ElectricCyan
import ca.sekhrit.alarmpro.ui.theme.ElevatedSurface
import ca.sekhrit.alarmpro.ui.theme.WarmAmber
import ca.sekhrit.alarmpro.util.AlarmGrouping
import ca.sekhrit.alarmpro.util.RepeatCalculator
import ca.sekhrit.alarmpro.util.TimeUtils
import ca.sekhrit.alarmpro.viewmodel.AlarmViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedAlarmsScreen(
    onBack: () -> Unit,
    viewModel: AlarmViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val allAlarms by viewModel.alarms.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val archivedAlarms = remember(allAlarms) { allAlarms.filter { it.isArchived } }
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }

    var collapsedGroupIds by remember { mutableStateOf(setOf<String>()) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchFieldFocused by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteGroupId by remember { mutableStateOf<String?>(null) }
    var deleteGroupLabel by remember { mutableStateOf("") }

    fun closeSearch() {
        if (!showSearch) return
        showSearch = false
        searchQuery = ""
        searchFieldFocused = false
        focusManager.clearFocus()
    }

    fun exitSelectionMode() {
        selectionMode = false
        selectedIds = emptySet()
    }

    fun toggleSelected(alarmId: String) {
        selectedIds = if (alarmId in selectedIds) selectedIds - alarmId else selectedIds + alarmId
    }

    fun enterSelectionMode(alarmId: String) {
        selectionMode = true
        selectedIds = setOf(alarmId)
    }

    LaunchedEffect(archivedAlarms) {
        val archivedIds = archivedAlarms.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(archivedIds)
        if (archivedIds.isEmpty()) {
            selectionMode = false
            closeSearch()
        }
    }

    val filteredArchivedAlarms = remember(archivedAlarms, groups, searchQuery, settings.use24HourFormat) {
        if (searchQuery.isBlank()) {
            archivedAlarms
        } else {
            archivedAlarms.filter { alarm ->
                val groupLabel = groups.find { it.id == alarm.groupId }?.label.orEmpty()
                alarm.label.contains(searchQuery, ignoreCase = true) ||
                    groupLabel.contains(searchQuery, ignoreCase = true) ||
                    TimeUtils.formatTime(alarm.time, settings.use24HourFormat)
                        .contains(searchQuery, ignoreCase = true) ||
                    RepeatCalculator.summary(alarm.repeat)
                        .contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val listEntries = remember(filteredArchivedAlarms, groups, collapsedGroupIds, searchQuery) {
        AlarmGrouping.buildArchivedListEntries(
            alarms = filteredArchivedAlarms,
            groups = groups,
            collapsedGroupIds = if (searchQuery.isNotBlank()) emptySet() else collapsedGroupIds
        )
    }

    val selectableAlarmIds = remember(filteredArchivedAlarms) {
        filteredArchivedAlarms.map { it.id }.toSet()
    }

    BackHandler(enabled = selectionMode) {
        exitSelectionMode()
    }

    BackHandler(enabled = showSearch && !selectionMode) {
        closeSearch()
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete archived alarms") },
            text = {
                Text(
                    if (selectedIds.size == 1) "Delete this archived alarm?"
                    else "Delete ${selectedIds.size} archived alarms?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAlarms(selectedIds)
                        showDeleteConfirm = false
                        exitSelectionMode()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    deleteGroupId?.let { groupId ->
        AlertDialog(
            onDismissRequest = { deleteGroupId = null },
            title = { Text("Delete archived group") },
            text = {
                Text("Delete \"$deleteGroupLabel\" and all archived alarms in this group?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteArchivedGroup(groupId)
                        deleteGroupId = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteGroupId = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { AutoSizingTopAppBarTitle("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { exitSelectionMode() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit selection")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                selectedIds = if (selectedIds.size == selectableAlarmIds.size) {
                                    emptySet()
                                } else {
                                    selectableAlarmIds
                                }
                            }
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Select all")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            } else {
                Column {
                    TopAppBar(
                        title = { AutoSizingTopAppBarTitle("Archived alarms") },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            if (archivedAlarms.isNotEmpty()) {
                                IconButton(onClick = { if (showSearch) closeSearch() else showSearch = true }) {
                                    Icon(Icons.Default.Search, contentDescription = "Search archived alarms")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                    if (showSearch) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search archived alarms") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 8.dp)
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        searchFieldFocused = true
                                    } else if (searchFieldFocused) {
                                        closeSearch()
                                    }
                                }
                        )
                        LaunchedEffect(Unit) {
                            searchFocusRequester.requestFocus()
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (selectionMode && selectedIds.isNotEmpty()) {
                ArchivedSelectionBottomBar(
                    onUnarchive = {
                        viewModel.unarchiveAlarms(selectedIds)
                        exitSelectionMode()
                    },
                    onDelete = { showDeleteConfirm = true }
                )
            }
        }
    ) { innerPadding ->
        if (listEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .then(
                        if (showSearch) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { closeSearch() }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (archivedAlarms.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No archived alarms",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Archived alarms and groups will appear here.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "No matching archived alarms",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = if (selectionMode && selectedIds.isNotEmpty()) 96.dp else 24.dp
                )
            ) {
                items(
                    items = listEntries,
                    key = { entry ->
                        when (entry) {
                            is AlarmGrouping.ListEntry.GroupHeader -> "archived_group_${entry.group.id}"
                            is AlarmGrouping.ListEntry.AlarmRow -> "archived_alarm_${entry.alarm.id}"
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is AlarmGrouping.ListEntry.GroupHeader -> {
                            val groupAlarmIds = entry.alarms.map { it.id }.toSet()
                            ArchivedGroupHeaderCard(
                                header = entry,
                                selectionMode = selectionMode,
                                groupSelected = groupAlarmIds.isNotEmpty() && groupAlarmIds.all { it in selectedIds },
                                onToggleExpand = {
                                    if (!selectionMode) {
                                        closeSearch()
                                        val id = entry.group.id
                                        collapsedGroupIds = if (id in collapsedGroupIds) {
                                            collapsedGroupIds - id
                                        } else {
                                            collapsedGroupIds + id
                                        }
                                    }
                                },
                                onUnarchiveGroup = {
                                    closeSearch()
                                    viewModel.unarchiveGroup(entry.group.id)
                                },
                                onDeleteGroup = {
                                    closeSearch()
                                    deleteGroupId = entry.group.id
                                    deleteGroupLabel = entry.group.label
                                },
                                onLongPress = {
                                    closeSearch()
                                    if (selectionMode) {
                                        selectedIds = selectedIds + groupAlarmIds
                                    } else {
                                        selectionMode = true
                                        selectedIds = groupAlarmIds
                                    }
                                },
                                onClick = {
                                    closeSearch()
                                    if (selectionMode) {
                                        selectedIds = if (groupAlarmIds.all { it in selectedIds }) {
                                            selectedIds - groupAlarmIds
                                        } else {
                                            selectedIds + groupAlarmIds
                                        }
                                    } else {
                                        val id = entry.group.id
                                        collapsedGroupIds = if (id in collapsedGroupIds) {
                                            collapsedGroupIds - id
                                        } else {
                                            collapsedGroupIds + id
                                        }
                                    }
                                }
                            )
                        }
                        is AlarmGrouping.ListEntry.AlarmRow -> {
                            val displayLabel = AlarmGrouping.effectiveLabel(
                                entry.alarm,
                                entry.group,
                                entry.indexInGroup
                            )
                            ArchivedAlarmCard(
                                alarm = entry.alarm,
                                displayLabel = displayLabel,
                                use24Hour = settings.use24HourFormat,
                                indented = entry.group != null,
                                selectionMode = selectionMode,
                                selected = entry.alarm.id in selectedIds,
                                onSelectToggle = { toggleSelected(entry.alarm.id) },
                                onLongPress = {
                                    closeSearch()
                                    enterSelectionMode(entry.alarm.id)
                                },
                                onUnarchive = {
                                    closeSearch()
                                    viewModel.unarchiveAlarm(entry.alarm)
                                },
                                onDelete = {
                                    closeSearch()
                                    viewModel.deleteAlarm(entry.alarm)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchivedGroupHeaderCard(
    header: AlarmGrouping.ListEntry.GroupHeader,
    selectionMode: Boolean,
    groupSelected: Boolean,
    onToggleExpand: () -> Unit,
    onUnarchiveGroup: () -> Unit,
    onDeleteGroup: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(shape)
            .background(if (groupSelected) CardSurface.copy(alpha = 0.9f) else CardSurface)
            .then(
                if (groupSelected) {
                    Modifier.border(2.dp, ElectricCyan, shape)
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Checkbox(
                checked = groupSelected,
                onCheckedChange = { onClick() }
            )
        } else {
            IconButton(onClick = onToggleExpand) {
                Icon(
                    imageVector = if (header.group.isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = if (header.group.isCollapsed) "Expand group" else "Collapse group"
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Folder,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = header.group.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = buildString {
                    val count = header.alarms.size
                    append(if (count == 1) "1 alarm" else "$count alarms")
                    if (header.group.isCollapsed) append(" · collapsed")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!selectionMode) {
            IconButton(onClick = onUnarchiveGroup) {
                Icon(
                    Icons.Default.Unarchive,
                    contentDescription = "Unarchive group",
                    tint = ElectricCyan
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Archived group options")
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Unarchive group") },
                        onClick = {
                            showMenu = false
                            onUnarchiveGroup()
                        },
                        leadingIcon = { Icon(Icons.Default.Unarchive, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete group") },
                        onClick = {
                            showMenu = false
                            onDeleteGroup()
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchivedAlarmCard(
    alarm: Alarm,
    displayLabel: String,
    use24Hour: Boolean,
    indented: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onSelectToggle: () -> Unit,
    onLongPress: () -> Unit,
    onUnarchive: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val timeParts = TimeUtils.formatAlarmTimeParts(alarm.time, use24Hour)
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .padding(start = if (indented) 20.dp else 0.dp)
            .clip(shape)
            .background(
                if (selected) CardSurface.copy(alpha = 0.9f) else ElevatedSurface.copy(alpha = 0.75f)
            )
            .then(
                if (selected) {
                    Modifier.border(2.dp, ElectricCyan, shape)
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = {
                    if (selectionMode) onSelectToggle()
                },
                onLongClick = onLongPress
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onSelectToggle() }
            )
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            if (displayLabel.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Label,
                        contentDescription = null,
                        tint = WarmAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = displayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = timeParts.time,
                    style = MaterialTheme.typography.displaySmall,
                    color = contentColor
                )
                timeParts.period?.let { period ->
                    Text(
                        text = period,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (alarm.repeat.type != RepeatType.ONCE) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = RepeatCalculator.summary(alarm.repeat),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (alarm.silent) {
                Spacer(modifier = Modifier.height(4.dp))
                SilentAlarmBadge(
                    alarm = alarm,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!selectionMode) {
            IconButton(onClick = onUnarchive) {
                Icon(
                    Icons.Default.Unarchive,
                    contentDescription = "Unarchive alarm",
                    tint = ElectricCyan
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Archived alarm options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Unarchive") },
                        onClick = {
                            showMenu = false
                            onUnarchive()
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Unarchive, contentDescription = null)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            showMenu = false
                            onDelete()
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Delete, contentDescription = null)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchivedSelectionBottomBar(
    onUnarchive: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(color = CardSurface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onUnarchive) {
                Icon(Icons.Default.Unarchive, contentDescription = null, tint = ElectricCyan)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Unarchive")
            }
            TextButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = WarmAmber)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Delete")
            }
        }
    }
}
