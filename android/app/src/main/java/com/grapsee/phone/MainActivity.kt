package com.grapsee.phone

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import android.telecom.PhoneAccountHandle
import android.provider.Settings
import android.provider.CalendarContract
import java.time.LocalDate
import java.time.ZoneOffset
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val ROLE_NOT_GRANTED_MESSAGE = "Android did not grant Grapsee the default phone role."
private const val RESTRICTED_SETTINGS_HELP = "https://support.google.com/android/answer/12623953"

private const val HANDOFF_UNAVAILABLE_WARNING = "No compatible phone app is available on this device."

internal data class DialerReadiness(
    val isDefault: Boolean = false, val canCall: Boolean = false, val canNotify: Boolean = false,
    val fullScreen: Boolean = false, val canReadHistory: Boolean = false
)

class MainActivity : ComponentActivity() {
    private var readiness by mutableStateOf(DialerReadiness())
    private var refreshVersion by mutableIntStateOf(0)
    private var seed by mutableStateOf<String?>(null)
    private var seedVersion by mutableIntStateOf(0)
    private var roleStatus by mutableStateOf("")
    private var exportFeedback by mutableStateOf("")
    private var pendingHistoryExport:String?=null
    private var pendingSettingsExport:String?=null
    private var exportWriting=false
    @Volatile private var historyAccessVersion=0
    private var pendingExportAccessVersion:Int?=null
    private var lineRefreshVersion by mutableIntStateOf(0)
    private val exportScope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val historyDocument=registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){ uri->
        val payload=pendingHistoryExport
        val requestedAccess=pendingExportAccessVersion
        pendingHistoryExport=null;pendingExportAccessVersion=null
        writeExport(uri,payload,history=true,requestedAccess=requestedAccess)
    }
    private val settingsDocument=registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")){ uri->
        val payload=pendingSettingsExport;pendingSettingsExport=null
        writeExport(uri,payload,history=false)
    }

    private fun requestHistoryExport(csv:String){
        if(!wantsHistory()||csv.length>64000){exportFeedback="Call history export unavailable.";return}
        if(exportWriting||pendingHistoryExport!=null||pendingSettingsExport!=null){
            exportFeedback="Finish the current export first.";return
        }
        pendingHistoryExport=csv
        pendingExportAccessVersion=historyAccessVersion
        runCatching{historyDocument.launch("grapsee-phone-call-history.csv")}.onFailure{
            pendingHistoryExport=null;pendingExportAccessVersion=null;exportFeedback="No compatible document picker is available."
        }
    }
    private fun requestSettingsExport(json:String){
        if(json.length>4096){exportFeedback="Settings export unavailable.";return}
        if(exportWriting||pendingHistoryExport!=null||pendingSettingsExport!=null){
            exportFeedback="Finish the current export first.";return
        }
        pendingSettingsExport=json
        runCatching{settingsDocument.launch("grapsee-phone-local-settings.json")}.onFailure{
            pendingSettingsExport=null;exportFeedback="No compatible document picker is available."
        }
    }
    private fun writeExport(uri:Uri?,payload:String?,history:Boolean,requestedAccess:Int?=null){
        if(uri==null){exportFeedback="Export canceled.";return}
        fun permitted()=!history||(wantsHistory()&&requestedAccess==historyAccessVersion)
        if(exportWriting||payload==null||uri.scheme!="content"||(history&&!wantsHistory())||!permitted()){
            exportFeedback="Export unavailable; Grapsee did not write content.";return
        }
        exportWriting=true
        exportScope.launch{
            try {
                val saved=withContext(Dispatchers.IO){runCatching{
                    // The destination was chosen explicitly. Recheck consent before opening
                    // and again before writing; a provider may create/truncate on open.
                    if(history&&!wantsHistory()||!permitted())return@runCatching false
                    contentResolver.openOutputStream(uri,"wt")?.use{stream->
                        if(history&&!wantsHistory()||!permitted())return@runCatching false
                        stream.write(payload.toByteArray(Charsets.UTF_8))
                        true
                    }?:false
                }.getOrDefault(false)}
                exportFeedback=if(saved)"File saved to your chosen location."else
                    "Export could not be completed. Your chosen destination may contain an empty or partial file."
            } finally { exportWriting=false }
        }
    }
    @Volatile private var active = false
    private var historyObserver: AutoCloseable? = null
    private val handler = Handler(Looper.getMainLooper())
    private var linePoll=0
    private val refreshWhileVisible = object : Runnable {
        override fun run() {
            if (!active) return
            if (computeReadiness() != readiness) refreshReadiness()
            if(++linePoll>=5) {
                linePoll=0
                if(readiness.isDefault&&readiness.canCall)lineRefreshVersion++
            }
            handler.postDelayed(this, 2000L)
        }
    }
    private val rolePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        roleStatus = if (PhoneRole.isDefault(this)) "" else ROLE_NOT_GRANTED_MESSAGE
        refreshReadiness()
    }
    private val systemSettings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshReadiness() }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshReadiness() }
    private val historyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // An OS denial is not durable consent, even if Android grants a role again later.
        choices.edit().putBoolean("history-enabled",granted && PhoneHistory.canRead(this)).apply()
        refreshReadiness()
    }

    private val choices get() = getSharedPreferences("phone-feature-choices", MODE_PRIVATE)
    private fun wantsHistory() = choices.getBoolean("history-enabled", false) && PhoneHistory.canRead(this)
    private fun computeReadiness() = DialerReadiness(PhoneRole.isDefault(this), PhoneRole.canPlaceCall(this),
        PhoneRole.canNotify(this), PhoneRole.canShowFullScreen(this), wantsHistory())

    private fun revokeHistoryConsent() {
        if(choices.getBoolean("history-enabled",false)){
            choices.edit().putBoolean("history-enabled",false).apply()
            historyAccessVersion++
        }
        pendingHistoryExport=null;pendingExportAccessVersion=null
    }

    private fun refreshReadiness() {
        readiness=computeReadiness()
        // Loss of the role OR the actual permission revokes our independent local opt-in.
        // A later grant must not resume history reads without a new explicit user action.
        if(!PhoneHistory.canRead(this) && choices.getBoolean("history-enabled",false)) {
            revokeHistoryConsent()
            readiness=computeReadiness()
        }
        lineRefreshVersion++
        if(readiness.isDefault) roleStatus=""
        if(active && readiness.canReadHistory) {
            if(historyObserver==null) historyObserver=PhoneHistory.observe(this) { refreshReadiness() }
        } else {
            historyObserver?.close()
            historyObserver=null
        }
        refreshVersion++
    }

    private fun requestRole() {
        if(PhoneRole.isDefault(this)) { refreshReadiness(); return }
        val request=PhoneRole.requestIntent(this)
        if(request==null) {
            roleStatus="This device does not currently offer the default phone role."
            return
        }
        roleStatus=""
        runCatching { rolePicker.launch(request) }.onFailure {
            roleStatus="Android could not open the default phone picker. Try again from system settings."
        }
    }

    // These actions only open public OS settings/help on an explicit tap.
    // They do not change restricted settings, permissions, or the dialer role.
    private fun openPhoneAppInfo() {
        runCatching {
            systemSettings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package",packageName,null)))
        }.onFailure {
            roleStatus="Android could not open App info. Review Grapsee Phone in your device's Apps settings."
        }
    }

    private fun openRestrictedSettingsHelp() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(RESTRICTED_SETTINGS_HELP)))
        }.onFailure {
            roleStatus="Android Help could not be opened. Review your device's official restricted-settings guidance."
        }
    }

    private fun requestCallPermission() {
        if (PhoneRole.isDefault(this) && !PhoneRole.canPlaceCall(this)) permission.launch(Manifest.permission.CALL_PHONE)
    }

    private fun requestHistoryPermission() {
        if (!PhoneRole.isDefault(this)) return
        if (PhoneHistory.canRead(this)) {
            choices.edit().putBoolean("history-enabled",true).apply()
            refreshReadiness()
        } else historyPermission.launch(Manifest.permission.READ_CALL_LOG)
    }

    private fun stopHistory() {
        revokeHistoryConsent()
        refreshReadiness()
    }

    private fun requestNotifications() {
        if (!PhoneRole.isDefault(this)) return
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else runCatching { systemSettings.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
    }

    private fun requestFullScreen() {
        if (Build.VERSION.SDK_INT >= 34 && PhoneRole.isDefault(this)) runCatching {
            systemSettings.launch(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.fromParts("package", packageName, null)))
        }
    }

    private fun openMessageDraft(number:String):Boolean {
        if(DialRules.normalize(number)!=number) return false
        return runCatching {
            startActivity(Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)))
            true
        }.getOrDefault(false)
    }

    // All of these open a system composer or chooser on a deliberate user tap.
    // No email/message/event is sent or saved automatically, and no provider writes occur here.
    private fun openEmailDraft(email:String):Boolean {
        if(email.length>254 || !email.contains('@') || email.any{it.isWhitespace()||it.isISOControl()}) return false
        return runCatching {
            startActivity(Intent(Intent.ACTION_SENDTO,Uri.fromParts("mailto",email,null)))
            true
        }.getOrDefault(false)
    }

    private fun openBirthdayDraft(birthday:String,name:String):Boolean {
        return runCatching {
            val born=LocalDate.parse(birthday)
            val today=LocalDate.now()
            val next=(today.year..today.year+8).mapNotNull { year ->
                runCatching{LocalDate.of(year,born.monthValue,born.dayOfMonth)}.getOrNull()
            }.firstOrNull{!it.isBefore(today)} ?: return false
            val from=next.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val to=next.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val draft=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE,"$name birthday")
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,from)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,to)
                .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY,true)
            startActivity(draft)
            true
        }.getOrDefault(false)
    }

    private fun openContactShare(line:SavedLine,meta:ContactMeta):Boolean {
        val contact=buildString {
            append(line.name);append("\n");append(line.number)
            if(meta.secondaryNumber.isNotBlank()){append("\n");append(meta.secondaryNumber)}
            if(meta.email.isNotBlank()){append("\n");append(meta.email)}
        }
        // Private notes, birthday, profile, history and line preferences are not shared.
        return runCatching {
            val send=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,contact)
            startActivity(Intent.createChooser(send,"Share contact"))
            true
        }.getOrDefault(false)
    }

    override fun onResume() {
        super.onResume()
        active=true
        refreshReadiness()
        handler.removeCallbacks(refreshWhileVisible)
        handler.postDelayed(refreshWhileVisible,2000L)
    }

    override fun onDestroy(){
        pendingHistoryExport=null;pendingSettingsExport=null;exportScope.cancel()
        super.onDestroy()
    }

    override fun onPause() {
        active=false
        handler.removeCallbacks(refreshWhileVisible)
        historyObserver?.close()
        historyObserver=null
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        PhoneRole.dialDraft(intent)?.let { seed=it; seedVersion++ }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("phone-inbound-version", seedVersion)
        outState.putString("phone-role-status",roleStatus)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle=SystemBarStyle.auto(0xFFF6F5F0.toInt(),0xFF17191D.toInt()))
        roleStatus=savedInstanceState?.getString("phone-role-status").orEmpty()
        seed = PhoneRole.dialDraft(intent)
        seedVersion=savedInstanceState?.getInt("phone-inbound-version") ?: if (seed != null) 1 else 0
        refreshReadiness()
        setContent {
            PhoneTheme {
                var calls by remember { mutableStateOf<List<DisplayCall>?>(null) }
                var historyLoading by remember { mutableStateOf(false) }
                var callLines by remember { mutableStateOf<List<AvailableLine>>(emptyList()) }
                var linesLoaded by remember { mutableStateOf(false) }
                var linesUnavailable by remember { mutableStateOf(false) }
                val version = refreshVersion
                val state = readiness
                LaunchedEffect(state.canReadHistory,version) {
                    historyLoading=state.canReadHistory
                    if(state.canReadHistory) {
                        val result=withContext(Dispatchers.IO) {
                            runCatching { PhoneHistory.read(this@MainActivity) { active&&wantsHistory() } }.getOrNull()
                        }
                        calls=if(active&&wantsHistory()) result else null
                    } else calls=null
                    historyLoading=false
                }
                LaunchedEffect(state.isDefault,state.canCall,lineRefreshVersion) {
                    if(!state.isDefault||!state.canCall) {
                        callLines=emptyList();linesLoaded=false;linesUnavailable=false
                    } else {
                        val actual=withContext(Dispatchers.IO) { PhoneRole.tryAvailableLines(this@MainActivity) }
                        if(PhoneRole.isDefault(this@MainActivity)&&PhoneRole.canPlaceCall(this@MainActivity)){
                            callLines=actual.orEmpty();linesLoaded=true;linesUnavailable=actual==null
                        }else{callLines=emptyList();linesLoaded=false;linesUnavailable=false}
                    }
                }
                // The in-call service publishes transient state; observe revisions even if
                // its Call list identity has not changed (e.g. disconnect/hold).
                val liveRevision=CallSession.revision
                val hasActiveCall=remember(liveRevision,state.isDefault,CallSession.calls){
                    TelecomCallActivity.hasCalls(this@MainActivity)
                }
                PhoneHome(remember { LineStore(applicationContext) }, favoriteStore=remember{FavoriteStore(applicationContext)},contactStore=remember{ContactMetaStore(applicationContext)},routingStore=remember{PhoneRoutingStore(applicationContext)},interactionStore=remember{PhoneInteractionStore(applicationContext)},readiness=state,
                    requestRole=::requestRole, requestRoleInfo=::openPhoneAppInfo, requestRoleHelp=::openRestrictedSettingsHelp, requestCalling=::requestCallPermission,
                    requestHistory=::requestHistoryPermission, stopHistory=::stopHistory, requestNotifications=::requestNotifications,
                    requestFullScreen=::requestFullScreen, nativeCalls=if(state.canReadHistory) calls else null, historyLoading=historyLoading,roleStatus=roleStatus,
                    inboundDraft=seed, inboundVersion=seedVersion,
                    availableLines=if(state.isDefault && state.canCall) callLines else emptyList(),
                    linesLoading=state.isDefault&&state.canCall&&!linesLoaded,
                    linesUnavailable=linesUnavailable,
                    messageDraft=::openMessageDraft,emailDraft=::openEmailDraft,calendarDraft=::openBirthdayDraft,shareContact=::openContactShare,
                    returnToCall=if(hasActiveCall) ({ TelecomCallActivity.openCurrent(this); Unit }) else null,
                    exportHistory=::requestHistoryExport,exportSettings=::requestSettingsExport,exportFeedback=exportFeedback,
                    directLineCall={n,account->PhoneRole.placeReviewedCall(this,n,account)},
                    directCall={ number -> PhoneRole.placeReviewedCall(this,number) }
                ) { number ->
                    // Never route ACTION_DIAL to ourselves after the default role changes.
                    if (PhoneRole.isDefault(this)) false else try {
                        val manager=getSystemService(android.telecom.TelecomManager::class.java)
                        val systemDialer=manager?.defaultDialerPackage
                        if(systemDialer.isNullOrBlank() || systemDialer==packageName) false
                        else {
                            startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).setPackage(systemDialer))
                            true
                        }
                    } catch (_: ActivityNotFoundException) { false }
                      catch (_: SecurityException) { false }
                }
            }
        }
    }
}
@Composable
internal fun PhoneHome(store: Lines, favoriteStore:FavoriteStore?=null,contactStore:ContactMetaStore?=null,routingStore:PhoneRoutingStore?=null,interactionStore:PhoneInteractionStore?=null,
    readiness: DialerReadiness? = null, requestRole: (() -> Unit)? = null,
    requestRoleInfo: (() -> Unit)? = null, requestRoleHelp: (() -> Unit)? = null,
    requestCalling: (() -> Unit)? = null, requestHistory: (() -> Unit)? = null, stopHistory: (() -> Unit)? = null,
    requestNotifications: (() -> Unit)? = null, requestFullScreen: (() -> Unit)? = null,
    nativeCalls: List<DisplayCall>? = null, historyLoading:Boolean=false,roleStatus:String="", inboundDraft: String? = null, inboundVersion: Int = 0,
    availableLines:List<AvailableLine> = emptyList(), linesLoading:Boolean=false, linesUnavailable:Boolean=false, messageDraft:((String)->Boolean)?=null,
    emailDraft:((String)->Boolean)?=null,calendarDraft:((String,String)->Boolean)?=null,shareContact:((SavedLine,ContactMeta)->Boolean)?=null,
    returnToCall:(()->Unit)?=null,exportHistory:((String)->Unit)?=null,exportSettings:((String)->Unit)?=null,exportFeedback:String="",
    directLineCall:((String,PhoneAccountHandle)->Boolean)?=null,
    directCall: ((String) -> Boolean)? = null, handoff: (String) -> Boolean) {
    var number by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var lines by remember { mutableStateOf(emptyList<SavedLine>()) }
    var favorites by remember { mutableStateOf(FavoriteState()) }
    var favoritesReady by remember { mutableStateOf(false) }
    var showingFavorites by rememberSaveable { mutableStateOf(false) }
    var addingFavorite by rememberSaveable { mutableStateOf(false) }
    var detailNumber by remember { mutableStateOf<String?>(null) }
    var contactNumber by remember { mutableStateOf<String?>(null) }
    var showingRecents by rememberSaveable { mutableStateOf(false) }
    var showingSearch by rememberSaveable { mutableStateOf(false) }
    var initialQuery by rememberSaveable { mutableStateOf("") }
    var initialSearchFilter by rememberSaveable { mutableIntStateOf(0) }
    var contactMeta by remember { mutableStateOf<Map<String,ContactMeta>>(emptyMap()) }
    var localProfile by remember { mutableStateOf(LocalPhoneProfile()) }
    var contactsMetaReady by remember { mutableStateOf(false) }
    var selectedLine by rememberSaveable { mutableStateOf<PhoneAccountHandle?>(null) }
    var selectedLineExplicit by rememberSaveable { mutableStateOf(false) }
    var reviewedContact by remember { mutableStateOf<String?>(null) }
    var routingReason by rememberSaveable { mutableStateOf("") }
    var routing by remember { mutableStateOf(PhoneRoutingState()) }
    var routingReady by remember { mutableStateOf(routingStore==null) }
    var routingBusy by remember { mutableStateOf(false) }
    var toolsPage by rememberSaveable { mutableStateOf("") }
    var toolsTrail by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var toolsTrailNumbers by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var toolsTrailDetails by rememberSaveable { mutableStateOf(arrayListOf<Boolean>()) }
    var inWorkflow by remember {mutableStateOf(false)}
    val pageStates=rememberSaveableStateHolder()
    var interaction by remember { mutableStateOf(PhoneInteractionState()) }
    var interactionReady by remember { mutableStateOf(interactionStore==null) }
    var interactionBusy by remember { mutableStateOf(false) }
    var resetBusy by remember { mutableStateOf(false) }
    var voicemailDetail by rememberSaveable { mutableStateOf(false) }
    var safetyNumber by rememberSaveable { mutableStateOf("") }
    var reviewedLine by rememberSaveable { mutableStateOf<PhoneAccountHandle?>(null) }
    var reviewedSystemLine by rememberSaveable { mutableStateOf(false) }
    var readable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf("") }
    var warning by remember { mutableStateOf("") }
    var draftFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val flagContext=androidx.compose.ui.platform.LocalContext.current.applicationContext
    var localWarning by remember { mutableStateOf(false) }
    var flaggedNumbers by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(toolsPage) {
        if(toolsPage.isBlank()) flaggedNumbers=withContext(Dispatchers.IO){
            runCatching{LocalSpamFlags(flagContext).read().keys.toSet()}.getOrNull()
        }
    }
    LaunchedEffect(dialog,chosen) {
        localWarning=false
        if(dialog=="dial" && DialRules.normalize(chosen)==chosen) {
            val reviewed=chosen
            val listed=withContext(Dispatchers.IO){runCatching{LocalSpamWarnings(flagContext).shouldWarn(reviewed)}.getOrDefault(false)}
            if(dialog=="dial" && chosen==reviewed)localWarning=listed
        }
    }
    LaunchedEffect(interactionStore){
        val result=withContext(Dispatchers.IO){runCatching{interactionStore?.read()?:PhoneInteractionState()}}
        result.onSuccess{interaction=it;interactionReady=true}.onFailure{warning="Local interaction preferences unavailable."}
    }
    fun changeInteraction(next:PhoneInteractionState){
        if(!interactionReady||interactionBusy||resetBusy){warning="Interaction settings unavailable or saving.";return}
        interactionBusy=true
        scope.launch{
            val ok=withContext(Dispatchers.IO){runCatching{interactionStore?.write(next)?:true}.getOrDefault(false)}
            if(ok){interaction=next;warning=""}else warning="Could not save interaction settings."
            interactionBusy=false
        }
    }
    fun resetLocalSettings(){
        if(resetBusy||routingBusy||interactionBusy||busy||!routingReady||!interactionReady){warning="Preferences are not ready to reset.";return}
        resetBusy=true
        scope.launch{
            val reset=withContext(Dispatchers.IO){
                val routes=runCatching{routingStore?.write(PhoneRoutingState())?:true}.getOrDefault(false)
                val interactions=runCatching{interactionStore?.write(PhoneInteractionState())?:true}.getOrDefault(false)
                val replies=runCatching{QuickReplyStore(flagContext).write(QuickReplyState())}.getOrDefault(false)
                val flags=runCatching{LocalSpamWarnings(flagContext).setEnabled(true)}.getOrDefault(false)
                listOf(routes,interactions,replies,flags)
            }
            if(reset[0])routing=PhoneRoutingState()
            if(reset[1])interaction=PhoneInteractionState()
            val failed=listOf("calling line preferences","interaction preferences","quick responses","warning display").filterIndexed { i,_->!reset[i] }
            warning=if(failed.isEmpty())"Local preferences reset. Contacts, notes, call history, blocklist and system settings unchanged." else
                "Could not reset ${failed.joinToString()}. Other successful resets were applied. Saved data and system settings were not changed."
            resetBusy=false
        }
    }
    fun exportLocalSettings(){
        if(!routingReady||!interactionReady||routingBusy||interactionBusy||resetBusy||busy){warning="Preferences are not ready to export.";return}
        val routes=routing;val interactions=interaction
        scope.launch{
            val payload=withContext(Dispatchers.IO){runCatching{
                phoneSettingsJson(routes,interactions,QuickReplyStore(flagContext).read(),LocalSpamWarnings(flagContext).isEnabled())
            }.getOrNull()}
            if(payload==null||exportSettings==null)warning="Local settings export unavailable."
            else exportSettings.invoke(payload)
        }
    }
    val editorFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var editorFocused by remember { mutableStateOf(false) }
    var reviewStartedFromEditor by rememberSaveable { mutableStateOf(false) }
    var restoreEditorOnClose by remember { mutableStateOf(false) }
    val draft = DialRules.inspect(number)
    val normalized = draft.number
    var reviewedForCall by rememberSaveable { mutableStateOf(false) }
    var handledSeed by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(readiness?.isDefault,readiness?.canCall) {
        if(dialog=="dial" && readiness!=null && (reviewedForCall!=readiness.isDefault ||
            (reviewedForCall && !readiness.canCall))) {
            dialog="";reviewedLine=null;reviewedContact=null;reviewedSystemLine=false
            draftFeedback="Phone setup changed. Review the number again."
        }
    }
    LaunchedEffect(availableLines,linesUnavailable) {
        if(dialog=="dial"&&reviewedForCall&&linesUnavailable) reviewedSystemLine=false
        if(selectedLine!=null && availableLines.none{it.handle==selectedLine}) { selectedLine=null; selectedLineExplicit=false }
        if(dialog=="dial" && reviewedLine!=null && availableLines.none{it.handle==reviewedLine}) {
            dialog=""
            reviewedLine=null
            draftFeedback="The selected calling line is no longer available. Review again."
        }
    }
    LaunchedEffect(nativeCalls,detailNumber) {
        if(detailNumber!=null && nativeCalls.orEmpty().none{it.number==detailNumber}) {
            detailNumber=null
            warning="Call history is no longer available."
        }
    }
    LaunchedEffect(lines,contactNumber) {
        if(contactNumber!=null && lines.none{it.number==contactNumber}) contactNumber=null
    }
    LaunchedEffect(inboundVersion) {
        if (inboundVersion > handledSeed && inboundDraft != null) {
            handledSeed=inboundVersion
            number=inboundDraft
            detailNumber=null
            contactNumber=null
            showingRecents=false
            showingSearch=false
            showingFavorites=false
            toolsPage="";toolsTrail=arrayListOf();toolsTrailNumbers=arrayListOf();toolsTrailDetails=arrayListOf();voicemailDetail=false;selectedLine=null;selectedLineExplicit=false
            addingFavorite=false;inWorkflow=false
            tab=2
            dialog=""
            draftFeedback=null
            warning=""
        }
    }
    LaunchedEffect(dialog, tab, toolsPage, inWorkflow, restoreEditorOnClose) {
        if (dialog.isEmpty() && tab == 2 && toolsPage.isEmpty() && !inWorkflow && restoreEditorOnClose) {
            // Wait until the review window is gone before requesting input focus.
            withFrameNanos { }
            editorFocus.requestFocus()
            restoreEditorOnClose = false
        }
    }
    LaunchedEffect(store) {
        val result = withContext(Dispatchers.IO) { runCatching { store.read() } }
        result.onSuccess { saved ->
            lines=saved
            val pref=withContext(Dispatchers.IO) { runCatching {
                val value=favoriteStore?.read(saved) ?: FavoriteState(saved.map{it.number})
                if(favoriteStore!=null) check(favoriteStore.write(value)) {"Favorites unavailable"}
                value
            } }
            pref.onSuccess { favorites=it;favoritesReady=true }.onFailure {
                warning="Favorites could not be loaded. Your saved numbers have not been changed."
            }
            val details=withContext(Dispatchers.IO){runCatching{
                Pair(contactStore?.read(saved)?:emptyMap(),contactStore?.readProfile()?:LocalPhoneProfile())
            }}
            details.onSuccess{(record,profile)->contactMeta=record;localProfile=profile;contactsMetaReady=true}
                .onFailure{warning="Local contact details could not be loaded."}
            readable=true
        }.onFailure { warning = "Saved numbers could not be loaded. Your existing list has not been changed." }
    }
    LaunchedEffect(routingStore) {
        val result=withContext(Dispatchers.IO){runCatching{routingStore?.read()?:PhoneRoutingState()}}
        result.onSuccess{routing=it;routingReady=true}.onFailure{warning="Calling line preferences could not be loaded."}
    }
    fun changeRouting(next:PhoneRoutingState) {
        if(!routingReady || routingBusy || resetBusy || busy) {warning="Calling line preferences are unavailable or saving.";return}
        routingBusy=true
        val safe=next.reconcile(lines)
        scope.launch {
            val ok=withContext(Dispatchers.IO){runCatching{routingStore?.write(safe)?:true}.getOrDefault(false)}
            if(ok){routing=safe;warning=""}else warning="Calling line preferences could not be saved."
            routingBusy=false
        }
    }
    fun cancelDial() {
        restoreEditorOnClose = reviewStartedFromEditor
        reviewStartedFromEditor = false
        reviewedLine=null;reviewedContact=null;reviewedSystemLine=false
        dialog = ""
        draftFeedback = "Handoff canceled. Your number is still on the keypad."
    }
    fun persist(next: List<SavedLine>) {
        if (!readable || busy || routingBusy || resetBusy) {
            warning="Saved numbers are unavailable or another change is saving.";return
        }
        val previous=lines
        val added=next.any { n->previous.none{it.number==n.number} }
        val removed=previous.any { n->next.none{it.number==n.number} }
        // If a cleanup previously failed, don't allow old metadata, favorites or line
        // preferences to attach to a freshly saved number. Reconcile before adding it.
        if(added && (!favoritesReady||!contactsMetaReady||!routingReady)){
            warning="Local preferences could not be loaded. Reopen Phone before adding a number.";return
        }
        busy = true
        val addRequested=addingFavorite
        val savedNumber=chosen
        val oldFavorites=favorites.reconcile(previous)
        val oldMeta=contactMeta.filterKeys{n->previous.any{it.number==n}}
        val oldRouting=routing.reconcile(previous)
        scope.launch {
            try {
                val clean=if(added)withContext(Dispatchers.IO){runCatching{
                    (favoriteStore?.write(oldFavorites)?:true) &&
                    (contactStore?.write(oldMeta)?:true) &&
                    (routingStore?.write(oldRouting)?:true)
                }.getOrDefault(false)}else true
                if(!clean){
                    warning="Could not reconcile saved preferences. Your number has not been added."
                    return@launch
                }
                val ok=withContext(Dispatchers.IO){runCatching{store.write(next)}.getOrDefault(false)}
                if(!ok){warning="Could not save the change. Try again.";return@launch}
                lines=next
                val updated=oldFavorites.reconcile(next).let { pref ->
                    if(addRequested && next.any{it.number==savedNumber}) pref.copy(order=(pref.order+savedNumber).distinct()) else pref
                }
                val safeMeta=oldMeta.filterKeys{n->next.any{it.number==n}}
                val safeRouting=oldRouting.reconcile(next)
                favorites=updated;contactMeta=safeMeta;routing=safeRouting
                val failed=mutableListOf<String>()
                if(favoritesReady&&(removed||updated!=oldFavorites)) {
                    val saved=withContext(Dispatchers.IO){runCatching{favoriteStore?.write(updated)?:true}.getOrDefault(false)}
                    if(!saved){favoritesReady=false;failed+="favorites"}
                }
                if(contactsMetaReady&&removed) {
                    val saved=withContext(Dispatchers.IO){runCatching{contactStore?.write(safeMeta)?:true}.getOrDefault(false)}
                    if(!saved){contactsMetaReady=false;failed+="contact details"}
                }
                if(routingReady&&removed) {
                    val saved=withContext(Dispatchers.IO){runCatching{routingStore?.write(safeRouting)?:true}.getOrDefault(false)}
                    if(!saved){routingReady=false;failed+="line preferences"}
                }
                warning=if(failed.isEmpty())"" else
                    "Saved number changed, but ${failed.joinToString()} could not be saved. Reopen Phone before adding numbers."
                dialog=""
                if(addRequested && addingFavorite){addingFavorite=false;showingFavorites=true;tab=0}
            } finally {busy=false}
        }
    }
    fun changeFavorites(next:FavoriteState) {
        if(!favoritesReady || busy) { warning="Favorite preferences are not available yet.";return }
        val safe=next.reconcile(lines)
        busy=true
        scope.launch {
            val ok=withContext(Dispatchers.IO){runCatching{favoriteStore?.write(safe)?:true}.getOrDefault(false)}
            if(ok){favorites=safe;warning=""}else warning="Could not save favorite preferences. Try again."
            busy=false
        }
    }
    fun saveContactMeta(number:String,record:ContactMeta) {
        val valid=record.validated()
        if(valid==null) {warning="Check the contact details and try again.";return}
        if(!contactsMetaReady || busy || lines.none{it.number==number}) {warning="Local contact details are not available.";return}
        val previous=contactMeta[number]
        if(valid.preferredLineKey.isNotBlank() && valid.preferredLineKey!=previous?.preferredLineKey &&
            availableLines.none{it.contactKey()==valid.preferredLineKey}) {
            warning="The preferred calling line is no longer available.";return
        }
        val next=contactMeta+(number to valid)
        busy=true
        scope.launch{
            val ok=withContext(Dispatchers.IO){runCatching{contactStore?.write(next)?:true}.getOrDefault(false)}
            if(ok){contactMeta=next;warning=""} else warning="Could not save local contact details."
            busy=false
        }
    }
    fun saveLocalProfile(profile:LocalPhoneProfile) {
        val valid=profile.validated()
        if(valid==null || !contactsMetaReady || busy){warning="Check My Card details and try again.";return}
        busy=true
        scope.launch {
            val ok=withContext(Dispatchers.IO){runCatching{contactStore?.writeProfile(valid)?:true}.getOrDefault(false)}
            if(ok){localProfile=valid;warning=""}else warning="Could not save My Card."
            busy=false
        }
    }
    val palette=phonePalette()
    fun goTo(i:Int) {
        focusManager.clearFocus(force=true)
        (toolsTrail+toolsPage).filter{it.isNotBlank()}.forEach{pageStates.removeState("tool:$it")}
        pageStates.removeState("search")
        pageStates.removeState("history-detail")
        pageStates.removeState("contact-detail")
        inWorkflow=false
        detailNumber=null
        contactNumber=null
        showingFavorites=false
        showingRecents=false
        showingSearch=false
        toolsPage="";toolsTrail=arrayListOf();toolsTrailNumbers=arrayListOf();toolsTrailDetails=arrayListOf();voicemailDetail=false;safetyNumber=""
        if(i!=2) addingFavorite=false
        tab=i
        warning=""
        draftFeedback=null
        restoreEditorOnClose=false
    }
    fun openTool(page:String,initial:String="") {
        // Tool sheets/pages are a layer over the invoking screen; closing them returns
        // to the actual contact/detail/recents/keypad context instead of losing it.
        focusManager.clearFocus(force=true)
        toolsTrail=arrayListOf();toolsTrailNumbers=arrayListOf();toolsTrailDetails=arrayListOf()
        inWorkflow=false
        pageStates.removeState("tool:$page")
        toolsPage=page;voicemailDetail=false
        safetyNumber=initial;warning=""
    }
    fun pushTool(page:String,initial:String=""){
        if(toolsPage.isBlank()){openTool(page,initial);return}
        if(page==toolsPage)return
        focusManager.clearFocus(force=true)
        // A link back to an existing parent returns to that route rather than making
        // an Account→Settings→Account loop.
        val existing=toolsTrail.lastIndexOf(page)
        if(existing>=0){
            pageStates.removeState("tool:$toolsPage")
            for(p in toolsTrail.drop(existing+1))pageStates.removeState("tool:$p")
            toolsPage=page;safetyNumber=toolsTrailNumbers.getOrNull(existing).orEmpty()
            toolsTrail=ArrayList(toolsTrail.take(existing))
            toolsTrailNumbers=ArrayList(toolsTrailNumbers.take(existing))
            voicemailDetail=toolsTrailDetails.getOrNull(existing)?:false
            toolsTrailDetails=ArrayList(toolsTrailDetails.take(existing))
            inWorkflow=false;warning="";return
        }
        pageStates.removeState("tool:$page")
        inWorkflow=false
        toolsTrail=ArrayList(toolsTrail+toolsPage)
        toolsTrailNumbers=ArrayList(toolsTrailNumbers+safetyNumber)
        toolsTrailDetails=ArrayList(toolsTrailDetails+voicemailDetail)
        toolsPage=page;voicemailDetail=false;safetyNumber=initial;warning=""
    }
    fun closeTool(){
        focusManager.clearFocus(force=true)
        pageStates.removeState("tool:$toolsPage")
        inWorkflow=false
        toolsPage=toolsTrail.lastOrNull().orEmpty()
        toolsTrail=ArrayList(toolsTrail.dropLast(1))
        safetyNumber=toolsTrailNumbers.lastOrNull().orEmpty()
        toolsTrailNumbers=ArrayList(toolsTrailNumbers.dropLast(1))
        voicemailDetail=toolsTrailDetails.lastOrNull()?:false
        toolsTrailDetails=ArrayList(toolsTrailDetails.dropLast(1))
        warning=""
    }
    fun review(value:String=number,account:PhoneAccountHandle?=null,primary:String?=null) {
        val safe=DialRules.normalize(value)?:return
        val manualKey=account?.let{handle->availableLines.firstOrNull{it.handle==handle}?.contactKey() ?: ""}
            ?: if(tab==2 && selectedLineExplicit && primary==null) availableLines.firstOrNull{it.handle==selectedLine}?.contactKey().orEmpty() else null
        val local=primary?.takeIf{n->lines.any{it.number==n}} ?: safe.takeIf{n->lines.any{it.number==n}}
        val decision=resolveRouting(routing,local,local?.let{contactMeta[it]},availableLines.map{it.contactKey()}.toSet(),manualKey)
        val fromEditor=editorFocused && tab==2
        if(tab!=2 || toolsPage.isNotEmpty()) {goTo(2);number=value}
        else number=value
        if(readiness?.isDefault==true && !readiness.canCall) {
            draftFeedback="Enable calling permission before reviewing this call."
            return
        }
        if(readiness?.isDefault==true&&linesLoading){
            draftFeedback="Checking available calling lines. Review again shortly.";return
        }
        restoreEditorOnClose=false
        reviewStartedFromEditor=fromEditor
        if(fromEditor) focusManager.clearFocus(force=true)
        chosen=safe
        reviewedForCall=readiness?.isDefault==true
        reviewedLine=if(reviewedForCall) availableLines.firstOrNull{it.contactKey()==decision.lineKey}?.handle else null
        reviewedSystemLine=reviewedForCall&&availableLines.isEmpty()&&!linesUnavailable&&decision.reason=="Ask every time"
        reviewedContact=local
        routingReason=decision.reason
        if(reviewedForCall && reviewedLine==null && availableLines.size==1 && decision.reason=="Ask every time")
            reviewedLine=availableLines.first().handle
        draftFeedback=null
        dialog="dial"
    }
    fun contactReview(primary:String,target:String=primary) {
        review(target,primary=primary)
    }
    fun editSavedName(value:String) {
        val current=lines.firstOrNull{it.number==value}?:return
        chosen=current.number
        label=current.name
        addingFavorite=false
        dialog="save"
    }
    fun removeSaved(value:String) {
        if(lines.none{it.number==value}) return
        chosen=value
        addingFavorite=false
        // Called only by the contact view's explicit local-delete confirmation.
        persist(lines.filterNot{it.number==value})
    }
    fun openContact(value:String) {
        if(lines.any{it.number==value}){
            focusManager.clearFocus(force=true)
            pageStates.removeState("contact-detail");contactNumber=value
        }
    }
    fun openHistory(value:String) {
        if(nativeCalls.orEmpty().any{it.number==value && DialRules.normalize(it.number)==it.number}){
            focusManager.clearFocus(force=true)
            pageStates.removeState("history-detail");detailNumber=value
        }
    }
    fun openRecents() {
        goTo(0);showingRecents=true
    }
    fun openSearch(query:String="",filter:Int=0) {
        pageStates.removeState("search")
        initialQuery=query.take(256)
        initialSearchFilter=filter
        showingSearch=true
        warning=""
    }
    fun saveNumber(value:String=number) {
        val safe=DialRules.normalize(value)?:return
        if(!readable || busy) return
        focusManager.clearFocus(force=true)
        // A save editor is a child of its invoking screen. Do not replace an unrelated
        // keypad draft when saving from history or a contact.
        chosen=safe
        label=lines.find{it.number==safe}?.name.orEmpty()
        dialog="save"
    }
    fun openMessage(value:String) {
        if(messageDraft?.invoke(value)!=true) warning="No compatible messaging composer is available."
    }
    val voicemailLine=availableLines.firstOrNull{it.handle==selectedLine} ?: availableLines.firstOrNull{it.contactKey()==routing.defaultLineKey}
        ?: availableLines.singleOrNull()
    val voicemail=voicemailLine?.voicemail?.takeIf{DialRules.normalize(it)==it}
    fun cancelSave(){if(!busy){dialog="";addingFavorite=false;warning=""}}
    BackHandler(enabled=dialog=="save" || toolsPage.isNotEmpty() || detailNumber!=null || contactNumber!=null || showingSearch || showingRecents || showingFavorites) {
        when {
            dialog=="save"->cancelSave()
            toolsPage=="voicemail" && voicemailDetail->voicemailDetail=false
            toolsPage.isNotBlank()->closeTool()
            detailNumber!=null->detailNumber=null
            contactNumber!=null->contactNumber=null
            showingSearch->showingSearch=false
            showingRecents->showingRecents=false
            else->showingFavorites=false
        }
    }
    val currentDetail=nativeCalls?.firstOrNull{it.number==detailNumber}?.let { entry ->
        lines.firstOrNull{it.number==entry.number}?.let { local -> entry.copy(title=local.name,initials=local.name.take(1).uppercase(),contact=true) } ?: entry
    }
    val currentContact=lines.firstOrNull{it.number==contactNumber}
    val visibleKey=when{
        dialog=="save"->"save-number"
        toolsPage.isNotBlank()->"tool:$toolsPage"
        currentDetail!=null->"history-detail"
        currentContact!=null->"contact-detail"
        showingSearch->"search"
        showingRecents->"recents"
        showingFavorites->"favorites"
        tab==0->"home"
        tab==2->"keypad"
        else->"contacts"
    }
    Scaffold(containerColor=palette.page,topBar={
        // Real Telecom calls are still handled by the independent InCallService activity.
        // If a call remains active while navigating account or editors, keep the genuine
        // return affordance available without replacing a local form or synthesizing a call.
        if(returnToCall!=null&&(inWorkflow||(visibleKey!="home"&&visibleKey!="keypad"))){
            Surface(color=palette.card,modifier=Modifier.fillMaxWidth().statusBarsPadding().displayCutoutPadding()){
                TextButton(onClick=returnToCall,modifier=Modifier.fillMaxWidth()) {Text("Return to call")}
            }
        }
    },bottomBar={if(dialog!="save" && !inWorkflow && detailNumber==null && contactNumber==null && !showingSearch && (toolsPage.isEmpty() || toolsPage=="voicemail" && !voicemailDetail&&toolsTrail.isEmpty())) PhoneNavigation(tab,::goTo)}) { insets ->
        pageStates.SaveableStateProvider(visibleKey) {
        PhoneSoftEntry(visibleKey,allowMotion=returnToCall==null&&dialog.isBlank()) {
        when {
            dialog=="save" -> PhoneAccountTheme {
                val next=DialRules.saved(lines,chosen,label)
                PhoneSaveNumberPage(chosen,label,lines.any{it.number==chosen},lines.size>=DialRules.capacity&&lines.none{it.number==chosen},
                    busy,warning,onName={label=it;warning=""},onSave={if(next!=null)persist(next)},
                    canSave=next!=null&&readable,onBack=::cancelSave,modifier=Modifier.fillMaxSize().padding(insets).imePadding())
            }
            toolsPage in setOf("menu","account","my-card","permissions","privacy","appearance","account-info")->PhoneAccountTheme {
            when{
            toolsPage=="menu" -> PhoneMenuPage(readiness,::closeTool,onOpen={destination->
                when(destination){
                    "contacts"->goTo(1)
                    "keypad"->goTo(2)
                    "recents"->openRecents()
                    "favorites"->{goTo(0);showingFavorites=true}
                    "search"->{goTo(0);openSearch()}
                    else->pushTool(destination)
                }
            },modifier=Modifier.fillMaxSize().padding(insets).imePadding())
            toolsPage=="account" -> PhoneAccountPage(localProfile,contactsMetaReady,readiness,availableLines,
                linesLoading||linesUnavailable,onBack=::closeTool,onOpen={pushTool(it)},modifier=Modifier.fillMaxSize().padding(insets).imePadding())
            toolsPage=="my-card" -> PhoneMyCardPage(localProfile,contactsMetaReady,busy,warning,
                onSave=::saveLocalProfile,onBack=::closeTool,modifier=Modifier.fillMaxSize().padding(insets).imePadding())
            toolsPage=="permissions" -> PhonePermissionPage(readiness,roleStatus,requestRole,requestCalling,requestHistory,stopHistory,
                requestNotifications,requestFullScreen,requestRoleInfo,requestRoleHelp,::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
            toolsPage=="privacy" -> PhonePrivacyPage(readiness,{pushTool(it)},::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
            toolsPage=="appearance" -> PhoneAppearancePage(interaction,interactionReady,interactionBusy||resetBusy,warning,
                ::changeInteraction,{pushTool(it)},::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
            toolsPage=="account-info" -> PhoneAccountInfoPage(::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
            else->Unit
            }
            }
            toolsPage in setOf("settings","recordings","forwarding","wifi","quick","sounds","accessibility","spam-settings","about","diagnostics","advanced","sim-network","sip","blocked-settings")->PhoneSettingsTheme(toolsPage){
                when {
                    toolsPage=="settings"->PhoneSettings(readiness,availableLines,localProfile,
                        onOpen={route->pushTool(if(route=="blocked")"blocked-settings" else route)},onBack=::closeTool,
                        modifier=Modifier.fillMaxSize().padding(insets).imePadding(),linesUnavailable=linesLoading||linesUnavailable)
                    toolsPage=="recordings"->PhoneRecordings(onBack=::closeTool,onHistory=::openRecents,
                        modifier=Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="forwarding"->PhoneForwardingSettings(availableLines,::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="wifi"->PhoneWifiCallingSettings(availableLines,::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="quick"->PhoneQuickResponses(::closeTool,Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="sounds"||toolsPage=="accessibility"->PhoneAudioAccessibility(accessibility=toolsPage=="accessibility",
                        state=interaction,onChange=::changeInteraction,onBack=::closeTool,modifier=Modifier.fillMaxSize().padding(insets).imePadding(),
                        warning=if(!interactionReady)"Local interaction settings unavailable." else warning)
                    toolsPage=="spam-settings"->PhoneSpamSettings(onBack=::closeTool,onOpenBlocked={pushTool("blocked-settings")},
                        onOpenManualFlags={pushTool("safety")},history=nativeCalls,modifier=Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="about"->PhoneAbout(onBack=::closeTool,onDiagnostics={pushTool("diagnostics")},modifier=Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="advanced"->PhoneAdvancedSettings(historyAvailable=readiness?.canReadHistory==true&&nativeCalls!=null&&exportHistory!=null,
                        historyCount=nativeCalls?.size?:0,onBack=::closeTool,onSip={pushTool("sip")},onSimNetwork={pushTool("sim-network")},
                        onDiagnostics={pushTool("diagnostics")},onExportHistory={
                            if(readiness?.canReadHistory==true&&nativeCalls!=null)exportHistory?.invoke(phoneHistoryCsv(nativeCalls))
                            else warning="Call history export unavailable."
                        },onExportSettings=::exportLocalSettings,onReset=::resetLocalSettings,resetBusy=resetBusy,
                        feedback=listOf(warning,exportFeedback).filter{it.isNotBlank()}.joinToString("\n"),
                        modifier=Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="sim-network"->PhoneSimNetwork(availableLines,routing,readiness?.isDefault==true&&readiness.canCall,
                        onCallingLines={pushTool("lines")},onBack=::closeTool,modifier=Modifier.fillMaxSize().padding(insets).imePadding(),
                        warning=if(linesLoading)"Checking Android calling accounts."else if(linesUnavailable)"Android calling accounts could not be read."else warning)
                    toolsPage=="sip"->PhoneSipSettings(
                        routingLabel=if(routing.defaultLineKey.isBlank())"Ask every time" else availableLines.firstOrNull{it.contactKey()==routing.defaultLineKey}?.label?:"Previously selected line unavailable",
                        onBack=::closeTool,onRouting={pushTool("lines")},modifier=Modifier.fillMaxSize().padding(insets).imePadding())
                    toolsPage=="blocked-settings"->PhoneBlockedNumbers(onBack=::closeTool,modifier=Modifier.fillMaxSize().padding(insets).imePadding(),initialNumber=safetyNumber,saved=lines,settingsStyle=true)
                    toolsPage=="diagnostics"->PhoneAboutDiagnostics(diagnostics=true,
                        readiness=readiness,lineCount=if(linesUnavailable||linesLoading||readiness?.canCall!=true)null else availableLines.size,onBack=::closeTool,onSettings={requestRoleInfo?.invoke()},
                        modifier=Modifier.fillMaxSize().padding(insets).imePadding(),setup={
                            if(readiness!=null)PhoneSetupCard(readiness,roleStatus,requestRole,requestCalling,requestHistory,
                                requestNotifications,requestFullScreen,requestRoleInfo=requestRoleInfo,requestRoleHelp=requestRoleHelp)
                        })
                    else->Unit
                }
            }
            toolsPage=="voicemail"->PhoneVoicemail(
                lines=availableLines,history=nativeCalls,saved=lines,ready=readiness?.isDefault==true && readiness.canCall,
                detail=voicemailDetail,onDetail={voicemailDetail=it},onBack=::closeTool,
                onCarrier={line->line.voicemail?.let{review(it,line.handle)}},onCall={contactReview(it)},onMessage=::openMessage,
                onContact={n->if(lines.any{it.number==n}){goTo(1);openContact(n)}else saveNumber(n)},
                onSettings={pushTool("lines")},modifier=Modifier.fillMaxSize().padding(insets).imePadding(),onSubpageChanged={inWorkflow=it})
            toolsPage=="lines"->PhoneCallingLines(availableLines,lines,contactMeta,routing,
                readiness?.isDefault==true && readiness.canCall,onChange=::changeRouting,onSaveMeta=::saveContactMeta,
                onBack=::closeTool,onNetworkSettings={if(toolsTrail.lastOrNull()=="sim-network")closeTool() else pushTool("sim-network")},modifier=Modifier.fillMaxSize().padding(insets).imePadding(),
                warning=if(!routingReady)"Calling line preferences unavailable."
                    else if(linesLoading)"Checking Android calling accounts."
                    else if(linesUnavailable)"Android calling accounts could not be read."else warning)
            toolsPage=="blocked"->PhoneBlockedNumbers(onBack=::closeTool,
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),initialNumber=safetyNumber,saved=lines)
            toolsPage=="safety"->PhoneCallerSafety(onBack=::closeTool,onOpenBlocked={n->pushTool("blocked",n)},
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),history=nativeCalls,initialReport=safetyNumber)
            detailNumber!=null && currentDetail!=null -> PhoneHistoryDetail(
                entry=currentDetail,calls=nativeCalls,onBack={detailNumber=null},
                onCall={contactReview(it)},onMessage=::openMessage,onBlock={openTool("blocked",it)},onReport={openTool("safety",it)},onContact={value->if(lines.any{it.number==value}){detailNumber=null;openContact(value)}else saveNumber(value)},modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning
            )
            contactNumber!=null && currentContact!=null -> PhoneContactDetail(
                line=currentContact,meta=contactMeta[currentContact.number]?:ContactMeta(),
                favorite=currentContact.number in favorites.order,history=nativeCalls,availableLines=availableLines,
                onBack={contactNumber=null},onFavorite={
                    val n=currentContact.number
                    changeFavorites(favorites.copy(order=if(n in favorites.order) favorites.order.filterNot{it==n} else favorites.order+n))
                },
                onEditName={editSavedName(currentContact.number)},onSaveMeta={saveContactMeta(currentContact.number,it)},
                onCall={contactReview(currentContact.number,it)},onMessage=::openMessage,
                onEmail={if(emailDraft?.invoke(it)!=true) warning="No compatible email composer is available."},
                onCalendar={date,name->if(calendarDraft?.invoke(date,name)!=true) warning="No compatible calendar composer is available."},
                onShare={line,meta->if(shareContact?.invoke(line,meta)!=true) warning="No compatible share chooser is available."},
                onRemove={removeSaved(currentContact.number)},onHistory=::openHistory,onBlock={openTool("blocked",it)},
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning
            )
            showingSearch -> PhoneSearch(lines=lines,favorites=favorites,calls=nativeCalls,
                onBack={showingSearch=false},onCall={contactReview(it)},onMessage=::openMessage,onContact={openContact(it.number)},
                onInfo={openHistory(it.number)},modifier=Modifier.fillMaxSize().padding(insets).imePadding(),
                initialQuery=initialQuery,initialFilter=initialSearchFilter,metadata=contactMeta,warning=warning)
            showingRecents -> PhoneRecentCalls(calls=nativeCalls,onBack={showingRecents=false},
                onSearch={openSearch(filter=2)},onKeypad={goTo(2)},onCall={contactReview(it)},onInfo={openHistory(it.number)},
                onSave={saveNumber(it)},onBlock={openTool("blocked",it)},modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning)
            showingFavorites -> PhoneFavorites(
                lines=lines,state=favorites,history=nativeCalls,voicemailLabel=if(voicemail!=null) voicemailLine?.label else null,
                onChange=::changeFavorites,onBack={showingFavorites=false},
                onAddByDial={goTo(2);addingFavorite=true},onCall={contactReview(it)},onMessage=::openMessage,
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning,onSubpageChanged={inWorkflow=it}
            )
            tab==0 -> HomeDashboard(
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),
                lines=lines,readable=readable,warning=warning,roleStatus=roleStatus,favoriteNumbers=favorites.order,
                readiness=readiness,requestDefault=requestRole,requestRoleInfo=requestRoleInfo,requestRoleHelp=requestRoleHelp,requestCalling=requestCalling,
                requestHistory=requestHistory,requestNotifications=requestNotifications,
                requestFullScreen=requestFullScreen,nativeCalls=nativeCalls,historyLoading=historyLoading,
                onKeypad={goTo(2)},onContacts={goTo(1)},onUseNumber={contactReview(it)},onSaveNumber={saveNumber(it)},
                onFavorites={showingFavorites=true},onHistory=::openHistory,onRecentCalls=::openRecents,
                onSearch={openSearch(it)},onVoicemail={openTool("voicemail")},onCallingLines={openTool("lines")},
                onBlocked={openTool("blocked",it)},onSafety={openTool("safety",it)},onSettings={openTool("settings")},returnToCall=returnToCall,
                flaggedNumbers=flaggedNumbers,onAccount={openTool("account")},onMenu={openTool("menu")},onPermissions={openTool("permissions")}
            )
            tab==2 -> PhoneKeypad(
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),number=number,
                onNumber={number=it;warning="";draftFeedback=null},feedback=draftFeedback,warning=warning,
                editorFocus=editorFocus,onEditorFocus={editorFocused=it},saved=lines,history=nativeCalls,
                lines=availableLines,selectedLine=selectedLine,onLine={handle->selectedLine=handle;selectedLineExplicit=true},
                canReview=normalized!=null && (readiness?.isDefault!=true || readiness?.canCall==true&&!linesLoading),
                direct=readiness?.isDefault==true,canSave=readable && normalized!=null && !busy,
                onDigit={key->if(editorFocused) focusManager.clearFocus(force=true);if(number.length<80){number+=key};draftFeedback=null;warning=""},
                onLongDigit={key->
                    if(editorFocused) focusManager.clearFocus(force=true)
                    when(key) {
                        "0" -> if(number.isEmpty()){number="+";draftFeedback=null;warning=""}
                            else draftFeedback="The international prefix belongs at the start of the number."
                        "1" -> if(voicemail!=null) {
                            selectedLine=voicemailLine?.handle
                            number=voicemail
                            review(voicemail,voicemailLine?.handle)
                        } else openTool("voicemail")
                        else -> {
                            val target=key.toIntOrNull()?.let{favorites.speed[it]}
                            if(target!=null && lines.any{it.number==target}) {number=target;contactReview(target)}
                            else draftFeedback="No speed dial assigned to $key. Open Favorites to assign it."
                        }
                    }
                },
                onDelete={if(editorFocused) focusManager.clearFocus(force=true);number=number.dropLast(1);warning="";draftFeedback=if(number.isEmpty()) "Phone number cleared." else null},
                onClear={number="";warning="";draftFeedback="Phone number cleared."},
                onReview={review()},onSave={saveNumber()},onSuggestion={number=it;draftFeedback=null;warning=""},onCallingLines={openTool("lines")},interaction=interaction,
                onSubpageChanged={inWorkflow=it},
                setup={
                    if(returnToCall!=null) TextButton(onClick=returnToCall){Text("Return to call")}
                    if(readiness!=null) PhoneSetupCard(readiness,roleStatus,requestRole,requestCalling,
                        requestHistory,requestNotifications,requestFullScreen,forKeypad=true,requestRoleInfo=requestRoleInfo,requestRoleHelp=requestRoleHelp,compactReview={openTool("permissions")})
                }
            )
            else -> PhoneContacts(lines=lines,favorites=favorites,metadata=contactMeta,profile=localProfile,
                onOpen=::openContact,onCall={contactReview(it)},onAdd={goTo(2)},onProfile=::saveLocalProfile,
                onSearch={openSearch(it,1)},onRemove=::removeSaved,onUse={goTo(2);number=it},
                onOpenProfile={openTool("my-card")},onSubpageChanged={inWorkflow=it},
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning)
        }
        }
        }
    }
    when(dialog) {
        "dial" -> PhoneSheet(onDismissRequest={cancelDial()},title={Text("Check the number")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                val spoken = chosen.map { if (it == '+') "plus" else it.toString() }.joinToString(", ")
                Text(chosen, modifier=Modifier.clearAndSetSemantics { contentDescription="Number: $spoken" })
                if(localWarning) Text("You marked this number for a private spam warning. This is not a verified spam classification.",color=palette.danger)
                Text(if(reviewedForCall) "Call this exact number using Android Telecom. Carrier service is required." else "Grapsee is not your default phone app. This hands the reviewed number to the current system dialer.")
                if(reviewedForCall) {
                    Text(routingReason)
                    if(availableLines.isEmpty()){
                        Text(when{linesLoading->"Checking available calling lines."
                            linesUnavailable->"Android could not supply calling accounts. You may explicitly let Android choose."
                            else->"No calling line is listed by Android. You may explicitly let Android choose."})
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            RadioButton(selected=reviewedSystemLine,onClick={reviewedSystemLine=true;reviewedLine=null;routingReason="Android-managed calling line"},enabled=!linesLoading,modifier=Modifier.semantics{contentDescription="Let Android choose"})
                            Text("Let Android choose",Modifier.weight(1f))
                        }
                    }
                    availableLines.forEach{line->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            RadioButton(selected=reviewedLine==line.handle,onClick={reviewedLine=line.handle;reviewedSystemLine=false;routingReason="Selected calling line"})
                            Text(line.label,Modifier.weight(1f))
                        }
                    }
                }
            }},
            confirmButton={TextButton(enabled=!reviewedForCall || !linesLoading&&(reviewedLine!=null&&availableLines.any{it.handle==reviewedLine}||reviewedSystemLine&&availableLines.isEmpty()),onClick={
                reviewStartedFromEditor = false
                dialog = ""
                val n = DialRules.normalize(chosen)
                val accepted = n!=null && if(reviewedForCall) {
                    val account=reviewedLine
                    if(account!=null) availableLines.any{it.handle==account} && directLineCall?.invoke(n,account)==true
                    else reviewedSystemLine&&availableLines.isEmpty()&&directCall?.invoke(n)==true
                } else handoff(n)
                if (!accepted) {
                    warning = if(reviewedForCall) "Calling is unavailable. Check the default phone role, calling permission and carrier service." else HANDOFF_UNAVAILABLE_WARNING
                } else {
                    // A later successful handoff should not leave the previous failure visible.
                    warning = ""
                    val local=reviewedContact
                    val key=availableLines.firstOrNull{it.handle==reviewedLine}?.contactKey()
                    if(reviewedForCall && routingReady && local!=null && key!=null && lines.any{it.number==local}){
                        val next=routing.rememberConfirmed(local,key,availableLines.map{it.contactKey()}.toSet())
                        if(next!=routing) changeRouting(next)
                    }
                }
                reviewedContact=null;reviewedLine=null;reviewedSystemLine=false
            }){Text(if(reviewedForCall) "Call number" else "Open phone app")}},
            dismissButton={TextButton(onClick={cancelDial()}){Text("Cancel")}})
        "remove" -> PhoneSheet(onDismissRequest={if(!busy) dialog=""},title={Text("Remove saved number?")},text={Text(chosen+" will be removed from this app only.")},
            confirmButton={TextButton(onClick={persist(lines.filterNot{it.number==chosen})},enabled=!busy){Text("Remove")}},
            dismissButton={TextButton(onClick={dialog=""},enabled=!busy){Text("Cancel")}})
    }
}
