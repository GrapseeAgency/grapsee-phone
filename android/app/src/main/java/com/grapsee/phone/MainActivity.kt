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
    private var active = false
    private var historyObserver: AutoCloseable? = null
    private val handler = Handler(Looper.getMainLooper())
    private val refreshWhileVisible = object : Runnable {
        override fun run() {
            if (!active) return
            if (computeReadiness() != readiness) refreshReadiness()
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

    private fun refreshReadiness() {
        readiness=computeReadiness()
        if(!readiness.isDefault && choices.getBoolean("history-enabled",false)) {
            choices.edit().putBoolean("history-enabled",false).apply()
        }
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
        choices.edit().putBoolean("history-enabled",false).apply()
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

    override fun onResume() {
        super.onResume()
        active=true
        refreshReadiness()
        handler.removeCallbacks(refreshWhileVisible)
        handler.postDelayed(refreshWhileVisible,2000L)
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
                val version = refreshVersion
                val state = readiness
                LaunchedEffect(state.canReadHistory,version) {
                    historyLoading=state.canReadHistory
                    if(state.canReadHistory) {
                        val result=withContext(Dispatchers.IO) { runCatching { PhoneHistory.read(this@MainActivity) }.getOrNull() }
                        calls=if(wantsHistory()) result else null
                    } else calls=null
                    historyLoading=false
                }
                LaunchedEffect(state.isDefault,state.canCall,version) {
                    val actual=if(state.isDefault && state.canCall) withContext(Dispatchers.IO) {
                        PhoneRole.availableLines(this@MainActivity)
                    } else emptyList()
                    callLines=if(PhoneRole.isDefault(this@MainActivity)&&PhoneRole.canPlaceCall(this@MainActivity)) actual else emptyList()
                }
                PhoneHome(remember { LineStore(applicationContext) }, favoriteStore=remember{FavoriteStore(applicationContext)},readiness=state,
                    requestRole=::requestRole, requestRoleInfo=::openPhoneAppInfo, requestRoleHelp=::openRestrictedSettingsHelp, requestCalling=::requestCallPermission,
                    requestHistory=::requestHistoryPermission, stopHistory=::stopHistory, requestNotifications=::requestNotifications,
                    requestFullScreen=::requestFullScreen, nativeCalls=if(state.canReadHistory) calls else null, historyLoading=historyLoading,roleStatus=roleStatus,
                    inboundDraft=seed, inboundVersion=seedVersion,
                    availableLines=if(state.isDefault && state.canCall) callLines else emptyList(),
                    messageDraft=::openMessageDraft,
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
internal fun PhoneHome(store: Lines, favoriteStore:FavoriteStore?=null,
    readiness: DialerReadiness? = null, requestRole: (() -> Unit)? = null,
    requestRoleInfo: (() -> Unit)? = null, requestRoleHelp: (() -> Unit)? = null,
    requestCalling: (() -> Unit)? = null, requestHistory: (() -> Unit)? = null, stopHistory: (() -> Unit)? = null,
    requestNotifications: (() -> Unit)? = null, requestFullScreen: (() -> Unit)? = null,
    nativeCalls: List<DisplayCall>? = null, historyLoading:Boolean=false,roleStatus:String="", inboundDraft: String? = null, inboundVersion: Int = 0,
    availableLines:List<AvailableLine> = emptyList(), messageDraft:((String)->Boolean)?=null,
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
    var selectedLine by rememberSaveable { mutableStateOf<PhoneAccountHandle?>(null) }
    var reviewedLine by rememberSaveable { mutableStateOf<PhoneAccountHandle?>(null) }
    var readable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf("") }
    var warning by remember { mutableStateOf("") }
    var draftFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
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
            dialog=""
            draftFeedback="Phone setup changed. Review the number again."
        }
    }
    LaunchedEffect(availableLines) {
        if(selectedLine!=null && availableLines.none{it.handle==selectedLine}) selectedLine=null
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
    LaunchedEffect(inboundVersion) {
        if (inboundVersion > handledSeed && inboundDraft != null) {
            handledSeed=inboundVersion
            number=inboundDraft
            detailNumber=null
            showingFavorites=false
            addingFavorite=false
            tab=2
            dialog=""
            draftFeedback=null
            warning=""
        }
    }
    LaunchedEffect(dialog, tab, restoreEditorOnClose) {
        if (dialog.isEmpty() && tab == 2 && restoreEditorOnClose) {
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
            readable=true
        }.onFailure { warning = "Saved numbers could not be loaded. Your existing list has not been changed." }
    }
    fun cancelDial() {
        restoreEditorOnClose = reviewStartedFromEditor
        reviewStartedFromEditor = false
        reviewedLine=null
        dialog = ""
        draftFeedback = "Handoff canceled. Your number is still on the keypad."
    }
    fun persist(next: List<SavedLine>) {
        if (!readable || busy) return
        busy = true
        val addRequested=addingFavorite
        val savedNumber=chosen
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { store.write(next) }.getOrDefault(false) }
            if (ok) {
                lines=next
                val updated=favorites.reconcile(next).let { pref ->
                    if(addRequested && next.any{it.number==savedNumber}) pref.copy(order=(pref.order+savedNumber).distinct()) else pref
                }
                if(favoritesReady) {
                    val prefOk=withContext(Dispatchers.IO) {runCatching {favoriteStore?.write(updated) ?: true}.getOrDefault(false)}
                    if(prefOk) { favorites=updated; warning="" }
                    else { favorites=favorites.reconcile(next); warning="Saved number changed, but favorite preferences could not be saved." }
                } else warning=""
                dialog=""
                if(addRequested && addingFavorite) { addingFavorite=false; showingFavorites=true; tab=0 }
            } else { dialog = ""; warning = "Could not save the change. Try again." }
            busy = false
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
    val palette=phonePalette()
    fun goTo(i:Int) {
        focusManager.clearFocus(force=true)
        detailNumber=null
        showingFavorites=false
        if(i!=2) addingFavorite=false
        tab=i
        warning=""
        draftFeedback=null
        restoreEditorOnClose=false
    }
    fun review(value:String=number) {
        val safe=DialRules.normalize(value)?:return
        val fromEditor=editorFocused && tab==2
        if(tab!=2) {goTo(2);number=value}
        else number=value
        if(readiness?.isDefault==true && !readiness.canCall) {
            draftFeedback="Enable calling permission before reviewing this call."
            return
        }
        restoreEditorOnClose=false
        reviewStartedFromEditor=fromEditor
        if(fromEditor) focusManager.clearFocus(force=true)
        chosen=safe
        reviewedForCall=readiness?.isDefault==true
        reviewedLine=if(reviewedForCall) selectedLine else null
        draftFeedback=null
        dialog="dial"
    }
    fun saveNumber(value:String=number) {
        val safe=DialRules.normalize(value)?:return
        if(!readable || busy) return
        if(tab!=2) goTo(2)
        number=value
        chosen=safe
        label=lines.find{it.number==safe}?.name.orEmpty()
        dialog="save"
    }
    fun openMessage(value:String) {
        if(messageDraft?.invoke(value)!=true) warning="No compatible messaging composer is available."
    }
    val voicemailLine=availableLines.firstOrNull{it.handle==selectedLine} ?: availableLines.singleOrNull()
    val voicemail=voicemailLine?.voicemail?.takeIf{DialRules.normalize(it)==it}
    BackHandler(enabled=detailNumber!=null || showingFavorites) {
        if(detailNumber!=null) detailNumber=null else showingFavorites=false
    }
    val currentDetail=nativeCalls?.firstOrNull{it.number==detailNumber}?.let { entry ->
        lines.firstOrNull{it.number==entry.number}?.let { local -> entry.copy(title=local.name,initials=local.name.take(1).uppercase(),contact=true) } ?: entry
    }
    Scaffold(containerColor=palette.page,bottomBar={if(detailNumber==null) PhoneNavigation(tab,::goTo)}) { insets ->
        when {
            detailNumber!=null && currentDetail!=null -> PhoneHistoryDetail(
                entry=currentDetail,calls=nativeCalls,onBack={detailNumber=null},
                onCall={review(it)},onMessage=::openMessage,onContact={saveNumber(it)},modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning
            )
            showingFavorites -> PhoneFavorites(
                lines=lines,state=favorites,history=nativeCalls,voicemailLabel=if(voicemail!=null) voicemailLine?.label else null,
                onChange=::changeFavorites,onBack={showingFavorites=false},
                onAddByDial={goTo(2);addingFavorite=true},onCall={review(it)},onMessage=::openMessage,
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),warning=warning
            )
            tab==0 -> HomeDashboard(
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),
                lines=lines,readable=readable,warning=warning,roleStatus=roleStatus,favoriteNumbers=favorites.order,
                readiness=readiness,requestDefault=requestRole,requestRoleInfo=requestRoleInfo,requestRoleHelp=requestRoleHelp,requestCalling=requestCalling,
                requestHistory=requestHistory,stopHistory=stopHistory,requestNotifications=requestNotifications,
                requestFullScreen=requestFullScreen,nativeCalls=nativeCalls,historyLoading=historyLoading,
                onKeypad={goTo(2)},onContacts={goTo(1)},onUseNumber={review(it)},onSaveNumber={saveNumber(it)},
                onFavorites={showingFavorites=true},onHistory={n->if(nativeCalls.orEmpty().any{it.number==n}) detailNumber=n}
            )
            tab==2 -> PhoneKeypad(
                modifier=Modifier.fillMaxSize().padding(insets).imePadding(),number=number,
                onNumber={number=it;warning="";draftFeedback=null},feedback=draftFeedback,warning=warning,
                editorFocus=editorFocus,onEditorFocus={editorFocused=it},saved=lines,history=nativeCalls,
                lines=availableLines,selectedLine=selectedLine,onLine={handle->selectedLine=handle},
                canReview=normalized!=null && (readiness?.isDefault!=true || readiness?.canCall==true),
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
                            review(voicemail)
                        } else draftFeedback="Voicemail is not available for the current calling line."
                        else -> {
                            val target=key.toIntOrNull()?.let{favorites.speed[it]}
                            if(target!=null && lines.any{it.number==target}) {number=target;review(target)}
                            else draftFeedback="No speed dial assigned to $key. Open Favorites to assign it."
                        }
                    }
                },
                onDelete={if(editorFocused) focusManager.clearFocus(force=true);number=number.dropLast(1);warning="";draftFeedback=if(number.isEmpty()) "Phone number cleared." else null},
                onClear={number="";warning="";draftFeedback="Phone number cleared."},
                onReview={review()},onSave={saveNumber()},onSuggestion={number=it;draftFeedback=null;warning=""},
                setup={
                    if(readiness!=null) PhoneSetupCard(readiness,roleStatus,requestRole,requestCalling,
                        requestHistory,requestNotifications,requestFullScreen,forKeypad=true,requestRoleInfo=requestRoleInfo,requestRoleHelp=requestRoleHelp)
                }
            )
            else -> Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).imePadding().padding(horizontal=22.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Saved numbers",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.semantics{heading()})
                Text("Numbers you choose to keep here. Your device contacts are never imported.")
                if(warning.isNotEmpty()) Text(warning,color=MaterialTheme.colorScheme.error)
                if(lines.isEmpty() && readable) OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(20.dp)) {
                    Text("No saved numbers yet",style=MaterialTheme.typography.titleMedium)
                    Text("Enter a number on the keypad, then give it a name.")
                    TextButton(onClick={goTo(2)}){Text("Open keypad")}
                } }
                lines.forEach { line -> OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                    Text(line.name,style=MaterialTheme.typography.titleMedium);Text(line.number)
                    Row {
                        TextButton(onClick={goTo(2);number=line.number}){Text("Use number")}
                        TextButton(onClick={chosen=line.number;dialog="remove"},enabled=!busy && readable){Text("Remove")}
                    }
                } } }
            }
        }
    }
    when(dialog) {
        "dial" -> PhoneSheet(onDismissRequest={cancelDial()},title={Text("Check the number")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                val spoken = chosen.map { if (it == '+') "plus" else it.toString() }.joinToString(", ")
                Text(chosen, modifier=Modifier.clearAndSetSemantics { contentDescription="Number: $spoken" })
                Text(if(reviewedForCall) "Call this exact number using Android Telecom. Carrier service is required." else "Grapsee is not your default phone app. This hands the reviewed number to the current system dialer.")
                if(reviewedForCall) availableLines.firstOrNull{it.handle==reviewedLine}?.let{Text("Calling line: "+it.label)}
            }},
            confirmButton={TextButton(onClick={
                reviewStartedFromEditor = false
                dialog = ""
                val n = DialRules.normalize(chosen)
                val accepted = n!=null && if(reviewedForCall) {
                    val account=reviewedLine
                    if(account!=null) availableLines.any{it.handle==account} && directLineCall?.invoke(n,account)==true
                    else directCall?.invoke(n)==true
                } else handoff(n)
                if (!accepted) {
                    warning = if(reviewedForCall) "Calling is unavailable. Check the default phone role, calling permission and carrier service." else HANDOFF_UNAVAILABLE_WARNING
                } else {
                    // A later successful handoff should not leave the previous failure visible.
                    warning = ""
                }
            }){Text(if(reviewedForCall) "Call number" else "Open phone app")}},
            dismissButton={TextButton(onClick={cancelDial()}){Text("Cancel")}})
        "save" -> PhoneSheet(onDismissRequest={if(!busy) dialog=""},title={Text("Save number")},text={Column {
            Text(chosen); OutlinedTextField(value=label,onValueChange={label=it},label={Text("Name")},singleLine=true)
            Text(if(lines.size>=DialRules.capacity && lines.none{it.number==chosen}) "Your list is full. Remove a number first." else "Up to 40 characters. Saving again updates the name.")
        }},confirmButton={val next=DialRules.saved(lines,chosen,label); TextButton(onClick={if(next!=null) persist(next)},enabled=next!=null && !busy){Text("Save")}},
            dismissButton={TextButton(onClick={dialog=""},enabled=!busy){Text("Cancel")}})
        "remove" -> PhoneSheet(onDismissRequest={if(!busy) dialog=""},title={Text("Remove saved number?")},text={Text(chosen+" will be removed from this app only.")},
            confirmButton={TextButton(onClick={persist(lines.filterNot{it.number==chosen})},enabled=!busy){Text("Remove")}},
            dismissButton={TextButton(onClick={dialog=""},enabled=!busy){Text("Cancel")}})
    }
}
