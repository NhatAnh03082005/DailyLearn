package com.example.dailylearn.di

import android.net.Uri
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.R
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.library.DocumentImporter
import com.example.dailylearn.feature.account.library.DocumentOrigin
import com.example.dailylearn.feature.account.library.FileImporter
import com.example.dailylearn.feature.account.library.LibraryLinks
import com.example.dailylearn.feature.account.library.LibraryScreen
import com.example.dailylearn.feature.account.library.LibraryValidation
import com.example.dailylearn.feature.account.library.LibraryViewModel
import com.example.dailylearn.feature.account.library.presentation.PrivateSearchScreen
import com.example.dailylearn.feature.account.library.presentation.PrivateSearchViewModel
import com.example.dailylearn.feature.account.offline.OfflineDownloadsScreen
import com.example.dailylearn.feature.account.offline.OfflineDownloadsViewModel
import com.example.dailylearn.feature.account.profile.ProfileScreen
import com.example.dailylearn.feature.account.profile.ProfileViewModel
import com.example.dailylearn.feature.account.reader.LibraryReaderFiles
import com.example.dailylearn.feature.account.reader.ReaderDocument
import com.example.dailylearn.feature.account.reader.ReaderFile
import com.example.dailylearn.feature.account.reader.ReaderScreen
import com.example.dailylearn.feature.account.reader.ReaderViewModel
import com.example.dailylearn.feature.account.reader.ReadingStateStore
import com.example.dailylearn.feature.account.reader.resolveReaderDocument
import com.example.dailylearn.feature.account.scan.ImageCopier
import com.example.dailylearn.feature.account.scan.MlKitPageTextRecognizer
import com.example.dailylearn.feature.account.scan.ScanImageProcessor
import com.example.dailylearn.feature.account.scan.ScanReviewScreen
import com.example.dailylearn.feature.account.scan.ScanSaver
import com.example.dailylearn.feature.account.scan.ScanScreen
import com.example.dailylearn.feature.account.scan.ScanViewModel
import com.example.dailylearn.feature.account.session.AccountSessionState
import java.io.File
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Everything the navigation graph needs from the signed-in account (F01–F05). */
internal class AccountIntegration(
    private val readyState: State<AccountSessionState.Ready>,
    val services: AccountServices,
    val onSignOut: () -> Unit,
) {
    /** Latest account state; reading it inside a composable recomposes when the profile or workspaces change. */
    val ready: AccountSessionState.Ready get() = readyState.value

    /** Rejects work started by [owner] after the account or workspace changed (C1). */
    fun checkSession(owner: StudySession) {
        val active = ready.session
        if (active.userId != owner.userId || services.firebaseAuth.currentUser?.uid != owner.userId) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
        if (active.workspaceId != owner.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
    }

    suspend fun idToken(owner: StudySession): String {
        checkSession(owner)
        val token = services.auth.idToken() ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        checkSession(owner)
        return token
    }
}

/** Reading material bundled with the app: available to guests and before the first upload. */
internal data class SampleDocument(val document: DocumentMetadata, val asset: String)

private const val MAX_SCAN_IMAGE_BYTES = 25L * 1024 * 1024

internal fun NavGraphBuilder.accountRoutes(
    route: String,
    account: AccountIntegration,
    sample: SampleDocument,
    nav: NavHostController,
    onBack: () -> Unit,
    onSaveSamplePage: ((Int) -> Unit)? = null,
    profileExtras: @Composable () -> Unit = {},
    seminarAccount: (@Composable () -> Unit)? = null,
) {
    val services = account.services
    val session = account.ready.session
    val emulator = FirebaseEnvironment.usesEmulator
    val configured = BuildConfig.F20_BASE_URL
    val baseUrl = if (configured.isBlank()) {
        if (emulator) "http://127.0.0.1:8083" else null
    } else {
        val parsed = URL(configured)
        if (emulator && parsed.protocol == "http" && parsed.host in setOf("127.0.0.1", "10.0.2.2")) {
            "http://${parsed.host}:8083"
        } else configured
    }
    fun checkSession() {
        val active = account.ready.session
        if (session.userId != active.userId || session.userId != services.firebaseAuth.currentUser?.uid) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
        if (session.workspaceId != active.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
    }
    fun openReader(documentId: String, version: Int, page: Int? = null) =
        nav.navigate("account/reader/${Uri.encode(documentId)}/$version" + (page?.let { "?page=$it" } ?: ""))

    composable(route) {
        val context = LocalContext.current
        val model = viewModel(key = "library:${session.userId}:${session.workspaceId}") {
            val importer = DocumentImporter(context)
            val indexer = baseUrl?.let { url ->
                providePrivateLibraryIndex(session, url, emulator, { services.auth.idToken() }, ::checkSession)
            }
            LibraryViewModel(session, services.library, FileImporter(importer::import), services.offline, indexer)
        }
        LibraryScreen(
            model = model,
            workspaceName = account.ready.session.workspaceName,
            displayName = account.ready.session.displayName,
            isEmailVerified = account.ready.user.isEmailVerified,
            sampleDocuments = listOf(sample.document),
            links = LibraryLinks(
                onOpenProfile = { nav.navigate("account/profile") },
                onOpenScan = { nav.navigate("account/scan") },
                onOpenOffline = { nav.navigate("account/offline") },
                onOpenSeminarIndex = seminarAccount?.let { { nav.navigate("account/seminar") } },
                onOpenPrivateSearch = { nav.navigate("account/library-search") },
            ),
            onOpenDocument = { id, version -> openReader(id, version) },
            onOpenSample = { nav.navigate("account/sample") },
            onBack = onBack,
        )
    }
    composable("account/library-search") {
        val context = LocalContext.current
        val model = viewModel(key = "library-search:${session.userId}:${session.workspaceId}") {
            PrivateSearchViewModel(providePrivateLibrarySearch(context, session, services.library, services.offline,
                baseUrl, emulator, { checkSession(); services.auth.idToken() }, ::checkSession))
        }
        PrivateSearchScreen(model, onOpen = { openReader(it.documentId, it.version, it.page) }, onBack = onBack)
    }
    composable("account/profile") {
        val ready = account.ready
        val model = viewModel { ProfileViewModel(ready.user.userId, ready.profile, services.auth, services.profiles) }
        ProfileScreen(
            model = model,
            user = ready.user,
            workspaces = ready.workspaces,
            activeWorkspaceId = ready.session.workspaceId,
            onSignOut = account.onSignOut,
            onBack = onBack,
            extras = profileExtras,
        )
    }
    composable("account/offline") {
        val model = viewModel { OfflineDownloadsViewModel(session, services.offline, services.library) }
        OfflineDownloadsScreen(model, onOpen = { openReader(it.entry.documentId, it.entry.documentVersion) }, onBack = onBack)
    }
    composable("account/scan") {
        ScanScreen(scanViewModel(account), onReview = { nav.navigate("account/scan/review") }, onBack = onBack)
    }
    composable("account/scan/review") { entry ->
        val parent = remember(entry) { nav.getBackStackEntry("account/scan") }
        val model = viewModel<ScanViewModel>(viewModelStoreOwner = parent)
        ScanReviewScreen(model, onSaved = { nav.popBackStack(route, inclusive = false) }, onBack = onBack)
    }
    composable(
        "account/reader/{documentId}/{version}?page={page}",
        arguments = listOf(
            navArgument("documentId") { type = NavType.StringType },
            navArgument("version") { type = NavType.IntType },
            navArgument("page") { type = NavType.IntType; defaultValue = 0 },
        ),
    ) { entry ->
        val arguments = requireNotNull(entry.arguments)
        val documentId = arguments.getString("documentId").orEmpty()
        val version = arguments.getInt("version")
        val page = arguments.getInt("page").takeIf { it > 0 }
        val resolved by produceState<Result<ReaderDocument>?>(null, documentId, version) {
            value = runCatching { resolveReaderDocument(session, services.library, services.offline, documentId, version) }
        }
        val document = resolved?.getOrNull()
        when {
            resolved == null -> FeatureScreen(stringResource(R.string.reader_title), onBack) { CircularProgressIndicator() }
            document == null -> FeatureScreen(stringResource(R.string.reader_title), onBack) {
                StudyError(requireNotNull(resolved).exceptionOrNull()?.toErrorCode() ?: ErrorCode.UNAVAILABLE)
            }
            else -> {
                val context = LocalContext.current
                val model = viewModel(key = "reader-$documentId-$version") {
                    ReaderViewModel(
                        session, document, LibraryReaderFiles(context, session, services.library, services.offline),
                        services.reader, initialPage = page, pdfOcr = providePdfPageOcr(),
                    )
                }
                ReaderScreen(
                    stringResource(R.string.reader_version_title, document.fileName, version),
                    model, onBack, notes = remember(context) { provideReaderNotes(context) },
                    onDocumentAnswer = { selected -> openDocumentAnswer(nav, documentId, version, selected) },
                )
            }
        }
    }
    composable("account/sample") {
        SampleReader(session, sample, services.reader, onBack, onSaveSamplePage)
    }
    if (seminarAccount != null) {
        composable("account/seminar") { seminarAccount() }
    }
}

@Composable
internal fun SampleReader(
    session: StudySession,
    sample: SampleDocument,
    store: ReadingStateStore,
    onBack: () -> Unit,
    onSavePage: ((Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val document = sample.document
    val model = viewModel {
        ReaderViewModel(
            session,
            ReaderDocument(document.documentId, document.documentVersion, document.fileName, document.mimeType),
            { _ ->
                val file = File(context.cacheDir, "sample-${document.documentId}-v${document.documentVersion}.pdf")
                withContext(Dispatchers.IO) {
                    if (!file.exists()) {
                        // Copy to a temporary name first so an interrupted copy is never opened as the document.
                        val partial = File(context.cacheDir, file.name + ".part")
                        context.assets.open(sample.asset).use { input -> partial.outputStream().use { input.copyTo(it) } }
                        if (!partial.renameTo(file)) throw StudyDataException(ErrorCode.UNAVAILABLE)
                    }
                }
                ReaderFile(file, isOfflineCopy = true)
            },
            store,
            pdfOcr = providePdfPageOcr(),
        )
    }
    ReaderScreen(document.fileName, model, onBack, onSavePage = onSavePage,
        notes = remember(context) { provideReaderNotes(context) })
}

@Composable
private fun scanViewModel(account: AccountIntegration): ScanViewModel {
    val context = LocalContext.current
    val session = account.ready.session
    val language = if (LocalConfiguration.current.locales[0]?.language == "vi") "vi" else "en"
    return viewModel {
        val appContext = context.applicationContext
        val emulator = FirebaseEnvironment.usesEmulator
        val configured = BuildConfig.F20_BASE_URL.takeIf(String::isNotBlank)?.let(::URL)
        val documentsUrl = when {
            emulator && configured == null -> "http://127.0.0.1:8083"
            emulator && configured?.protocol == "http" && configured.host in setOf("127.0.0.1", "10.0.2.2") ->
                "http://${configured.host}:8083"
            else -> configured?.toString()
        }
        fun checkScope() {
            val active = account.ready.session
            if (active.userId != session.userId || account.services.firebaseAuth.currentUser?.uid != session.userId) {
                throw StudyDataException(ErrorCode.UNAUTHENTICATED)
            }
            if (active.workspaceId != session.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
        }
        ScanViewModel(
            workDirectory = File(appContext.filesDir, "scan-sessions/${UUID.randomUUID()}"),
            processor = ScanImageProcessor(),
            recognizer = MlKitPageTextRecognizer(),
            copier = ImageCopier { uri, destination ->
                withContext(Dispatchers.IO) {
                    val input = appContext.contentResolver.openInputStream(uri) ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
                    input.use { source ->
                        destination.outputStream().use { target ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var total = 0L
                            while (true) {
                                val count = source.read(buffer)
                                if (count < 0) break
                                total += count
                                if (total > MAX_SCAN_IMAGE_BYTES) throw StudyDataException(ErrorCode.INVALID_INPUT)
                                target.write(buffer, 0, count)
                            }
                        }
                    }
                }
            },
            saver = ScanSaver { pdf, name, ocrPages ->
                val fileName = LibraryValidation.safeFileName(name, LibraryValidation.MIME_PDF)
                val imported = DocumentImporter(appContext).importLocal(pdf, fileName, ocrPages)
                account.services.library.enqueueUpload(session, imported, folderId = null, origin = DocumentOrigin.SCAN)
            },
            advancedRecognizer = documentsUrl?.let {
                provideAdvancedPageOcr(it, emulator, language, { checkScope(); account.services.auth.idToken() }, ::checkScope)
            },
        )
    }
}
