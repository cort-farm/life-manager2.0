package com.example.ui.files

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.AppContainer
import com.example.data.local.TrashItemEntity
import com.example.util.FileTrash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------------------
// Phone files page (الملفات).
//
// Everything here works directly on the phone's own shared storage.
// Nothing is uploaded, synced or stored in Firebase or anywhere else.
// Full access (browse all folders, create, rename, move, delete) needs the
// system "All files access" grant on Android 11+; the screen asks for it.
//
// The four base folders (Pictures, Music, Documents, Movies) are real
// folders on the phone: they are created on disk when the page opens and they
// cannot be renamed, moved or deleted from here. Tapping one opens a category
// view, with the folder's own subfolders listed first.
//
// Photos, Videos and Audio come from MediaStore - the same index the phone's
// gallery uses - so everything visible in the gallery appears here and no
// app-private files do. The Files (documents) category scans only the user's
// own well-known folders (Documents, Download) and only real document types,
// so app/system files (xml, json, db, caches, hidden files) never appear and
// cannot be harmed from here.
// ---------------------------------------------------------------------------

private data class FileItem(
    val file: File,
    val isDir: Boolean,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long
)

private data class BaseFolder(val nameAr: String, val nameEn: String, val dirName: String)

private val baseFolders = listOf(
    BaseFolder("الصور", "Photos", Environment.DIRECTORY_PICTURES),
    BaseFolder("الأصوات", "Audio", Environment.DIRECTORY_MUSIC),
    BaseFolder("الملفات", "Files", Environment.DIRECTORY_DOCUMENTS),
    BaseFolder("الفيديوهات", "Videos", Environment.DIRECTORY_MOVIES)
)

// Extensions Coil/Android can actually decode; others get a generic icon.
private val imageExts = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")
private val videoExts = setOf(
    "mp4", "mkv", "avi", "3gp", "3g2", "webm", "mov", "m4v", "wmv", "flv", "mpg", "mpeg", "vob"
)
private val audioExts = setOf(
    "mp3", "wav", "m4a", "aac", "ogg", "oga", "flac", "amr", "opus", "wma", "mid", "midi", "aif", "aiff", "mka"
)
// Documents the user owns. Deliberately excludes app/system file types
// (xml, json, db, log, ini...) so config and app-data files stay hidden.
private val documentExts = setOf(
    "pdf", "doc", "docx", "dot", "dotx", "odt", "rtf", "txt", "md", "xls", "xlsx", "xlsm", "csv", "ods",
    "ppt", "pptx", "pps", "ppsx", "odp", "epub", "mobi", "djvu", "pages", "numbers", "key",
    "apk", "xapk", "apks", "aab", "zip", "rar", "7z", "tar", "gz", "html", "htm",
    "vcf", "ics", "tex"
)

private fun isUserDocument(name: String): Boolean = extOf(name) in documentExts

// Folders made inside the category's base folder (including empty ones) are
// listed first so a new folder shows up where it was created.
private fun baseSubdirs(cat: BaseFolder): List<FileItem> =
    (File(storageRoot(), cat.dirName).listFiles() ?: emptyArray())
        .filter { it.isDirectory && !it.name.startsWith(".") }
        .sortedBy { it.name.lowercase(Locale.getDefault()) }
        .map { FileItem(it, true, it.name, 0L, it.lastModified()) }

/** Category listing: media comes from MediaStore, documents from a whitelist. */
private fun scanCategory(context: android.content.Context, cat: BaseFolder): List<FileItem> =
    if (cat.nameEn == "Files") scanDocumentsCategory() else scanMediaCategory(context, cat)

/**
 * Photos / Videos / Audio from MediaStore, the same index the phone's
 * gallery reads: everything in the gallery shows here, and app-private
 * files never do.
 */
private fun scanMediaCategory(context: android.content.Context, cat: BaseFolder): List<FileItem> {
    val uri = when (cat.nameEn) {
        "Photos" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        "Videos" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    }
    val out = ArrayList<FileItem>()
    // RELATIVE_PATH replaced DATA on Android 10+; ask for it only where it exists.
    val projection = buildList {
        add(MediaStore.MediaColumns._ID)
        add(MediaStore.MediaColumns.DISPLAY_NAME)
        add(MediaStore.MediaColumns.SIZE)
        add(MediaStore.MediaColumns.DATE_MODIFIED)
        add(MediaStore.MediaColumns.DATA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(MediaStore.MediaColumns.RELATIVE_PATH)
    }.toTypedArray()
    try {
        context.contentResolver.query(
            uri, projection, null, null,
            MediaStore.MediaColumns.DATE_MODIFIED + " DESC"
        )?.use { c ->
            val idCol = c.getColumnIndex(MediaStore.MediaColumns._ID)
            val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val dateCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)
            val relPathCol = c.getColumnIndex("relative_path")
            while (c.moveToNext()) {
                val name = (if (nameCol >= 0) c.getString(nameCol) else null)
                    ?: (if (idCol >= 0) c.getString(idCol) else null)
                    ?: continue
                val file = resolveMediaFile(c, dataCol, relPathCol, name) ?: continue
                val size = if (sizeCol >= 0) c.getLong(sizeCol) else file.length()
                // DATE_MODIFIED is seconds; FileItem wants millis.
                val modified = if (dateCol >= 0) c.getLong(dateCol) * 1000 else file.lastModified()
                out.add(FileItem(file, false, name, size, modified))
            }
        }
    } catch (e: Exception) {
        // If MediaStore is unavailable, show the base folder's subfolders only.
    }
    return baseSubdirs(cat) + out
}

/**
 * Finds the real file behind a MediaStore row.
 *
 * MediaStore.DATA is deprecated from Android 10: it can be empty, or point at a path that no
 * longer exists, which used to make real files vanish from this list. When DATA does not lead
 * to a file we rebuild the path from RELATIVE_PATH (the documented replacement), and we also
 * check the usual shared folders as a last resort.
 */
private fun resolveMediaFile(
    c: android.database.Cursor,
    dataCol: Int,
    relPathCol: Int,
    name: String
): File? {
    val dataPath = if (dataCol >= 0) c.getString(dataCol) else null
    if (!dataPath.isNullOrBlank()) {
        val direct = File(dataPath)
        if (direct.isFile) return direct
    }
    val relPath = if (relPathCol >= 0) c.getString(relPathCol) else null
    val root = Environment.getExternalStorageDirectory()
    if (!relPath.isNullOrBlank()) {
        val rebuilt = File(root, relPath.trimEnd('/') + "/" + name)
        if (rebuilt.isFile) return rebuilt
    }
    for (dir in listOf(
        Environment.DIRECTORY_DCIM,
        Environment.DIRECTORY_PICTURES,
        Environment.DIRECTORY_MOVIES,
        Environment.DIRECTORY_MUSIC,
        Environment.DIRECTORY_DOWNLOADS
    )) {
        val candidate = File(File(root, dir), name)
        if (candidate.isFile) return candidate
    }
    // Keep the best-known path even when the file cannot be confirmed, so the row is not
    // silently dropped from the list; the screen reports it as missing when it is opened.
    if (!dataPath.isNullOrBlank()) return File(dataPath)
    if (!relPath.isNullOrBlank()) return File(root, relPath.trimEnd('/') + "/" + name)
    return null
}

/**
 * The Files (documents) category: only the user's own well-known folders,
 * only real document types. Hidden files, caches and anything under an
 * Android folder are skipped, so files an app or the system needs never
 * show up here.
 */
private val documentRootNames = listOf(
    Environment.DIRECTORY_DOCUMENTS,
    Environment.DIRECTORY_DOWNLOADS
)

private fun scanDocumentsCategory(): List<FileItem> {
    val root = storageRoot()
    val out = ArrayList<FileItem>()
    val seen = HashSet<String>()
    for (rootName in documentRootNames) {
        val start = File(root, rootName)
        if (!start.isDirectory) continue
        val stack = java.util.ArrayDeque<File>()
        stack.add(start)
        while (stack.isNotEmpty()) {
            val d = stack.removeLast()
            val kids = d.listFiles() ?: continue
            for (f in kids) {
                if (f.name.startsWith(".")) continue
                if (f.isDirectory) {
                    if (f.name.equals("cache", ignoreCase = true)) continue
                    if (f.name == "Android") continue
                    stack.add(f)
                } else if (isUserDocument(f.name) && seen.add(f.absolutePath)) {
                    out.add(FileItem(f, false, f.name, f.length(), f.lastModified()))
                }
            }
        }
    }
    val filesBase = baseFolders.first { it.nameEn == "Files" }
    return baseSubdirs(filesBase) + out.sortedByDescending { it.lastModified }
}

// Sort modes for the listings. SORT_AUTO keeps each view's natural order
// (categories: newest first; plain folders: name); the rest apply to every
// view except the storage root, whose base-folder rows are fixed.
private const val SORT_AUTO = "auto"
private const val SORT_NEWEST = "newest"
private const val SORT_OLDEST = "oldest"
private const val SORT_NAME = "name"
private const val SORT_EXT = "ext"

private fun sortFilesFor(items: List<FileItem>, mode: String): List<FileItem> {
    val byName = { f: FileItem -> f.name.lowercase(Locale.getDefault()) }
    val dirs = items.filter { it.isDir }.sortedBy(byName)
    val files = items.filter { !it.isDir }
    val sorted = when (mode) {
        SORT_OLDEST -> files.sortedWith(compareBy({ it.lastModified }, byName))
        SORT_NAME -> files.sortedBy(byName)
        SORT_EXT -> files.sortedWith(compareBy({ extOf(it.name) }, byName))
        else -> files.sortedWith(compareByDescending<FileItem> { it.lastModified }.thenBy(byName))
    }
    return dirs + sorted
}

private fun extOf(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.US)
private fun isImage(name: String) = extOf(name) in imageExts
private fun isVideo(name: String) = extOf(name) in videoExts
private fun isAudio(name: String) = extOf(name) in audioExts

private fun hasStorageAccess(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}

/** Result of listing a directory; [unreadable] marks a folder that exists but could not be read. */
private class Listing(val items: List<FileItem>, val unreadable: Boolean)

private fun storageRoot(): File = Environment.getExternalStorageDirectory()

private fun isBaseFolderDir(f: File): Boolean =
    f.parentFile?.absolutePath == storageRoot().absolutePath &&
        baseFolders.any { it.dirName == f.name }

private fun baseFolderOf(f: File): BaseFolder? =
    baseFolders.firstOrNull {
        it.dirName == f.name && f.parentFile?.absolutePath == storageRoot().absolutePath
    }

private fun listDirContents(context: android.content.Context, dir: File?, category: BaseFolder? = null, showOthers: Boolean = true): Listing {
    val storageRoot = storageRoot()
    if (dir == null && category != null) return Listing(scanCategory(context, category), unreadable = false)
    if (dir == null) {
        // Root view: the four base folders first (always visible), then any
        // other folders and files sitting at the storage root.
        // Create the base folders when missing so they are real, browsable
        // targets (some phones lack Documents/Music/Movies by default).
        val baseDirs = baseFolders.map { File(storageRoot, it.dirName) }
        baseDirs.forEach { if (!it.exists()) it.mkdirs() }
        val basePaths = baseDirs.map { it.absolutePath }.toSet()
        val baseItems = baseDirs.map { f ->
            FileItem(f, true, f.name, 0L, if (f.exists()) f.lastModified() else 0L)
        }
        val others = (storageRoot.listFiles() ?: emptyArray())
            .filter { it.absolutePath !in basePaths && !it.name.startsWith(".") }
            .map { f ->
                FileItem(f, f.isDirectory, f.name, if (f.isFile) f.length() else 0L, f.lastModified())
            }
        return Listing(if (showOthers) baseItems + sortItems(others) else baseItems, unreadable = false)
    }
    if (!dir.exists() || !dir.isDirectory) return Listing(emptyList(), unreadable = false)
    val kids = dir.listFiles() ?: return Listing(emptyList(), unreadable = true)
    val children = kids
        .filter { !it.name.startsWith(".") }
        .map { f ->
            FileItem(f, f.isDirectory, f.name, if (f.isFile) f.length() else 0L, f.lastModified())
        }
    return Listing(sortItems(children), unreadable = false)
}

private fun sortItems(items: List<FileItem>): List<FileItem> =
    items.sortedWith(compareBy({ !it.isDir }, { it.name.lowercase(Locale.getDefault()) }))

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

private fun formatDate(millis: Long, isArabic: Boolean): String {
    if (millis <= 0) return ""
    val locale = if (isArabic) Locale("ar") else Locale.US
    return SimpleDateFormat("yyyy/MM/dd", locale).format(Date(millis))
}

private fun displayName(item: FileItem, isArabic: Boolean): String {
    val match = baseFolderOf(item.file)
    return if (match != null) (if (isArabic) match.nameAr else match.nameEn) else item.name
}

@Composable
fun FilesScreen(
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var permissionTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        permissionTick++
        onPauseOrDispose { }
    }
    val granted = remember(permissionTick) { hasStorageAccess(context) }

    if (!granted) {
        StoragePermissionGate(
            isArabic = isArabic,
            modifier = modifier,
            onPermissionResult = { permissionTick++ }
        )
        return
    }

    // State survives rotation/process death where practical (saveable).
    var currentDirPath by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryName by rememberSaveable { mutableStateOf<String?>(null) }
    var showOthers by rememberSaveable { mutableStateOf(false) }
    var gridMode by rememberSaveable { mutableStateOf(false) }
    var sortMode by rememberSaveable { mutableStateOf(SORT_AUTO) }
    var selectedList by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showNewFolderDialog by rememberSaveable { mutableStateOf(false) }
    var renameTargetPath by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showTrash by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The trash is local only; if the container is not ready (previews, tests) it stays empty.
    val trashDao = remember { runCatching { AppContainer.database.trashDao() }.getOrNull() }
    val trashItems by remember(trashDao) {
        trashDao?.observeAll() ?: flowOf(emptyList<TrashItemEntity>())
    }.collectAsState(initial = emptyList())
    var showMoveDialog by rememberSaveable { mutableStateOf(false) }

    val currentDir: File? = currentDirPath?.let { File(it) }
    val category: BaseFolder? = baseFolders.firstOrNull { it.dirName == categoryName }
    val selected: Set<String> = selectedList.toSet()

    fun setSelected(s: Set<String>) { selectedList = ArrayList(s) }
    fun toggleSelect(path: String) {
        setSelected(if (path in selected) selected - path else selected + path)
    }

    val listing by produceState<Listing?>(initialValue = null, currentDirPath, categoryName, showOthers, refreshTick) {
        value = null
        value = withContext(Dispatchers.IO) { listDirContents(context, currentDir, category, showOthers) }
    }

    fun refresh() { refreshTick++ }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun navigateUp() {
        val root = storageRoot()
        if (currentDir == null) {
            // In a category view: up goes back to the storage root.
            categoryName = null
            return
        }
        val parent = currentDir?.parentFile
        val baseDir = category?.let { File(root, it.dirName) }
        currentDirPath = when {
            parent == null || parent.absolutePath == root.absolutePath -> null
            // A folder opened from a category goes back to that category view.
            baseDir != null && parent.absolutePath == baseDir.absolutePath -> null
            else -> parent.absolutePath
        }
    }

    // Phone back button: clear selection first, then go up a folder; at the
    // root it falls through to the app's normal back behavior.
    BackHandler(enabled = selected.isNotEmpty()) { setSelected(emptySet()) }
    BackHandler(enabled = selected.isEmpty() && (currentDir != null || category != null)) { navigateUp() }

    fun openFile(item: FileItem) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                item.file
            )
            val mime = MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extOf(item.name)) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(if (isArabic) "لا يوجد تطبيق لفتح هذا الملف" else "No app can open this file")
        } catch (e: Exception) {
            toast(if (isArabic) "تعذر فتح الملف" else "Could not open file")
        }
    }

    val selectionMode = selected.isNotEmpty()

    // The four base folders at the root are protected: they cannot enter
    // selection, so they can never be renamed, moved or deleted here.
    fun isProtectedRow(item: FileItem): Boolean =
        currentDir == null && category == null && item.isDir && baseFolders.any { it.dirName == item.name }

    val rowClick: (FileItem) -> Unit = { item ->
        when {
            selectionMode -> if (!isProtectedRow(item)) toggleSelect(item.file.absolutePath)
            item.isDir -> {
                val baseMatch = if (currentDir == null && category == null)
                    baseFolders.firstOrNull { it.dirName == item.name } else null
                if (baseMatch != null) categoryName = baseMatch.dirName
                else currentDirPath = item.file.absolutePath
            }
            else -> openFile(item)
        }
    }
    val rowLongClick: (FileItem) -> Unit = { item ->
        if (!isProtectedRow(item)) toggleSelect(item.file.absolutePath)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        if (selectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { setSelected(emptySet()) }) {
                    Icon(Icons.Filled.Close, contentDescription = if (isArabic) "إلغاء" else "Cancel")
                }
                Text(
                    text = if (isArabic) "${selected.size} محدد" else "${selected.size} selected",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                if (selected.size == 1) {
                    val item = listing?.items?.firstOrNull { it.file.absolutePath == selected.first() }
                    IconButton(onClick = { if (item != null) renameTargetPath = item.file.absolutePath }) {
                        Icon(
                            Icons.Filled.DriveFileRenameOutline,
                            contentDescription = if (isArabic) "إعادة تسمية" else "Rename"
                        )
                    }
                }
                IconButton(onClick = { showMoveDialog = true }) {
                    Icon(
                        Icons.Filled.DriveFileMove,
                        contentDescription = if (isArabic) "نقل" else "Move"
                    )
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = if (isArabic) "حذف" else "Delete",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentDir != null || category != null) {
                    IconButton(onClick = { navigateUp() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isArabic) "رجوع" else "Up"
                        )
                    }
                }
                Text(
                    text = when {
                        currentDir == null && category != null ->
                            category!!.let { if (isArabic) it.nameAr else it.nameEn }
                        currentDir == null -> if (isArabic) "مساحة الهاتف" else "Phone storage"
                        baseFolderOf(currentDir) != null ->
                            baseFolderOf(currentDir)!!.let { if (isArabic) it.nameAr else it.nameEn }
                        else -> currentDir.name
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                IconButton(onClick = { showNewFolderDialog = true }) {
                    Icon(
                        Icons.Filled.CreateNewFolder,
                        contentDescription = if (isArabic) "مجلد جديد" else "New folder",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                var showSortMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            Icons.AutoMirrored.Filled.Sort,
                            contentDescription = if (isArabic) "ترتيب" else "Sort"
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        listOf(
                            SORT_AUTO to (if (isArabic) "الافتراضي" else "Default"),
                            SORT_NEWEST to (if (isArabic) "الأحدث" else "Newest"),
                            SORT_OLDEST to (if (isArabic) "الأقدم" else "Oldest"),
                            SORT_NAME to (if (isArabic) "الاسم" else "Name"),
                            SORT_EXT to (if (isArabic) "الامتداد" else "Extension")
                        ).forEach { (mode, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    sortMode = mode
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = { gridMode = !gridMode }) {
                    Icon(
                        if (gridMode) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                        contentDescription = if (isArabic) "تغيير العرض" else "Toggle view"
                    )
                }
                IconButton(
                    onClick = { showTrash = true },
                    modifier = Modifier.testTag("open_trash_btn")
                ) {
                    Icon(
                        Icons.Filled.DeleteSweep,
                        contentDescription = if (isArabic) "سلة المحذوفات" else "Trash"
                    )
                }
                IconButton(onClick = { refresh() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = if (isArabic) "تحديث" else "Refresh")
                }
            }
        }

        // Content
        val current = listing
        if (current == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (current.unreadable) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isArabic) "تعذر قراءة هذا المجلد" else "Could not read this folder",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (current.items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isArabic) "هذا المجلد فارغ" else "This folder is empty",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (!gridMode) {
            // The show/hide-other-files toggle belongs to the storage root
            // only. Inside a category the listing already is the whole
            // category, so the toggle has nothing to hide (it used to split
            // the category list after the first four rows).
            val atRoot = currentDir == null && category == null
            val displayItems =
                if (currentDir == null && category == null) current.items
                else if (sortMode == SORT_AUTO) current.items
                else sortFilesFor(current.items, sortMode)
            val head = if (atRoot) displayItems.take(baseFolders.size) else displayItems
            val tail = if (atRoot) displayItems.drop(baseFolders.size) else emptyList()
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                listItems(head, key = { it.file.absolutePath }) { item ->
                    FileRow(
                        item = item,
                        isArabic = isArabic,
                        selected = item.file.absolutePath in selected,
                        selectionMode = selectionMode,
                        onClick = { rowClick(item) },
                        onLongClick = { rowLongClick(item) }
                    )
                }
                if (atRoot) {
                    item(key = "toggle-others") { OthersToggle(isArabic, showOthers) { showOthers = !showOthers } }
                    listItems(tail, key = { it.file.absolutePath }) { item ->
                        FileRow(
                            item = item,
                            isArabic = isArabic,
                            selected = item.file.absolutePath in selected,
                            selectionMode = selectionMode,
                            onClick = { rowClick(item) },
                            onLongClick = { rowLongClick(item) }
                        )
                    }
                }
            }
        } else {
            val atRoot = currentDir == null && category == null
            val displayItems =
                if (currentDir == null && category == null) current.items
                else if (sortMode == SORT_AUTO) current.items
                else sortFilesFor(current.items, sortMode)
            val head = if (atRoot) displayItems.take(baseFolders.size) else displayItems
            val tail = if (atRoot) displayItems.drop(baseFolders.size) else emptyList()
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                gridItems(head, key = { it.file.absolutePath }) { item ->
                    FileCard(
                        item = item,
                        isArabic = isArabic,
                        selected = item.file.absolutePath in selected,
                        selectionMode = selectionMode,
                        onClick = { rowClick(item) },
                        onLongClick = { rowLongClick(item) }
                    )
                }
                if (atRoot) {
                    item(key = "toggle-others", span = { GridItemSpan(maxLineSpan) }) {
                        OthersToggle(isArabic, showOthers) { showOthers = !showOthers }
                    }
                    gridItems(tail, key = { it.file.absolutePath }) { item ->
                        FileCard(
                            item = item,
                            isArabic = isArabic,
                            selected = item.file.absolutePath in selected,
                            selectionMode = selectionMode,
                            onClick = { rowClick(item) },
                            onLongClick = { rowLongClick(item) }
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        NewFolderDialog(
            isArabic = isArabic,
            onDismiss = { showNewFolderDialog = false },
            onCreate = { name ->
                val parent = category?.let { File(storageRoot(), it.dirName).also { d -> d.mkdirs() } }
                    ?: currentDir ?: storageRoot()
                val target = File(parent, name)
                if (target.exists()) {
                    toast(if (isArabic) "يوجد مجلد بهذا الاسم بالفعل" else "A folder with this name already exists")
                } else if (target.mkdirs()) {
                    toast(if (isArabic) "تم إنشاء المجلد" else "Folder created")
                    refresh()
                } else {
                    toast(if (isArabic) "تعذر إنشاء المجلد" else "Could not create folder")
                }
                showNewFolderDialog = false
            }
        )
    }

    renameTargetPath?.let { path ->
        val target = File(path)
        RenameDialog(
            isArabic = isArabic,
            currentName = target.name,
            onDismiss = { renameTargetPath = null },
            onRename = { newName ->
                val dest = File(target.parentFile, newName)
                if (dest.exists()) {
                    toast(if (isArabic) "يوجد ملف بهذا الاسم بالفعل" else "Name already in use")
                } else if (target.renameTo(dest)) {
                    toast(if (isArabic) "تمت إعادة التسمية" else "Renamed")
                    setSelected(emptySet())
                    refresh()
                } else {
                    toast(if (isArabic) "تعذرت إعادة التسمية" else "Rename failed")
                }
                renameTargetPath = null
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isArabic) "نقل إلى سلة المحذوفات؟" else "Move to the trash?") },
            text = {
                Text(
                    if (isArabic)
                        "سينتقل ${selected.size} عنصر إلى سلة المحذوفات، ويمكنك استرجاعه أو إفراغ السلة لاحقاً."
                    else
                        "${selected.size} item(s) will move to the trash. You can restore them, or empty the trash later."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val dao = trashDao
                    showDeleteConfirm = false
                    if (dao == null) {
                        toast(if (isArabic) "تعذر الوصول إلى السلة" else "The trash is unavailable")
                        return@TextButton
                    }
                    val paths = selected.toList()
                    setSelected(emptySet())
                    scope.launch {
                        var moved = 0
                        withContext(Dispatchers.IO) {
                            paths.forEach { path ->
                                if (FileTrash.moveToTrash(File(path), dao)) moved++
                            }
                        }
                        toast(
                            if (isArabic) "نُقل $moved عنصر إلى السلة" else "Moved $moved item(s) to the trash"
                        )
                        refresh()
                    }
                }) {
                    Text(if (isArabic) "نقل" else "Move to trash", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel")
                }
            }
        )
    }

    if (showTrash) {
        val dao = trashDao
        TrashScreen(
            isArabic = isArabic,
            items = trashItems,
            onRestore = { item ->
                if (dao != null) {
                    scope.launch {
                        val restored = withContext(Dispatchers.IO) { FileTrash.restore(item, dao) }
                        toast(
                            if (restored) {
                                if (isArabic) "تم الاسترجاع" else "Restored"
                            } else {
                                if (isArabic) "تعذر الاسترجاع" else "Could not restore it"
                            }
                        )
                        refresh()
                    }
                }
            },
            onDeleteForever = { item ->
                if (dao != null) {
                    scope.launch {
                        withContext(Dispatchers.IO) { FileTrash.deleteForever(item, dao) }
                        refresh()
                    }
                }
            },
            onEmptyTrash = {
                if (dao != null) {
                    scope.launch {
                        withContext(Dispatchers.IO) { FileTrash.empty(dao) }
                        refresh()
                    }
                }
            },
            onBack = { showTrash = false }
        )
    }

    if (showMoveDialog) {
        MoveDialog(
            isArabic = isArabic,
            blockedPaths = selected,
            onDismiss = { showMoveDialog = false },
            onPick = { destDir ->
                var ok = 0
                var failed = 0
                selected.forEach { path ->
                    val src = File(path)
                    val dest = File(destDir, src.name)
                    val insideItself = src.isDirectory &&
                        (destDir.absolutePath == src.absolutePath ||
                            destDir.absolutePath.startsWith(src.absolutePath + File.separator))
                    when {
                        insideItself -> failed++
                        // Already in that folder: a no-op, not a failure.
                        dest.absolutePath == src.absolutePath -> ok++
                        dest.exists() -> failed++
                        src.renameTo(dest) -> ok++
                        else -> failed++
                    }
                }
                toast(
                    if (isArabic)
                        if (failed == 0) "تم نقل $ok عنصر" else "تم نقل $ok وتعذر نقل $failed"
                    else
                        if (failed == 0) "Moved $ok item(s)" else "Moved $ok, $failed failed"
                )
                setSelected(emptySet())
                showMoveDialog = false
                refresh()
            }
        )
    }
}

@Composable
private fun StoragePermissionGate(
    isArabic: Boolean,
    modifier: Modifier = Modifier,
    onPermissionResult: () -> Unit
) {
    val context = LocalContext.current
    val legacyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { onPermissionResult() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isArabic) "الوصول إلى ملفات الهاتف" else "Access to phone files",
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isArabic)
                "لعرض ملفات هاتفك وتنظيمها (إنشاء مجلدات وإعادة تسمية ونقل وحذف)، يحتاج التطبيق إذن «الوصول إلى كل الملفات». كل شيء يبقى على هاتفك، ولا يُرفع أي ملف إلى الإنترنت."
            else
                "To show and organize your phone files (create folders, rename, move, delete), the app needs \"All files access\". Everything stays on your phone; nothing is uploaded.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            fontSize = 14.sp
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + context.packageName)
                    )
                    context.startActivity(intent)
                } catch (e: Exception) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            } else {
                legacyLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    )
                )
            }
        }) {
            Text(if (isArabic) "منح الإذن" else "Grant access")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    item: FileItem,
    isArabic: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    else MaterialTheme.colorScheme.surface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = bg)
        ) {
            ItemThumb(item = item, modifier = Modifier.size(44.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName(item, isArabic),
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    if (!item.isDir) append(formatSize(item.sizeBytes))
                    if (item.lastModified > 0) {
                        if (isNotEmpty()) append(" · ")
                        append(formatDate(item.lastModified, isArabic))
                    }
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selectionMode) {
            Icon(
                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) (if (isArabic) "محدد" else "Selected") else (if (isArabic) "غير محدد" else "Not selected"),
                tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileCard(
    item: FileItem,
    isArabic: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ItemThumb(
                item = item,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = displayName(item, isArabic),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ItemThumb(item: FileItem, modifier: Modifier = Modifier) {
    when {
        item.isDir -> ThumbIcon(Icons.Filled.Folder, modifier)
        isImage(item.name) -> AsyncImage(
            model = item.file,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
        isVideo(item.name) -> VideoThumb(item = item, modifier = modifier)
        isAudio(item.name) -> ThumbIcon(Icons.Filled.MusicNote, modifier)
        extOf(item.name) == "pdf" -> ThumbIcon(Icons.Filled.PictureAsPdf, modifier)
        else -> ThumbIcon(Icons.AutoMirrored.Filled.InsertDriveFile, modifier)
    }
}

@Composable
private fun ThumbIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun VideoThumb(item: FileItem, modifier: Modifier = Modifier) {
    val thumb by produceState<ImageBitmap?>(initialValue = null, item.file) {
        value = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ThumbnailUtils.createVideoThumbnail(
                        item.file,
                        android.util.Size(256, 256),
                        null
                    )?.asImageBitmap()
                } else {
                    val b = android.media.MediaMetadataRetriever().run {
                        try {
                            setDataSource(item.file.absolutePath)
                            frameAtTime
                        } catch (e: Exception) {
                            null
                        } finally {
                            try { release() } catch (_: Exception) {}
                        }
                    }
                    b?.asImageBitmap()
                }
            } catch (e: Exception) {
                null
            }
        }
    }
    val bitmap = thumb
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        ThumbIcon(Icons.Filled.Movie, modifier)
    }
}

@Composable
private fun NewFolderDialog(
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "مجلد جديد" else "New folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(if (isArabic) "اسم المجلد" else "Folder name") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text(if (isArabic) "إنشاء" else "Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isArabic) "إلغاء" else "Cancel") }
        }
    )
}

@Composable
private fun RenameDialog(
    isArabic: Boolean,
    currentName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "إعادة التسمية" else "Rename") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(if (isArabic) "الاسم الجديد" else "New name") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank() && name.trim() != currentName) onRename(name.trim()) },
                enabled = name.isNotBlank() && name.trim() != currentName
            ) { Text(if (isArabic) "حفظ" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isArabic) "إلغاء" else "Cancel") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MoveDialog(
    isArabic: Boolean,
    blockedPaths: Set<String>,
    onDismiss: () -> Unit,
    onPick: (File) -> Unit
) {
    val storageRoot = storageRoot()
    var pickerDir by remember { mutableStateOf(storageRoot) }
    val subdirs by produceState<List<File>>(initialValue = emptyList(), pickerDir) {
        value = withContext(Dispatchers.IO) {
            // At the root, make sure the four base folders exist so they can
            // be picked as move destinations, then list real folders.
            if (pickerDir.absolutePath == storageRoot.absolutePath) {
                baseFolders.forEach { val f = File(storageRoot, it.dirName); if (!f.exists()) f.mkdirs() }
            }
            (pickerDir.listFiles() ?: emptyArray())
                .filter { it.isDirectory && !it.name.startsWith(".") && it.absolutePath !in blockedPaths }
                .sortedWith(
                    compareBy(
                        { baseFolders.indexOfFirst { bf -> bf.dirName == it.name && it.parentFile?.absolutePath == storageRoot.absolutePath }.let { i -> if (i < 0) Int.MAX_VALUE else i } },
                        { it.name.lowercase(Locale.getDefault()) }
                    )
                )
        }
    }
    val isRoot = pickerDir.absolutePath == storageRoot.absolutePath

    fun pickerLabel(dir: File): String {
        val match = baseFolders.firstOrNull {
            it.dirName == dir.name && dir.parentFile?.absolutePath == storageRoot.absolutePath
        }
        return if (match != null) (if (isArabic) match.nameAr else match.nameEn) else dir.name
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isRoot) {
                    IconButton(onClick = {
                        pickerDir.parentFile?.let { pickerDir = it }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isArabic) "رجوع" else "Up"
                        )
                    }
                }
                Text(
                    text = (if (isArabic) "نقل إلى: " else "Move to: ") +
                        (if (isRoot) (if (isArabic) "الرئيسية" else "Storage root") else pickerLabel(pickerDir)),
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            if (subdirs.isEmpty()) {
                Text(
                    if (isArabic) "لا توجد مجلدات فرعية هنا" else "No subfolders here",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    listItems(subdirs, key = { it.absolutePath }) { dir ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .combinedClickable(onClick = { pickerDir = dir }, onLongClick = {})
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                pickerLabel(dir),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onPick(pickerDir) }) {
                Text(if (isArabic) "نقل هنا" else "Move here")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OthersToggle(isArabic: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onToggle, onLongClick = {})
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = if (isArabic) "عرض أو إخفاء باقي الملفات" else "Show or hide other files",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (expanded)
                (if (isArabic) "إخفاء باقي الملفات" else "Hide other files")
            else
                (if (isArabic) "عرض باقي الملفات" else "Show other files"),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
