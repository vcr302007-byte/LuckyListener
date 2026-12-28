package com.lucklistener.app

import android.Manifest
import android.content.ContentUris
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.lifecycle.lifecycleScope
import com.lucklistener.app.data.LibraryDatabase
import com.lucklistener.app.data.LibraryTrackEntity
import com.lucklistener.app.data.ListeningHistoryEntity
import com.lucklistener.app.data.PlaylistEntity
import com.lucklistener.app.data.PlaylistTrackEntity
import kotlinx.coroutines.launch
import com.google.common.util.concurrent.ListenableFuture

private data class LocalTrack(val id: Long, val title: String, val artist: String, val uri: Uri, val artworkUri: Uri?)

class MainActivity : ComponentActivity() {
    private var player: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var tracks by mutableStateOf<List<LocalTrack>>(emptyList())
    private var selectedTrack by mutableStateOf<LocalTrack?>(null)
    private var isPlaying by mutableStateOf(false)
    private var permissionGranted by mutableStateOf(false)
    private var searchQuery by mutableStateOf("")
    private var favourites by mutableStateOf<Set<Long>>(emptySet())
    private var playlists by mutableStateOf<List<PlaylistEntity>>(emptyList())
    private var selectedPlaylistId by mutableStateOf<Long?>(null)
    private var selectedPlaylistTracks by mutableStateOf<List<PlaylistTrackEntity>>(emptyList())
    private var recentHistory by mutableStateOf<List<ListeningHistoryEntity>>(emptyList())
    private val database by lazy { LibraryDatabase.getInstance(this) }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
        if (granted) loadTracks()
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        connectPlaybackService()
        favourites = getSharedPreferences("lucky_listener", MODE_PRIVATE)
            .getStringSet("favourites", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        lifecycleScope.launch {
            val databaseFavourites = database.libraryDao().getTracks()
                .filter { it.isFavourite }
                .map { it.mediaId }
                .toSet()
            favourites = favourites + databaseFavourites
            playlists = database.libraryDao().getPlaylists()
            recentHistory = database.libraryDao().getRecentHistory(100)
        }
        permissionGranted = hasAudioPermission()
        if (permissionGranted) loadTracks()
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101114)) {
                    LuckyListenerScreen(
                        tracks = tracks,
                        selectedTrack = selectedTrack,
                        isPlaying = isPlaying,
                        permissionGranted = permissionGranted,
                        searchQuery = searchQuery,
                        favourites = favourites,
                        playlists = playlists,
                        recentHistory = recentHistory,
                        selectedPlaylistId = selectedPlaylistId,
                        selectedPlaylistTracks = selectedPlaylistTracks,
                        playbackController = player,
                        onSearchChanged = { searchQuery = it },
                        onToggleFavourite = { toggleFavourite(it) },
                        onRequestPermission = { requestAudioPermission() },
                        onTrackSelected = { playTrack(it) },
                        onTogglePlayback = { togglePlayback() },
                        onNext = { skipNext() },
                        onPrevious = { skipPrevious() },
                        onSeek = { player?.seekTo(it) },
                        onCreatePlaylist = { createPlaylist(it) },
                        onAddCurrentToPlaylist = { addCurrentToPlaylist(it) },
                        onSelectPlaylist = { selectPlaylist(it) },
                        onPlayPlaylist = { playPlaylist(it) },
                        onRenamePlaylist = { playlistId, name -> renamePlaylist(playlistId, name) },
                        onDeletePlaylist = { deletePlaylist(it) },
                        onClearHistory = { clearListeningHistory() },
                        onRemovePlaylistTrack = { playlistId, mediaId -> removePlaylistTrack(playlistId, mediaId) }
                    )
                }
            }
        }
    }

    private fun connectPlaybackService() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener({
                runCatching { future.get() }.onSuccess { controller ->
                    if (isFinishing || isDestroyed) {
                        controller.release()
                    } else {
                        player = controller
                        controller.addListener(object : androidx.media3.common.Player.Listener {
                            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
                            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                                val uri = mediaItem?.localConfiguration?.uri?.toString()
                                val track = tracks.firstOrNull { it.uri.toString() == uri }
                                selectedTrack = track
                                if (track != null && reason != androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                                    lifecycleScope.launch {
                                        database.libraryDao().addHistory(
                                            ListeningHistoryEntity(mediaId = track.id, title = track.title, artist = track.artist)
                                        )
                                        recentHistory = database.libraryDao().getRecentHistory(100)
                                    }
                                }
                            }
                        })
                        selectedTrack?.let { playTrack(it) }
                    }
                }
            }, ContextCompat.getMainExecutor(this))
        }
    }

    private fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        permissionLauncher.launch(permission)
    }

    private fun loadTracks() {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM_ID)
        val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"
        val result = mutableListOf<LocalTrack>()
        contentResolver.query(collection, projection, selection, null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                result += LocalTrack(
                    id,
                    cursor.getString(titleColumn) ?: "Unknown title",
                    cursor.getString(artistColumn)?.takeUnless { it == "<unknown>" } ?: "Unknown artist",
                    ContentUris.withAppendedId(collection, id),
                    cursor.getLong(albumColumn).takeIf { it > 0L }?.let {
                        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), it)
                    }
                )
            }
        }
        tracks = result
        lifecycleScope.launch {
            val favouriteIds = favourites
            database.libraryDao().upsertTracks(result.map { track ->
                LibraryTrackEntity(track.id, track.title, track.artist, track.uri.toString(), isFavourite = track.id in favouriteIds)
            })
        }
    }

    private fun mediaItem(track: LocalTrack): MediaItem = MediaItem.Builder()
        .setUri(track.uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setArtworkUri(track.artworkUri)
                .build()
        )
        .build()

    private fun playTrack(track: LocalTrack) {
        selectedTrack = track
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val controller = player ?: return
        val index = tracks.indexOfFirst { it.id == track.id }
        if (index >= 0) {
            controller.setMediaItems(tracks.map(::mediaItem), index, 0L)
            controller.prepare()
            controller.play()
        }
    }

    private fun toggleFavourite(track: LocalTrack) {
        favourites = if (track.id in favourites) favourites - track.id else favourites + track.id
        getSharedPreferences("lucky_listener", MODE_PRIVATE).edit()
            .putStringSet("favourites", favourites.map { it.toString() }.toSet()).apply()
        lifecycleScope.launch { database.libraryDao().setFavourite(track.id, track.id in favourites) }
    }

    private fun createPlaylist(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        lifecycleScope.launch {
            database.libraryDao().createPlaylist(PlaylistEntity(name = cleanName))
            playlists = database.libraryDao().getPlaylists()
        }
    }

    private fun addCurrentToPlaylist(playlistId: Long) {
        val track = selectedTrack ?: return
        lifecycleScope.launch {
            val position = database.libraryDao().getNextPlaylistPosition(playlistId)
            database.libraryDao().addTrackToPlaylist(PlaylistTrackEntity(playlistId, track.id, position))
            if (selectedPlaylistId == playlistId) selectedPlaylistTracks = database.libraryDao().getPlaylistTracks(playlistId)
        }
    }

    private fun selectPlaylist(playlistId: Long) {
        lifecycleScope.launch {
            selectedPlaylistId = if (selectedPlaylistId == playlistId) null else playlistId
            selectedPlaylistTracks = selectedPlaylistId?.let { database.libraryDao().getPlaylistTracks(it) }.orEmpty()
        }
    }

    private fun playPlaylist(playlistId: Long) {
        lifecycleScope.launch {
            val queue = database.libraryDao().getPlaylistTracks(playlistId)
                .sortedBy { it.position }
                .mapNotNull { item -> tracks.firstOrNull { it.id == item.mediaId } }
            if (queue.isEmpty()) return@launch
            val controller = player ?: return@launch
            controller.setMediaItems(queue.map(::mediaItem), 0, 0L)
            controller.prepare()
            controller.play()
        }
    }

    private fun renamePlaylist(playlistId: Long, name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        lifecycleScope.launch {
            database.libraryDao().renamePlaylist(playlistId, cleanName)
            playlists = database.libraryDao().getPlaylists()
        }
    }

    private fun deletePlaylist(playlistId: Long) {
        lifecycleScope.launch {
            database.libraryDao().deletePlaylistTracks(playlistId)
            database.libraryDao().deletePlaylist(playlistId)
            if (selectedPlaylistId == playlistId) {
                selectedPlaylistId = null
                selectedPlaylistTracks = emptyList()
            }
            playlists = database.libraryDao().getPlaylists()
        }
    }

    private fun clearListeningHistory() {
        lifecycleScope.launch {
            database.libraryDao().clearHistory()
            recentHistory = emptyList()
        }
    }

    private fun removePlaylistTrack(playlistId: Long, mediaId: Long) {
        lifecycleScope.launch {
            database.libraryDao().removeTrackFromPlaylist(playlistId, mediaId)
            if (selectedPlaylistId == playlistId) selectedPlaylistTracks = database.libraryDao().getPlaylistTracks(playlistId)
        }
    }

    private fun togglePlayback() {
        player?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    private fun skipNext() {
        player?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }
    }

    private fun skipPrevious() {
        player?.let {
            if (it.currentPosition > 3000L) it.seekTo(0)
            else if (it.hasPreviousMediaItem()) it.seekToPreviousMediaItem()
        }
    }

    override fun onDestroy() {
        player = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun LuckyListenerScreen(
    tracks: List<LocalTrack>,
    selectedTrack: LocalTrack?,
    isPlaying: Boolean,
    permissionGranted: Boolean,
    searchQuery: String,
    favourites: Set<Long>,
    playlists: List<PlaylistEntity>,
    recentHistory: List<ListeningHistoryEntity>,
    selectedPlaylistId: Long?,
    selectedPlaylistTracks: List<PlaylistTrackEntity>,
    onSelectPlaylist: (Long) -> Unit,
    onPlayPlaylist: (Long) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onRemovePlaylistTrack: (Long, Long) -> Unit,
    playbackController: MediaController?,
    onSeek: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onAddCurrentToPlaylist: (Long) -> Unit,
    onSearchChanged: (String) -> Unit,
    onToggleFavourite: (LocalTrack) -> Unit,
    onRequestPermission: () -> Unit,
    onTrackSelected: (LocalTrack) -> Unit,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    var playlistName by remember { mutableStateOf("") }
    var renameValue by remember { mutableStateOf("") }
    var playbackPosition by remember { mutableLongStateOf(0L) }
    var playbackDuration by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playbackController, selectedTrack) {
        while (true) {
            playbackPosition = playbackController?.currentPosition?.coerceAtLeast(0L) ?: 0L
            playbackDuration = playbackController?.duration?.takeIf { it > 0L } ?: 0L
            delay(500)
        }
    }
    val filteredTracks = tracks.filter {
        it.title.contains(searchQuery, ignoreCase = true) ||
            it.artist.contains(searchQuery, ignoreCase = true)
    }
    val recommendations = remember(tracks, recentHistory, favourites) {
        createRecommendations(tracks, recentHistory, favourites)
    }

    Column(
        Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1112), Color(0xFF1B2825), Color(0xFF101114))
                )
            )
            .padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Text("LuckyListener", color = Color(0xFFF5F2EA), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Your next favourite song is waiting.", color = Color(0xFFB8B5AD), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 24.dp))
        Text("YOUR LIBRARY", color = Color(0xFFB8C6A2), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("New playlist") })
            Button(onClick = { onCreatePlaylist(playlistName); playlistName = "" }, enabled = playlistName.isNotBlank(), modifier = Modifier.padding(start = 8.dp)) { Text("Create") }
        }
        playlists.forEach { playlist ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onSelectPlaylist(playlist.playlistId) }, modifier = Modifier.weight(1f)) {
                    Text(if (selectedPlaylistId == playlist.playlistId) "▾ ${playlist.name}" else "▸ ${playlist.name}", color = Color.White)
                }
                Button(onClick = { onPlayPlaylist(playlist.playlistId) }) { Text("Play") }
                Button(onClick = { onAddCurrentToPlaylist(playlist.playlistId) }, enabled = selectedTrack != null) { Text("Add") }
                TextButton(onClick = { onDeletePlaylist(playlist.playlistId) }) { Text("Delete") }
            }
            if (selectedPlaylistId == playlist.playlistId) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = renameValue, onValueChange = { renameValue = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Rename playlist") })
                    TextButton(onClick = { onRenamePlaylist(playlist.playlistId, renameValue); renameValue = "" }, enabled = renameValue.isNotBlank()) { Text("Save") }
                }
                val playlistItems = selectedPlaylistTracks.mapNotNull { item -> tracks.firstOrNull { it.id == item.mediaId } }
                if (playlistItems.isEmpty()) {
                    Text("This playlist is empty.", color = Color(0xFFAAA9A4), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
                } else {
                    playlistItems.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, color = Color(0xFFDDDDD8), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { onRemovePlaylistTrack(playlist.playlistId, item.id) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
        when {
            !permissionGranted -> {
                Spacer(Modifier.padding(top = 20.dp))
                Text("Allow access to audio files to see music stored on this device.", color = Color.White)
                Button(onClick = onRequestPermission, modifier = Modifier.padding(top = 12.dp)) { Text("Choose music access") }
            }
            else -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChanged,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    singleLine = true,
                    label = { Text("Search songs or artists") }
                )
                if (filteredTracks.isEmpty()) {
                    Text(if (tracks.isEmpty()) "No local songs found yet." else "No matching songs.", color = Color(0xFFB8B5AD), modifier = Modifier.padding(top = 20.dp))
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredTracks, key = { it.id }) { track ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(Color(0xFF27302D).copy(alpha = 0.62f), RoundedCornerShape(14.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                                    .clickable { onTrackSelected(track) }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFB8C6A2))
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = Color(0xFFAAA9A4), style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onToggleFavourite(track) }) {
                                    Icon(
                                        if (track.id in favourites) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = if (track.id in favourites) "Remove favourite" else "Add favourite",
                                        tint = Color(0xFFB8C6A2)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (recentHistory.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("RECENTLY PLAYED", color = Color(0xFFB8C6A2), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onClearHistory) { Text("Clear history") }
            }
            recentHistory.take(4).forEach { entry ->
                Text("${entry.title} · ${entry.artist}", color = Color(0xFFB8B5AD), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (recommendations.isNotEmpty()) {
            Text("MADE FOR YOU", color = Color(0xFFB8C6A2), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
            recommendations.take(5).forEach { track ->
                Row(
                    Modifier.fillMaxWidth().clickable { onTrackSelected(track) }.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFB8C6A2))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Color(0xFFAAA9A4), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        selectedTrack?.let { track ->
            Card(
                Modifier.fillMaxWidth().padding(top = 14.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF293630).copy(alpha = 0.82f))
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("NOW PLAYING", color = Color(0xFFB8C6A2), style = MaterialTheme.typography.labelSmall)
                    Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(track.artist, color = Color(0xFFB8B5AD), style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = if (playbackDuration > 0L) playbackPosition.coerceAtMost(playbackDuration).toFloat() else 0f,
                        onValueChange = { onSeek(it.toLong()) },
                        valueRange = 0f..playbackDuration.coerceAtLeast(1L).toFloat(),
                        enabled = playbackDuration > 0L
                    )
                    Text("${formatTime(playbackPosition)} / ${formatTime(playbackDuration)}", color = Color(0xFFB8B5AD), style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White) }
                        IconButton(onClick = onTogglePlayback) {
                            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play", tint = Color(0xFFB8C6A2))
                        }
                        IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White) }
                    }
                }
            }
        }
    }
}

private fun createRecommendations(
    tracks: List<LocalTrack>,
    history: List<ListeningHistoryEntity>,
    favourites: Set<Long>
): List<LocalTrack> {
    if (tracks.isEmpty()) return emptyList()
    val playCounts = history.groupingBy { it.mediaId }.eachCount()
    val artistAffinity = mutableMapOf<String, Double>()
    history.forEachIndexed { index, entry ->
        val recencyWeight = 1.0 - (index.toDouble() / history.size.coerceAtLeast(1))
        artistAffinity[entry.artist] = (artistAffinity[entry.artist] ?: 0.0) + recencyWeight
    }
    val ranked = tracks
        .filter { (playCounts[it.id] ?: 0) < 3 }
        .map { track ->
            val familiarityPenalty = (playCounts[track.id] ?: 0) * 2.5
            val favouriteBoost = if (track.id in favourites) 1.5 else 0.0
            val artistScore = (artistAffinity[track.artist] ?: 0.0) * 2.0
            track to (artistScore + favouriteBoost - familiarityPenalty)
        }
        .sortedByDescending { it.second }
        .map { it.first }
    val diverse = mutableListOf<LocalTrack>()
    val remaining = ranked.toMutableList()
    while (remaining.isNotEmpty() && diverse.size < 12) {
        val nextIndex = remaining.indexOfFirst { candidate ->
            diverse.lastOrNull()?.artist != candidate.artist
        }.takeIf { it >= 0 } ?: 0
        diverse += remaining.removeAt(nextIndex)
    }
    return diverse
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
