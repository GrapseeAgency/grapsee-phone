"""Check source-level project invariants. Does not simulate iOS or Android."""
from pathlib import Path
import json
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
def data(path): return (ROOT / path).read_text()
manifest = ET.fromstring(data('android/app/src/main/AndroidManifest.xml'))
assert {x.get('{http://schemas.android.com/apk/res/android}name') for x in manifest.findall('.//uses-permission')} == {
    'android.permission.CALL_PHONE', 'android.permission.READ_CALL_LOG',
    'android.permission.POST_NOTIFICATIONS', 'android.permission.USE_FULL_SCREEN_INTENT'
}, 'Unexpected requested Android permission'
ns = '{http://schemas.android.com/apk/res/android}'
assert manifest.find('application').get(ns+'allowBackup') == 'false'
assert [a.get(ns+'name') for a in manifest.findall('.//action')] == [
    'android.intent.action.MAIN', 'android.intent.action.DIAL', 'android.intent.action.DIAL', 'android.telecom.InCallService']
svc = manifest.find('application/service')
assert svc.get(ns+'permission') == 'android.permission.BIND_INCALL_SERVICE' and svc.get(ns+'exported') == 'true'
metadata={m.get(ns+'name'):m.get(ns+'value') for m in svc.findall('meta-data')}
assert metadata['android.telecom.IN_CALL_SERVICE_UI']=='true'
assert metadata['android.telecom.IN_CALL_SERVICE_CAR_MODE_UI']=='false'
main=manifest.find("application/activity[@"+ns+"name='.MainActivity']")
assert main.get(ns+'exported')=='true'
dial=[f for f in main.findall('intent-filter') if f.find("action[@"+ns+"name='android.intent.action.DIAL']") is not None]
assert len(dial)==2 and all(f.find("category[@"+ns+"name='android.intent.category.DEFAULT']") is not None for f in dial)
assert {f.find('data').get(ns+'scheme') if f.find('data') is not None else None for f in dial}=={None,'tel'}
assert manifest.find("application/activity[@"+ns+"name='.TelecomCallActivity']").get(ns+'exported') == 'false'
role = data('android/app/src/main/java/com/grapsee/phone/PhoneRole.kt')
history = data('android/app/src/main/java/com/grapsee/phone/PhoneHistory.kt')
assert 'if (!canPlaceCall(context) || DialRules.normalize(number) != number)' in role
assert 'ROLE_DIALER' in role and 'manager.placeCall(' in role
assert 'PhoneRole.isDefault(context)' in history and history.count('check(canRead(context))') >= 3
assert 'READ_CALL_LOG' in history and 'contentResolver.query' in history
# No installable Home design preview, sample names/number list or fictional call log.
assert not (ROOT / 'android/app/src/debug/AndroidManifest.xml').exists()
assert not list((ROOT / 'android/app/src').rglob('PhonePreviewActivity.kt'))
dashboard = data('android/app/src/main/java/com/grapsee/phone/PhoneDashboard.kt')
assert 'val source=nativeCalls?.map' in dashboard
for filename in ('android/app/src/main/java/com/grapsee/phone/PhoneDashboard.kt',
                 'android/app/src/main/java/com/grapsee/phone/MainActivity.kt',
                 'ios/GrapseePhone/PhoneHome.swift'):
    source = data(filename)
    assert not any(marker in source for marker in ('PhonePreview', 'Design preview', 'PreviewLines',
        'Example line', 'Example region', 'synthetic-home-ui', '555-0104', '12025550104')), filename
android = data('android/app/src/main/java/com/grapsee/phone/MainActivity.kt')
ios = data('ios/GrapseePhone/PhoneHome.swift')
assert android.count('Intent.ACTION_DIAL') == 1 and 'Intent.ACTION_CALL' not in android and 'if (PhoneRole.isDefault(this)) false else try' in android
assert 'Uri.fromParts("tel", number, null)' in android
assert 'PhoneHistory.observe(this)' in android and 'historyObserver?.close()' in android
assert 'PhoneRole.placeReviewedCall(this,number)' in android and 'rolePicker.launch(request)' in android
assert 'PhoneKeypad(' in android and 'PhoneHistoryDetail(' in android and 'PhoneFavorites(' in android
assert all(entry in android for entry in ('PhoneContacts(', 'PhoneContactDetail(', 'PhoneRecentCalls(', 'PhoneSearch('))
assert 'ContactMetaStore(applicationContext)' in android
# Account is an actual route, never the old avatar sheet. Substantial forms use
# native page navigation; call confirmation and live Telecom source stay separate.
assert 'onAccount={openTool("account")}' in android and 'PhoneAccountPage(' in android
assert all(name in android for name in ('PhoneMyCardPage(', 'PhonePermissionPage(', 'PhonePrivacyPage(', 'PhoneAppearancePage(', 'PhoneSaveNumberPage('))
assert 'pageStates.SaveableStateProvider(visibleKey)' in android and 'PhoneWorkflowSurface(' in data('android/app/src/main/java/com/grapsee/phone/PhoneWorkflowSurface.kt')
assert 'panel="profile"' not in dashboard and 'panel="menu"' not in dashboard
assert 'onMenu={openTool("menu")}' in android and 'PhoneMenuPage(' in android
assert 'panel = "Phone menu"' not in ios and 'private var phoneMenuPage: some View' in ios
assert 'System.getenv("GITHUB_SHA")' in data('android/app/build.gradle.kts')
assert 'openProfile: { openRootTool(.account) }' in ios and 'private func openRootTool(_ page: PhoneToolPage)' in ios and 'private var accountPage: some View' in ios
assert '.sheet(isPresented:$editing)' not in ios

assert 'Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI' in android
assert 'Intent.ACTION_SENDTO,Uri.fromParts("mailto",email,null)' in android
assert 'Intent.createChooser(send,"Share contact")' in android
for name in ('ContactMetaStore.kt','PhoneContacts.kt','PhoneContactDetail.kt','PhoneRecentCalls.kt','PhoneSearch.kt'):
    source=data('android/app/src/main/java/com/grapsee/phone/'+name)
    assert not any(marker in source for marker in ('PhonePreviewActivity','Example line','555-0104','Fictional entries'))
    assert 'ContactsContract' not in source

assert all(entry in android for entry in ('PhoneVoicemail(', 'PhoneCallingLines(', 'PhoneBlockedNumbers(', 'PhoneCallerSafety(', 'resolveRouting(', 'TelecomCallActivity.hasCalls('))
dialer = data('android/app/src/main/java/com/grapsee/phone/PhoneInCallService.kt')
call_screen = data('android/app/src/main/java/com/grapsee/phone/PhoneCallScreen.kt')
assert 'RealPhoneCallScreen(calls' in dialer and 'FLAG_SECURE' in dialer
assert 'call.answer(' in call_screen and 'call.disconnect()' in call_screen and 'call.conference(other)' in call_screen
block = data('android/app/src/main/java/com/grapsee/phone/PhoneBlockStore.kt')
assert 'PhoneRole.isDefault(context)' in block and 'canCurrentUserBlockNumbers(context)' in block
assert 'PhoneNumberUtils.isEmergencyNumber(number)' in block and 'BlockedNumbers.CONTENT_URI' in block
voice = data('android/app/src/main/java/com/grapsee/phone/PhoneVoicemail.kt')
assert 'it.callType==Calls.VOICEMAIL_TYPE' in voice and 'contentResolver.query' not in voice and 'VoicemailContract' not in voice
for name in ('PhoneCallScreen.kt','PhoneVoicemail.kt','PhoneBlockStore.kt','PhoneSafety.kt','PhoneCallingLines.kt','PhoneRoutingStore.kt'):
    assert not any(marker in data('android/app/src/main/java/com/grapsee/phone/'+name) for marker in ('555-0104','12025550104','Example line','PhonePreviewActivity'))
assert all(entry in android for entry in ('PhoneSettings(', 'PhoneRecordings(', 'PhoneForwardingSettings(', 'PhoneWifiCallingSettings(', 'PhoneQuickResponses(', 'PhoneAudioAccessibility(', 'PhoneSpamSettings(', 'PhoneInteractionStore(applicationContext)', 'LocalSpamWarnings(flagContext).shouldWarn('))
quick=data('android/app/src/main/java/com/grapsee/phone/QuickReplyStore.kt')
assert 'validQuickReply' in quick and 'SharedPreferences' in quick and 'call.reject(true,response)' in call_screen
assert 'call.cannedTextResponses' in call_screen and 'CAPABILITY_RESPOND_VIA_TEXT' in call_screen
network=data('android/app/src/main/java/com/grapsee/phone/PhoneNetworkSettings.kt')
assert 'ACTION_WIRELESS_SETTINGS' in network and 'ACTION_WIFI_SETTINGS' in network and 'FLAG_SYSTEM' in network
assert 'handleMmi(' not in network and 'sendUssdRequest(' not in network
recordings=data('android/app/src/main/java/com/grapsee/phone/PhoneSettings.kt')
assert 'MediaRecorder(' not in recordings and 'AudioRecord(' not in recordings
assert 'PhoneSettingsTheme(toolsPage)' in android
assert android.index('Scaffold(containerColor=palette.page') < android.index('PhoneSettingsTheme(toolsPage)')
assert 'measuredSettingsPalette' in dashboard and '0xFFF8F7F3' in dashboard and '0xFFFAF8F4' in dashboard
assert all(entry in android for entry in ('PhoneAdvancedSettings(', 'PhoneSipSettings(', 'PhoneAbout(', 'PhoneSimNetwork(', 'settingsStyle=true'))
assert 'ActivityResultContracts.CreateDocument("text/csv")' in android and 'ActivityResultContracts.CreateDocument("application/json")' in android
assert 'history&&!wantsHistory()' in android and 'phoneHistoryCsv(nativeCalls)' in android
export=data('android/app/src/main/java/com/grapsee/phone/PhoneExport.kt')
assert 'rows.take(200)' in export and 'DialRules.normalize(it)==it' in export
assert all(forbidden not in export for forbidden in ('PhoneHistory.read(', 'ContentResolver','row.title','row.carrier'))
assert 'FavoriteStore(applicationContext)' in android and 'PhoneRole.tryAvailableLines(this@MainActivity)' in android
assert 'Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)' in android and 'SEND_SMS' not in android
assert 'Calls.DURATION' in history and 'timestampMillis' in history
for name in ('PhoneKeypad.kt','PhoneHistoryDetail.kt','FavoriteStore.kt','PhoneFavorites.kt','CallNoteStore.kt'):
    path='android/app/src/main/java/com/grapsee/phone/'+name
    assert (ROOT/path).exists()
    assert not any(marker in data(path) for marker in ('555-0104','12025550104','Example line','Example region','PhonePreviewActivity'))
assert 'ROLE_NOT_GRANTED_MESSAGE' in android and 'Settings.ACTION_APPLICATION_DETAILS_SETTINGS' in android
assert 'https://support.google.com/android/answer/12623953' in android
assert 'requestRoleInfo=::openPhoneAppInfo' in android and 'requestRoleHelp=::openRestrictedSettingsHelp' in android
assert 'EnhancedConfirmationManager' not in android and 'Settings.Secure.put' not in android
assert 'historyPermission.launch(Manifest.permission.READ_CALL_LOG)' in android
assert 'granted && PhoneHistory.canRead(this)' in android
assert 'if(!PhoneHistory.canRead(this) && choices.getBoolean("history-enabled",false))' in android
assert 'PhoneHistory.read(this@MainActivity) { active&&wantsHistory() }' in android
assert 'pendingExportAccessVersion=historyAccessVersion' in android
assert ios.count('openURL(url)') == 1 and 'URL(string:"tel:"+n)' in ios
assert 'CNContactStore' not in ios and 'CallKit' not in ios
props = data('android/gradle/wrapper/gradle-wrapper.properties')
assert re.search(r'^distributionSha256Sum=[0-9a-f]{64}$',props,re.M)
project = data('ios/GrapseePhone.xcodeproj/project.pbxproj')
scheme = ET.fromstring(data('ios/GrapseePhone.xcodeproj/xcshareddata/xcschemes/GrapseePhone.xcscheme'))
for product in scheme.findall('.//BuildableReference'):
    assert product.attrib['BlueprintIdentifier'] in project
for path in ['GrapseePhoneApp.swift','PhoneHome.swift','LineStore.swift','Core/DialRules.swift','Assets.xcassets']:
    assert ('"'+path+'"') in project and (ROOT/'ios/GrapseePhone'/path).exists()
for path in (ROOT/'ios/GrapseePhone/Assets.xcassets').rglob('Contents.json'):
    record=json.loads(path.read_text())
    assert record['info']['version']==1
    for item in record.get('images',[]):
        assert (path.parent/item['filename']).is_file()
assert all(str(p).find('xcuserdata')<0 for p in (ROOT/'ios/GrapseePhone.xcodeproj').rglob('*'))
print("PASS: manifest, handoff boundaries, pinned Gradle, shared Xcode scheme, sources and assets")
