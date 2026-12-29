package com.kinou.gameassist.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinou.gameassist.R
import com.kinou.gameassist.data.community.*
import com.kinou.gameassist.data.model.GameProfile
import com.kinou.gameassist.data.repository.ProfileRepository
import com.kinou.gameassist.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    repository: ProfileRepository,
    localProfiles: List<GameProfile>,
    onProfileImported: (GameProfile) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apiClient = remember { CommunityApiClient(context) }

    var profiles by remember { mutableStateOf<List<CommunityProfileSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var selectedGameFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSort by remember { mutableStateOf("popular") } // popular, recent, downloads

    var showPublishDialog by remember { mutableStateOf(false) }

    // Gardes anti double-submit (vote / import / publication)
    var votingId by remember { mutableStateOf<String?>(null) }
    var importingId by remember { mutableStateOf<String?>(null) }
    var isPublishing by remember { mutableStateOf(false) }

    val filterAllLabel = stringResource(R.string.community_filter_all)
    val sortPopularLabel = stringResource(R.string.community_sort_popular)
    val sortRecentLabel = stringResource(R.string.community_sort_recent)
    val sortDownloadsLabel = stringResource(R.string.community_sort_downloads)

    val gameFilters = remember(filterAllLabel) {
        listOf(
            filterAllLabel to null,
            "CoD Mobile" to "com.activision.callofduty.shooter",
            "Warzone" to "warzone",
            "PUBG" to "pubg",
            "Genshin" to "genshin"
        )
    }

    val sortOptions = remember(sortPopularLabel, sortRecentLabel, sortDownloadsLabel) {
        listOf(
            sortPopularLabel to "popular",
            sortRecentLabel to "recent",
            sortDownloadsLabel to "downloads"
        )
    }

    var loadJob by remember { mutableStateOf<Job?>(null) }

    fun loadProfiles(forceRefresh: Boolean = false) {
        // Annule toute requête en cours pour éviter qu'une réponse obsolète n'écrase la nouvelle.
        loadJob?.cancel()
        loadJob = scope.launch {
            if (profiles.isEmpty() || forceRefresh) {
                isLoading = true
            }
            errorMessage = null
            val result = apiClient.fetchProfiles(
                game = selectedGameFilter,
                search = searchQuery.ifBlank { null },
                sort = selectedSort,
                forceRefresh = forceRefresh
            )
            result.onSuccess { response ->
                profiles = response.profiles
                isLoading = false
            }.onFailure { ex ->
                errorMessage = ex.localizedMessage ?: context.getString(R.string.community_offline)
                isLoading = false
            }
        }
    }

    // Debounce search by 400ms and reload immediately on filter / sort change
    LaunchedEffect(searchQuery, selectedGameFilter, selectedSort) {
        if (searchQuery.isNotBlank()) {
            delay(400)
        }
        loadProfiles(forceRefresh = false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = LabelAccent)
                        Text(stringResource(R.string.community_title), fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = { loadProfiles(forceRefresh = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.community_refresh), tint = LabelText)
                    }
                    Button(
                        onClick = { showPublishDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = LabelAccent),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.padding(end = 8.dp).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = LabelVoid, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.community_share), color = LabelVoid, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LabelVoid,
                    titleContentColor = LabelText
                )
            )
        },
        containerColor = LabelVoid
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Search Bar with Debounce
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                },
                placeholder = { Text(stringResource(R.string.community_search_placeholder), color = LabelSecondaryText, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LabelSecondaryText) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.community_clear_cd), tint = LabelSecondaryText)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LabelAccent,
                    unfocusedBorderColor = LabelBorder,
                    focusedContainerColor = LabelGraphite,
                    unfocusedContainerColor = LabelGraphite
                ),
                singleLine = true
            )

            // 2. Game Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(gameFilters) { (label, pkg) ->
                    val isSelected = selectedGameFilter == pkg
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedGameFilter = pkg },
                        label = { Text(label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LabelAccent,
                            selectedLabelColor = LabelVoid,
                            containerColor = LabelGraphite,
                            labelColor = LabelSecondaryText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) LabelAccent else LabelBorder
                        )
                    )
                }
            }

            // 3. Sort Options Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LabelGraphite, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                sortOptions.forEach { (label, sortKey) ->
                    val isSelected = selectedSort == sortKey
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) LabelAccent else Color.Transparent)
                            .clickable { selectedSort = sortKey }
                            .heightIn(min = 48.dp)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) LabelVoid else LabelSecondaryText
                        )
                    }
                }
            }

            // 4. Profiles List
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(color = LabelAccent, strokeWidth = 3.dp)
                        Text(stringResource(R.string.community_title), color = LabelSecondaryText, fontSize = 13.sp)
                    }
                }
            } else if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = LabelTitanium),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LabelBorder),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, tint = LabelDanger, modifier = Modifier.size(40.dp))
                        Text(errorMessage ?: "", color = LabelSecondaryText, fontSize = 13.sp)
                        Button(
                            onClick = { loadProfiles(forceRefresh = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = LabelAccent),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(stringResource(R.string.community_retry), color = LabelVoid, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (profiles.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Inbox, contentDescription = null, tint = LabelSecondaryText, modifier = Modifier.size(48.dp))
                        Text(stringResource(R.string.community_empty_title), color = LabelSecondaryText, fontSize = 14.sp)
                        Text(stringResource(R.string.community_empty_desc), color = LabelAccent, fontSize = 12.sp)
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    itemsIndexed(
                        items = profiles,
                        key = { index, item -> item.id?.takeIf { it.isNotBlank() } ?: "profile_idx_$index" }
                    ) { _, item ->
                        CommunityProfileCard(
                            profile = item,
                            onVote = { voteVal ->
                                item.id?.let { profileId ->
                                    if (votingId == null) {
                                        votingId = profileId
                                        scope.launch {
                                            try {
                                                val res = apiClient.vote(profileId, voteVal)
                                                res.onSuccess { voteRes ->
                                                    profiles = profiles.map {
                                                        if (it.id == profileId) {
                                                            it.copy(
                                                                likesCount = voteRes.likes,
                                                                dislikesCount = voteRes.dislikes,
                                                                userVote = voteRes.currentVote
                                                            )
                                                        } else it
                                                    }
                                                }.onFailure { ex ->
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.community_vote_error, ex.localizedMessage ?: ""),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            } finally {
                                                votingId = null
                                            }
                                        }
                                    }
                                }
                            },
                            onImport = {
                                item.id?.let { profileId ->
                                    if (importingId == null) {
                                        importingId = profileId
                                        scope.launch {
                                            try {
                                                val detailRes = apiClient.getProfileDetail(profileId)
                                                detailRes.onSuccess { detail ->
                                                    val profileJson = detail.profileJson
                                                    if (profileJson.isNullOrBlank()) {
                                                        Toast.makeText(context, context.getString(R.string.community_import_error), Toast.LENGTH_SHORT).show()
                                                        return@onSuccess
                                                    }
                                                    apiClient.trackDownload(profileId)
                                                    profiles = profiles.map {
                                                        if (it.id == profileId) it.copy(downloadsCount = it.downloadsCount + 1) else it
                                                    }

                                                    val imported = repository.importProfileFromJsonAsync(profileJson)
                                                    if (imported != null) {
                                                        onProfileImported(imported)
                                                        Toast.makeText(context, context.getString(R.string.community_import_success, imported.name), Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        Toast.makeText(context, context.getString(R.string.community_import_error), Toast.LENGTH_SHORT).show()
                                                    }
                                                }.onFailure { ex ->
                                                    Toast.makeText(context, context.getString(R.string.community_download_error, ex.message ?: ""), Toast.LENGTH_SHORT).show()
                                                }
                                            } finally {
                                                importingId = null
                                            }
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // 5. Publish Dialog
        if (showPublishDialog) {
            PublishProfileDialog(
                localProfiles = localProfiles,
                onDismiss = { showPublishDialog = false },
                onPublish = { req ->
                    if (!isPublishing) {
                        isPublishing = true
                        scope.launch {
                            try {
                                val res = apiClient.publishProfile(req)
                                res.onSuccess {
                                    Toast.makeText(context, context.getString(R.string.community_publish_success), Toast.LENGTH_LONG).show()
                                    showPublishDialog = false
                                    loadProfiles(forceRefresh = true)
                                }.onFailure { ex ->
                                    Toast.makeText(context, context.getString(R.string.community_publish_error, ex.message ?: ""), Toast.LENGTH_LONG).show()
                                }
                            } finally {
                                isPublishing = false
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun CommunityProfileCard(
    profile: CommunityProfileSummary,
    onVote: (Int) -> Unit,
    onImport: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val dateStr = if (profile.createdAt > 0) dateFormat.format(Date(profile.createdAt)) else ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LabelGraphite),
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LabelBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.title ?: "", fontWeight = FontWeight.Bold, color = LabelText, fontSize = 17.sp, maxLines = 2)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Surface(
                            color = LabelAccent.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                profile.gameName ?: "",
                                color = LabelAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = LabelTechnical.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                profile.controllerType,
                                color = LabelTechnical,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Import Button
                Button(
                    onClick = onImport,
                    colors = ButtonDefaults.buttonColors(containerColor = LabelAccent),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = LabelVoid, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.btn_import), color = LabelVoid, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }

            if (!profile.description.isNullOrBlank()) {
                Text(profile.description, color = LabelSecondaryText, fontSize = 12.sp, maxLines = 2)
            }

            HorizontalDivider(color = LabelBorder.copy(alpha = 0.5f), thickness = 1.dp)

            // Footer: Author, Downloads, Likes & Dislikes
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.community_author_prefix, profile.authorName ?: ""), color = LabelSecondaryText, fontSize = 11.sp)
                    if (dateStr.isNotEmpty()) {
                        Text("• $dateStr", color = LabelSecondaryText.copy(alpha = 0.6f), fontSize = 11.sp)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Downloads
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, tint = LabelSecondaryText, modifier = Modifier.size(14.dp))
                        Text("${profile.downloadsCount}", color = LabelSecondaryText, fontSize = 11.sp)
                    }

                    // Like Button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onVote(if (profile.userVote == 1) 0 else 1) }
                            .heightIn(min = 48.dp)
                            .background(if (profile.userVote == 1) LabelTechnical.copy(alpha = 0.2f) else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            Icons.Default.ThumbUp,
                            contentDescription = stringResource(R.string.community_like_cd),
                            tint = if (profile.userVote == 1) LabelTechnical else LabelSecondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            "${profile.likesCount}",
                            color = if (profile.userVote == 1) LabelTechnical else LabelSecondaryText,
                            fontSize = 11.sp,
                            fontWeight = if (profile.userVote == 1) FontWeight.Bold else FontWeight.Normal
                        )
                    }

                    // Dislike Button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onVote(if (profile.userVote == -1) 0 else -1) }
                            .heightIn(min = 48.dp)
                            .background(if (profile.userVote == -1) LabelDanger.copy(alpha = 0.2f) else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            Icons.Default.ThumbDown,
                            contentDescription = stringResource(R.string.community_dislike_cd),
                            tint = if (profile.userVote == -1) LabelDanger else LabelSecondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            "${profile.dislikesCount}",
                            color = if (profile.userVote == -1) LabelDanger else LabelSecondaryText,
                            fontSize = 11.sp,
                            fontWeight = if (profile.userVote == -1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PublishProfileDialog(
    localProfiles: List<GameProfile>,
    onDismiss: () -> Unit,
    onPublish: (PublishProfileRequest) -> Unit
) {
    val context = LocalContext.current
    val defaultGamepadType = stringResource(R.string.community_gamepad_placeholder)
    val jsonSerializer = remember { Json { prettyPrint = true; encodeDefaults = true } }
    var selectedProfile by remember { mutableStateOf(localProfiles.firstOrNull()) }
    var title by remember(selectedProfile) { mutableStateOf(selectedProfile?.name ?: "") }
    var description by remember { mutableStateOf("") }
    var authorName by remember { mutableStateOf("") }
    var controllerType by remember { mutableStateOf(defaultGamepadType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.community_publish_title), fontWeight = FontWeight.Bold, color = LabelText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.community_publish_select), color = LabelSecondaryText, fontSize = 12.sp)

                // Select profile dropdown / list
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(localProfiles) { prof ->
                        val active = prof.id == selectedProfile?.id
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedProfile = prof
                                title = prof.name
                            },
                            label = { Text(prof.name, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LabelAccent,
                                selectedLabelColor = LabelVoid,
                                containerColor = LabelGraphite,
                                labelColor = LabelSecondaryText
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.community_publish_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = authorName,
                    onValueChange = { authorName = it },
                    label = { Text(stringResource(R.string.community_publish_author)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.community_publish_desc)) },
                    modifier = Modifier.fillMaxWidth().height(80.dp)
                )

                OutlinedTextField(
                    value = controllerType,
                    onValueChange = { controllerType = it },
                    label = { Text(stringResource(R.string.community_publish_gamepad)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val prof = selectedProfile
                    if (prof != null && title.isNotBlank() && authorName.isNotBlank()) {
                        val json = jsonSerializer.encodeToString(prof)
                        onPublish(
                            PublishProfileRequest(
                                title = title.trim(),
                                description = description.trim(),
                                gameName = when (prof.packageName) {
                                    "com.activision.callofduty.shooter" -> "CoD Mobile"
                                    else -> prof.packageName.substringAfterLast('.', prof.packageName)
                                },
                                packageName = prof.packageName,
                                authorName = authorName.trim(),
                                controllerType = controllerType.trim(),
                                profileJson = json
                            )
                        )
                    }
                },
                enabled = selectedProfile != null && title.isNotBlank() && authorName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = LabelAccent)
            ) {
                Text(stringResource(R.string.community_publish_btn), color = LabelVoid, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = LabelSecondaryText)
            }
        },
        containerColor = LabelTitanium
    )
}
